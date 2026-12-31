package com.example.wifivpnlink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.wifivpnlink.data.PrefsStore
import com.example.wifivpnlink.model.RuntimeSnapshot
import com.example.wifivpnlink.model.ThemeMode
import com.example.wifivpnlink.service.WifiMonitorService

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    prefs: PrefsStore,
    snapshot: RuntimeSnapshot,
    themeMode: ThemeMode,
    onToggleMonitor: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onExcludedChange: (Set<String>) -> Unit,
    onOnlyStopChanged: (Boolean) -> Unit,
    onTileAddedOrSelected: () -> Unit
) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var excludedSsids by remember { mutableStateOf(prefs.getExcludedSsids()) }
    var newSsid by remember { mutableStateOf("") }
    var probeUrlInput by remember { mutableStateOf(prefs.getProbeUrl()) }
    var onlyStopIfAppStarted by remember { mutableStateOf(prefs.getOnlyStopIfAppStarted()) }
    var showPicker by remember { mutableStateOf(false) }
    var selectedTile by remember { mutableStateOf(prefs.getSelectedTile()) }
    val (tileDisplayName, tileInstalled) = prefs.resolveDisplayName(selectedTile)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Wi-Fi VPN Link") },
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    if (snapshot.serviceRunning) "监控运行中" else "监控已停止",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "当前 Wi-Fi：${snapshot.currentSsid ?: "未连接（蜂窝直连）"}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Switch(checked = snapshot.serviceRunning, onCheckedChange = { onToggleMonitor() })
                        }
                        Spacer(Modifier.height(8.dp))
                        val reachable = snapshot.googleReachable
                        val probeText = when {
                            snapshot.excludedHit -> "已命中排除名单（跳过探测）"
                            reachable == null -> "尚未探测"
                            reachable -> "目标可达"
                            else -> "目标不可达"
                        }
                        Text(
                            "探测：$probeText  ·  VPN：${if (snapshot.vpnActive) "已连接" else "未连接"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text("目标地址：${prefs.getProbeUrl()}", style = MaterialTheme.typography.bodySmall)
                        Text("最近动作：${snapshot.lastAction}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("自定义连通性探测", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = probeUrlInput,
                            onValueChange = { probeUrlInput = it },
                            label = { Text("探测目标 URL") },
                            placeholder = { Text(PrefsStore.DEFAULT_PROBE_URL) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            FilledTonalButton(onClick = {
                                prefs.setProbeUrl(probeUrlInput)
                                probeUrlInput = prefs.getProbeUrl()
                                WifiMonitorService.probeNow(context)
                            }) {
                                Text("保存并立即检测")
                            }
                        }
                    }
                }
            }

            item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("VPN 磁贴联动", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(tileDisplayName, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (tileInstalled) "断网自动联动关闭" else "请先安装或配置有效磁贴",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            FilledTonalButton(onClick = { showPicker = true }) {
                                Text("切换 / 新增")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("仅关闭本 App 拉起的 VPN", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = onlyStopIfAppStarted,
                                onCheckedChange = {
                                    onlyStopIfAppStarted = it
                                    prefs.setOnlyStopIfAppStarted(it)
                                    onOnlyStopChanged(it)
                                }
                            )
                        }
                    }
                }
            }

            item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("排除 Wi-Fi 列表（命中不测也不启）", style = MaterialTheme.typography.titleMedium)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newSsid,
                                onValueChange = { newSsid = it },
                                label = { Text("输入 Wi-Fi 名称") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(onClick = {
                                val trimmed = newSsid.trim()
                                if (trimmed.isNotEmpty()) {
                                    excludedSsids = excludedSsids + trimmed
                                    prefs.setExcludedSsids(excludedSsids)
                                    onExcludedChange(excludedSsids)
                                    newSsid = ""
                                }
                            }) {
                                Icon(Icons.Default.Add, contentDescription = null)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            excludedSsids.forEach { ssid ->
                                InputChip(
                                    selected = false,
                                    onClick = {
                                        excludedSsids = excludedSsids - ssid
                                        prefs.setExcludedSsids(excludedSsids)
                                        onExcludedChange(excludedSsids)
                                    },
                                    label = { Text(ssid) },
                                    trailingIcon = { Icon(Icons.Default.Close, contentDescription = null) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("外观与壁纸取色", style = MaterialTheme.typography.titleMedium)
                        val options = listOf(
                            ThemeMode.SYSTEM to "跟随系统",
                            ThemeMode.LIGHT to "浅色",
                            ThemeMode.DARK to "深色"
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            options.forEachIndexed { idx, (mode, label) ->
                                SegmentedButton(
                                    selected = themeMode == mode,
                                    onClick = { onThemeChange(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("运行日志", style = MaterialTheme.typography.titleMedium)
                        snapshot.logs.take(25).forEach { line ->
                            Text(line, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        TilePickerSheet(
            prefs = prefs,
            tiles = prefs.allTiles(),
            selectedId = selectedTile.id,
            onSelect = { tile ->
                prefs.setSelectedTileId(tile.id)
                selectedTile = tile
                showPicker = false
                onTileAddedOrSelected()
            },
            onAddCustom = { comp, label ->
                prefs.addCustomTile(comp, label)
                val added = prefs.allTiles().last()
                prefs.setSelectedTileId(added.id)
                selectedTile = added
                showPicker = false
                onTileAddedOrSelected()
            },
            onDismiss = { showPicker = false }
        )
    }
}
