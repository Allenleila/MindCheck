package com.allenleila.mindcheck

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.icu.text.AlphabeticIndex
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import com.allenleila.mindcheck.service.AccessibilityServiceKeeper
import com.allenleila.mindcheck.service.AppInterceptorService
import com.allenleila.mindcheck.ui.theme.MindCheckTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val interceptedApp = intent.getStringExtra("INTERCEPTED_PACKAGE")
        val isTimeExpired = intent.getBooleanExtra("TIME_EXPIRED", false)

        setContent {
            MindCheckTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (interceptedApp != null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (isTimeExpired) {
                                ExpiredScreen { action -> handleExpiredAction(action) }
                            } else {
                                Text("正在拦截: $interceptedApp")
                            }
                        }
                    } else {
                        MainNavigationContainer()
                    }
                }
            }
        }
    }

    private fun handleExpiredAction(action: String) {
        if (action == "FINISH") {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(homeIntent)
            finish()
        } else {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }
}

@Composable
fun MainNavigationContainer() {
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text("首页") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    label = { Text("受控应用") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> HomeScreen()
                1 -> AppSelectionScreen()
            }
        }
    }
}

@Composable
fun HomeScreen() {
    val context = LocalContext.current

    var hasA11y by remember { mutableStateOf(false) }
    var hasOverlay by remember { mutableStateOf(false) }
    var isIgnoringBattery by remember { mutableStateOf(false) }
    var lastAccessibilityRecoveryAt by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            if (!AppInterceptorService.isRunning &&
                AccessibilityServiceKeeper.isServiceEnabledInSettings(context) &&
                now - lastAccessibilityRecoveryAt > 30_000L
            ) {
                AccessibilityServiceKeeper.rebindIfEnabledButDisconnected(context)
                lastAccessibilityRecoveryAt = now
            }

            hasA11y = AppInterceptorService.isRunning
            hasOverlay = Settings.canDrawOverlays(context)
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            isIgnoringBattery = powerManager.isIgnoringBatteryOptimizations(context.packageName)
            delay(1000)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "MindCheck",
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black),
            color = MaterialTheme.colorScheme.primary
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            )
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("专注助手已就绪", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "MindCheck 会在你打开受控应用前要求输入使用意图，并在任务结束后自动锁定，帮助你拿回时间主权。",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Text("状态检查", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

        PermissionRow("无障碍服务", "用于监测应用启动", hasA11y) {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        PermissionRow("悬浮窗权限", "用于显示拦截弹窗", hasOverlay) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
            )
        }

        PermissionRow("忽略电池优化", "降低后台服务被系统关闭的概率", isIgnoringBattery) {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}

@Composable
fun PermissionRow(title: String, desc: String, isOk: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { if (!isOk) onClick() },
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            if (isOk) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF4CAF50))
            } else {
                Text("去设置", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun AppSelectionScreen() {
    val context = LocalContext.current
    val packageManager = context.packageManager
    val prefs = remember { context.getSharedPreferences("MindCheckPrefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var installedApps by remember { mutableStateOf(listOf<AppItem>()) }
    var selectedPackages by remember {
        mutableStateOf(prefs.getStringSet("controlled_apps", emptySet()) ?: emptySet())
    }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        installedApps = getInstalledApps(packageManager)
        isLoading = false
    }

    val filteredApps = remember(installedApps, searchQuery) {
        installedApps.filter {
            it.name.contains(searchQuery, ignoreCase = true)
        }
    }

    val letters = remember { ('A'..'Z').map { it.toString() } + "#" }
    val indexMap = remember(filteredApps) {
        val map = mutableMapOf<String, Int>()
        filteredApps.forEachIndexed { index, app ->
            if (!map.containsKey(app.sortBucket)) map[app.sortBucket] = index
        }
        map
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "受控应用",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            color = MaterialTheme.colorScheme.primary
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .shadow(4.dp, CircleShape)
                .background(MaterialTheme.colorScheme.surface, CircleShape),
            placeholder = { Text("搜索应用...", color = Color.Gray) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            singleLine = true,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(end = 32.dp),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        AppRowModern(
                            app = app,
                            isSelected = selectedPackages.contains(app.packageName),
                            onCheckedChange = { isChecked ->
                                val newSelected = selectedPackages.toMutableSet()
                                if (isChecked) newSelected.add(app.packageName) else newSelected.remove(app.packageName)
                                selectedPackages = newSelected
                                prefs.edit { putStringSet("controlled_apps", newSelected) }
                            }
                        )
                    }
                }

                var indexBarHeight by remember { mutableFloatStateOf(0f) }
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .wrapContentHeight()
                        .width(30.dp)
                        .onGloballyPositioned { indexBarHeight = it.size.height.toFloat() }
                        .pointerInput(letters, indexMap) {
                            detectDragGestures { change, _ ->
                                val y = change.position.y
                                if (y in 0f..indexBarHeight) {
                                    val index = (y / (indexBarHeight / letters.size)).toInt()
                                        .coerceIn(0, letters.size - 1)
                                    indexMap[letters[index]]?.let {
                                        scope.launch { listState.scrollToItem(it) }
                                    }
                                }
                            }
                        },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    letters.forEach { letter ->
                        val hasItems = indexMap.containsKey(letter)
                        Text(
                            text = letter,
                            fontSize = 10.sp,
                            fontWeight = if (hasItems) FontWeight.ExtraBold else FontWeight.Normal,
                            color = if (hasItems) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.5f),
                            modifier = Modifier.height(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AppRowModern(app: AppItem, isSelected: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onCheckedChange(!isSelected) },
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            app.icon?.let {
                Image(
                    bitmap = it.toBitmap().asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } ?: Spacer(modifier = Modifier.size(44.dp))

            Text(
                text = app.name,
                modifier = Modifier
                    .padding(start = 16.dp)
                    .weight(1f),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1
            )

            if (isSelected) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            } else {
                Box(modifier = Modifier.size(24.dp).background(Color.Gray.copy(alpha = 0.1f), CircleShape))
            }
        }
    }
}

data class AppItem(
    val name: String,
    val packageName: String,
    val icon: android.graphics.drawable.Drawable?,
    val sortBucket: String
)

private fun getInstalledApps(packageManager: PackageManager): List<AppItem> {
    val apps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
    val collator = Collator.getInstance(Locale.CHINA)
    val indexer = AlphabeticIndex<Unit>(Locale.CHINA).buildImmutableIndex()

    return apps
        .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != "com.allenleila.mindcheck" }
        .map { appInfo ->
            val name = appInfo.loadLabel(packageManager).toString()
            val bucketIndex = indexer.getBucketIndex(name)
            val bucketLabel = indexer.getBucket(bucketIndex).label
            val sortBucket = if (bucketLabel.length == 1 && bucketLabel[0] in 'A'..'Z') bucketLabel else "#"
            AppItem(name, appInfo.packageName, appInfo.loadIcon(packageManager), sortBucket)
        }
        .sortedWith { a, b ->
            val bucketCompare = if (a.sortBucket == b.sortBucket) {
                0
            } else if (a.sortBucket == "#") {
                1
            } else if (b.sortBucket == "#") {
                -1
            } else {
                a.sortBucket.compareTo(b.sortBucket)
            }
            if (bucketCompare != 0) bucketCompare else collator.compare(a.name, b.name)
        }
}

@Composable
fun ExpiredScreen(onAction: (String) -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .padding(24.dp),
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.95f)
        )
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Text(
                text = "时间已到",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = "你的专注任务已经结束。",
                color = MaterialTheme.colorScheme.onErrorContainer
            )

            Button(
                onClick = { onAction("FINISH") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("已完成，立即退出")
            }

            TextButton(onClick = { onAction("EXTEND") }) {
                Text("我需要继续使用", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}
