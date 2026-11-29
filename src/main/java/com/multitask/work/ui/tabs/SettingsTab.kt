package com.multitask.work.ui.tabs

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.multitask.work.LauncherPreferences
import com.multitask.work.R
import com.multitask.work.WindowLaunchHelper
import kotlin.math.roundToInt

@Composable
fun SettingsTab(
    isServiceRunning: Boolean,
    hasOverlayPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    diagnostic: WindowLaunchHelper.FreeformDiagnostic,
    contentPadding: PaddingValues,
    onToggleService: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityPermission: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var showBatteryTips by remember { mutableStateOf(false) }
    var showA11yDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    var isRightEdge by remember { mutableStateOf(LauncherPreferences.isEdgeBarOnRight(context)) }
    var yFraction by remember(isLandscape) {
        mutableFloatStateOf(LauncherPreferences.getEdgeBarYFraction(context, isLandscape))
    }

    var hasNotifPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(contentPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Setup Process + Floating Edge Handle ON/OFF unified FIRST
            SettingsSectionCard(title = "1. Setup & Floating Edge Handle") {
                SettingsActionRow(
                    iconRes = if (hasOverlayPermission) R.drawable.ic_ui_check else R.drawable.ic_ui_accessibility,
                    iconTint = if (hasOverlayPermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    title = "Step 1 • Display Over Other Apps",
                    subtitle = if (hasOverlayPermission) "Granted — edge handle can draw over apps." else "Required first to show the floating edge handle.",
                    onClick = onRequestOverlayPermission
                ) {
                    OutlinedButton(onClick = onRequestOverlayPermission) {
                        Text(if (hasOverlayPermission) "Granted" else "Allow")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingsActionRow(
                    iconRes = if (hasAccessibilityPermission) R.drawable.ic_ui_check else R.drawable.ic_ui_accessibility,
                    iconTint = if (hasAccessibilityPermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    title = "Step 2 • Accessibility Service",
                    subtitle = if (hasAccessibilityPermission) "Active — Split Screen & live app transform ready." else "Required for Split Screen docking and active app detection.",
                    onClick = { showA11yDialog = true }
                ) {
                    OutlinedButton(onClick = { showA11yDialog = true }) {
                        Text(if (hasAccessibilityPermission) "Active" else "Enable")
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsActionRow(
                        iconRes = if (hasNotifPermission) R.drawable.ic_ui_check else R.drawable.ic_ui_bell,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Step 3 • Foreground Notification",
                        subtitle = if (hasNotifPermission) "Granted — keeps overlay running reliably." else "Allow notification permission so Android keeps service alive.",
                        onClick = {
                            if (!hasNotifPermission) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    ) {
                        Switch(
                            checked = hasNotifPermission,
                            onCheckedChange = {
                                if (!hasNotifPermission) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingsActionRow(
                    iconRes = if (diagnostic.isDesktopModePossible) R.drawable.ic_ui_check else R.drawable.ic_ui_help,
                    iconTint = if (diagnostic.isDesktopModePossible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    title = "Step 4 • System Freeform Mode",
                    subtitle = if (diagnostic.isDesktopModePossible) {
                        "Freeform floating windows supported by your device."
                    } else {
                        "Enable 'Enable freeform windows' in Developer Options if floating fails."
                    },
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                ) {
                    OutlinedButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }) {
                        Text("Dev Options")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Floating Edge Handle ON/OFF unified right at the end of Setup
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isServiceRunning && hasOverlayPermission) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            if (!hasOverlayPermission) {
                                onRequestOverlayPermission()
                            } else {
                                onToggleService(!isServiceRunning)
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_nav_touchpad),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Floating Edge Handle",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when {
                                    !hasOverlayPermission -> "Complete Step 1 first to turn on Edge Handle."
                                    isServiceRunning -> "ON — edge handle is docked on screen."
                                    else -> "OFF — switch on after completing setup above."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isServiceRunning && hasOverlayPermission,
                            onCheckedChange = { turnOn ->
                                if (turnOn && !hasOverlayPermission) {
                                    onRequestOverlayPermission()
                                } else {
                                    onToggleService(turnOn)
                                }
                            }
                        )
                    }
                }
            }

            // 2. Edge Handle Appearance & Docking
            SettingsSectionCard(title = "2. Edge Handle Dock & Position") {
                SettingsToggleRow(
                    title = "Dock on Right Screen Edge",
                    subtitle = if (isRightEdge) "Edge handle is docked to the right edge" else "Edge handle is docked to the left edge",
                    checked = isRightEdge,
                    onCheckedChange = { onRight ->
                        isRightEdge = onRight
                        LauncherPreferences.setEdgeBarOnRight(context, onRight)
                    }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingsSliderRow(
                    label = if (isLandscape) "Landscape Position (Y%)" else "Portrait Position (Y%)",
                    valueText = "${(yFraction * 100).roundToInt()}%",
                    value = yFraction,
                    range = 0.10f..0.90f,
                    onValueChange = { newVal ->
                        yFraction = newVal
                        LauncherPreferences.setEdgeBarYFraction(context, newVal, isLandscape)
                    }
                )
            }

            // 3. Keep Service Alive & Battery Tips
            SettingsSectionCard(title = "3. Background Stability") {
                SettingsActionRow(
                    iconRes = R.drawable.ic_ui_battery,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "Keep Overlay Alive",
                    subtitle = "Battery saver tips for MIUI, HyperOS, ColorOS, and OxygenOS.",
                    onClick = { showBatteryTips = true }
                ) {
                    TextButton(onClick = { showBatteryTips = true }) {
                        Text("Tips")
                    }
                }
            }

            // 4. Privacy & No Data Collection Notice
            SettingsSectionCard(title = "4. Privacy & Data Policy") {
                SettingsActionRow(
                    iconRes = R.drawable.ic_ui_shield,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "Zero Data Collection • 100% Offline",
                    subtitle = "We do not collect, track, or share any personal data, app list, or screen content. No internet permission is used.",
                    onClick = { showPrivacyDialog = true }
                ) {
                    TextButton(onClick = { showPrivacyDialog = true }) {
                        Text("Policy")
                    }
                }
            }
        }
    }

    if (showA11yDialog) {
        AlertDialog(
            onDismissRequest = { showA11yDialog = false },
            title = { Text("Accessibility Service Setup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Multitask Launcher uses Accessibility API strictly locally to:")
                    Text("• Trigger Split Screen docking via system accessibility actions.")
                    Text("• Detect the current active app to transform it between fullscreen and floating window.")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasAccessibilityPermission) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Android 13+ Restricted Setting Guide:",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "If greyed out: Open App Info → tap ⋮ menu at top right → Allow restricted settings → return and enable Accessibility.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        "100% offline, zero internet permissions required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showA11yDialog = false
                    onRequestAccessibilityPermission()
                }) {
                    Text("Open Accessibility")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = {
                    showA11yDialog = false
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                    )
                }) {
                    Text("App Info")
                }
            }
        )
    }

    if (showBatteryTips) {
        AlertDialog(
            onDismissRequest = { showBatteryTips = false },
            title = { Text("Keep Service Running") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("If Android stops the floating edge bar in background:")
                    Text("• Open App Info → Battery → Set to Unrestricted.")
                    Text("• On Xiaomi / HyperOS: Enable Autostart and set Battery Saver to 'No restrictions'.")
                    Text("• On Oppo / Realme / Vivo: Enable Background Running and lock app in recents.")
                }
            },
            confirmButton = {
                Button(onClick = {
                    showBatteryTips = false
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                    )
                }) {
                    Text("Open App Info")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatteryTips = false }) { Text("Close") }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "We do not collect, store, track, or share any personal data.",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("• 100% Offline: This app has zero internet permission and cannot transmit any data.")
                    Text("• Installed Apps List: Used locally on your device only to show apps in your launcher panel.")
                    Text("• Accessibility Service: Used locally only to trigger Split Screen and detect the foreground app package for window resizing. No screen content or text is ever read.")
                    Text("• No Ads & No Analytics: Zero third-party trackers or telemetry.")
                }
            },
            confirmButton = {
                Button(onClick = { showPrivacyDialog = false }) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
fun SettingsSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

@Composable
private fun SettingsActionRow(
    @DrawableRes iconRes: Int,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing()
    }
}
