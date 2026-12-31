package com.example.wifivpnlink.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.wifivpnlink.data.PrefsStore
import com.example.wifivpnlink.model.VpnTilePreset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TilePickerSheet(
    prefs: PrefsStore,
    tiles: List<VpnTilePreset>,
    selectedId: String,
    onSelect: (VpnTilePreset) -> Unit,
    onAddCustom: (component: String, label: String) -> Unit,
    onDismiss: () -> Unit
) {
    var showAddForm by remember { mutableStateOf(false) }
    var customComponent by remember { mutableStateOf("") }
    var customLabel by remember { mutableStateOf("") }
    val scanned = remember { prefs.scanSystemQsTiles() }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("选择联动 VPN 磁贴", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { showAddForm = !showAddForm }) {
                    Text(if (showAddForm) "返回列表" else "新增磁贴")
                }
            }

            if (showAddForm) {
                OutlinedTextField(
                    value = customLabel,
                    onValueChange = { customLabel = it },
                    label = { Text("桌面显示名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = customComponent,
                    onValueChange = { customComponent = it },
                    label = { Text("磁贴组件（包名/Service类名）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (customComponent.contains("/")) {
                            onAddCustom(customComponent, customLabel)
                            showAddForm = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("保存自定义磁贴")
                }

                if (scanned.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("从系统磁贴快捷填入", style = MaterialTheme.typography.labelLarge)
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(scanned, key = { it.component }) { item ->
                            val (displayName, _) = prefs.resolveDisplayName(item)
                            ListItem(
                                headlineContent = { Text(displayName) },
                                supportingContent = { Text(if (item.isCustom) "系统快捷磁贴" else "预设") },
                                modifier = Modifier.clickable {
                                    customLabel = displayName
                                    customComponent = item.component
                                }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(tiles, key = { it.id }) { item ->
                        val (displayName, installed) = prefs.resolveDisplayName(item)
                        ListItem(
                            headlineContent = { Text(displayName) },
                            supportingContent = {
                                Text(
                                    when {
                                        !installed -> "未安装对应应用"
                                        item.isCustom -> "自定义磁贴"
                                        else -> "内置预设"
                                    }
                                )
                            },
                            leadingContent = {
                                RadioButton(selected = item.id == selectedId, onClick = { onSelect(item) })
                            },
                            modifier = Modifier.clickable { onSelect(item) }
                        )
                        HorizontalDivider()
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
