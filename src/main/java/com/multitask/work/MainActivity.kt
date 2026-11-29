package com.multitask.work

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.multitask.work.ui.tabs.AppsTab
import com.multitask.work.ui.tabs.LauncherTab
import com.multitask.work.ui.tabs.SettingsTab
import com.multitask.work.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private data class NavTabItem(
    val label: String,
    @param:DrawableRes val iconRes: Int
)

private val MAIN_TABS = listOf(
    NavTabItem("Launcher", R.drawable.ic_nav_touchpad),
    NavTabItem("Apps", R.drawable.ic_nav_customize),
    NavTabItem("Settings", R.drawable.ic_nav_settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                MultitaskMainScreen()
            }
        }
    }
}

@Composable
fun MultitaskMainScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasAccessibilityPermission by remember {
        mutableStateOf(MultitaskAccessibilityService.isEnabledInSystemSettings(context))
    }
    var isServiceRunning by remember { mutableStateOf(FloatingService.isRunning) }
    var currentMode by remember {
        mutableStateOf(
            if (FloatingService.isRunning) FloatingService.activeLaunchMode
            else LauncherPreferences.getDefaultLaunchMode(context)
        )
    }
    var diagnosticInfo by remember {
        mutableStateOf(
            WindowLaunchHelper.FreeformDiagnostic(
                isDeveloperOptionEnabled = false,
                hasFreeformFeature = false,
                isDesktopModePossible = true,
                notes = "Checking freeform support..."
            )
        )
    }
    var favoriteApps by remember { mutableStateOf(LauncherPreferences.getFavoriteApps(context)) }
    var cachedAppEntries by remember {
        mutableStateOf(AppCache.getCachedList().associateBy { it.packageName })
    }
    var isTileAdded by remember { mutableStateOf(LauncherPreferences.isQuickTileAdded(context)) }

    // Background-load all installed apps & auto-initialize all apps for floating window
    LaunchedEffect(Unit) {
        val diag = withContext(Dispatchers.IO) {
            WindowLaunchHelper.checkFreeformSupport(context)
        }
        diagnosticInfo = diag

        val entries = AppCache.ensureLoadedAndAutoInitialized(context)
        cachedAppEntries = entries.associateBy { it.packageName }
        favoriteApps = LauncherPreferences.getFavoriteApps(context)
    }

    // Listen for favorites and quick tile updates in real time
    DisposableEffect(context) {
        val favListener: () -> Unit = {
            favoriteApps = LauncherPreferences.getFavoriteApps(context)
        }
        val tileListener: (Boolean) -> Unit = { added ->
            isTileAdded = added
        }
        LauncherPreferences.addOnChangeListener(favListener)
        LauncherPreferences.addOnTileStateListener(tileListener)
        onDispose {
            LauncherPreferences.removeOnChangeListener(favListener)
            LauncherPreferences.removeOnTileStateListener(tileListener)
        }
    }

    // Re-check permission & service state on resume without blocking main thread
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                hasAccessibilityPermission = MultitaskAccessibilityService.isEnabledInSystemSettings(context)
                isServiceRunning = FloatingService.isRunning
                currentMode = if (FloatingService.isRunning) {
                    FloatingService.activeLaunchMode
                } else {
                    LauncherPreferences.getDefaultLaunchMode(context)
                }
                isTileAdded = LauncherPreferences.isQuickTileAdded(context)
                favoriteApps = LauncherPreferences.getFavoriteApps(context)
                scope.launch {
                    val diag = withContext(Dispatchers.IO) {
                        WindowLaunchHelper.checkFreeformSupport(context)
                    }
                    diagnosticInfo = diag
                    if (AppCache.getCachedList().isEmpty()) {
                        val entries = AppCache.ensureLoadedAndAutoInitialized(context)
                        cachedAppEntries = entries.associateBy { it.packageName }
                        favoriteApps = LauncherPreferences.getFavoriteApps(context)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun startOverlayService() {
        if (!hasOverlayPermission) {
            Toast.makeText(context, "Grant 'Display over other apps' permission first", Toast.LENGTH_LONG).show()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            context.startActivity(intent)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasNotification = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotification) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val serviceIntent = Intent(context, FloatingService::class.java).apply {
            action = FloatingService.ACTION_START
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
        isServiceRunning = true
        Toast.makeText(context, "Multitask Edge Handle started!", Toast.LENGTH_SHORT).show()
    }

    fun stopOverlayService() {
        val serviceIntent = Intent(context, FloatingService::class.java).apply {
            action = FloatingService.ACTION_STOP
        }
        context.startService(serviceIntent)
        isServiceRunning = false
        Toast.makeText(context, "Multitask Edge Handle stopped", Toast.LENGTH_SHORT).show()
    }

    val pagerState = rememberPagerState(pageCount = { MAIN_TABS.size })

    fun switchToTab(index: Int) {
        scope.launch {
            if (abs(pagerState.currentPage - index) > 1) {
                pagerState.scrollToPage(index)
            } else {
                pagerState.animateScrollToPage(index, animationSpec = tween(durationMillis = 140))
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
        ),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_action_floating_app),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Multitask Launcher",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                diagnosticInfo = withContext(Dispatchers.IO) {
                                    WindowLaunchHelper.checkFreeformSupport(context)
                                }
                                val entries = AppCache.loadAllLaunchableApps(context, forceRefresh = true)
                                cachedAppEntries = entries.associateBy { it.packageName }
                            }
                            isServiceRunning = FloatingService.isRunning
                            hasOverlayPermission = Settings.canDrawOverlays(context)
                            hasAccessibilityPermission = MultitaskAccessibilityService.isEnabledInSystemSettings(context)
                            isTileAdded = LauncherPreferences.isQuickTileAdded(context)
                            favoriteApps = LauncherPreferences.getFavoriteApps(context)
                            Toast.makeText(context, "Refreshed status", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ui_reset),
                            contentDescription = "Refresh",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 2,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val tabContentPadding = PaddingValues(bottom = 104.dp)
                when (page) {
                    0 -> LauncherTab(
                        isServiceRunning = isServiceRunning,
                        hasOverlayPermission = hasOverlayPermission,
                        hasAccessibilityPermission = hasAccessibilityPermission,
                        isTileAdded = isTileAdded,
                        currentMode = currentMode,
                        favoriteApps = favoriteApps,
                        cachedApps = cachedAppEntries,
                        contentPadding = tabContentPadding,
                        onOpenSetupInSettings = { switchToTab(2) },
                        onSelectMode = { newMode ->
                            currentMode = newMode
                            LauncherPreferences.setDefaultLaunchMode(context, newMode)
                            if (isServiceRunning) {
                                val modeIntent = Intent(context, FloatingService::class.java).apply {
                                    action = FloatingService.ACTION_SET_MODE
                                    putExtra(FloatingService.EXTRA_MODE, newMode.name)
                                }
                                context.startService(modeIntent)
                            }
                        },
                        onLaunchApp = { pkg ->
                            val result = WindowLaunchHelper.launchApp(context, pkg, currentMode)
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        },
                        onOpenAppPicker = {
                            context.startActivity(Intent(context, AppPickerActivity::class.java))
                        },
                        onTileAdded = {
                            LauncherPreferences.setQuickTileAdded(context, true)
                            isTileAdded = true
                        }
                    )

                    1 -> AppsTab(
                        favoriteApps = favoriteApps,
                        cachedApps = cachedAppEntries,
                        contentPadding = tabContentPadding,
                        onLaunchApp = { pkg ->
                            val result = WindowLaunchHelper.launchApp(context, pkg, currentMode)
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        },
                        onOpenAppPicker = {
                            context.startActivity(Intent(context, AppPickerActivity::class.java))
                        },
                        onRemoveApp = { pkg ->
                            LauncherPreferences.removeFavorite(context, pkg)
                            favoriteApps = LauncherPreferences.getFavoriteApps(context)
                        }
                    )

                    else -> SettingsTab(
                        isServiceRunning = isServiceRunning,
                        hasOverlayPermission = hasOverlayPermission,
                        hasAccessibilityPermission = hasAccessibilityPermission,
                        diagnostic = diagnosticInfo,
                        contentPadding = tabContentPadding,
                        onToggleService = { turnOn ->
                            if (turnOn) startOverlayService() else stopOverlayService()
                        },
                        onRequestOverlayPermission = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                        },
                        onRequestAccessibilityPermission = {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        }
                    )
                }
            }

            FloatingBottomDock(
                selectedIndex = pagerState.currentPage,
                onSelect = { index -> switchToTab(index) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            )
        }
    }
}

@Composable
private fun FloatingBottomDock(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MAIN_TABS.forEachIndexed { index, tab ->
                val selected = selectedIndex == index
                val pillColor = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    Color.Transparent
                }
                val contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = pillColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { onSelect(index) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = tab.label,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
