package com.multitask.work

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.multitask.work.ui.components.BentoIconBadge
import com.multitask.work.ui.components.BottomScrollFade
import com.multitask.work.ui.components.ThemeBackdrop
import com.multitask.work.ui.components.bentoPressClickable
import com.multitask.work.ui.tabs.AppsTab
import com.multitask.work.ui.tabs.LauncherTab
import com.multitask.work.ui.tabs.SettingsTab
import com.multitask.work.ui.theme.AppTheme
import com.multitask.work.ui.theme.LocalBentoTokens
import com.multitask.work.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private data class NavTabItem(
    val label: String,
    val subtitle: String,
    @param:DrawableRes val iconRes: Int
)

private val MAIN_TABS = listOf(
    NavTabItem("Launcher", "Control Deck", R.drawable.ic_nav_touchpad),
    NavTabItem("Apps", "App Library", R.drawable.ic_ui_grid),
    NavTabItem("Settings", "Calibration", R.drawable.ic_nav_settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            var activeTheme by remember { mutableStateOf(LauncherPreferences.getAppTheme(context)) }

            DisposableEffect(context) {
                val listener: (AppTheme) -> Unit = { newTheme ->
                    activeTheme = newTheme
                }
                LauncherPreferences.addOnThemeChangeListener(listener)
                onDispose { LauncherPreferences.removeOnThemeChangeListener(listener) }
            }

            MyApplicationTheme(appTheme = activeTheme) {
                MultitaskMainScreen(
                    activeTheme = activeTheme,
                    onSelectTheme = { selected ->
                        activeTheme = selected
                        LauncherPreferences.setAppTheme(context, selected)
                    }
                )
            }
        }
    }
}

@Composable
fun MultitaskMainScreen(
    activeTheme: AppTheme,
    onSelectTheme: (AppTheme) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scope = rememberCoroutineScope()
    val tokens = LocalBentoTokens.current

    fun checkNotifGranted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasAccessibilityPermission by remember {
        mutableStateOf(
            MultitaskAccessibilityService.isRunning ||
                MultitaskAccessibilityService.isEnabledInSystemSettings(context)
        )
    }
    var hasNotifPermission by remember { mutableStateOf(checkNotifGranted()) }
    var isServiceRunning by remember { mutableStateOf(FloatingService.isRunning) }
    var isRightEdge by remember { mutableStateOf(LauncherPreferences.isEdgeBarOnRight(context)) }
    var yFraction by remember(isLandscape) {
        mutableFloatStateOf(LauncherPreferences.getEdgeBarYFraction(context, isLandscape))
    }
    var activeApp by remember { mutableStateOf(MultitaskAccessibilityService.getActiveApp(context)) }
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
    var pinnedApps by remember { mutableStateOf(LauncherPreferences.getPinnedApps(context)) }
    var cachedAppsList by remember { mutableStateOf(AppCache.getCachedList()) }
    var cachedAppsMap by remember {
        mutableStateOf(cachedAppsList.associateBy { it.packageName })
    }
    var isTileAdded by remember { mutableStateOf(LauncherPreferences.isQuickTileAdded(context)) }
    var pinnedOnly by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    val tabScrolledMap = remember { mutableStateMapOf(0 to false, 1 to false, 2 to false) }

    // 2-stage background load: shows pinned/top apps rapidly, completes rest off main thread
    LaunchedEffect(Unit) {
        diagnosticInfo = withContext(Dispatchers.IO) {
            WindowLaunchHelper.checkFreeformSupport(context)
        }
        val entries = AppCache.ensureLoadedAndAutoInitialized(context)
        cachedAppsList = entries
        cachedAppsMap = entries.associateBy { it.packageName }
        favoriteApps = LauncherPreferences.getFavoriteApps(context)
        pinnedApps = LauncherPreferences.getPinnedApps(context)
    }

    DisposableEffect(context, isLandscape) {
        val favListener: () -> Unit = {
            favoriteApps = LauncherPreferences.getFavoriteApps(context)
            pinnedApps = LauncherPreferences.getPinnedApps(context)
        }
        val edgeListener: () -> Unit = {
            isRightEdge = LauncherPreferences.isEdgeBarOnRight(context)
            yFraction = LauncherPreferences.getEdgeBarYFraction(context, isLandscape)
        }
        val tileListener: (Boolean) -> Unit = { added ->
            isTileAdded = added
        }
        val cacheListener: (List<CachedAppEntry>) -> Unit = { entries ->
            cachedAppsList = entries
            cachedAppsMap = entries.associateBy { it.packageName }
        }
        LauncherPreferences.addOnChangeListener(favListener)
        LauncherPreferences.addOnEdgeConfigChangeListener(edgeListener)
        LauncherPreferences.addOnTileStateListener(tileListener)
        AppCache.addUpdateListener(cacheListener)
        onDispose {
            LauncherPreferences.removeOnChangeListener(favListener)
            LauncherPreferences.removeOnEdgeConfigChangeListener(edgeListener)
            LauncherPreferences.removeOnTileStateListener(tileListener)
            AppCache.removeUpdateListener(cacheListener)
        }
    }

    DisposableEffect(lifecycleOwner, isLandscape) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                hasAccessibilityPermission = MultitaskAccessibilityService.isRunning ||
                    MultitaskAccessibilityService.isEnabledInSystemSettings(context)
                hasNotifPermission = checkNotifGranted()
                isServiceRunning = FloatingService.isRunning
                isRightEdge = LauncherPreferences.isEdgeBarOnRight(context)
                yFraction = LauncherPreferences.getEdgeBarYFraction(context, isLandscape)
                activeApp = MultitaskAccessibilityService.getActiveApp(context)
                currentMode = if (FloatingService.isRunning) {
                    FloatingService.activeLaunchMode
                } else {
                    LauncherPreferences.getDefaultLaunchMode(context)
                }
                isTileAdded = LauncherPreferences.isQuickTileAdded(context)
                favoriteApps = LauncherPreferences.getFavoriteApps(context)
                pinnedApps = LauncherPreferences.getPinnedApps(context)
                scope.launch {
                    diagnosticInfo = withContext(Dispatchers.IO) {
                        WindowLaunchHelper.checkFreeformSupport(context)
                    }
                    if (!AppCache.isComplete() || AppCache.getCachedList().isEmpty()) {
                        val entries = AppCache.ensureLoadedAndAutoInitialized(context)
                        cachedAppsList = entries
                        cachedAppsMap = entries.associateBy { it.packageName }
                        favoriteApps = LauncherPreferences.getFavoriteApps(context)
                        pinnedApps = LauncherPreferences.getPinnedApps(context)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    fun openOverlayPermissionSettings() {
        val opened = WindowLaunchHelper.safeStartActivity(
            context,
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ),
            fallbackIntent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
        )
        if (!opened) {
            Toast.makeText(context, "Open Settings > Display over other apps", Toast.LENGTH_LONG).show()
        }
    }

    fun openAccessibilitySettings() {
        val opened = WindowLaunchHelper.safeStartActivity(
            context,
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            fallbackIntent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        if (!opened) {
            Toast.makeText(context, "Open Settings > Accessibility", Toast.LENGTH_LONG).show()
        }
    }

    fun sendOverlayAction(action: String): Boolean {
        val serviceIntent = Intent(context, FloatingService::class.java).apply {
            this.action = action
        }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !FloatingService.isRunning) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
            true
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to start overlay service right now", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun startOverlayService(openPanelImmediately: Boolean = false) {
        if (!hasOverlayPermission) {
            Toast.makeText(context, "Grant 'Display over other apps' permission first", Toast.LENGTH_LONG).show()
            openOverlayPermissionSettings()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val started = sendOverlayAction(
            if (openPanelImmediately) FloatingService.ACTION_OPEN_PANEL
            else FloatingService.ACTION_START
        )
        if (started) {
            isServiceRunning = true
            if (!openPanelImmediately) {
                Toast.makeText(context, "Edge Handle enabled", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun stopOverlayService() {
        try {
            val serviceIntent = Intent(context, FloatingService::class.java).apply {
                action = FloatingService.ACTION_STOP
            }
            context.startService(serviceIntent)
            isServiceRunning = false
            Toast.makeText(context, "Edge Handle hidden", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            isServiceRunning = FloatingService.isRunning
        }
    }

    val pagerState = rememberPagerState(pageCount = { MAIN_TABS.size })
    val isActiveTabScrolled = tabScrolledMap[pagerState.currentPage] == true

    fun switchToTab(index: Int) {
        scope.launch {
            if (abs(pagerState.currentPage - index) > 1) {
                pagerState.animateScrollToPage(
                    index,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                )
            } else {
                pagerState.animateScrollToPage(
                    index,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    ThemeBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            topBar = {
                RedesignTopBar(
                    subtitle = MAIN_TABS[pagerState.currentPage].subtitle,
                    scrolled = isActiveTabScrolled,
                    activeTheme = activeTheme,
                    onOpenPanel = { startOverlayService(openPanelImmediately = true) },
                    onOpenThemePicker = { showThemeDialog = true },
                    onRefresh = {
                        scope.launch {
                            diagnosticInfo = withContext(Dispatchers.IO) {
                                WindowLaunchHelper.checkFreeformSupport(context)
                            }
                            val entries = AppCache.loadAllLaunchableApps(context, forceRefresh = true)
                            cachedAppsList = entries
                            cachedAppsMap = entries.associateBy { it.packageName }
                        }
                        isServiceRunning = FloatingService.isRunning
                        hasOverlayPermission = Settings.canDrawOverlays(context)
                        hasAccessibilityPermission = MultitaskAccessibilityService.isRunning ||
                            MultitaskAccessibilityService.isEnabledInSystemSettings(context)
                        hasNotifPermission = checkNotifGranted()
                        isRightEdge = LauncherPreferences.isEdgeBarOnRight(context)
                        yFraction = LauncherPreferences.getEdgeBarYFraction(context, isLandscape)
                        activeApp = MultitaskAccessibilityService.getActiveApp(context)
                        isTileAdded = LauncherPreferences.isQuickTileAdded(context)
                        favoriteApps = LauncherPreferences.getFavoriteApps(context)
                        pinnedApps = LauncherPreferences.getPinnedApps(context)
                        Toast.makeText(context, "Synced engine & apps", Toast.LENGTH_SHORT).show()
                    }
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
                    val tabContentPadding = PaddingValues(bottom = 94.dp)
                    when (page) {
                        0 -> LauncherTab(
                            isServiceRunning = isServiceRunning,
                            hasOverlayPermission = hasOverlayPermission,
                            hasAccessibilityPermission = hasAccessibilityPermission,
                            isTileAdded = isTileAdded,
                            isRightEdge = isRightEdge,
                            yFraction = yFraction,
                            activeApp = activeApp,
                            currentMode = currentMode,
                            pinnedApps = pinnedApps,
                            favoriteApps = favoriteApps,
                            cachedApps = cachedAppsMap,
                            contentPadding = tabContentPadding,
                            onScrolledChange = { tabScrolledMap[0] = it },
                            onToggleEdgeHandle = { turnOn ->
                                if (turnOn) startOverlayService(openPanelImmediately = false)
                                else stopOverlayService()
                            },
                            onOpenSetupInSettings = { switchToTab(2) },
                            onSelectMode = { newMode ->
                                currentMode = newMode
                                LauncherPreferences.setDefaultLaunchMode(context, newMode)
                                if (FloatingService.isRunning) {
                                    try {
                                        val modeIntent = Intent(context, FloatingService::class.java).apply {
                                            action = FloatingService.ACTION_SET_MODE
                                            putExtra(FloatingService.EXTRA_MODE, newMode.name)
                                        }
                                        context.startService(modeIntent)
                                    } catch (_: Exception) {}
                                }
                            },
                            onLaunchApp = { pkg ->
                                val result = WindowLaunchHelper.launchApp(context, pkg, currentMode)
                                if (!result.success) {
                                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onManageQuickLaunch = {
                                switchToTab(1)
                            },
                            onRefreshActiveApp = {
                                activeApp = MultitaskAccessibilityService.getActiveApp(context)
                                Toast.makeText(
                                    context,
                                    "Active app: ${activeApp?.second ?: "Open an app first"}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onTileAdded = {
                                LauncherPreferences.setQuickTileAdded(context, true)
                                isTileAdded = true
                            }
                        )

                        1 -> AppsTab(
                            pinnedApps = pinnedApps,
                            favoriteApps = favoriteApps,
                            cachedAppsList = cachedAppsList,
                            pinnedOnly = pinnedOnly,
                            onTogglePinnedOnly = { pinnedOnly = !pinnedOnly },
                            contentPadding = tabContentPadding,
                            onScrolledChange = { tabScrolledMap[1] = it },
                            onLaunchApp = { pkg ->
                                val result = WindowLaunchHelper.launchApp(context, pkg, currentMode)
                                if (!result.success) {
                                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onTogglePin = { pkg ->
                                val nowPinned = LauncherPreferences.togglePinned(context, pkg)
                                pinnedApps = LauncherPreferences.getPinnedApps(context)
                                val label = cachedAppsMap[pkg]?.label ?: pkg
                                Toast.makeText(
                                    context,
                                    if (nowPinned) "Pinned $label" else "Unpinned $label",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )

                        else -> SettingsTab(
                            activeTheme = activeTheme,
                            isServiceRunning = isServiceRunning,
                            hasOverlayPermission = hasOverlayPermission,
                            hasAccessibilityPermission = hasAccessibilityPermission,
                            hasNotifPermission = hasNotifPermission,
                            isRightEdge = isRightEdge,
                            yFraction = yFraction,
                            diagnostic = diagnosticInfo,
                            contentPadding = tabContentPadding,
                            onScrolledChange = { tabScrolledMap[2] = it },
                            onSelectTheme = onSelectTheme,
                            onToggleService = { turnOn ->
                                if (turnOn) startOverlayService(openPanelImmediately = false)
                                else stopOverlayService()
                            },
                            onToggleRightEdge = { onRight ->
                                isRightEdge = onRight
                                LauncherPreferences.setEdgeBarOnRight(context, onRight)
                                Toast.makeText(
                                    context,
                                    if (onRight) "Docked to right edge" else "Docked to left edge",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onChangeYFraction = { fraction, land ->
                                yFraction = fraction
                                LauncherPreferences.setEdgeBarYFraction(context, fraction, land)
                            },
                            onRequestOverlayPermission = ::openOverlayPermissionSettings,
                            onRequestAccessibilityPermission = ::openAccessibilitySettings,
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    WindowLaunchHelper.safeStartActivity(
                                        context,
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null)
                                        )
                                    )
                                }
                            }
                        )
                    }
                }

                // Progressive bottom fade matching HTML .bottom-fade
                BottomScrollFade(
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                // Floating Pill Navigation Dock with continuous sliding pill indicator
                val pagePosition = pagerState.currentPage + pagerState.currentPageOffsetFraction
                FloatingPillDock(
                    pagePosition = pagePosition,
                    selectedIndex = pagerState.currentPage,
                    onSelect = ::switchToTab,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 16.dp)
                )
            }
        }
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            containerColor = tokens.cardElevated,
            title = {
                Text(
                    text = "Select Theme",
                    color = tokens.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppTheme.entries.forEach { themeItem ->
                        val selected = activeTheme == themeItem
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) tokens.accentSoft else tokens.inset,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 0.5.dp,
                                color = if (selected) tokens.accentPrimary else tokens.borderHairline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bentoPressClickable(pressedScale = 0.97f) {
                                    onSelectTheme(themeItem)
                                    showThemeDialog = false
                                    Toast.makeText(context, "Theme: ${themeItem.title}", Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(themeItem.swatchCanvas)
                                        .border(0.5.dp, Color(0x44808080), RoundedCornerShape(7.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(themeItem.dotColor)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = themeItem.title,
                                        color = if (selected) tokens.accentPrimary else tokens.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = themeItem.subtitle,
                                        color = tokens.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(tokens.accentPrimary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_ui_check_stroke),
                                            contentDescription = "Selected",
                                            tint = tokens.accentPrimaryInk,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Close", color = tokens.accentPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun RedesignTopBar(
    subtitle: String,
    scrolled: Boolean,
    activeTheme: AppTheme,
    onOpenPanel: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onRefresh: () -> Unit
) {
    val tokens = LocalBentoTokens.current
    val dividerColor by animateColorAsState(
        targetValue = if (scrolled) tokens.borderHairline else Color.Transparent,
        animationSpec = tween(200),
        label = "topBarDivider"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.topBarBg)
            .statusBarsPadding()
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val isVeryCompact = maxWidth < 350.dp
            Row(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(horizontal = if (isVeryCompact) 12.dp else 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    BentoIconBadge(
                        iconRes = R.drawable.ic_action_floating_app,
                        size = 34.dp,
                        iconSize = 18.dp,
                        cornerRadius = 11.dp
                    )
                    Column {
                        Text(
                            text = "Multitask",
                            color = tokens.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.35).sp,
                            lineHeight = 19.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        AnimatedContent(
                            targetState = subtitle,
                            transitionSpec = {
                                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                            },
                            label = "subtitleTransition"
                        ) { targetSubtitle ->
                            Text(
                                text = targetSubtitle,
                                color = tokens.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Panel pill button
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.card,
                        border = BorderStroke(0.5.dp, tokens.borderHairline),
                        modifier = Modifier
                            .height(34.dp)
                            .bentoPressClickable(pressedScale = 0.94f, onClick = onOpenPanel)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (isVeryCompact) 9.dp else 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_panel),
                                contentDescription = "Open Panel",
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            if (!isVeryCompact) {
                                Text(
                                    text = "Panel",
                                    color = tokens.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Theme palette button
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.card,
                        border = BorderStroke(0.5.dp, tokens.borderHairline),
                        modifier = Modifier
                            .size(34.dp)
                            .bentoPressClickable(pressedScale = 0.92f, onClick = onOpenThemePicker)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_palette),
                                contentDescription = "Switch Theme",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(5.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(activeTheme.dotColor)
                            )
                        }
                    }

                    // Refresh button
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.card,
                        border = BorderStroke(0.5.dp, tokens.borderHairline),
                        modifier = Modifier
                            .size(34.dp)
                            .bentoPressClickable(pressedScale = 0.92f, onClick = onRefresh)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_reset),
                                contentDescription = "Refresh",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
    }
}

/**
 * Floating centered pill navigation dock with smooth continuous pager-linked sliding indicator,
 * faithfully matching `.floating-dock` in the redesign HTML.
 */
@Composable
private fun FloatingPillDock(
    pagePosition: Float,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalBentoTokens.current
    val count = MAIN_TABS.size

    Surface(
        shape = CircleShape,
        color = tokens.dockBg,
        shadowElevation = if (tokens.isLight) 8.dp else 4.dp,
        border = BorderStroke(0.5.dp, tokens.borderStrong),
        modifier = modifier
            .widthIn(max = 318.dp)
            .fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp)
        ) {
            val tabWidth = maxWidth / count
            val clampedPos = pagePosition.coerceIn(0f, (count - 1).toFloat())

            // Smooth sliding active pill linked directly to pager scroll offset
            Box(
                modifier = Modifier
                    .offset(x = tabWidth * clampedPos)
                    .width(tabWidth)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(tokens.dockPill)
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                MAIN_TABS.forEachIndexed { index, tab ->
                    val active = index == selectedIndex
                    val fg by animateColorAsState(
                        targetValue = if (active) tokens.accentPrimary else tokens.textSecondary,
                        animationSpec = tween(180),
                        label = "dockTabFg$index"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = tab.label,
                            tint = fg,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tab.label,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
