package com.example.wifivpnlink.model

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class VpnTilePreset(
    val id: String,
    val fallbackName: String,
    val component: String, // 包名/Service类名
    val isCustom: Boolean = false
)

data class RuntimeSnapshot(
    val serviceRunning: Boolean = false,
    val currentSsid: String? = null,
    val excludedHit: Boolean = false,
    val googleReachable: Boolean? = null,
    val vpnActive: Boolean = false,
    val controlledByApp: Boolean = false,
    val lastAction: String = "待机",
    val logs: List<String> = emptyList()
)
