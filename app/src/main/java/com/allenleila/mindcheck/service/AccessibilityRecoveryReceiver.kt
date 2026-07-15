package com.allenleila.mindcheck.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class AccessibilityRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (!AccessibilityServiceKeeper.hasWriteSecureSettingsPermission(context)) {
            return
        }

        val rebound = AccessibilityServiceKeeper.rebindIfEnabledButDisconnected(context)
        Log.d("MindCheckDebug", "Accessibility recovery check: action=$action, rebound=$rebound")
    }
}
