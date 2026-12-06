package com.multitask.work.ui.tabs

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multitask.work.CachedAppEntry
import com.multitask.work.LauncherPreferences
import com.multitask.work.MultitaskAccessibilityService
import com.multitask.work.MultitaskTileService
import com.multitask.work.R
import com.multitask.work.WindowLaunchHelper
import com.multitask.work.ui.components.AdaptiveCenteredColumn
import com.multitask.work.ui.components.BentoCard
import com.multitask.work.ui.components.BentoIconBadge
import com.multitask.work.ui.components.BentoInset
import com.multitask.work.ui.components.MonoBadge
import com.multitask.work.ui.components.TactileSwitch
import com.multitask.work.ui.theme.LocalBentoTokens
import kotlin.math.roundToInt

@Composable
fun LauncherTab(
    isServiceRunning: Boolean,
    hasOverlayPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    isTileAdded: Boolean,
    currentMode: WindowLaunchHelper.LaunchMode,
    pinnedApps: List<String>,
    favoriteApps: List<String>,
    cachedApps: Map<String, CachedAppEntry>,
    contentPadding: PaddingValues,
    onToggleEdgeHandle: (Boolean) -> Unit,
    onOpenSetupInSettings: () -> Unit,
    onSelectMode: (WindowLaunchHelper.LaunchMode) -> Unit,
    onLaunchApp: (String) -> Unit,
    onManageQuickLaunch: () -> Unit,
    onTileAdded: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalBentoTokens.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var activeApp by remember { mutableStateOf(MultitaskAccessibilityService.getActiveApp(context)) }
    var showQuickTileDialog by remember { mutableStateOf(false) }

    val isRightEdge = LauncherPreferences.isEdgeBarOnRight(context)
    val yPercent = (LauncherPreferences.getEdgeBarYFraction(context, isLandscape) * 100f).roundToInt()

    val quickLaunchEntries = remember(pinnedApps, favoriteApps, cachedApps) {
        val pinned = pinnedApps.mapNotNull { cachedApps[it] }
        if (pinned.isNotEmpty()) pinned.take(9)
        else favoriteApps.mapNotNull { cachedApps[it] }.take(6)
    }

    fun requestQuickTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sbm = context.getSystemService(StatusBarManager::class.java)
            sbm?.requestAddTileService(
                ComponentName(context, MultitaskTileService::class.java),
                "Multitask Bubble",
                Icon.createWithResource(context, R.drawable.ic_qs_tile),
                context.mainExecutor
            ) { resultCode ->
                when (resultCode) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> {
                        onTileAdded()
                        Toast.makeText(context, "Quick Settings tile ready!", Toast.LENGTH_SHORT).show()
                    }
                    else -> {
                        Toast.makeText(context, "Quick Settings tile not added", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } else {
            showQuickTileDialog = true
        }
    }

    AdaptiveCenteredColumn(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalSpacing = 12.dp,
        bottomPadding = contentPadding.calculateBottomPadding() + 14.dp
    ) { isCompact, isWide ->

        // 1. Hero Pure Freeform Engine + Master Edge Handle Toggle Strip
        BentoCard {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BentoIconBadge(
                    iconRes = R.drawable.ic_ui_shield,
                    size = 38.dp,
                    iconSize = 18.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Pure Freeform Engine",
                            color = tokens.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        MonoBadge(text = "OFFLINE")
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "100% offline • Zero data collection • Floating & split-screen engine.",
                        color = tokens.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            val handleActive = isServiceRunning && hasOverlayPermission
            val edgeLabel = if (isRightEdge) "Right Edge" else "Left Edge"
            val handleSub = when {
                !hasOverlayPermission -> "Setup required • Grant overlay permission"
                handleActive -> "Active • $edgeLabel at $yPercent%"
                else -> "Disabled • Tap switch to enable handle"
            }

            BentoInset(
                onClick = {
                    if (!hasOverlayPermission) {
                        onOpenSetupInSettings()
                    } else {
                        onToggleEdgeHandle(!isServiceRunning)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (handleActive) tokens.accentPrimary else tokens.textMuted)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Floating Edge Handle",
                            color = tokens.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = handleSub,
                            color = tokens.textMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TactileSwitch(
                        checked = handleActive,
                        onCheckedChange = { turnOn ->
                            if (turnOn && !hasOverlayPermission) {
                                onOpenSetupInSettings()
                            } else {
                                onToggleEdgeHandle(turnOn)
                            }
                        }
                    )
                }
            }
        }

        // 2. Default Launch Mode (3 Visual Wireframe Tiles)
        BentoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Default Launch Mode",
                        color = tokens.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Choose how apps open from launcher & edge panel",
                        color = tokens.textSecondary,
                        fontSize = 10.5.sp
                    )
                }
                val modeBadge = when (currentMode) {
                    WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM -> "FLOATING"
                    WindowLaunchHelper.LaunchMode.FULLSCREEN -> "FULLSCREEN"
                    WindowLaunchHelper.LaunchMode.SPLIT_SCREEN -> "SPLIT SCREEN"
                }
                MonoBadge(
                    text = modeBadge,
                    backgroundColor = tokens.inset,
                    textColor = tokens.accentSecondary,
                    borderColor = tokens.borderHairline
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 8.dp)
            ) {
                WindowLaunchHelper.LaunchMode.entries.forEach { mode ->
                    val selected = currentMode == mode
                    LaunchModeWireTile(
                        mode = mode,
                        selected = selected,
                        isCompact = isCompact,
                        onClick = { onSelectMode(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 3. Transform Current App (Tactile Control Deck)
        BentoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Transform Current App",
                        color = tokens.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            !hasAccessibilityPermission -> "Requires Accessibility Service (enable in Settings)"
                            activeApp != null -> "Detected: ${activeApp!!.second}"
                            else -> "Switch active window geometry live"
                        },
                        color = if (!hasAccessibilityPermission) tokens.dangerText else tokens.textSecondary,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(tokens.accentSoft)
                        .clickable {
                            if (!hasAccessibilityPermission) {
                                onOpenSetupInSettings()
                            } else {
                                activeApp = MultitaskAccessibilityService.getActiveApp(context)
                                Toast.makeText(
                                    context,
                                    "Active app: ${activeApp?.second ?: "Open an app first"}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Icon(
                        painter = painterResource(
                            if (hasAccessibilityPermission) R.drawable.ic_ui_reset else R.drawable.ic_ui_accessibility
                        ),
                        contentDescription = "Detect active app",
                        tint = tokens.accentPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (hasAccessibilityPermission) "Detect" else "Setup",
                        color = tokens.accentPrimary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Primary Float CTA
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.accentPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val res = WindowLaunchHelper.transformCurrentApp(context, toFloating = true)
                            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 11.dp, horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_action_floating_app),
                            contentDescription = null,
                            tint = tokens.accentPrimaryInk,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Float",
                            color = tokens.accentPrimaryInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Secondary Fullscreen CTA
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.inset,
                    border = BorderStroke(1.dp, tokens.borderStrong),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val res = WindowLaunchHelper.transformCurrentApp(context, toFloating = false)
                            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 11.dp, horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ui_fullscreen),
                            contentDescription = null,
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Fullscreen",
                            color = tokens.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 4. Quick Launch Bento Grid (Adaptive 3-col phone / 4-col wide tablet)
        BentoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Quick Launch",
                        color = tokens.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = tokens.textSecondary)) {
                                append("Tap any pinned app to open in ")
                            }
                            withStyle(
                                SpanStyle(
                                    color = tokens.accentPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            ) {
                                append(currentMode.label)
                            }
                        },
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(tokens.accentSoft)
                        .clickable(onClick = onManageQuickLaunch)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Manage",
                        color = tokens.accentPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (quickLaunchEntries.isEmpty()) {
                Text(
                    text = if (favoriteApps.isEmpty()) "Pin apps in the Apps tab for instant launch." else "Loading pinned apps...",
                    color = tokens.textMuted,
                    fontSize = 11.sp
                )
            } else {
                val cols = if (isWide) 4 else 3
                val visibleGridApps = if (isWide) quickLaunchEntries.take(8) else quickLaunchEntries.take(6)
                val rows = visibleGridApps.chunked(cols)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { rowApps ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowApps.forEach { app ->
                                BentoInset(
                                    onClick = { onLaunchApp(app.packageName) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(tokens.cardElevated)
                                                .border(1.dp, tokens.borderHairline, RoundedCornerShape(11.dp))
                                                .padding(4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Image(
                                                bitmap = app.iconBitmap,
                                                contentDescription = app.label,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                        }
                                        Text(
                                            text = app.label,
                                            color = tokens.textPrimary,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                            repeat(cols - rowApps.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // 5. Compact Quick Settings Tile Card
        BentoCard(onClick = { requestQuickTile() }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BentoIconBadge(
                    iconRes = if (isTileAdded) R.drawable.ic_ui_check else R.drawable.ic_ui_tile,
                    size = 34.dp,
                    iconSize = 16.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quick Settings Tile",
                        color = tokens.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isTileAdded) {
                            "1-tap toggle ready in notification shade"
                        } else {
                            "Add Multitask toggle to notification shade"
                        },
                        color = tokens.textSecondary,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isTileAdded) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tokens.accentSoft)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ui_check),
                            contentDescription = "Added",
                            tint = tokens.accentPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Added",
                            color = tokens.accentPrimary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tokens.inset)
                            .border(1.dp, tokens.borderStrong, CircleShape)
                            .clickable { requestQuickTile() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "Add Tile" else "How",
                            color = tokens.textPrimary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showQuickTileDialog) {
        AlertDialog(
            onDismissRequest = { showQuickTileDialog = false },
            containerColor = tokens.cardElevated,
            title = { Text("Add Quick Settings Tile", color = tokens.textPrimary) },
            text = {
                Text(
                    "Swipe down twice from the top of your screen, tap Edit (pencil icon), and drag \"Multitask Bubble\" into your active Quick Settings tiles.",
                    color = tokens.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onTileAdded()
                        showQuickTileDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accentPrimary,
                        contentColor = tokens.accentPrimaryInk
                    )
                ) {
                    Text("Mark as Added")
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickTileDialog = false }) {
                    Text("Close", color = tokens.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun LaunchModeWireTile(
    mode: WindowLaunchHelper.LaunchMode,
    selected: Boolean,
    isCompact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalBentoTokens.current
    val bg = if (selected) tokens.accentSoft else tokens.inset
    val borderColor = if (selected) tokens.accentPrimary else tokens.borderHairline
    val tint = if (selected) tokens.accentPrimary else tokens.textSecondary

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .height(if (isCompact) 78.dp else 84.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            ModeWireframeGraphic(mode = mode, tint = tint)
            Spacer(Modifier.height(7.dp))
            Text(
                text = mode.label,
                color = tint,
                fontSize = if (isCompact) 10.sp else 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 12.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ModeWireframeGraphic(
    mode: WindowLaunchHelper.LaunchMode,
    tint: Color
) {
    Canvas(modifier = Modifier.size(28.dp)) {
        val w = size.width
        val h = size.height
        val outerW = w * 0.78f
        val outerH = h * 0.70f
        val left = (w - outerW) / 2f
        val top = (h - outerH) / 2f
        val r = CornerRadius(w * 0.14f, w * 0.14f)

        when (mode) {
            WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM -> {
                drawRoundRect(
                    color = tint.copy(alpha = 0.35f),
                    topLeft = Offset(left, top),
                    size = Size(outerW, outerH),
                    cornerRadius = r,
                    style = Stroke(width = 1.8.dp.toPx())
                )
                val innerLeft = left + outerW * 0.32f
                val innerTop = top + outerH * 0.18f
                val innerW = outerW * 0.56f
                val innerH = outerH * 0.52f
                val innerR = CornerRadius(w * 0.08f, w * 0.08f)
                drawRoundRect(
                    color = tint.copy(alpha = 0.22f),
                    topLeft = Offset(innerLeft, innerTop),
                    size = Size(innerW, innerH),
                    cornerRadius = innerR
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(innerLeft, innerTop),
                    size = Size(innerW, innerH),
                    cornerRadius = innerR,
                    style = Stroke(width = 1.9.dp.toPx())
                )
            }

            WindowLaunchHelper.LaunchMode.FULLSCREEN -> {
                drawRoundRect(
                    color = tint.copy(alpha = 0.16f),
                    topLeft = Offset(left, top),
                    size = Size(outerW, outerH),
                    cornerRadius = r
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(left, top),
                    size = Size(outerW, outerH),
                    cornerRadius = r,
                    style = Stroke(width = 1.9.dp.toPx())
                )
                val pad = outerW * 0.22f
                val arm = outerW * 0.18f
                val stroke = 1.8.dp.toPx()
                // Top-left corner bracket
                drawLine(tint, Offset(left + pad, top + pad), Offset(left + pad + arm, top + pad), stroke, StrokeCap.Round)
                drawLine(tint, Offset(left + pad, top + pad), Offset(left + pad, top + pad + arm), stroke, StrokeCap.Round)
                // Bottom-right corner bracket
                val bx = left + outerW - pad
                val by = top + outerH - pad
                drawLine(tint, Offset(bx, by), Offset(bx - arm, by), stroke, StrokeCap.Round)
                drawLine(tint, Offset(bx, by), Offset(bx, by - arm), stroke, StrokeCap.Round)
            }

            WindowLaunchHelper.LaunchMode.SPLIT_SCREEN -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(left, top),
                    size = Size(outerW, outerH),
                    cornerRadius = r,
                    style = Stroke(width = 1.8.dp.toPx())
                )
                val midY = top + outerH * 0.5f
                drawLine(tint, Offset(left, midY), Offset(left + outerW, midY), 1.8.dp.toPx())
                drawRoundRect(
                    color = tint.copy(alpha = 0.25f),
                    topLeft = Offset(left + outerW * 0.14f, top + outerH * 0.14f),
                    size = Size(outerW * 0.72f, outerH * 0.22f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
            }
        }
    }
}
