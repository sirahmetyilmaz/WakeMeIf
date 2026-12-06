package com.wakemeif

import android.content.Context
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.text.format.DateFormat
import java.util.Date

/**
 * Quick Settings tile: one tap pauses every alarm for [Store.pauseMinutes] (e.g. during a meeting),
 * another tap resumes. Long press opens the settings.
 */
class PauseTileService : TileService() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(Appearance.wrap(base))
    }

    override fun onStartListening() {
        super.onStartListening()
        render()
    }

    override fun onClick() {
        super.onClick()
        val store = Store(this)
        when {
            store.isPaused() -> store.pausedUntil = 0L
            !store.masterEnabled -> store.masterEnabled = true
            else -> store.pausedUntil = System.currentTimeMillis() + store.pauseMinutes * 60_000L
        }
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val store = Store(this)
        val active = store.masterEnabled && !store.isPaused()
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat)
        tile.label = getString(R.string.app_name)
        tile.subtitle = when {
            store.isPaused() -> getString(R.string.tile_paused, DateFormat.getTimeFormat(this).format(Date(store.pausedUntil)))
            !store.masterEnabled -> getString(R.string.tile_off)
            else -> getString(R.string.tile_on)
        }
        tile.updateTile()
    }
}
