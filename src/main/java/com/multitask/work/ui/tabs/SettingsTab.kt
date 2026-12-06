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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.multitask.work.LauncherPreferences
import com.multitask.work.R
import com.multitask.work.WindowLaunchHelper
import com.multitask.work.ui.components.AdaptiveCenteredColumn
import com.multitask.work.ui.components.BentoCard
import com.multitask.work.ui.components.BentoIconBadge
import com.multitask.work.ui.components.BentoInset
import com.multitask.work.ui.components.MonoBadge
import com.multitask.work.ui.components.TactileSwitch
import com.multitask.work.ui.theme.AppTheme
import com.multitask.work.ui.theme.LocalBentoTokens
import kotlin.math.roundToInt

@Composable
fun SettingsTab(
    activeTheme: AppTheme,
    isServiceRunning: Boolean,
    hasOverlayPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    diagnostic: WindowLaunchHelper.FreeformDiagnostic,
    contentPadding: PaddingValues,
    onSelectTheme: (AppTheme) -> Unit,
    onToggleService: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityPermission: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalBentoTokens.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var showStabilityTips by remember { mutableStateOf(false) }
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

    AdaptiveCenteredColumn(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalSpacing = 12.dp,
        bottomPadding = contentPadding.calculateBottomPadding() + 14.dp
    ) { isCompact, isWide ->

        // 1. Setup & Floating Edge Handle
        BentoCard {
            Text(
                text = "1. Setup & Floating Edge Handle",
                color = tokens.accentPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))

            // Step 1: Display over other apps
            SetupStepRow(
                done = hasOverlayPermission,
                title = "Step 1 • Display Over Other Apps",
                subtitle = if (hasOverlayPermission) "Granted — edge handle can draw over apps." else "Required to draw floating edge handle.",
                actionLabel = if (hasOverlayPermission) "Granted" else "Allow",
                highlightedAction = !hasOverlayPermission,
                onClick = onRequestOverlayPermission
            )

            HorizontalDivider(
                color = tokens.borderHairline,
                modifier = Modifier.padding(vertical = 10.dp)
            )

            // Step 2: Accessibility Service
            SetupStepRow(
                done = hasAccessibilityPermission,
                title = "Step 2 • Accessibility Service",
                subtitle = if (hasAccessibilityPermission) "Active — Split Screen & live transform ready." else "Required for Split Screen & live transform.",
                actionLabel = if (hasAccessibilityPermission) "Active" else "Enable",
                highlightedAction = !hasAccessibilityPermission,
                onClick = { showA11yDialog = true }
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                HorizontalDivider(
                    color = tokens.borderHairline,
                    modifier = Modifier.padding(vertical = 10.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!hasNotifPermission) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StepStatusIndicator(done = hasNotifPermission)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Step 3 • Foreground Notification",
                            color = tokens.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (hasNotifPermission) "Keeps overlay service alive reliably." else "Allow notification to keep service running.",
                            color = tokens.textSecondary,
                            fontSize = 10.5.sp
                        )
                    }
                    TactileSwitch(
                        checked = hasNotifPermission,
                        onCheckedChange = {
                            if (!hasNotifPermission) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )
                }
            }

            HorizontalDivider(
                color = tokens.borderHairline,
                modifier = Modifier.padding(vertical = 10.dp)
            )

            // Step 4: System Freeform Mode
            SetupStepRow(
                done = diagnostic.isDesktopModePossible,
                unknown = !diagnostic.isDesktopModePossible,
                title = "Step 4 • System Freeform Mode",
                subtitle = if (diagnostic.isDesktopModePossible) {
                    "Freeform windows ready on your device."
                } else {
                    "Enable freeform windows in Dev Options."
                },
                actionLabel = "Dev Options",
                highlightedAction = false,
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            )

            Spacer(Modifier.height(12.dp))

            // Highlighted Master Floating Edge Handle Switch Row
            val edgeActive = isServiceRunning && hasOverlayPermission
            BentoInset(
                onClick = {
                    if (!hasOverlayPermission) onRequestOverlayPermission()
                    else onToggleService(!isServiceRunning)
                },
                accentBorder = edgeActive,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BentoIconBadge(
                        iconRes = R.drawable.ic_nav_touchpad,
                        size = 34.dp,
                        iconSize = 16.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Floating Edge Handle",
                            color = tokens.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                !hasOverlayPermission -> "Grant Step 1 permission first"
                                isServiceRunning -> "ON — Tap edge tab anytime to open panel"
                                else -> "OFF — Switch on to show screen border handle"
                            },
                            color = tokens.textSecondary,
                            fontSize = 10.5.sp
                        )
                    }
                    TactileSwitch(
                        checked = edgeActive,
                        onCheckedChange = { turnOn ->
                            if (turnOn && !hasOverlayPermission) onRequestOverlayPermission()
                            else onToggleService(turnOn)
                        }
                    )
                }
            }
        }

        // 2. Appearance / Theme Mode Selector (4 Prototype Themes)
        BentoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "2. Theme Style",
                        color = tokens.accentPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Applies across app & floating overlay panel",
                        color = tokens.textSecondary,
                        fontSize = 10.5.sp
                    )
                }
                MonoBadge(text = "4 THEMES")
            }

            Spacer(Modifier.height(10.dp))

            val cols = if (isWide) 4 else 2
            val themeRows = AppTheme.entries.chunked(cols)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                themeRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { themeItem ->
                            val selected = activeTheme == themeItem
                            Surface(
                                shape = RoundedCornerShape(tokens.innerRadius),
                                color = if (selected) tokens.accentSoft else tokens.inset,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) tokens.accentPrimary else tokens.borderHairline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(tokens.innerRadius))
                                    .clickable { onSelectTheme(themeItem) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = if (isCompact) 9.dp else 11.dp,
                                        vertical = 10.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(themeItem.dotColor)
                                            .border(1.dp, tokens.borderStrong, CircleShape)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = themeItem.title,
                                            color = if (selected) tokens.accentPrimary else tokens.textPrimary,
                                            fontSize = if (isCompact) 11.sp else 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = themeItem.subtitle,
                                            color = tokens.textMuted,
                                            fontSize = 9.5.sp,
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
        }

        // 3. Edge Handle Dock & Position
        BentoCard {
            Text(
                text = "3. Edge Handle Dock & Position",
                color = tokens.accentPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dock on Right Screen Edge",
                        color = tokens.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isRightEdge) "Edge handle is docked to the right edge" else "Edge handle is docked to the left edge",
                        color = tokens.textSecondary,
                        fontSize = 10.5.sp
                    )
                }
                TactileSwitch(
                    checked = isRightEdge,
                    onCheckedChange = { onRight ->
                        isRightEdge = onRight
                        LauncherPreferences.setEdgeBarOnRight(context, onRight)
                    }
                )
            }

            HorizontalDivider(
                color = tokens.borderHairline,
                modifier = Modifier.padding(vertical = 10.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isLandscape) "Landscape Position (Y%)" else "Portrait Position (Y%)",
                    color = tokens.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                MonoBadge(
                    text = "${(yFraction * 100f).roundToInt()}%",
                    backgroundColor = tokens.inset,
                    textColor = tokens.accentPrimary,
                    borderColor = tokens.borderHairline
                )
            }

            Slider(
                value = yFraction.coerceIn(0.14f, 0.78f),
                onValueChange = { newVal ->
                    yFraction = newVal
                    LauncherPreferences.setEdgeBarYFraction(context, newVal, isLandscape)
                },
                valueRange = 0.14f..0.78f,
                colors = SliderDefaults.colors(
                    thumbColor = tokens.accentPrimary,
                    activeTrackColor = tokens.accentPrimary,
                    inactiveTrackColor = tokens.inset
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("TOP (14%)", color = tokens.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                Text("CENTER (46%)", color = tokens.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                Text("BOTTOM (78%)", color = tokens.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
            }
        }

        // 4. Background Stability (Expandable Tips Drawer)
        BentoCard {
            Text(
                text = "4. Background Stability",
                color = tokens.accentPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showStabilityTips = !showStabilityTips },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BentoIconBadge(
                    iconRes = R.drawable.ic_ui_battery,
                    size = 34.dp,
                    iconSize = 16.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Keep Overlay Alive",
                        color = tokens.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Battery tips for HyperOS, MIUI & ColorOS",
                        color = tokens.textSecondary,
                        fontSize = 10.5.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(tokens.accentSoft)
                        .clickable { showStabilityTips = !showStabilityTips }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (showStabilityTips) "Hide" else "Tips",
                        color = tokens.accentPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            AnimatedVisibility(visible = showStabilityTips) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    BentoInset(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = tokens.textPrimary, fontWeight = FontWeight.Bold)) {
                                        append("HyperOS / MIUI: ")
                                    }
                                    withStyle(SpanStyle(color = tokens.textSecondary)) {
                                        append("Enable Autostart and set Battery Saver to \"No restrictions\".")
                                    }
                                },
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp
                            )
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = tokens.textPrimary, fontWeight = FontWeight.Bold)) {
                                        append("ColorOS / OxygenOS / Vivo: ")
                                    }
                                    withStyle(SpanStyle(color = tokens.textSecondary)) {
                                        append("Allow Background Running and lock Multitask Launcher in Recent Apps tray.")
                                    }
                                },
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Open App Battery Settings →",
                                color = tokens.accentPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null)
                                            )
                                        )
                                    }
                                    .padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // 5. Privacy & Data Policy
        BentoCard(onClick = { showPrivacyDialog = true }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "5. Privacy & Data Policy",
                    color = tokens.accentPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
                MonoBadge(text = "ZERO NETWORK")
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Multitask Launcher requests zero internet permissions. Installed app icons and package names stay strictly on your local device memory.",
                color = tokens.textSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "View full offline guarantee →",
                color = tokens.accentPrimary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    if (showA11yDialog) {
        AlertDialog(
            onDismissRequest = { showA11yDialog = false },
            containerColor = tokens.cardElevated,
            title = { Text("Accessibility Service Setup", color = tokens.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Multitask Launcher uses Accessibility API strictly locally to:",
                        color = tokens.textPrimary
                    )
                    Text("• Trigger Split Screen docking via system accessibility actions.", color = tokens.textSecondary, fontSize = 13.sp)
                    Text("• Detect the current active app to transform it between fullscreen and floating window.", color = tokens.textSecondary, fontSize = 13.sp)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasAccessibilityPermission) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Android 13+ Restricted Setting Guide:",
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.accentPrimary
                        )
                        Text(
                            text = "If greyed out: Open App Info → tap ⋮ menu at top right → Allow restricted settings → return and enable Accessibility.",
                            color = tokens.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showA11yDialog = false
                        onRequestAccessibilityPermission()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accentPrimary,
                        contentColor = tokens.accentPrimaryInk
                    )
                ) {
                    Text("Open Accessibility")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showA11yDialog = false
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                        )
                    }
                ) {
                    Text("App Info", color = tokens.textPrimary)
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = tokens.cardElevated,
            title = { Text("Privacy & Data Policy", color = tokens.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "We do not collect, store, track, or share any personal data.",
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                    Text("• 100% Offline: Zero INTERNET permission declared in AndroidManifest.", color = tokens.textSecondary, fontSize = 13.sp)
                    Text("• Installed Apps List: Used locally in RAM only to show launch shortcuts.", color = tokens.textSecondary, fontSize = 13.sp)
                    Text("• Accessibility Service: Used strictly to trigger Split Screen and read active foreground package name. Screen text or UI content is never inspected or stored.", color = tokens.textSecondary, fontSize = 13.sp)
                    Text("• No Ads, No Telemetry, No Analytics.", color = tokens.textSecondary, fontSize = 13.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPrivacyDialog = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accentPrimary,
                        contentColor = tokens.accentPrimaryInk
                    )
                ) {
                    Text("Got it")
                }
            }
        )
    }
}

@Composable
private fun StepStatusIndicator(
    done: Boolean,
    unknown: Boolean = false
) {
    val tokens = LocalBentoTokens.current
    val bg = when {
        done -> tokens.accentSoft
        unknown -> tokens.inset
        else -> tokens.dangerBg
    }
    val fg = when {
        done -> tokens.accentPrimary
        unknown -> tokens.textSecondary
        else -> tokens.dangerText
    }
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (unknown) Modifier.border(1.dp, tokens.borderStrong, CircleShape) else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (done) {
            Icon(
                painter = painterResource(R.drawable.ic_ui_check),
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
        } else {
            Text(
                text = if (unknown) "?" else "!",
                color = fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SetupStepRow(
    done: Boolean,
    unknown: Boolean = false,
    title: String,
    subtitle: String,
    actionLabel: String,
    highlightedAction: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalBentoTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StepStatusIndicator(done = done, unknown = unknown)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = tokens.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = tokens.textSecondary,
                fontSize = 10.5.sp
            )
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (highlightedAction) tokens.accentPrimary else tokens.inset)
                .border(
                    1.dp,
                    if (highlightedAction) tokens.accentPrimary else tokens.borderStrong,
                    CircleShape
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            Text(
                text = actionLabel,
                color = if (highlightedAction) tokens.accentPrimaryInk else tokens.textSecondary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}
