package com.example.wifivpnlink

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.wifivpnlink.data.PrefsStore
import com.example.wifivpnlink.service.WifiMonitorService
import com.example.wifivpnlink.ui.MainScreen
import com.example.wifivpnlink.ui.WifiVpnLinkTheme

class MainActivity : ComponentActivity() {

    private val notifPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val prefs = PrefsStore(this)

        setContent {
            var themeMode by remember { mutableStateOf(prefs.getThemeMode()) }
            val snapshot by WifiMonitorService.state.collectAsState()

            WifiVpnLinkTheme(themeMode = themeMode) {
                MainScreen(
                    prefs = prefs,
                    snapshot = snapshot,
                    themeMode = themeMode,
                    onToggleMonitor = { WifiMonitorService.toggle(this) },
                    onThemeChange = {
                        themeMode = it
                        prefs.setThemeMode(it)
                    },
                    onExcludedChange = {},
                    onOnlyStopChanged = {},
                    onTileAddedOrSelected = {}
                )
            }
        }
    }
}
