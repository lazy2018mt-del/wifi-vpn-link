package com.example.wifivpnlink

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.wifivpnlink.service.WifiMonitorService

class MonitorTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        WifiMonitorService.toggle(this)
        val nextActive = !WifiMonitorService.state.value.serviceRunning
        qsTile?.apply {
            state = if (nextActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            subtitle = if (nextActive) "监控中" else "已停止"
            updateTile()
        }
    }

    private fun syncTile() {
        val active = WifiMonitorService.state.value.serviceRunning
        qsTile?.apply {
            state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            subtitle = if (active) "监控中" else "已停止"
            updateTile()
        }
    }
}
