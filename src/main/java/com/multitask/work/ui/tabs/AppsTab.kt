package com.multitask.work.ui.tabs

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multitask.work.AppCategory
import com.multitask.work.CachedAppEntry
import com.multitask.work.R
import com.multitask.work.ui.components.BentoCard
import com.multitask.work.ui.components.bentoPressClickable
import com.multitask.work.ui.theme.LocalBentoTokens

@Composable
fun AppsTab(
    pinnedApps: List<String>,
    favoriteApps: List<String>,
    cachedAppsList: List<CachedAppEntry>,
    pinnedOnly: Boolean,
    onTogglePinnedOnly: () -> Unit,
    contentPadding: PaddingValues,
    onScrolledChange: (Boolean) -> Unit,
    onLaunchApp: (String) -> Unit,
    onTogglePin: (String) -> Unit
) {
    val tokens = LocalBentoTokens.current
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 }
    }
    LaunchedEffect(isScrolled) { onScrolledChange(isScrolled) }

    var searchQuery by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf(AppCategory.ALL) }

    val pinnedSet = remember(pinnedApps) { pinnedApps.toHashSet() }
    val normalizedQuery = remember(searchQuery) { searchQuery.trim().lowercase() }

    val visibleApps = remember(cachedAppsList, normalizedQuery, selectedCategory, pinnedOnly, pinnedSet) {
        cachedAppsList.filter { app ->
            if (pinnedOnly && !pinnedSet.contains(app.packageName)) return@filter false
            if (selectedCategory != AppCategory.ALL && app.category != selectedCategory) return@filter false
            if (normalizedQuery.isNotEmpty() &&
                !app.label.lowercase().contains(normalizedQuery) &&
                !app.packageName.lowercase().contains(normalizedQuery)
            ) {
                return@filter false
            }
            true
        }
    }

    val readyCount = remember(favoriteApps, cachedAppsList) {
        if (cachedAppsList.isNotEmpty()) cachedAppsList.size else favoriteApps.size
    }

    val searchBorderColor by animateColorAsState(
        targetValue = if (searchFocused) tokens.accentPrimary else tokens.borderHairline,
        animationSpec = tween(200),
        label = "searchBorder"
    )

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPad = if (maxWidth < 360.dp) 12.dp else 16.dp

        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = horizontalPad,
                end = horizontalPad,
                top = 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 18.dp
            )
        ) {
            // 1. Summary Row + Pinned Only Toggle Chip
            item(key = "summary") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    color = tokens.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            ) { append("${pinnedApps.size}") }
                            withStyle(SpanStyle(color = tokens.textSecondary)) { append(" pinned  •  ") }
                            withStyle(
                                SpanStyle(
                                    color = tokens.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            ) { append("$readyCount") }
                            withStyle(SpanStyle(color = tokens.textSecondary)) { append(" ready") }
                        },
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    FilterPillChip(
                        label = "Pinned Only",
                        active = pinnedOnly,
                        onClick = onTogglePinnedOnly
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            // 2. Search Capsule
            item(key = "search") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.card)
                        .border(if (searchFocused) 1.dp else 0.5.dp, searchBorderColor, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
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
                                text = "Search app or package name...",
                                color = tokens.textMuted,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = tokens.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            cursorBrush = SolidColor(tokens.accentPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { searchFocused = it.isFocused }
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(tokens.cardElevated)
                                .bentoPressClickable(pressedScale = 0.88f) { searchQuery = "" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_clear),
                                contentDescription = "Clear search",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // 3. Horizontal Category Filter Chips
            item(key = "categories") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    AppCategory.entries.forEach { category ->
                        FilterPillChip(
                            label = category.label,
                            active = selectedCategory == category,
                            onClick = { selectedCategory = category }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // 4. Empty State OR Grouped Rounded App List Card
            if (visibleApps.isEmpty()) {
                item(key = "empty") {
                    BentoCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_action_all_apps),
                                contentDescription = null,
                                tint = tokens.textMuted,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (cachedAppsList.isEmpty()) "Loading installed apps..." else "No apps match your filter.",
                                color = tokens.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (cachedAppsList.isEmpty()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "Preparing icons in background...",
                                    color = tokens.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = visibleApps,
                    key = { _, app -> app.packageName }
                ) { index, app ->
                    val isFirst = index == 0
                    val isLast = index == visibleApps.lastIndex
                    val isPinned = pinnedSet.contains(app.packageName)

                    val rowShape = RoundedCornerShape(
                        topStart = if (isFirst) 24.dp else 0.dp,
                        topEnd = if (isFirst) 24.dp else 0.dp,
                        bottomStart = if (isLast) 24.dp else 0.dp,
                        bottomEnd = if (isLast) 24.dp else 0.dp
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(tokens.card)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.cardElevated)
                                    .border(0.5.dp, tokens.borderHairline, RoundedCornerShape(12.dp))
                                    .padding(3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = app.iconBitmap,
                                    contentDescription = app.label,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(9.dp))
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
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isPinned) {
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
                                    color = tokens.textSecondary,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Inline Bookmark Pin Icon Button
                            val pinBg by animateColorAsState(
                                targetValue = if (isPinned) tokens.accentSoft else Color.Transparent,
                                animationSpec = tween(180),
                                label = "pinBg"
                            )
                            val pinTint by animateColorAsState(
                                targetValue = if (isPinned) tokens.accentPrimary else tokens.textMuted,
                                animationSpec = tween(180),
                                label = "pinTint"
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .bentoPressClickable(pressedScale = 0.88f) {
                                        onTogglePin(app.packageName)
                                    }
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(pinBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (isPinned) R.drawable.ic_ui_bookmark_filled
                                        else R.drawable.ic_ui_bookmark
                                    ),
                                    contentDescription = if (isPinned) "Unpin ${app.label}" else "Pin ${app.label}",
                                    tint = pinTint,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            // Open Pill Button
                            Box(
                                modifier = Modifier
                                    .height(32.dp)
                                    .bentoPressClickable(pressedScale = 0.94f) {
                                        onLaunchApp(app.packageName)
                                    }
                                    .clip(CircleShape)
                                    .background(tokens.cardElevated)
                                    .border(0.5.dp, tokens.borderHairline, CircleShape)
                                    .padding(horizontal = 13.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Open",
                                    color = tokens.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        if (!isLast) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = tokens.borderHairline,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPillChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalBentoTokens.current
    val bg by animateColorAsState(
        targetValue = if (active) tokens.accentPrimary else tokens.card,
        animationSpec = tween(200),
        label = "chipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (active) tokens.accentPrimaryInk else tokens.textSecondary,
        animationSpec = tween(200),
        label = "chipFg"
    )
    val borderMod = if (!active) {
        Modifier.border(0.5.dp, tokens.borderHairline, CircleShape)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .bentoPressClickable(pressedScale = 0.94f, onClick = onClick)
            .clip(CircleShape)
            .background(bg)
            .then(borderMod)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
