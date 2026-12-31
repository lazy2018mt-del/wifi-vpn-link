package com.example.wifivpnlink.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.service.quicksettings.TileService
import com.example.wifivpnlink.model.ThemeMode
import com.example.wifivpnlink.model.VpnTilePreset
import org.json.JSONArray
import org.json.JSONObject

class PrefsStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("wifi_vpn_link_prefs", Context.MODE_PRIVATE)

    val builtInPresets: List<VpnTilePreset> = listOf(
        VpnTilePreset(
            id = "preset_web3jsq",
            fallbackName = "Web3加速器",
            component = "com.web3jsq.web3jsq/com.web3jsq.web3jsq.VpnTileSerrvice"
        ),
        VpnTilePreset(
            id = "preset_clash",
            fallbackName = "Clash",
            component = "com.follow.clash/com.follow.clash.TileService"
        )
    )

    fun getExcludedSsids(): Set<String> =
        prefs.getStringSet("excluded_ssids", emptySet())?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
            ?: emptySet()

    fun setExcludedSsids(ssids: Set<String>) {
        prefs.edit().putStringSet("excluded_ssids", ssids.map { it.trim() }.filter { it.isNotEmpty() }.toSet()).apply()
    }

    fun getDisconnectDelaySec(): Int = prefs.getInt("disconnect_delay_sec", 4)
    fun setDisconnectDelaySec(sec: Int) = prefs.edit().putInt("disconnect_delay_sec", sec.coerceIn(0, 30)).apply()

    fun getOnlyStopIfAppStarted(): Boolean = prefs.getBoolean("only_stop_if_app_started", true)
    fun setOnlyStopIfAppStarted(v: Boolean) = prefs.edit().putBoolean("only_stop_if_app_started", v).apply()

    fun getThemeMode(): ThemeMode =
        runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", "SYSTEM")!!) }.getOrDefault(ThemeMode.SYSTEM)

    fun setThemeMode(mode: ThemeMode) = prefs.edit().putString("theme_mode", mode.name).apply()

    fun getProbeUrl(): String =
        prefs.getString("probe_url", DEFAULT_PROBE_URL)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_PROBE_URL

    fun setProbeUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        prefs.edit().putString("probe_url", normalized).apply()
    }

    fun getCustomTiles(): List<VpnTilePreset> {
        val raw = prefs.getString("custom_tiles", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        VpnTilePreset(
                            id = o.getString("id"),
                            fallbackName = o.optString("label", "自定义 VPN"),
                            component = o.getString("component"),
                            isCustom = true
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addCustomTile(component: String, customLabel: String? = null) {
        val normalized = component.trim()
        if (!normalized.contains("/")) return
        val current = getCustomTiles().toMutableList()
        current.removeAll { it.component == normalized }
        current.add(
            VpnTilePreset(
                id = "custom_${normalized.hashCode()}",
                fallbackName = customLabel?.takeIf { it.isNotBlank() } ?: "自定义 VPN",
                component = normalized,
                isCustom = true
            )
        )
        val arr = JSONArray()
        current.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("label", it.fallbackName)
                put("component", it.component)
            })
        }
        prefs.edit().putString("custom_tiles", arr.toString()).apply()
    }

    fun allTiles(): List<VpnTilePreset> = builtInPresets + getCustomTiles()

    fun getSelectedTileId(): String = prefs.getString("selected_tile_id", builtInPresets.first().id) ?: builtInPresets.first().id
    fun setSelectedTileId(id: String) = prefs.edit().putString("selected_tile_id", id).apply()

    fun getSelectedTile(): VpnTilePreset {
        val id = getSelectedTileId()
        return allTiles().firstOrNull { it.id == id } ?: builtInPresets.first()
    }

    /** 仅返回桌面应用名，不暴露包名 */
    fun resolveDisplayName(preset: VpnTilePreset): Pair<String, Boolean> {
        val pkg = preset.component.substringBefore("/", "")
        if (pkg.isBlank()) return preset.fallbackName to false
        return try {
            val info = context.packageManager.getApplicationInfo(pkg, 0)
            val label = context.packageManager.getApplicationLabel(info).toString().trim()
            (label.ifBlank { preset.fallbackName }) to true
        } catch (_: PackageManager.NameNotFoundException) {
            "${preset.fallbackName}（未安装）" to false
        }
    }

    /** 扫描系统里声明了 QS_TILE 的服务，供“新增自定义磁贴”选择 */
    fun scanSystemQsTiles(): List<VpnTilePreset> {
        val intent = Intent(TileService.ACTION_QS_TILE)
        val resolved = context.packageManager.queryIntentServices(intent, PackageManager.MATCH_ALL)
        return resolved.mapNotNull { ri ->
            val si = ri.serviceInfo ?: return@mapNotNull null
            if (si.packageName == context.packageName) return@mapNotNull null
            val appName = context.packageManager.getApplicationLabel(si.applicationInfo).toString().trim()
            val comp = "${si.packageName}/${si.name}"
            VpnTilePreset(
                id = "sys_${comp.hashCode()}",
                fallbackName = appName.ifBlank { "磁贴服务" },
                component = comp,
                isCustom = true
            )
        }.distinctBy { it.component }
    }

    companion object {
        const val DEFAULT_PROBE_URL = "https://www.google.com"
    }
}
