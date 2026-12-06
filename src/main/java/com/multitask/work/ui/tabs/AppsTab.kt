package com.multitask.work.ui.tabs

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multitask.work.AppCategory
import com.multitask.work.CachedAppEntry
import com.multitask.work.R
import com.multitask.work.ui.components.BentoCard
import com.multitask.work.ui.components.BentoIconBadge
import com.multitask.work.ui.components.BentoInset
import com.multitask.work.ui.theme.LocalBentoTokens

@Composable
fun AppsTab(
    pinnedApps: List<String>,
    favoriteApps: List<String>,
    cachedAppsList: List<CachedAppEntry>,
    manageMode: Boolean,
    onToggleManageMode: () -> Unit,
    contentPadding: PaddingValues,
    onLaunchApp: (String) -> Unit,
    onTogglePin: (String) -> Unit
) {
    val tokens = LocalBentoTokens.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(AppCategory.ALL) }

    val pinnedSet = remember(pinnedApps) { pinnedApps.toHashSet() }
    val normalizedQuery = remember(searchQuery) { searchQuery.trim().lowercase() }

    val visibleApps = remember(cachedAppsList, normalizedQuery, selectedCategory) {
        cachedAppsList.filter { app ->
            val matchesCat = selectedCategory == AppCategory.ALL || app.category == selectedCategory
            val matchesSearch = normalizedQuery.isEmpty() ||
                app.label.lowercase().contains(normalizedQuery) ||
                app.packageName.lowercase().contains(normalizedQuery)
            matchesCat && matchesSearch
        }
    }

    val readyCount = remember(favoriteApps, cachedAppsList) {
        if (cachedAppsList.isNotEmpty()) cachedAppsList.size else favoriteApps.size
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPad = if (maxWidth < 360.dp) 12.dp else 16.dp

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = horizontalPad,
                end = horizontalPad,
                top = 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 14.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Panel Apps Summary Card
            item(key = "header") {
                BentoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            BentoIconBadge(
                                iconRes = R.drawable.ic_ui_grid,
                                size = 38.dp,
                                iconSize = 18.dp
                            )
                            Column {
                                Text(
                                    text = "Panel Apps",
                                    color = tokens.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${pinnedApps.size} pinned • $readyCount apps ready",
                                    color = tokens.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.accentPrimary)
                                .clickable(onClick = onToggleManageMode)
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = if (manageMode) "Done" else "Manage",
                                color = tokens.accentPrimaryInk,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 2. Inset Search Input + Category Filter Strip
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BentoInset(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_search),
                                contentDescription = null,
                                tint = tokens.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search package or app name...",
                                        color = tokens.textMuted,
                                        fontSize = 12.sp
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = tokens.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Normal
                                    ),
                                    cursorBrush = SolidColor(tokens.accentPrimary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_ui_clear),
                                    contentDescription = "Clear search",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { searchQuery = "" }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppCategory.entries.forEach { category ->
                            val active = selectedCategory == category
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) tokens.accentPrimary else tokens.card)
                                    .then(
                                        if (!active) Modifier.border(1.dp, tokens.borderHairline, CircleShape)
                                        else Modifier
                                    )
                                    .clickable { selectedCategory = category }
                                    .padding(horizontal = 13.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = category.label,
                                    color = if (active) tokens.accentPrimaryInk else tokens.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (visibleApps.isEmpty()) {
                item(key = "empty") {
                    BentoCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_action_all_apps),
                                contentDescription = null,
                                tint = tokens.textMuted,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (cachedAppsList.isEmpty()) "Loading installed apps..." else "No matching apps found",
                                color = tokens.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (cachedAppsList.isEmpty()) "Preparing icons in background..." else "Try clearing search or switching category.",
                                color = tokens.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            } else {
                items(
                    items = visibleApps,
                    key = { it.packageName }
                ) { app ->
                    val isPinned = pinnedSet.contains(app.packageName)
                    BentoCard(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        onClick = {
                            if (manageMode) onTogglePin(app.packageName) else onLaunchApp(app.packageName)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(tokens.inset)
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

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = app.label,
                                        color = tokens.textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isPinned && !manageMode) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(tokens.accentPrimary)
                                        )
                                    }
                                }
                                Text(
                                    text = app.packageName,
                                    color = tokens.textMuted,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (manageMode) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isPinned) tokens.accentSoft else tokens.inset)
                                        .border(
                                            1.dp,
                                            if (isPinned) tokens.accentPrimary else tokens.borderHairline,
                                            CircleShape
                                        )
                                        .clickable { onTogglePin(app.packageName) }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = if (isPinned) "Pinned" else "Pin",
                                        color = if (isPinned) tokens.accentPrimary else tokens.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(tokens.inset)
                                        .border(1.dp, tokens.borderStrong, CircleShape)
                                        .clickable { onLaunchApp(app.packageName) }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "Launch",
                                        color = tokens.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
