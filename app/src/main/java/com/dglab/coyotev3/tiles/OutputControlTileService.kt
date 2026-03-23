package com.dglab.coyotev3.tiles

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.dglab.coyotev3.control.ACTION_SET_OUTPUT_ENABLED
import com.dglab.coyotev3.control.EXTRA_OUTPUT_ENABLED
import com.dglab.coyotev3.data.AppSettingsStore

class OutputControlTileService : TileService() {
    private lateinit var settingsStore: AppSettingsStore

    override fun onCreate() {
        super.onCreate()
        settingsStore = AppSettingsStore(applicationContext)
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTile(settingsStore.isOutputEnabled())
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val enabled = !settingsStore.isOutputEnabled()
        settingsStore.setOutputEnabled(enabled)
        sendBroadcast(
            Intent(ACTION_SET_OUTPUT_ENABLED)
                .setPackage(packageName)
                .putExtra(EXTRA_OUTPUT_ENABLED, enabled)
        )
        updateTile(enabled)
    }

    private fun updateTile(enabled: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (enabled) "输出: 开" else "输出: 关"
        tile.updateTile()
    }
}

object OutputTileSync {
    fun requestRefresh(context: android.content.Context) {
        TileService.requestListeningState(
            context,
            ComponentName(context, OutputControlTileService::class.java)
        )
    }
}
