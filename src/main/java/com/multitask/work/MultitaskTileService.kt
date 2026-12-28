package com.multitask.work

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Lets the user flip the floating edge handle on/off directly from the Quick Settings shade,
 * and keeps LauncherPreferences synced when the tile is added, removed, or queried.
 */
class MultitaskTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        LauncherPreferences.setQuickTileAdded(this, true)
        refreshTile()
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        LauncherPreferences.setQuickTileAdded(this, false)
    }

    override fun onStartListening() {
        super.onStartListening()
        LauncherPreferences.setQuickTileAdded(this, true)
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val hasOverlayPermission = Settings.canDrawOverlays(this)
        val isRunning = FloatingService.isRunning

        tile.label = "Multitask Launcher"
        when {
            isRunning -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = "Running"
            }
            !hasOverlayPermission -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = "Permission needed"
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = "Stopped"
            }
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()

        if (!Settings.canDrawOverlays(this)) {
            val openApp = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pending = android.app.PendingIntent.getActivity(
                        this,
                        0,
                        openApp,
                        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    startActivityAndCollapse(pending)
                } else {
                    @Suppress("DEPRECATION")
                    startActivity(openApp)
                }
            } catch (_: Exception) {}
            return
        }

        val willRun = !FloatingService.isRunning
        val tile = qsTile
        if (tile != null) {
            tile.state = if (willRun) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = if (willRun) "Running" else "Stopped"
            }
            tile.updateTile()
        }

        val serviceIntent = Intent(this, FloatingService::class.java).apply {
            action = if (willRun) FloatingService.ACTION_START else FloatingService.ACTION_STOP
        }

        val started = try {
            if (willRun) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
            } else {
                startService(serviceIntent)
            }
            true
        } catch (_: Exception) {
            false
        }
        if (!started) {
            refreshTile()
        }
    }
}
