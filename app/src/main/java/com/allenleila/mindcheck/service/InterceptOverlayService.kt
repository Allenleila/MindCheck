package com.allenleila.mindcheck.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.allenleila.mindcheck.ui.theme.MindCheckTheme

class InterceptOverlayService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private lateinit var windowManager: WindowManager
    private var composeView: ComposeView? = null

    private var targetPackage = mutableStateOf("")
    private var targetAppName = mutableStateOf("未知应用")
    private var timeExpired = mutableStateOf(false)

    private val lifecycleRegistry: LifecycleRegistry by lazy { LifecycleRegistry(this) }
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val packageName = intent?.getStringExtra("INTERCEPTED_PACKAGE").orEmpty()
        if (packageName.isBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        targetPackage.value = packageName
        targetAppName.value = getAppLabel(packageName)
        timeExpired.value = intent?.getBooleanExtra("TIME_EXPIRED", false) == true
        AppInterceptorService.markOverlayShown(packageName)

        if (composeView == null) {
            initOverlay()
        } else {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        return START_NOT_STICKY
    }

    private fun initOverlay() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT
        ).apply {
            dimAmount = 0.7f
            gravity = Gravity.CENTER
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@InterceptOverlayService)
            setViewTreeSavedStateRegistryOwner(this@InterceptOverlayService)
            setContent {
                MindCheckTheme {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth(0.9f)
                                .widthIn(max = 760.dp)
                                .padding(16.dp),
                            shape = RoundedCornerShape(28.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                        ) {
                            InterceptContent(
                                packageName = targetPackage.value,
                                appName = targetAppName.value,
                                isTimeExpired = timeExpired.value
                            )
                        }
                    }
                }
            }
        }

        try {
            windowManager.addView(composeView, params)
        } catch (e: Exception) {
            android.util.Log.e("MindCheckDebug", "添加拦截弹窗失败", e)
            AppInterceptorService.markOverlayClosed()
            stopSelf()
            return
        }

        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    @OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
    @Composable
    private fun InterceptContent(packageName: String, appName: String, isTimeExpired: Boolean) {
        var purpose by remember(packageName, isTimeExpired) { mutableStateOf("") }
        var selectedDuration by remember(packageName, isTimeExpired) { mutableStateOf("10") }
        var customDuration by remember(packageName, isTimeExpired) { mutableStateOf("") }
        val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        val contentModifier = Modifier
            .padding(if (isLandscape) 24.dp else 28.dp)
            .verticalScroll(rememberScrollState())

        if (isLandscape) {
            Row(
                modifier = contentModifier,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PurposeColumn(
                    appName = appName,
                    isTimeExpired = isTimeExpired,
                    purpose = purpose,
                    onPurposeChange = { purpose = it },
                    modifier = Modifier.weight(1f)
                )
                DurationColumn(
                    selectedDuration = selectedDuration,
                    customDuration = customDuration,
                    onDurationSelected = {
                        selectedDuration = it
                        customDuration = ""
                    },
                    onCustomDurationChange = {
                        if (it.all(Char::isDigit)) {
                            customDuration = it
                            if (it.isNotBlank()) selectedDuration = CUSTOM_DURATION
                        }
                    },
                    onConfirm = {
                        startCountdown(packageName, selectedDuration, customDuration)
                    },
                    onExit = { exitTargetApp() },
                    confirmText = "确认并开始",
                    showExit = isTimeExpired,
                    enabled = purpose.isNotBlank() && (selectedDuration != CUSTOM_DURATION || customDuration.isNotBlank()),
                    modifier = Modifier.weight(1.15f)
                )
            }
        } else {
            Column(
                modifier = contentModifier,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                PurposeColumn(
                    appName = appName,
                    isTimeExpired = isTimeExpired,
                    purpose = purpose,
                    onPurposeChange = { purpose = it },
                    modifier = Modifier.fillMaxWidth()
                )
                DurationColumn(
                    selectedDuration = selectedDuration,
                    customDuration = customDuration,
                    onDurationSelected = {
                        selectedDuration = it
                        customDuration = ""
                    },
                    onCustomDurationChange = {
                        if (it.all(Char::isDigit)) {
                            customDuration = it
                            if (it.isNotBlank()) selectedDuration = CUSTOM_DURATION
                        }
                    },
                    onConfirm = {
                        startCountdown(packageName, selectedDuration, customDuration)
                    },
                    onExit = { exitTargetApp() },
                    confirmText = "确认意图并开始",
                    showExit = isTimeExpired,
                    enabled = purpose.isNotBlank() && (selectedDuration != CUSTOM_DURATION || customDuration.isNotBlank()),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    @Composable
    private fun PurposeColumn(
        appName: String,
        isTimeExpired: Boolean,
        purpose: String,
        onPurposeChange: (String) -> Unit,
        modifier: Modifier = Modifier
    ) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "MIND CHECK",
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.sp),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isTimeExpired) "专注时间已结束" else "准备进入：$appName",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    textAlign = TextAlign.Center
                )
            }
            OutlinedTextField(
                value = purpose,
                onValueChange = onPurposeChange,
                label = { Text("你的使用目的是什么？") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                singleLine = true
            )
        }
    }

    @OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
    @Composable
    private fun DurationColumn(
        selectedDuration: String,
        customDuration: String,
        onDurationSelected: (String) -> Unit,
        onCustomDurationChange: (String) -> Unit,
        onConfirm: () -> Unit,
        onExit: () -> Unit,
        confirmText: String,
        showExit: Boolean,
        enabled: Boolean,
        modifier: Modifier = Modifier
    ) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = " 计划使用时长（分钟）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DURATION_OPTIONS.forEach { option ->
                    FilterChip(
                        selected = selectedDuration == option,
                        onClick = { onDurationSelected(option) },
                        label = { Text(option) },
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = customDuration,
                onValueChange = onCustomDurationChange,
                label = { Text("或者输入自定义时长") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )

            Button(
                onClick = onConfirm,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                enabled = enabled
            ) {
                Text(confirmText, fontWeight = FontWeight.Bold)
            }

            if (showExit) {
                TextButton(
                    onClick = onExit,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("已完成，退出应用")
                }
            }
        }
    }

    private fun startCountdown(packageName: String, selectedDuration: String, customDuration: String) {
        val durationInt = when (selectedDuration) {
            UNLIMITED_DURATION -> 999
            CUSTOM_DURATION -> customDuration.toIntOrNull() ?: 10
            else -> selectedDuration.toIntOrNull() ?: 10
        }

        startForegroundService(
            Intent(this, FloatingWindowService::class.java).apply {
                putExtra("DURATION_MINUTES", durationInt.coerceAtLeast(1))
                putExtra("TARGET_PACKAGE", packageName)
            }
        )
        stopSelf()
    }

    private fun getAppLabel(packageName: String): String {
        if (packageName.isBlank()) return "未知应用"

        return try {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private fun exitTargetApp() {
        AppInterceptorService.clearSession()
        AppInterceptorService.markOverlayClosed()
        startActivity(Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        })
        stopSelf()
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)

        AppInterceptorService.markOverlayClosed()
        composeView?.let {
            if (it.isAttachedToWindow) {
                try {
                    windowManager.removeView(it)
                } catch (e: Exception) {
                    android.util.Log.w("MindCheckDebug", "移除拦截弹窗失败", e)
                }
            }
        }
        composeView = null
        super.onDestroy()
    }

    companion object {
        private const val UNLIMITED_DURATION = "无限制"
        private const val CUSTOM_DURATION = "自定义"
        private val DURATION_OPTIONS = listOf("3", "5", "10", "15", "20", "30", UNLIMITED_DURATION)
    }
}
