package com.allenleila.mindcheck.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

object AccessibilityServiceKeeper {
    private const val REBIND_DELAY_MS = 1000L

    fun serviceComponentName(context: Context): String {
        return ComponentName(context, AppInterceptorService::class.java).flattenToString()
    }

    fun hasWriteSecureSettingsPermission(context: Context): Boolean {
        return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
    }

    fun getEnabledServices(context: Context): MutableSet<String> {
        val raw = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()

        return raw
            .split(':')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableSet()
    }

    fun isServiceEnabledInSettings(context: Context): Boolean {
        return getEnabledServices(context).contains(serviceComponentName(context))
    }

    fun setServiceEnabled(context: Context, enabled: Boolean, forceRebind: Boolean = false): Boolean {
        if (!hasWriteSecureSettingsPermission(context)) return false

        return try {
            val componentName = serviceComponentName(context)
            val services = getEnabledServices(context)

            if (enabled) {
                Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)

                if (forceRebind || services.contains(componentName)) {
                    services.remove(componentName)
                    putEnabledServices(context, services)
                    Thread.sleep(REBIND_DELAY_MS)
                }

                services.add(componentName)
            } else {
                services.remove(componentName)
            }

            putEnabledServices(context, services)

            if (!enabled && services.isEmpty()) {
                Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
            }

            true
        } catch (e: Exception) {
            android.util.Log.w("MindCheckDebug", "切换无障碍安全设置失败", e)
            false
        }
    }

    fun rebindIfEnabledButDisconnected(context: Context): Boolean {
        if (AppInterceptorService.isRunning) return false
        if (!isServiceEnabledInSettings(context)) return false

        android.util.Log.w("MindCheckDebug", "无障碍设置仍启用但服务未连接，尝试重新绑定")
        return setServiceEnabled(context, enabled = true, forceRebind = true)
    }

    private fun putEnabledServices(context: Context, services: Set<String>) {
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            services.joinToString(":")
        )
    }
}
