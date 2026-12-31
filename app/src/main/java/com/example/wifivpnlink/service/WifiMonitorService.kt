package com.example.wifivpnlink.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.wifivpnlink.R
import com.example.wifivpnlink.data.PrefsStore
import com.example.wifivpnlink.model.RuntimeSnapshot
import com.example.wifivpnlink.root.RootHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WifiMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var prefs: PrefsStore
    private lateinit var cm: ConnectivityManager

    private var activeWifiNetwork: Network? = null
    private var lastTriggeredKey: String? = null
    private var controlledByApp = false
    private var disconnectJob: Job? = null
    private var evaluateJob: Job? = null

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            disconnectJob?.cancel()
            activeWifiNetwork = network
            scheduleEvaluate(network, force = false)
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            ) {
                disconnectJob?.cancel()
                activeWifiNetwork = network
            }
        }

        override fun onLost(network: Network) {
            if (activeWifiNetwork == network) {
                activeWifiNetwork = null
                lastTriggeredKey = null
                scheduleDisconnect()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsStore(this)
        cm = getSystemService(ConnectivityManager::class.java)
        startForeground(NOTIF_ID, buildNotification("监控已启动，等待 Wi-Fi 状态"))
        updateState { it.copy(serviceRunning = true) }
        appendLog("前台监控服务已启动")
        registerWifiCallback()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_PROBE_NOW) {
            val targetNetwork = activeWifiNetwork ?: cm.activeNetwork
            scheduleEvaluate(targetNetwork, force = true, skipDebounce = true)
        }
        return START_STICKY
    }

    private fun registerWifiCallback() {
        val req = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        cm.registerNetworkCallback(req, networkCallback)
    }

    private fun scheduleEvaluate(
        network: Network?,
        force: Boolean,
        skipDebounce: Boolean = false
    ) {
        evaluateJob?.cancel()
        evaluateJob = scope.launch(Dispatchers.IO) {
            if (!skipDebounce) {
                delay(2500)
            }
            val ssid = readCurrentSsid()
            val excluded = isExcluded(ssid)
            updateState { it.copy(currentSsid = ssid, excludedHit = excluded) }

            if (excluded && !force) {
                appendLog("命中排除 Wi-Fi（${ssid ?: "未知"}），跳过探测与 VPN")
                updateNotification("已排除 Wi-Fi：${ssid ?: "未知"}")
                return@launch
            }

            val key = "${network?.networkHandle ?: 0L}_${ssid.orEmpty()}"
            if (!force && key == lastTriggeredKey) return@launch

            val probeUrl = prefs.getProbeUrl()
            appendLog("预检目标：$probeUrl")

            val preResult = probeUrl(probeUrl, bindNetwork = network)
            val vpnBefore = RootHelper.isVpnInterfaceUp()
            updateState {
                it.copy(
                    googleReachable = preResult.ok,
                    vpnActive = vpnBefore,
                    lastAction = "预检 ${if (preResult.ok) "可达" else "不通"}（${preResult.detail}）"
                )
            }

            if (preResult.ok) {
                appendLog("预检可达（${preResult.detail}），无需启动 VPN")
                updateNotification("直连正常（$probeUrl）")
                return@launch
            }

            lastTriggeredKey = key
            if (!vpnBefore) {
                val tile = prefs.getSelectedTile()
                val clicked = RootHelper.clickTile(tile.component)
                controlledByApp = clicked
                val (displayName, _) = prefs.resolveDisplayName(tile)
                appendLog("预检不通（${preResult.detail}）-> 触发 $displayName（${if (clicked) "成功" else "失败"}）")
                updateState {
                    it.copy(
                        controlledByApp = controlledByApp,
                        lastAction = "已触发 VPN，等待复检..."
                    )
                }
                updateNotification("已触发 VPN，正在复检...")

                // 等 VPN 磁贴拉起并建立 TUN 路由后再做二次复检（防死循环：绝不再点磁贴）
                delay(3500)
                val postResult = probeUrl(probeUrl, bindNetwork = null)
                val vpnAfter = RootHelper.isVpnInterfaceUp()
                val postText = if (postResult.ok) {
                    "复检可达（${postResult.detail}）"
                } else {
                    "复检仍不通（${postResult.detail}）"
                }
                appendLog("VPN 启动后$postText")
                updateState {
                    it.copy(
                        googleReachable = postResult.ok,
                        vpnActive = vpnAfter,
                        lastAction = postText
                    )
                }
                updateNotification(postText)
            } else {
                appendLog("预检不通（${preResult.detail}），但 VPN 已在线；执行复检")
                val postResult = probeUrl(probeUrl, bindNetwork = null)
                val postText = if (postResult.ok) {
                    "VPN 在线且复检可达（${postResult.detail}）"
                } else {
                    "VPN 在线但复检仍不通（${postResult.detail}）"
                }
                appendLog(postText)
                updateState {
                    it.copy(
                        googleReachable = postResult.ok,
                        vpnActive = true,
                        lastAction = postText
                    )
                }
            }
        }
    }

    private data class ProbeResult(val ok: Boolean, val detail: String)

    private fun probeUrl(rawUrl: String, bindNetwork: Network?): ProbeResult {
        val target = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            rawUrl
        } else {
            "https://$rawUrl"
        }
        return runCatching {
            val url = URL(target)
            val conn = (bindNetwork?.openConnection(url) ?: url.openConnection()) as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 4000
            conn.readTimeout = 4000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "Mozilla/5.0")
            try {
                conn.connect()
                val code = conn.responseCode
                val ok = code in 200..399
                ProbeResult(ok = ok, detail = "HTTP $code")
            } finally {
                conn.disconnect()
            }
        }.getOrElse { e ->
            ProbeResult(ok = false, detail = e.javaClass.simpleName)
        }
    }

    private fun scheduleDisconnect() {
        disconnectJob?.cancel()
        val delayMs = prefs.getDisconnectDelaySec() * 1000L
        disconnectJob = scope.launch(Dispatchers.IO) {
            if (delayMs > 0) delay(delayMs)
            if (activeWifiNetwork != null) return@launch

            val vpnUp = RootHelper.isVpnInterfaceUp()
            val shouldStop = vpnUp && (!prefs.getOnlyStopIfAppStarted() || controlledByApp)
            if (shouldStop) {
                val tile = prefs.getSelectedTile()
                val ok = RootHelper.clickTile(tile.component)
                controlledByApp = false
                val (displayName, _) = prefs.resolveDisplayName(tile)
                appendLog("Wi-Fi 断开 -> 关闭 $displayName（${if (ok) "成功" else "失败"}）")
                updateState {
                    it.copy(
                        currentSsid = null,
                        vpnActive = RootHelper.isVpnInterfaceUp(),
                        controlledByApp = false,
                        lastAction = "已断开 VPN"
                    )
                }
                updateNotification("Wi-Fi 已断开，已停用 VPN")
            } else {
                controlledByApp = false
                updateState {
                    it.copy(
                        currentSsid = null,
                        vpnActive = vpnUp,
                        controlledByApp = false,
                        lastAction = "Wi-Fi 已断开"
                    )
                }
                updateNotification("Wi-Fi 已断开，走蜂窝直连")
            }
        }
    }

    private fun isExcluded(ssid: String?): Boolean {
        if (ssid.isNullOrBlank()) return false
        val target = ssid.trim().lowercase(Locale.ROOT)
        return prefs.getExcludedSsids().any { it.lowercase(Locale.ROOT) == target }
    }

    @Suppress("DEPRECATION")
    private fun readCurrentSsid(): String? {
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val raw = wm?.connectionInfo?.ssid
        if (!raw.isNullOrBlank() && raw != "<unknown ssid>") {
            return raw.removeSurrounding("\"")
        }
        val lp: LinkProperties? = activeWifiNetwork?.let { cm.getLinkProperties(it) }
        return lp?.interfaceName
    }

    private fun appendLog(msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        updateState { state ->
            val next = (listOf("[$ts] $msg") + state.logs).take(120)
            state.copy(logs = next)
        }
    }

    private fun updateState(transform: (RuntimeSnapshot) -> RuntimeSnapshot) {
        _state.value = transform(_state.value)
    }

    private fun buildNotification(text: String): Notification {
        val mgr = getSystemService(NotificationManager::class.java)
        if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Wi-Fi VPN 联动监控", NotificationManager.IMPORTANCE_LOW)
            )
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_monitor)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.notify(NOTIF_ID, buildNotification(text))
    }

    override fun onDestroy() {
        evaluateJob?.cancel()
        disconnectJob?.cancel()
        runCatching { cm.unregisterNetworkCallback(networkCallback) }
        updateState { it.copy(serviceRunning = false, lastAction = "监控已停止") }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_PROBE_NOW = "com.example.wifivpnlink.action.PROBE_NOW"
        private const val CHANNEL_ID = "wifi_vpn_link_channel"
        private const val NOTIF_ID = 1001

        private val _state = MutableStateFlow(RuntimeSnapshot())
        val state: StateFlow<RuntimeSnapshot> = _state.asStateFlow()

        fun toggle(context: Context) {
            val intent = Intent(context, WifiMonitorService::class.java)
            if (_state.value.serviceRunning) {
                context.stopService(intent)
            } else {
                context.startForegroundService(intent)
            }
        }

        fun probeNow(context: Context) {
            val intent = Intent(context, WifiMonitorService::class.java).apply {
                action = ACTION_PROBE_NOW
            }
            context.startForegroundService(intent)
        }
    }
}
