package com.allenleila.mindcheck.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.view.accessibility.AccessibilityEvent

class AppInterceptorService : AccessibilityService() {

    companion object {
        private const val SELF_PACKAGE = "com.allenleila.mindcheck"

        var instance: AppInterceptorService? = null
        val isRunning: Boolean get() = instance != null
        var activeSessionPackage: String? = null
        var overlayTargetPackage: String? = null
        var isOverlayShowing = false
        var isTimerRunning = false

        fun markOverlayShown(packageName: String) {
            overlayTargetPackage = packageName
            isOverlayShowing = true
        }

        fun markOverlayClosed() {
            overlayTargetPackage = null
            isOverlayShowing = false
        }

        fun markSessionStarted(packageName: String?) {
            activeSessionPackage = packageName
            isTimerRunning = packageName != null
        }

        fun clearSession() {
            activeSessionPackage = null
            isTimerRunning = false
        }
    }

    private var controlledApps = mutableSetOf<String>()
    private lateinit var prefs: SharedPreferences
    private var lastOverlayRequestAt = 0L
    private var lastOverlayRequestPackage: String? = null

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "controlled_apps") {
            loadControlledApps()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        prefs = getSharedPreferences("MindCheckPrefs", Context.MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        loadControlledApps()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val packageName = event.packageName?.toString() ?: return
        android.util.Log.d(
            "MindCheckDebug",
            "窗口变化 -> 当前: $packageName, 放行: $activeSessionPackage, 弹窗: $overlayTargetPackage/$isOverlayShowing, 计时: $isTimerRunning"
        )

        if (packageName == SELF_PACKAGE || isTransientSystemPackage(packageName)) {
            return
        }

        val activePackage = activeSessionPackage
        if (isTimerRunning && activePackage != null && packageName != activePackage) {
            android.util.Log.d("MindCheckDebug", "提前离开 $activePackage 到 $packageName，结束任务")
            finishCurrentTask()
            return
        }

        if (!controlledApps.contains(packageName)) {
            if (isOverlayShowing) {
                android.util.Log.d("MindCheckDebug", "离开拦截目标到 $packageName，关闭弹窗")
                stopService(Intent(this, InterceptOverlayService::class.java))
                markOverlayClosed()
            }
            return
        }

        if (packageName == activePackage) return
        if (isOverlayShowing && overlayTargetPackage == packageName) return

        requestOverlay(packageName, isTimeExpired = false)
    }

    fun showTimeExpiredOverlay(packageName: String) {
        requestOverlay(packageName, isTimeExpired = true)
    }

    private fun requestOverlay(packageName: String, isTimeExpired: Boolean) {
        val now = System.currentTimeMillis()
        if (lastOverlayRequestPackage == packageName && now - lastOverlayRequestAt < 1_500L) {
            return
        }

        lastOverlayRequestAt = now
        lastOverlayRequestPackage = packageName
        markOverlayShown(packageName)

        android.util.Log.d("MindCheckDebug", "触发弹窗: $packageName, timeExpired=$isTimeExpired")
        startService(
            Intent(this, InterceptOverlayService::class.java).apply {
                putExtra("INTERCEPTED_PACKAGE", packageName)
                putExtra("TIME_EXPIRED", isTimeExpired)
            }
        )
    }

    private fun finishCurrentTask() {
        stopService(Intent(this, InterceptOverlayService::class.java))
        stopService(Intent(this, FloatingWindowService::class.java))
        markOverlayClosed()
        clearSession()
    }

    private fun isTransientSystemPackage(packageName: String): Boolean {
        if (packageName.contains("launcher") || packageName.endsWith(".home")) {
            return false
        }

        return packageName == "android" ||
            packageName == "com.android.systemui" ||
            packageName.contains("input") ||
            packageName.contains("coloros") ||
            packageName.contains("oplus") ||
            packageName.contains("sidebar") ||
            packageName.contains("settings") ||
            packageName.contains("permission")
    }

    override fun onInterrupt() {
        instance = null
        unregisterPrefsListener()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        unregisterPrefsListener()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        unregisterPrefsListener()
        super.onDestroy()
    }

    private fun loadControlledApps() {
        controlledApps = prefs.getStringSet("controlled_apps", emptySet())?.toMutableSet() ?: mutableSetOf()
    }

    private fun unregisterPrefsListener() {
        if (::prefs.isInitialized) {
            prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        }
    }
}
