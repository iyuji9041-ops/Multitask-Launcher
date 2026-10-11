package com.multitask.work

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.multitask.work.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                MultitaskLauncherDashboard()
            }
        }
    }
}

/**
 * Frosted-glass panel look: a soft translucent gradient fill + a faint light border, so cards
 * read as "glass" sitting on top of the gradient backdrop instead of flat opaque surfaces.
 * Real-time background blur (RenderEffect) needs API 31+; this approximation works down to
 * API 24 without extra dependencies, which is the actual constraint on this project.
 */
@Composable
private fun Modifier.glass(shape: RoundedCornerShape = RoundedCornerShape(20.dp)): Modifier = this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.03f))
        )
    )
    .border(1.dp, Color.White.copy(alpha = 0.14f), shape)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultitaskLauncherDashboard() {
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

    // Re-check overlay permission and service state on lifecycle RESUME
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

    // Permission launcher for Android 13+ Notifications
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1E1B4B), // deep indigo
                        Color(0xFF0F172A), // slate
                        Color(0xFF020617)  // near-black
                    )
                )
            )
    ) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Multitask Launcher",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Freeform Window Engine",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                ),
                actions = {
                    IconButton(
                        onClick = {
                            diagnosticInfo = WindowLaunchHelper.checkFreeformSupport(context)
                            isServiceRunning = FloatingService.isRunning
                            hasOverlayPermission = Settings.canDrawOverlays(context)
                            Toast.makeText(context, "Diagnostics refreshed", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh status"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. SYSTEM_ALERT_WINDOW Permission Warning / Status Card
            OverlayPermissionCard(
                hasPermission = hasOverlayPermission,
                onRequestPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(intent)
                }
            )

            // 2. Accessibility Permission Card -- required only for Split Screen mode
            // (see MultitaskAccessibilityService for why Android leaves no other option).
            AccessibilityPermissionCard(
                hasPermission = hasAccessibilityPermission,
                onRequestPermission = {
                    context.startActivity(
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            )

            // 3. Floating Service Control Card
            ServiceControlCard(
                hasPermission = hasOverlayPermission,
                isServiceRunning = isServiceRunning,
                onStartService = {
                    if (!hasOverlayPermission) {
                        Toast.makeText(context, "Grant 'Display over other apps' permission first", Toast.LENGTH_LONG).show()
                        return@ServiceControlCard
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
                    Toast.makeText(context, "Floating Overlay Bubble started!", Toast.LENGTH_SHORT).show()
                },
                onStopService = {
                    val serviceIntent = Intent(context, FloatingService::class.java).apply {
                        action = FloatingService.ACTION_STOP
                    }
                    context.startService(serviceIntent)
                    isServiceRunning = false
                    Toast.makeText(context, "Floating Overlay Bubble stopped", Toast.LENGTH_SHORT).show()
                }
            )

            // 4. Transform Current Active App Card (Fullscreen <-> Floating)
            TransformCurrentAppCard()

            // 5. Launch Mode Toggle Card (Freeform vs Fullscreen vs Split Screen)
            LaunchModeToggleCard(
                currentMode = currentMode,
                onModeSelected = { newMode ->
                    currentMode = newMode
                    if (isServiceRunning && newMode != FloatingService.activeLaunchMode) {
                        val toggleIntent = Intent(context, FloatingService::class.java).apply {
                            action = FloatingService.ACTION_TOGGLE_MODE
                        }
                        context.startService(toggleIntent)
                    }
                }
            )

            // 5. Favorite Apps Panel -- whatever the user picked via "Add App", plus Browser.
            // No more fixed YouTube/Gemini shortlist; this app isn't built around 3 apps anymore.
            FavoriteAppsCard(
                favoritePackages = favoriteApps,
                currentMode = currentMode,
                onLaunchApp = { packageName ->
                    // The Browser tile passes a sentinel "package" so it resolves to whatever
                    // browser the user has actually set as default, instead of a hardcoded app.
                    val result = if (packageName == WindowLaunchHelper.PSEUDO_PACKAGE_DEFAULT_BROWSER) {
                        WindowLaunchHelper.launchDefaultBrowser(
                            context = context,
                            mode = currentMode
                        )
                    } else {
                        WindowLaunchHelper.launchApp(
                            context = context,
                            targetPackage = packageName,
                            mode = currentMode
                        )
                    }
                    Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                },
                onAddApp = {
                    context.startActivity(Intent(context, AppPickerActivity::class.java))
                }
            )

            // 6. System Freeform Diagnostics Card
            FreeformDiagnosticCard(diagnostic = diagnosticInfo)

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
    }
}

@Composable
fun OverlayPermissionCard(
    hasPermission: Boolean,
    onRequestPermission: () -> Unit
) {
    PermissionStatusCard(
        testTag = "overlay_permission_card",
        hasPermission = hasPermission,
        titleGranted = "Display Over Other Apps: Granted",
        titleMissing = "Overlay Permission Required",
        descriptionGranted = "Floating bubble can be drawn persistently above any screen.",
        descriptionMissing = "Required to draw the persistent floating multitask bubble over other apps.",
        onRequestPermission = onRequestPermission
    )
}

/**
 * Accessibility is only needed for Split Screen mode -- Floating Window mode works without it.
 * Shown as its own status card (mirroring the overlay-permission one) so the requirement is
 * visible up front instead of Split Screen silently failing the first time someone taps it.
 */
@Composable
fun AccessibilityPermissionCard(
    hasPermission: Boolean,
    onRequestPermission: () -> Unit
) {
    PermissionStatusCard(
        testTag = "accessibility_permission_card",
        hasPermission = hasPermission,
        titleGranted = "Accessibility Service: Enabled",
        titleMissing = "Accessibility Permission Required for Split Screen",
        descriptionGranted = "Split Screen mode can dock apps using the system's split-screen action.",
        descriptionMissing = "Needed only for Split Screen mode -- Android has no other way for an app to trigger split-screen docking.",
        onRequestPermission = onRequestPermission
    )
}

@Composable
private fun PermissionStatusCard(
    testTag: String,
    hasPermission: Boolean,
    titleGranted: String,
    titleMissing: String,
    descriptionGranted: String,
    descriptionMissing: String,
    onRequestPermission: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        colors = CardDefaults.cardColors(
            containerColor = if (hasPermission) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.errorContainer
            }
        ),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (hasPermission) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (hasPermission) Color(0xFF10B981) else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasPermission) titleGranted else titleMissing,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (hasPermission) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = if (hasPermission) descriptionGranted else descriptionMissing,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasPermission) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onErrorContainer
                )
            }
            if (!hasPermission) {
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier.testTag("grant_permission_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Grant")
                }
            }
        }
    }
}

@Composable
fun ServiceControlCard(
    hasPermission: Boolean,
    isServiceRunning: Boolean,
    onStartService: () -> Unit,
    onStopService: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("service_control_card")
            .glass(),
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isServiceRunning) Color(0xFF10B981) else Color.Gray)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Overlay Service",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isServiceRunning) "Bubble is active on screen" else "Currently stopped",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Switch(
                    checked = isServiceRunning,
                    onCheckedChange = { turnOn -> if (turnOn) onStartService() else onStopService() },
                    enabled = hasPermission || isServiceRunning,
                    modifier = Modifier.testTag("overlay_service_switch")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "When active, a sleek, minimalist bar stays docked on the screen edge -- tap it anywhere in Android to open the launcher menu.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun TransformCurrentAppCard() {
    val context = LocalContext.current
    var activeApp by remember { mutableStateOf(MultitaskAccessibilityService.getActiveApp(context)) }
    val isA11yEnabled = MultitaskAccessibilityService.isEnabledInSystemSettings(context)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transform_current_app_card")
            .glass(),
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Transform Current App",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (activeApp != null) "Detected: ${activeApp!!.second}" else "Open any app to transform it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = {
                    activeApp = MultitaskAccessibilityService.getActiveApp(context)
                    Toast.makeText(context, "Checked active app: ${activeApp?.second ?: "None"}", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh active app")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (!isA11yEnabled) {
                Text(
                    text = "Accessibility Service is required to detect currently open apps on screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Enable Accessibility")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val res = WindowLaunchHelper.transformCurrentApp(context, toFloating = true)
                            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("🗗 Float Window")
                    }

                    Button(
                        onClick = {
                            val res = WindowLaunchHelper.transformCurrentApp(context, toFloating = false)
                            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("⛶ Fullscreen")
                    }
                }
            }
        }
    }
}

@Composable
fun LaunchModeToggleCard(
    currentMode: WindowLaunchHelper.LaunchMode,
    onModeSelected: (WindowLaunchHelper.LaunchMode) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("launch_mode_toggle_card")
            .glass(),
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Target Launch Mode",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Controls default mode for shortcuts: Floating Window, Fullscreen, or Split Screen",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Freeform Floating Option
                val isFloating = currentMode == WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isFloating) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { onModeSelected(WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM) }
                        .padding(vertical = 10.dp, horizontal = 4.dp)
                        .testTag("mode_floating_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Floating",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isFloating) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Freeform window",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            color = if (isFloating) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }

                // Fullscreen Option
                val isFullscreen = currentMode == WindowLaunchHelper.LaunchMode.FULLSCREEN
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isFullscreen) Color(0xFF10B981) else Color.Transparent)
                        .clickable { onModeSelected(WindowLaunchHelper.LaunchMode.FULLSCREEN) }
                        .padding(vertical = 10.dp, horizontal = 4.dp)
                        .testTag("mode_fullscreen_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Fullscreen",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isFullscreen) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Standard window",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            color = if (isFullscreen) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }

                // Split Screen Option
                val isSplitScreen = currentMode == WindowLaunchHelper.LaunchMode.SPLIT_SCREEN
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSplitScreen) MaterialTheme.colorScheme.secondary else Color.Transparent)
                        .clickable { onModeSelected(WindowLaunchHelper.LaunchMode.SPLIT_SCREEN) }
                        .padding(vertical = 10.dp, horizontal = 4.dp)
                        .testTag("mode_split_screen_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Split Screen",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSplitScreen) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Docked half",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            color = if (isSplitScreen) MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FavoriteAppsCard(
    favoritePackages: List<String>,
    currentMode: WindowLaunchHelper.LaunchMode,
    onLaunchApp: (String) -> Unit,
    onAddApp: () -> Unit
) {
    val context = LocalContext.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("favorite_apps_card")
            .glass(),
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Quick Launch",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap an app to test-launch it in ${currentMode.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onAddApp, modifier = Modifier.testTag("add_app_button")) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = "Add app")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Browser is always available -- resolves the device's actual default browser,
                // not a hardcoded package, so it works with Chrome/Firefox/Brave/etc.
                item {
                    QuickLaunchTile(
                        label = WindowLaunchHelper.getDefaultBrowserLabel(context),
                        icon = null,
                        accent = Color(0xFF0EA5E9),
                        onClick = { onLaunchApp(WindowLaunchHelper.PSEUDO_PACKAGE_DEFAULT_BROWSER) }
                    )
                }

                items(favoritePackages, key = { it }) { pkg ->
                    val icon = remember(pkg) {
                        try {
                            context.packageManager.getApplicationIcon(pkg)
                        } catch (e: PackageManager.NameNotFoundException) {
                            null
                        }
                    }
                    if (icon != null) {
                        QuickLaunchTile(
                            label = WindowLaunchHelper.getAppLabel(context, pkg),
                            icon = icon,
                            accent = MaterialTheme.colorScheme.surfaceVariant,
                            onClick = { onLaunchApp(pkg) }
                        )
                    }
                }

                if (favoritePackages.isEmpty()) {
                    item {
                        Text(
                            text = "No apps pinned yet -- tap + to add one",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun Drawable.toCachedImageBitmap(size: Int = 96): androidx.compose.ui.graphics.ImageBitmap {
    val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    setBounds(0, 0, size, size)
    draw(canvas)
    return bitmap.asImageBitmap()
}

@Composable
private fun QuickLaunchTile(
    label: String,
    icon: Drawable?,
    accent: Color,
    onClick: () -> Unit
) {
    val cachedBitmap = remember(icon) { icon?.toCachedImageBitmap() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clickable(onClick = onClick)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = accent,
            modifier = Modifier.size(48.dp)
        ) {
            if (cachedBitmap != null) {
                Image(
                    bitmap = cachedBitmap,
                    contentDescription = label,
                    modifier = Modifier.size(48.dp)
                )
            } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun FreeformDiagnosticCard(diagnostic: WindowLaunchHelper.FreeformDiagnostic) {
    val context = LocalContext.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("freeform_diagnostic_card")
            .glass(),
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (diagnostic.isDesktopModePossible) Icons.Default.CheckCircle else Icons.Default.Info,
                    contentDescription = null,
                    tint = if (diagnostic.isDesktopModePossible) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Freeform Window Setting",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (diagnostic.isDesktopModePossible) {
                    "Enabled -- floating windows can open normally."
                } else {
                    "Turn on \"Enable freeform windows\" in Developer Options to use floating windows."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!diagnostic.isDesktopModePossible) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Open Developer Options")
                }
            }
        }
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(text = "Hello $name!", modifier = modifier)
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    MyApplicationTheme { Greeting("Android") }
}
