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
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.multitask.work.ui.tabs.AppsTab
import com.multitask.work.ui.tabs.LauncherTab
import com.multitask.work.ui.tabs.SettingsTab
import com.multitask.work.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch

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

@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)
@Composable
fun MultitaskMainScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasAccessibilityPermission by remember {
        mutableStateOf(MultitaskAccessibilityService.isEnabledInSystemSettings(context))
    }
    var isServiceRunning by remember { mutableStateOf(FloatingService.isRunning) }
    var currentMode by remember { mutableStateOf(FloatingService.activeLaunchMode) }
    var diagnosticInfo by remember { mutableStateOf(WindowLaunchHelper.checkFreeformSupport(context)) }
    var favoriteApps by remember { mutableStateOf(LauncherPreferences.getFavoriteApps(context)) }

    // Re-check state on resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                hasAccessibilityPermission = MultitaskAccessibilityService.isEnabledInSystemSettings(context)
                isServiceRunning = FloatingService.isRunning
                currentMode = FloatingService.activeLaunchMode
                diagnosticInfo = WindowLaunchHelper.checkFreeformSupport(context)
                favoriteApps = LauncherPreferences.getFavoriteApps(context)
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
    val scope = rememberCoroutineScope()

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
                            diagnosticInfo = WindowLaunchHelper.checkFreeformSupport(context)
                            isServiceRunning = FloatingService.isRunning
                            hasOverlayPermission = Settings.canDrawOverlays(context)
                            hasAccessibilityPermission = MultitaskAccessibilityService.isEnabledInSystemSettings(context)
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
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val tabContentPadding = PaddingValues(bottom = 104.dp)
                when (page) {
                    0 -> LauncherTab(
                        isServiceRunning = isServiceRunning,
                        hasOverlayPermission = hasOverlayPermission,
                        currentMode = currentMode,
                        favoriteApps = favoriteApps,
                        contentPadding = tabContentPadding,
                        onToggleService = { turnOn ->
                            if (turnOn) startOverlayService() else stopOverlayService()
                        },
                        onSelectMode = { newMode ->
                            currentMode = newMode
                            if (isServiceRunning && newMode != FloatingService.activeLaunchMode) {
                                val toggleIntent = Intent(context, FloatingService::class.java).apply {
                                    action = FloatingService.ACTION_TOGGLE_MODE
                                }
                                context.startService(toggleIntent)
                            }
                        },
                        onLaunchApp = { pkg ->
                            val result = if (pkg == WindowLaunchHelper.PSEUDO_PACKAGE_DEFAULT_BROWSER) {
                                WindowLaunchHelper.launchDefaultBrowser(context, currentMode)
                            } else {
                                WindowLaunchHelper.launchApp(context, pkg, currentMode)
                            }
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        },
                        onOpenAppPicker = {
                            context.startActivity(Intent(context, AppPickerActivity::class.java))
                        },
                        onRequestOverlayPermission = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                        }
                    )

                    1 -> AppsTab(
                        favoriteApps = favoriteApps,
                        contentPadding = tabContentPadding,
                        onLaunchApp = { pkg ->
                            val result = if (pkg == WindowLaunchHelper.PSEUDO_PACKAGE_DEFAULT_BROWSER) {
                                WindowLaunchHelper.launchDefaultBrowser(context, currentMode)
                            } else {
                                WindowLaunchHelper.launchApp(context, pkg, currentMode)
                            }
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
                        hasOverlayPermission = hasOverlayPermission,
                        hasAccessibilityPermission = hasAccessibilityPermission,
                        diagnostic = diagnosticInfo,
                        contentPadding = tabContentPadding,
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

            // Floating Bottom Dock navigation (matching PhoneCursor design)
            FloatingBottomDock(
                selectedIndex = pagerState.currentPage,
                onSelect = { index ->
                    scope.launch {
                        pagerState.animateScrollToPage(index)
                    }
                },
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
                val pillColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                    label = "navPillColor"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "navContentColor"
                )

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
