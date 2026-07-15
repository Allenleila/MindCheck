package com.allenleila.mindcheck.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

class MindCheckTileService : TileService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onStartListening() {
        super.onStartListening()
        Thread {
            AccessibilityServiceKeeper.rebindIfEnabledButDisconnected(this)
            mainHandler.post { updateTileState() }
        }.start()
        updateTileState()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val isActive = AppInterceptorService.isRunning ||
            AccessibilityServiceKeeper.isServiceEnabledInSettings(this)

        tile.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (isActive) "专注保护中" else "点击开启保护"
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val isActive = AppInterceptorService.isRunning ||
            AccessibilityServiceKeeper.isServiceEnabledInSettings(this)

        if (isActive) {
            Thread {
                if (!AccessibilityServiceKeeper.setServiceEnabled(this, enabled = false)) {
                    mainHandler.post {
                        AppInterceptorService.instance?.disableSelf()
                        updateTileState()
                    }
                } else {
                    mainHandler.post { updateTileState() }
                }
            }.start()
        } else {
            Thread {
                if (AccessibilityServiceKeeper.setServiceEnabled(this, enabled = true)) {
                    mainHandler.post {
                        Toast.makeText(this, "MindCheck 无障碍已开启", Toast.LENGTH_SHORT).show()
                        updateTileState()
                    }
                    mainHandler.postDelayed({ updateTileState() }, 1200)
                } else {
                    mainHandler.post {
                        Toast.makeText(this, "需要先授予写入安全设置权限", Toast.LENGTH_SHORT).show()
                        openAccessibilitySettings()
                    }
                }
            }.start()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
