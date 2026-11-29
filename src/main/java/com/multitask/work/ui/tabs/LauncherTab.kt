package com.multitask.work.ui.tabs

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multitask.work.MultitaskAccessibilityService
import com.multitask.work.MultitaskTileService
import com.multitask.work.R
import com.multitask.work.WindowLaunchHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LauncherTab(
    isServiceRunning: Boolean,
    hasOverlayPermission: Boolean,
    currentMode: WindowLaunchHelper.LaunchMode,
    favoriteApps: List<String>,
    contentPadding: PaddingValues,
    onToggleService: (Boolean) -> Unit,
    onSelectMode: (WindowLaunchHelper.LaunchMode) -> Unit,
    onLaunchApp: (String) -> Unit,
    onOpenAppPicker: () -> Unit,
    onRequestOverlayPermission: () -> Unit
) {
    val context = LocalContext.current
    var activeApp by remember { mutableStateOf(MultitaskAccessibilityService.getActiveApp(context)) }
    val isA11yEnabled = MultitaskAccessibilityService.isEnabledInSystemSettings(context)
    var showQuickTileDialog by remember { mutableStateOf(false) }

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
                            text = "100% offline, sleek edge dock, floating window engine with instant app switching.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // 2. Service Control ActionCard
            ActionCard(
                iconRes = R.drawable.ic_nav_touchpad,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "Floating Edge Handle",
                subtitle = when {
                    !hasOverlayPermission -> "Requires 'Display over other apps' permission."
                    isServiceRunning -> "Active — edge handle is docked and ready to expand."
                    else -> "Currently stopped. Turn on to display the edge bar."
                },
                onClick = {
                    if (!hasOverlayPermission) {
                        onRequestOverlayPermission()
                    } else {
                        onToggleService(!isServiceRunning)
                    }
                }
            ) {
                Switch(
                    checked = isServiceRunning && hasOverlayPermission,
                    onCheckedChange = { onToggleService(it) },
                    enabled = hasOverlayPermission || isServiceRunning
                )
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
                                text = "Choose how apps open: Floating window, Split Screen, or Fullscreen",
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
                        WindowLaunchHelper.LaunchMode.values().forEach { mode ->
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

                    if (!isA11yEnabled) {
                        Text(
                            text = "Requires Accessibility Service to detect the foreground app.",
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
                                Text("🗗 Float")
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
                                Text("⛶ Fullscreen", color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    }
                }
            }

            // 5. Quick Launch Strip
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
                        Column {
                            Text(
                                text = "Quick Launch",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Tap any app to test-launch in ${currentMode.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onOpenAppPicker) {
                            Text("+ Add")
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            QuickLaunchTile(
                                label = WindowLaunchHelper.getDefaultBrowserLabel(context),
                                icon = null,
                                accent = MaterialTheme.colorScheme.primaryContainer,
                                onClick = { onLaunchApp(WindowLaunchHelper.PSEUDO_PACKAGE_DEFAULT_BROWSER) }
                            )
                        }

                        items(favoriteApps, key = { it }) { pkg ->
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
                                    accent = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    onClick = { onLaunchApp(pkg) }
                                )
                            }
                        }
                    }
                }
            }

            // 6. Quick Settings Tile Card
            ActionCard(
                iconRes = R.drawable.ic_ui_tile,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "Quick Settings Tile",
                subtitle = "Toggle Multitask Overlay ON/OFF with 1 tap from your notification shade.",
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val sbm = context.getSystemService(StatusBarManager::class.java)
                        sbm?.requestAddTileService(
                            ComponentName(context, MultitaskTileService::class.java),
                            "Multitask Bubble",
                            Icon.createWithResource(context, R.drawable.ic_qs_tile),
                            context.mainExecutor
                        ) { }
                    } else {
                        showQuickTileDialog = true
                    }
                }
            ) {
                OutlinedButton(onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val sbm = context.getSystemService(StatusBarManager::class.java)
                        sbm?.requestAddTileService(
                            ComponentName(context, MultitaskTileService::class.java),
                            "Multitask Bubble",
                            Icon.createWithResource(context, R.drawable.ic_qs_tile),
                            context.mainExecutor
                        ) { }
                    } else {
                        showQuickTileDialog = true
                    }
                }) {
                    Text(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "Add Tile" else "How")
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
                TextButton(onClick = { showQuickTileDialog = false }) { Text("OK") }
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
                        painter = painterResource(R.drawable.ic_action_open_app),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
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
