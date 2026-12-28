package com.multitask.work.ui.tabs

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.multitask.work.R
import com.multitask.work.WindowLaunchHelper
import com.multitask.work.ui.components.AdaptiveCenteredColumn
import com.multitask.work.ui.components.BentoCard
import com.multitask.work.ui.components.BentoIconBadge
import com.multitask.work.ui.components.BentoInset
import com.multitask.work.ui.components.LinkPill
import com.multitask.work.ui.components.MonoBadge
import com.multitask.work.ui.components.TactileSwitch
import com.multitask.work.ui.components.bentoPressClickable
import com.multitask.work.ui.theme.AppTheme
import com.multitask.work.ui.theme.LocalBentoTokens
import kotlin.math.roundToInt

@Composable
fun SettingsTab(
    activeTheme: AppTheme,
    isServiceRunning: Boolean,
    hasOverlayPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    hasNotifPermission: Boolean,
    isRightEdge: Boolean,
    yFraction: Float,
    diagnostic: WindowLaunchHelper.FreeformDiagnostic,
    contentPadding: PaddingValues,
    onScrolledChange: (Boolean) -> Unit,
    onSelectTheme: (AppTheme) -> Unit,
    onToggleService: (Boolean) -> Unit,
    onToggleRightEdge: (Boolean) -> Unit,
    onChangeYFraction: (Float, Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalBentoTokens.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scrollState = rememberScrollState()
    val isScrolled by remember { derivedStateOf { scrollState.value > 12 } }
    LaunchedEffect(isScrolled) { onScrolledChange(isScrolled) }

    var showStabilityTips by remember { mutableStateOf(false) }
    var showA11yDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    val totalSteps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 4 else 3
    val readySteps = (if (hasOverlayPermission) 1 else 0) +
        (if (hasAccessibilityPermission) 1 else 0) +
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && hasNotifPermission) 1 else 0) +
        (if (diagnostic.isDesktopModePossible) 1 else 0)
    val progressTarget = (readySteps.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "readinessProgress"
    )

    AdaptiveCenteredColumn(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        verticalSpacing = 14.dp,
        bottomPadding = contentPadding.calculateBottomPadding() + 18.dp
    ) { _, isWide ->

        // 1. System Calibration Card (matches HTML progress bar + rows)
        BentoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "System Calibration",
                    color = tokens.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                )
                MonoBadge(text = "$readySteps OF $totalSteps READY", isAccent = true)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 4.dp)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(tokens.inset)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(tokens.accentPrimary)
                )
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = tokens.borderHairline,
                modifier = Modifier.padding(vertical = 12.dp)
            )

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CalibrationRow(
                    iconRes = if (hasOverlayPermission) R.drawable.ic_ui_check_stroke else R.drawable.ic_ui_alert,
                    isOk = hasOverlayPermission,
                    isWarn = !hasOverlayPermission,
                    title = "Display Over Other Apps",
                    subtitle = if (hasOverlayPermission) "Edge handle can draw over apps" else "Required for floating handle",
                    onClick = onRequestOverlayPermission,
                    trailing = {
                        if (hasOverlayPermission) {
                            MonoBadge(text = "GRANTED", isAccent = true)
                        } else {
                            LinkPill(text = "Allow", onClick = onRequestOverlayPermission)
                        }
                    }
                )

                CalibrationRow(
                    iconRes = if (hasAccessibilityPermission) R.drawable.ic_ui_check_stroke else R.drawable.ic_ui_accessibility,
                    isOk = hasAccessibilityPermission,
                    isWarn = !hasAccessibilityPermission,
                    title = "Accessibility Service",
                    subtitle = if (hasAccessibilityPermission) "Split screen & live transform ready" else "Needed for Split Screen & transform",
                    onClick = { showA11yDialog = true },
                    trailing = {
                        if (hasAccessibilityPermission) {
                            MonoBadge(text = "ACTIVE", isAccent = true)
                        } else {
                            LinkPill(text = "Enable", onClick = { showA11yDialog = true })
                        }
                    }
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    CalibrationRow(
                        iconRes = R.drawable.ic_ui_bell,
                        isOk = hasNotifPermission,
                        isWarn = false,
                        title = "Foreground Notification",
                        subtitle = if (hasNotifPermission) "Keeps overlay service alive reliably" else "Tap to allow notifications",
                        onClick = onRequestNotificationPermission,
                        trailing = {
                            TactileSwitch(
                                checked = hasNotifPermission,
                                onCheckedChange = { onRequestNotificationPermission() }
                            )
                        }
                    )
                }

                CalibrationRow(
                    iconRes = if (diagnostic.isDesktopModePossible) R.drawable.ic_ui_check_stroke else R.drawable.ic_ui_alert,
                    isOk = diagnostic.isDesktopModePossible,
                    isWarn = !diagnostic.isDesktopModePossible,
                    title = "System Freeform Mode",
                    subtitle = if (diagnostic.isDesktopModePossible) "Ready on this device" else "Enable in Developer Options",
                    onClick = {
                        val opened = WindowLaunchHelper.safeStartActivity(
                            context,
                            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            },
                            fallbackIntent = Intent(Settings.ACTION_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                        if (!opened) {
                            Toast.makeText(context, "Open Android Developer Options > Freeform", Toast.LENGTH_SHORT).show()
                        }
                    },
                    trailing = {
                        LinkPill(
                            text = "Dev Options",
                            onClick = {
                                val opened = WindowLaunchHelper.safeStartActivity(
                                    context,
                                    Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    },
                                    fallbackIntent = Intent(Settings.ACTION_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                                if (!opened) {
                                    Toast.makeText(context, "Open Android Developer Options > Freeform", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                )

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = tokens.borderHairline,
                    modifier = Modifier.padding(vertical = 2.dp)
                )

                val edgeActive = isServiceRunning && hasOverlayPermission
                val sideLower = if (isRightEdge) "right" else "left"
                CalibrationRow(
                    iconRes = R.drawable.ic_ui_panel,
                    isOk = edgeActive,
                    isWarn = false,
                    title = "Floating Edge Handle",
                    subtitle = if (edgeActive) "Visible on $sideLower border" else "Hidden on screen border",
                    onClick = {
                        if (!hasOverlayPermission) onRequestOverlayPermission()
                        else onToggleService(!isServiceRunning)
                    },
                    trailing = {
                        TactileSwitch(
                            checked = edgeActive,
                            onCheckedChange = { turnOn ->
                                if (turnOn && !hasOverlayPermission) onRequestOverlayPermission()
                                else onToggleService(turnOn)
                            }
                        )
                    }
                )
            }
        }

        // 2. Theme Style — 2x2 Visual Mini-Preview Swatches (matches HTML!)
        BentoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Theme Style",
                        color = tokens.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Applies across app & edge panel",
                        color = tokens.textSecondary,
                        fontSize = 12.sp
                    )
                }
                MonoBadge(text = "4 THEMES")
            }

            Spacer(Modifier.height(12.dp))

            val cols = if (isWide) 4 else 2
            val rows = AppTheme.entries.chunked(cols)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { themeItem ->
                            val selected = activeTheme == themeItem
                            val borderColor by animateColorAsState(
                                targetValue = if (selected) tokens.accentPrimary else Color.Transparent,
                                animationSpec = tween(220),
                                label = "themeCardBorder"
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = tokens.cardElevated,
                                border = BorderStroke(1.5.dp, borderColor),
                                modifier = Modifier
                                    .weight(1f)
                                    .bentoPressClickable(pressedScale = 0.96f) {
                                        onSelectTheme(themeItem)
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    // Mini UI Swatch Preview
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(themeItem.swatchCanvas)
                                            .border(0.5.dp, Color(0x33808080), RoundedCornerShape(12.dp))
                                            .padding(7.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.6f)
                                                .height(10.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(themeItem.swatchBar)
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(18.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(themeItem.swatchCard)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(22.dp)
                                                    .height(18.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(themeItem.dotColor)
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = themeItem.title,
                                            color = tokens.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(tokens.accentPrimary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_ui_check_stroke),
                                                    contentDescription = "Selected",
                                                    tint = tokens.accentPrimaryInk,
                                                    modifier = Modifier.size(10.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = themeItem.subtitle,
                                        color = tokens.textSecondary,
                                        fontSize = 10.5.sp,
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

        // 3. Edge Handle Calibration with Live Mini-Phone Preview (matches HTML!)
        BentoCard {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Edge Handle Calibration",
                    color = tokens.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Live dock side & vertical position",
                    color = tokens.textSecondary,
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Dock on Right Edge",
                                color = tokens.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = if (isRightEdge) "Currently on right edge" else "Currently on left edge",
                                color = tokens.textSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TactileSwitch(
                            checked = isRightEdge,
                            onCheckedChange = onToggleRightEdge
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isLandscape) "Landscape Position (Y%)" else "Portrait Position (Y%)",
                                color = tokens.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            MonoBadge(
                                text = "${(yFraction * 100f).roundToInt()}%",
                                isAccent = true
                            )
                        }
                        Slider(
                            value = yFraction.coerceIn(0.14f, 0.78f),
                            onValueChange = { newVal ->
                                onChangeYFraction(newVal, isLandscape)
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
                            Text("TOP", color = tokens.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                            Text("MID", color = tokens.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                            Text("BOT", color = tokens.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }

                // Live Animated Mini-Phone Preview
                LiveMiniPhonePreview(
                    isRightEdge = isRightEdge,
                    yFraction = yFraction.coerceIn(0.14f, 0.78f),
                    enabled = isServiceRunning && hasOverlayPermission
                )
            }
        }

        // 4. Background Stability Tips
        BentoCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .bentoPressClickable(pressedScale = 0.985f) {
                        showStabilityTips = !showStabilityTips
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BentoIconBadge(
                    iconRes = R.drawable.ic_ui_battery,
                    size = 34.dp,
                    iconSize = 17.dp,
                    tint = tokens.accentPrimary,
                    containerColor = tokens.accentSoft
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Keep Overlay Alive",
                        color = tokens.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Battery tips for HyperOS, MIUI & ColorOS",
                        color = tokens.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                LinkPill(
                    text = if (showStabilityTips) "Hide" else "Tips",
                    onClick = { showStabilityTips = !showStabilityTips }
                )
            }

            AnimatedVisibility(visible = showStabilityTips) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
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
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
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
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                            Spacer(Modifier.height(2.dp))
                            LinkPill(
                                text = "App Battery Settings",
                                onClick = {
                                    WindowLaunchHelper.safeStartActivity(
                                        context,
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null)
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        // 5. Privacy & Offline Guarantee
        BentoCard(onClick = { showPrivacyDialog = true }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Privacy & Data Policy",
                    color = tokens.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                MonoBadge(text = "ZERO NETWORK", isAccent = true)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Zero internet permissions. Installed app icons and package names stay strictly on your local device memory.",
                color = tokens.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "View offline guarantee →",
                color = tokens.accentPrimary,
                fontSize = 11.5.sp,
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
                        WindowLaunchHelper.safeStartActivity(
                            context,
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
                    Text("• No Cloud Backup: Shared preferences are explicitly excluded from cloud backups.", color = tokens.textSecondary, fontSize = 13.sp)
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
private fun CalibrationRow(
    iconRes: Int,
    isOk: Boolean,
    isWarn: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit
) {
    val tokens = LocalBentoTokens.current
    val iconTint = when {
        isWarn -> tokens.warningText
        isOk -> tokens.accentPrimary
        else -> tokens.textSecondary
    }
    val iconBg = when {
        isWarn -> tokens.warningBg
        isOk -> tokens.accentSoft
        else -> tokens.cardElevated
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bentoPressClickable(pressedScale = 0.985f, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BentoIconBadge(
            iconRes = iconRes,
            size = 34.dp,
            iconSize = 16.dp,
            tint = iconTint,
            containerColor = iconBg
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = tokens.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = tokens.textSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
}

@Composable
private fun LiveMiniPhonePreview(
    isRightEdge: Boolean,
    yFraction: Float,
    enabled: Boolean
) {
    val tokens = LocalBentoTokens.current
    val handleAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.25f,
        animationSpec = tween(220),
        label = "miniHandleAlpha"
    )
    val handleHeight = 28.dp

    BoxWithConstraints(
        modifier = Modifier
            .width(74.dp)
            .height(138.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(tokens.inset)
            .border(1.5.dp, tokens.borderStrong, RoundedCornerShape(16.dp))
    ) {
        // Mini speaker/notch pill
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 7.dp)
                .width(18.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(tokens.borderStrong)
        )

        val targetX = if (isRightEdge) maxWidth - 7.dp else 3.dp
        val xOffset by animateDpAsState(
            targetValue = targetX,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "miniHandleX"
        )
        val usableH = (maxHeight - handleHeight).coerceAtLeast(0.dp)
        val yOffset by animateDpAsState(
            targetValue = usableH * yFraction,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "miniHandleY"
        )

        Box(
            modifier = Modifier
                .offset(x = xOffset, y = yOffset)
                .width(4.dp)
                .height(handleHeight)
                .alpha(handleAlpha)
                .clip(CircleShape)
                .background(tokens.accentPrimary)
        )
    }
}
