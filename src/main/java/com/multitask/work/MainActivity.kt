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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.multitask.work.ui.components.BentoIconBadge
import com.multitask.work.ui.components.ThemeBackdrop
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
    NavTabItem("Launcher", "Pure Freeform Control Deck", R.drawable.ic_nav_touchpad),
    NavTabItem("Apps", "Pinned & Ready Applications", R.drawable.ic_ui_grid),
    NavTabItem("Settings", "Edge Handle & System Calibration", R.drawable.ic_nav_settings)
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
    val scope = rememberCoroutineScope()
    val tokens = LocalBentoTokens.current

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasAccessibilityPermission by remember {
        mutableStateOf(
            MultitaskAccessibilityService.isRunning ||
                MultitaskAccessibilityService.isEnabledInSystemSettings(context)
        )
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
    var pinnedApps by remember { mutableStateOf(LauncherPreferences.getPinnedApps(context)) }
    var cachedAppsList by remember { mutableStateOf(AppCache.getCachedList()) }
    var cachedAppsMap by remember {
        mutableStateOf(cachedAppsList.associateBy { it.packageName })
    }
    var isTileAdded by remember { mutableStateOf(LauncherPreferences.isQuickTileAdded(context)) }
    var appsManageMode by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }

    // 2-stage background load: shows pinned/top apps in <100ms, completes rest smoothly off main thread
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

    DisposableEffect(context) {
        val favListener: () -> Unit = {
            favoriteApps = LauncherPreferences.getFavoriteApps(context)
            pinnedApps = LauncherPreferences.getPinnedApps(context)
        }
        val tileListener: (Boolean) -> Unit = { added ->
            isTileAdded = added
        }
        val cacheListener: (List<CachedAppEntry>) -> Unit = { entries ->
            cachedAppsList = entries
            cachedAppsMap = entries.associateBy { it.packageName }
        }
        LauncherPreferences.addOnChangeListener(favListener)
        LauncherPreferences.addOnTileStateListener(tileListener)
        AppCache.addUpdateListener(cacheListener)
        onDispose {
            LauncherPreferences.removeOnChangeListener(favListener)
            LauncherPreferences.removeOnTileStateListener(tileListener)
            AppCache.removeUpdateListener(cacheListener)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                hasAccessibilityPermission = MultitaskAccessibilityService.isRunning ||
                    MultitaskAccessibilityService.isEnabledInSystemSettings(context)
                isServiceRunning = FloatingService.isRunning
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
                    if (AppCache.getCachedList().isEmpty()) {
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
    ) { _ -> }

    fun sendOverlayAction(action: String) {
        val serviceIntent = Intent(context, FloatingService::class.java).apply {
            this.action = action
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !FloatingService.isRunning) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
    }

    fun startOverlayService(openPanelImmediately: Boolean = false) {
        if (!hasOverlayPermission) {
            Toast.makeText(context, "Grant 'Display over other apps' permission first", Toast.LENGTH_LONG).show()
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
            )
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
        sendOverlayAction(if (openPanelImmediately) FloatingService.ACTION_OPEN_PANEL else FloatingService.ACTION_START)
        isServiceRunning = true
        if (!openPanelImmediately) {
            Toast.makeText(context, "Floating Edge Handle enabled", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopOverlayService() {
        val serviceIntent = Intent(context, FloatingService::class.java).apply {
            action = FloatingService.ACTION_STOP
        }
        context.startService(serviceIntent)
        isServiceRunning = false
        Toast.makeText(context, "Floating Edge Handle turned off", Toast.LENGTH_SHORT).show()
    }

    val pagerState = rememberPagerState(pageCount = { MAIN_TABS.size })

    fun switchToTab(index: Int) {
        scope.launch {
            if (abs(pagerState.currentPage - index) > 1) {
                pagerState.scrollToPage(index)
            } else {
                pagerState.animateScrollToPage(index, animationSpec = tween(durationMillis = 150))
            }
        }
    }

    ThemeBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            topBar = {
                BentoTopHeader(
                    subtitle = MAIN_TABS[pagerState.currentPage].subtitle,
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
                    val tabContentPadding = PaddingValues(bottom = 96.dp)
                    when (page) {
                        0 -> LauncherTab(
                            isServiceRunning = isServiceRunning,
                            hasOverlayPermission = hasOverlayPermission,
                            hasAccessibilityPermission = hasAccessibilityPermission,
                            isTileAdded = isTileAdded,
                            currentMode = currentMode,
                            pinnedApps = pinnedApps,
                            favoriteApps = favoriteApps,
                            cachedApps = cachedAppsMap,
                            contentPadding = tabContentPadding,
                            onToggleEdgeHandle = { turnOn ->
                                if (turnOn) startOverlayService(openPanelImmediately = false)
                                else stopOverlayService()
                            },
                            onOpenSetupInSettings = { switchToTab(2) },
                            onSelectMode = { newMode ->
                                currentMode = newMode
                                LauncherPreferences.setDefaultLaunchMode(context, newMode)
                                if (FloatingService.isRunning) {
                                    val modeIntent = Intent(context, FloatingService::class.java).apply {
                                        action = FloatingService.ACTION_SET_MODE
                                        putExtra(FloatingService.EXTRA_MODE, newMode.name)
                                    }
                                    context.startService(modeIntent)
                                }
                            },
                            onLaunchApp = { pkg ->
                                val result = WindowLaunchHelper.launchApp(context, pkg, currentMode)
                                if (!result.success) {
                                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onManageQuickLaunch = {
                                appsManageMode = true
                                switchToTab(1)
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
                            manageMode = appsManageMode,
                            onToggleManageMode = { appsManageMode = !appsManageMode },
                            contentPadding = tabContentPadding,
                            onLaunchApp = { pkg ->
                                val result = WindowLaunchHelper.launchApp(context, pkg, currentMode)
                                if (!result.success) {
                                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onTogglePin = { pkg ->
                                LauncherPreferences.togglePinned(context, pkg)
                                pinnedApps = LauncherPreferences.getPinnedApps(context)
                            }
                        )

                        else -> SettingsTab(
                            activeTheme = activeTheme,
                            isServiceRunning = isServiceRunning,
                            hasOverlayPermission = hasOverlayPermission,
                            hasAccessibilityPermission = hasAccessibilityPermission,
                            diagnostic = diagnosticInfo,
                            contentPadding = tabContentPadding,
                            onSelectTheme = onSelectTheme,
                            onToggleService = { turnOn ->
                                if (turnOn) startOverlayService(openPanelImmediately = false)
                                else stopOverlayService()
                            },
                            onRequestOverlayPermission = {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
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
                        .padding(horizontal = 16.dp, vertical = 14.dp)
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
                    text = "Select Theme Mode",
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
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) tokens.accentSoft else tokens.inset,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) tokens.accentPrimary else tokens.borderHairline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSelectTheme(themeItem)
                                    showThemeDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(themeItem.dotColor)
                                        .border(1.dp, tokens.borderStrong, CircleShape)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = themeItem.title,
                                        color = if (selected) tokens.accentPrimary else tokens.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = themeItem.subtitle,
                                        color = tokens.textSecondary,
                                        fontSize = 10.5.sp
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_ui_check),
                                        contentDescription = "Selected",
                                        tint = tokens.accentPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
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
private fun BentoTopHeader(
    subtitle: String,
    activeTheme: AppTheme,
    onOpenPanel: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onRefresh: () -> Unit
) {
    val tokens = LocalBentoTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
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
                        iconSize = 17.dp
                    )
                    Column {
                        Text(
                            text = "Multitask Launcher",
                            color = tokens.textPrimary,
                            fontSize = if (isVeryCompact) 14.5.sp else 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            color = tokens.textMuted,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Quick Panel launch button
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = tokens.card,
                        border = BorderStroke(1.dp, tokens.borderHairline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(11.dp))
                            .clickable(onClick = onOpenPanel)
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = if (isVeryCompact) 8.dp else 10.dp,
                                vertical = 7.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_panel),
                                contentDescription = "Open Panel",
                                tint = tokens.accentPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            if (!isVeryCompact) {
                                Text(
                                    text = "Panel",
                                    color = tokens.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Theme switcher quick button
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = tokens.card,
                        border = BorderStroke(1.dp, tokens.borderHairline),
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .clickable(onClick = onOpenThemePicker)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_palette),
                                contentDescription = "Switch Theme",
                                tint = tokens.accentSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(activeTheme.dotColor)
                            )
                        }
                    }

                    // Refresh button
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = tokens.card,
                        border = BorderStroke(1.dp, tokens.borderHairline),
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .clickable(onClick = onRefresh)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_reset),
                                contentDescription = "Refresh",
                                tint = tokens.accentPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = tokens.borderHairline)
    }
}

@Composable
private fun FloatingBottomDock(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalBentoTokens.current
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val compactDock = maxWidth < 340.dp
        Surface(
            shape = CircleShape,
            color = tokens.dockBg,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, tokens.borderStrong)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compactDock) 2.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MAIN_TABS.forEachIndexed { index, tab ->
                    val selected = selectedIndex == index
                    val bgColor = if (selected) tokens.accentSoft else Color.Transparent
                    val contentColor = if (selected) tokens.accentPrimary else tokens.textSecondary

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(bgColor)
                            .clickable { onSelect(index) }
                            .padding(
                                horizontal = if (compactDock) 11.dp else 15.dp,
                                vertical = 9.dp
                            )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                painter = painterResource(tab.iconRes),
                                contentDescription = tab.label,
                                tint = contentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(if (compactDock) 4.dp else 6.dp))
                            Text(
                                text = tab.label,
                                fontSize = if (compactDock) 11.sp else 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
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
}
