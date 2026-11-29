package com.multitask.work.ui.tabs

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multitask.work.CachedAppEntry
import com.multitask.work.MultitaskAccessibilityService
import com.multitask.work.MultitaskTileService
import com.multitask.work.R
import com.multitask.work.WindowLaunchHelper

@Composable
fun LauncherTab(
    isServiceRunning: Boolean,
    hasOverlayPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    isTileAdded: Boolean,
    currentMode: WindowLaunchHelper.LaunchMode,
    favoriteApps: List<String>,
    cachedApps: Map<String, CachedAppEntry>,
    contentPadding: PaddingValues,
    onOpenSetupInSettings: () -> Unit,
    onSelectMode: (WindowLaunchHelper.LaunchMode) -> Unit,
    onLaunchApp: (String) -> Unit,
    onOpenAppPicker: () -> Unit,
    onTileAdded: () -> Unit
) {
    val context = LocalContext.current
    var activeApp by remember { mutableStateOf(MultitaskAccessibilityService.getActiveApp(context)) }
    var showQuickTileDialog by remember { mutableStateOf(false) }

    val quickLaunchEntries = remember(favoriteApps, cachedApps) {
        favoriteApps.mapNotNull { pkg -> cachedApps[pkg] }.take(24)
    }

    val isSetupComplete = hasOverlayPermission && hasAccessibilityPermission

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
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> {
                        onTileAdded()
                        Toast.makeText(context, "Quick Settings tile added!", Toast.LENGTH_SHORT).show()
                    }
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> {
                        onTileAdded()
                        Toast.makeText(context, "Quick Settings tile is already added", Toast.LENGTH_SHORT).show()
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
            // 1. Top AMOLED Pure Freeform Banner
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_ui_shield),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = "Multitask Launcher • Pure Freeform",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "100% offline • Zero data collection • Floating & split-screen engine.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // 2. Unified Setup & Edge Handle Status Shortcut -> Points to Settings Setup section
            ActionCard(
                iconRes = if (isServiceRunning) R.drawable.ic_ui_check else R.drawable.ic_nav_touchpad,
                iconTint = if (isServiceRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                title = when {
                    !isSetupComplete -> "Setup & Floating Edge Handle"
                    isServiceRunning -> "Floating Edge Handle Active"
                    else -> "Setup Ready • Edge Handle Off"
                },
                subtitle = when {
                    !isSetupComplete -> "Complete permissions & turn on Floating Edge Handle in Settings."
                    isServiceRunning -> "Edge handle is docked and ready. Manage setup & position in Settings."
                    else -> "Setup complete! Turn on Floating Edge Handle in Settings."
                },
                onClick = onOpenSetupInSettings
            ) {
                OutlinedButton(onClick = onOpenSetupInSettings) {
                    Text(if (isSetupComplete) "Manage" else "Setup")
                }
            }

            // 3. Launch Mode Selector Card
            ElevatedCard(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_action_floating_app),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Default Launch Mode",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Choose how apps open: Floating window, Fullscreen, or Split Screen",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WindowLaunchHelper.LaunchMode.entries.forEach { mode ->
                            val isSelected = currentMode == mode
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectMode(mode) },
                                label = { Text(mode.label) },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(
                                            when (mode) {
                                                WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM -> R.drawable.ic_action_floating_app
                                                WindowLaunchHelper.LaunchMode.SPLIT_SCREEN -> R.drawable.ic_action_split_screen
                                                WindowLaunchHelper.LaunchMode.FULLSCREEN -> R.drawable.ic_action_launch_app
                                            }
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }

            // 4. Transform Current App Card
            ElevatedCard(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_action_all_apps),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "Transform Current App",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (activeApp != null) "Detected: ${activeApp!!.second}" else "Switch app window size live",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = {
                            activeApp = MultitaskAccessibilityService.getActiveApp(context)
                            Toast.makeText(context, "Active: ${activeApp?.second ?: "None"}", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_reset),
                                contentDescription = "Refresh",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (!hasAccessibilityPermission) {
                        Text(
                            text = "Requires Accessibility Service (enable in Settings > Setup).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    val res = WindowLaunchHelper.transformCurrentApp(context, toFloating = true)
                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Float")
                            }

                            Button(
                                onClick = {
                                    val res = WindowLaunchHelper.transformCurrentApp(context, toFloating = false)
                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            ) {
                                Text("Fullscreen", color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    }
                }
            }

            // 5. Quick Launch Strip (no built-in browser shortcut, all installed apps pre-cached)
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Quick Launch",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Tap any app to open in ${currentMode.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onOpenAppPicker) {
                            Text("Manage")
                        }
                    }

                    if (quickLaunchEntries.isEmpty()) {
                        Text(
                            text = if (favoriteApps.isEmpty()) "No apps selected yet." else "Loading apps...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(quickLaunchEntries, key = { it.packageName }) { app ->
                                QuickLaunchTile(
                                    label = app.label,
                                    iconBitmap = app.iconBitmap,
                                    accent = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    onClick = { onLaunchApp(app.packageName) }
                                )
                            }
                        }
                    }
                }
            }

            // 6. Quick Settings Tile Card (with proper right tick when added)
            ActionCard(
                iconRes = if (isTileAdded) R.drawable.ic_ui_check else R.drawable.ic_ui_tile,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "Quick Settings Tile",
                subtitle = if (isTileAdded) {
                    "Added to Quick Settings — 1-tap toggle ready in notification shade."
                } else {
                    "Toggle Multitask Overlay ON/OFF with 1 tap from your notification shade."
                },
                onClick = { requestQuickTile() }
            ) {
                if (isTileAdded) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_check),
                                contentDescription = "Added",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Added",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                } else {
                    OutlinedButton(onClick = { requestQuickTile() }) {
                        Text(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "Add Tile" else "How")
                    }
                }
            }
        }
    }

    if (showQuickTileDialog) {
        AlertDialog(
            onDismissRequest = { showQuickTileDialog = false },
            title = { Text("Add Quick Settings Tile") },
            text = {
                Text("Swipe down twice from the top of your screen, tap Edit (pencil icon), and drag \"Multitask Bubble\" into your active Quick Settings tiles.")
            },
            confirmButton = {
                Button(onClick = {
                    onTileAdded()
                    showQuickTileDialog = false
                }) {
                    Text("Mark as Added")
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickTileDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
fun ActionCard(
    @DrawableRes iconRes: Int,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            trailing()
        }
    }
}

@Composable
private fun QuickLaunchTile(
    label: String,
    iconBitmap: ImageBitmap,
    accent: Color,
    onClick: () -> Unit
) {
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
            Image(
                bitmap = iconBitmap,
                contentDescription = label,
                modifier = Modifier.size(48.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
