package com.multitask.work.ui.tabs

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multitask.work.CachedAppEntry
import com.multitask.work.MultitaskTileService
import com.multitask.work.R
import com.multitask.work.WindowLaunchHelper
import com.multitask.work.ui.components.AdaptiveCenteredColumn
import com.multitask.work.ui.components.BentoCard
import com.multitask.work.ui.components.BentoIconBadge
import com.multitask.work.ui.components.LinkPill
import com.multitask.work.ui.components.MonoBadge
import com.multitask.work.ui.components.PulsingStatusDot
import com.multitask.work.ui.components.SegmentItem
import com.multitask.work.ui.components.SlidingSegmentedControl
import com.multitask.work.ui.components.TactileSwitch
import com.multitask.work.ui.components.bentoPressClickable
import com.multitask.work.ui.theme.LocalBentoTokens
import kotlin.math.roundToInt

private val MODE_SEGMENTS = listOf(
    SegmentItem("Floating", R.drawable.ic_action_floating_app),
    SegmentItem("Fullscreen", R.drawable.ic_ui_fullscreen),
    SegmentItem("Split Screen", R.drawable.ic_action_split_screen)
)

@Composable
fun LauncherTab(
    isServiceRunning: Boolean,
    hasOverlayPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    isTileAdded: Boolean,
    isRightEdge: Boolean,
    yFraction: Float,
    activeApp: Pair<String, String>?,
    currentMode: WindowLaunchHelper.LaunchMode,
    pinnedApps: List<String>,
    favoriteApps: List<String>,
    cachedApps: Map<String, CachedAppEntry>,
    contentPadding: PaddingValues,
    onScrolledChange: (Boolean) -> Unit,
    onToggleEdgeHandle: (Boolean) -> Unit,
    onOpenSetupInSettings: () -> Unit,
    onSelectMode: (WindowLaunchHelper.LaunchMode) -> Unit,
    onLaunchApp: (String) -> Unit,
    onManageQuickLaunch: () -> Unit,
    onRefreshActiveApp: () -> Unit,
    onTileAdded: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalBentoTokens.current
    val scrollState = rememberScrollState()
    val isScrolled by remember { derivedStateOf { scrollState.value > 12 } }
    LaunchedEffect(isScrolled) { onScrolledChange(isScrolled) }

    var showQuickTileDialog by remember { mutableStateOf(false) }

    val yPercent = (yFraction * 100f).roundToInt()
    val quickLaunchEntries = remember(pinnedApps, favoriteApps, cachedApps) {
        val pinned = pinnedApps.mapNotNull { cachedApps[it] }
        if (pinned.isNotEmpty()) pinned
        else favoriteApps.mapNotNull { cachedApps[it] }.take(8)
    }

    fun requestQuickTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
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
            } catch (_: Exception) {
                showQuickTileDialog = true
            }
        } else {
            showQuickTileDialog = true
        }
    }

    AdaptiveCenteredColumn(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        verticalSpacing = 14.dp,
        bottomPadding = contentPadding.calculateBottomPadding() + 18.dp
    ) { _, isWide ->

        // 1. Hero Engine Status Card (mirrors HTML control deck hero)
        val handleActive = isServiceRunning && hasOverlayPermission
        val sideLabel = if (isRightEdge) "Right" else "Left"
        val handleSub = when {
            !hasOverlayPermission -> "Grant overlay permission in Settings"
            handleActive -> "Active on $sideLabel edge • Y: $yPercent%"
            else -> "Hidden — tap to show handle"
        }

        BentoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    BentoIconBadge(
                        iconRes = R.drawable.ic_ui_shield,
                        size = 40.dp,
                        iconSize = 20.dp,
                        cornerRadius = 14.dp,
                        tint = if (handleActive) tokens.accentPrimary else tokens.textSecondary,
                        containerColor = if (handleActive) tokens.accentSoft else tokens.cardElevated
                    )
                    Column {
                        Text(
                            text = "Freeform Engine",
                            color = tokens.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Local window compositor",
                            color = tokens.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
                MonoBadge(
                    text = if (handleActive) "ACTIVE" else "READY",
                    isAccent = handleActive
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "100% offline • Zero data collection • Live geometry ready for floating and split-screen launching.",
                color = tokens.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            HorizontalDivider(
                thickness = 0.5.dp,
                color = tokens.borderHairline,
                modifier = Modifier.padding(top = 14.dp, bottom = 12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .bentoPressClickable(pressedScale = 0.985f) {
                        if (!hasOverlayPermission) onOpenSetupInSettings()
                        else onToggleEdgeHandle(!isServiceRunning)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Floating Edge Handle",
                        color = tokens.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PulsingStatusDot(online = handleActive)
                        Text(
                            text = handleSub,
                            color = tokens.textSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TactileSwitch(
                    checked = handleActive,
                    onCheckedChange = { turnOn ->
                        if (turnOn && !hasOverlayPermission) onOpenSetupInSettings()
                        else onToggleEdgeHandle(turnOn)
                    }
                )
            }
        }

        // 2. Default Launch Mode (Smooth Sliding Segmented Control)
        val modeBadge = when (currentMode) {
            WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM -> "FLOATING"
            WindowLaunchHelper.LaunchMode.FULLSCREEN -> "FULLSCREEN"
            WindowLaunchHelper.LaunchMode.SPLIT_SCREEN -> "SPLIT SCREEN"
        }
        val modeSub = when (currentMode) {
            WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM -> "Opens in Floating Window"
            WindowLaunchHelper.LaunchMode.FULLSCREEN -> "Opens in Fullscreen"
            WindowLaunchHelper.LaunchMode.SPLIT_SCREEN -> "Opens in Split Screen"
        }

        BentoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Default Launch Mode",
                        color = tokens.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Used by launcher & edge panel",
                        color = tokens.textSecondary,
                        fontSize = 12.sp
                    )
                }
                MonoBadge(text = modeBadge, isAccent = true)
            }

            Spacer(Modifier.height(12.dp))

            SlidingSegmentedControl(
                items = MODE_SEGMENTS,
                selectedIndex = WindowLaunchHelper.LaunchMode.entries.indexOf(currentMode).coerceAtLeast(0),
                onSelect = { idx ->
                    WindowLaunchHelper.LaunchMode.entries.getOrNull(idx)?.let(onSelectMode)
                }
            )
        }

        // 3. Transform Active App (Compact Tactile Deck)
        BentoCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Transform Active App",
                        color = tokens.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    )
                    if (!hasAccessibilityPermission || activeApp != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (!hasAccessibilityPermission) {
                                "Enable Accessibility in Settings"
                            } else {
                                "Detected: ${activeApp!!.second}"
                            },
                            color = if (!hasAccessibilityPermission) tokens.warningText else tokens.textSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                LinkPill(
                    text = if (hasAccessibilityPermission) "Detect" else "Setup",
                    onClick = {
                        if (!hasAccessibilityPermission) {
                            onOpenSetupInSettings()
                        } else {
                            onRefreshActiveApp()
                        }
                    }
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Primary Float Window CTA
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = tokens.accentPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .bentoPressClickable(pressedScale = 0.96f) {
                            val res = WindowLaunchHelper.transformCurrentApp(context, toFloating = true)
                            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_action_floating_app),
                            contentDescription = null,
                            tint = tokens.accentPrimaryInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Float Window",
                            color = tokens.accentPrimaryInk,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                // Tonal Fullscreen CTA
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = tokens.cardElevated,
                    border = BorderStroke(0.5.dp, tokens.borderHairline),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .bentoPressClickable(pressedScale = 0.96f) {
                            val res = WindowLaunchHelper.transformCurrentApp(context, toFloating = false)
                            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ui_fullscreen),
                            contentDescription = null,
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Fullscreen",
                            color = tokens.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 4. Quick Launch 4-Column Squircle Grid
        BentoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Quick Launch",
                        color = tokens.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = modeSub,
                        color = tokens.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                LinkPill(text = "Manage", onClick = onManageQuickLaunch)
            }

            Spacer(Modifier.height(14.dp))

            if (quickLaunchEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (favoriteApps.isEmpty()) {
                            "No pinned apps yet. Tap Manage to pin apps."
                        } else {
                            "Loading pinned apps..."
                        },
                        color = tokens.textSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                val cols = if (isWide) 6 else 4
                val visibleApps = if (isWide) quickLaunchEntries.take(12) else quickLaunchEntries.take(8)
                val rows = visibleApps.chunked(cols)

                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    rows.forEach { rowApps ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowApps.forEach { app ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .bentoPressClickable(pressedScale = 0.92f) {
                                            onLaunchApp(app.packageName)
                                        }
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(tokens.cardElevated)
                                            .border(0.5.dp, tokens.borderHairline, RoundedCornerShape(16.dp))
                                            .padding(4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            bitmap = app.iconBitmap,
                                            contentDescription = app.label,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                    }
                                    Text(
                                        text = app.label,
                                        color = tokens.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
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

        // 5. Quick Settings Tile Card
        BentoCard(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            onClick = { requestQuickTile() }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BentoIconBadge(
                    iconRes = if (isTileAdded) R.drawable.ic_ui_tile else R.drawable.ic_ui_grid,
                    size = 34.dp,
                    iconSize = 17.dp,
                    tint = if (isTileAdded) tokens.accentPrimary else tokens.textSecondary,
                    containerColor = if (isTileAdded) tokens.accentSoft else tokens.cardElevated
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quick Settings Tile",
                        color = tokens.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = "1-tap toggle in notification shade",
                        color = tokens.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                MonoBadge(
                    text = if (isTileAdded) "ADDED" else "ADD TILE",
                    isAccent = isTileAdded
                )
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
