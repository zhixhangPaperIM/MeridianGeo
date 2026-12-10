package io.meridian.geotz.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.meridian.geotz.R
import io.meridian.geotz.core.privilege.TimezoneSanitizer

class MeridianTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val state = LocationMockService.runtimeState.value
        if (state.isRunning) {
            LocationMockService.stopAndRestore(this)
            qsTile?.let { tile ->
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = ""
                }
                tile.updateTile()
            }
        } else {
            qsTile?.let { tile ->
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Syncing..."
                }
                tile.updateTile()
            }
            LocationMockService.startSyncFromIp(this)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val state = LocationMockService.runtimeState.value
        tile.label = getString(R.string.qs_tile_label)
        if (state.isRunning) {
            tile.state = Tile.STATE_ACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val city = state.cityLabel.ifBlank { state.timezoneId }
                val offset = TimezoneSanitizer.formatUtcOffset(state.timezoneId)
                tile.subtitle = "$city · $offset"
            }
        } else {
            tile.state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = TimezoneSanitizer.formatUtcOffset(java.util.TimeZone.getDefault().id)
            }
        }
        tile.updateTile()
    }
}
