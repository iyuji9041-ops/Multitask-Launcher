package com.multitask.work.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multitask.work.ui.theme.LocalBentoTokens

/**
 * Tactile spring press scale matching the prototype's micro-interaction feel.
 */
@Composable
fun Modifier.bentoPressClickable(
    pressedScale: Float = 0.96f,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pressScale"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
}

/**
 * Ambient radial mist backdrop matching Obsidian Glass in the redesign HTML.
 */
@Composable
fun ThemeBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalBentoTokens.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.canvas)
    ) {
        if (tokens.hasAmbientGlow) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            tokens.accentPrimary.copy(alpha = 0.095f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.20f, size.height * 0.02f),
                        radius = size.maxDimension * 0.50f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            tokens.accentPrimary.copy(alpha = 0.055f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.90f, size.height * 0.96f),
                        radius = size.maxDimension * 0.44f
                    )
                )
            }
        }
        content()
    }
}

@Composable
fun BentoCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalBentoTokens.current
    val shape = RoundedCornerShape(tokens.cardRadius)
    val clickMod = if (onClick != null) {
        Modifier
            .bentoPressClickable(pressedScale = 0.975f, onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        shape = shape,
        color = tokens.card,
        border = BorderStroke(0.5.dp, tokens.borderHairline),
        shadowElevation = tokens.cardShadow,
        modifier = modifier
            .fillMaxWidth()
            .then(clickMod)
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun BentoInset(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accentBorder: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalBentoTokens.current
    val shape = RoundedCornerShape(tokens.innerRadius)
    val clickMod = if (onClick != null) {
        Modifier.bentoPressClickable(pressedScale = 0.96f, onClick = onClick)
    } else {
        Modifier
    }
    Surface(
        shape = shape,
        color = tokens.inset,
        border = BorderStroke(0.5.dp, if (accentBorder) tokens.accentPrimary else tokens.borderHairline),
        modifier = modifier.then(clickMod),
        content = {
            Box(content = content)
        }
    )
}

@Composable
fun BentoIconBadge(
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    iconSize: Dp = 17.dp,
    tint: Color? = null,
    containerColor: Color? = null,
    borderColor: Color? = null,
    cornerRadius: Dp = 11.dp
) {
    val tokens = LocalBentoTokens.current
    val finalTint = tint ?: tokens.accentPrimary
    val finalContainer = containerColor ?: tokens.accentSoft
    val shape = RoundedCornerShape(cornerRadius)
    val borderMod = if (borderColor != null) {
        Modifier.border(0.5.dp, borderColor, shape)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(finalContainer)
            .then(borderMod),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = finalTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun MonoBadge(
    text: String,
    modifier: Modifier = Modifier,
    isAccent: Boolean = false,
    backgroundColor: Color? = null,
    textColor: Color? = null,
    borderColor: Color? = null
) {
    val tokens = LocalBentoTokens.current
    val bg = backgroundColor ?: if (isAccent) tokens.accentSoft else tokens.cardElevated
    val fg = textColor ?: if (isAccent) tokens.accentPrimary else tokens.textSecondary
    val resolvedBorder = borderColor ?: if (isAccent) null else tokens.borderHairline
    val borderMod = if (resolvedBorder != null) {
        Modifier.border(0.5.dp, resolvedBorder, CircleShape)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .then(borderMod)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun LinkPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalBentoTokens.current
    Box(
        modifier = modifier
            .bentoPressClickable(pressedScale = 0.94f, onClick = onClick)
            .clip(CircleShape)
            .background(tokens.accentSoft)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = tokens.accentPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * Quiet breathing status dot matching `.status-dot.online` in the redesign HTML.
 */
@Composable
fun PulsingStatusDot(
    online: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalBentoTokens.current
    val dotColor by animateColorAsState(
        targetValue = if (online) tokens.accentPrimary else tokens.textMuted,
        animationSpec = tween(250),
        label = "statusDotColor"
    )
    if (online) {
        val transition = rememberInfiniteTransition(label = "pulseTransition")
        val alpha by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.42f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseAlpha"
        )
        val scale by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.84f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseScale"
        )
        Box(
            modifier = modifier
                .size(8.dp)
                .scale(scale)
                .alpha(alpha)
                .clip(CircleShape)
                .background(dotColor)
        )
    } else {
        Box(
            modifier = modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
    }
}

/**
 * Smooth spring pill switch (48x28dp) matching `.switch` in the redesign HTML.
 */
@Composable
fun TactileSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalBentoTokens.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) tokens.accentPrimary else tokens.inset,
        animationSpec = tween(durationMillis = 220),
        label = "switchTrack"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) Color.Transparent else tokens.borderStrong,
        animationSpec = tween(durationMillis = 220),
        label = "switchBorder"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) tokens.accentPrimaryInk else tokens.textSecondary,
        animationSpec = tween(durationMillis = 200),
        label = "switchThumb"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "switchOffset"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .width(48.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(0.5.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onCheckedChange(!checked) }
            .padding(3.5.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(21.dp)
                .shadow(elevation = 3.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

data class SegmentItem(
    val label: String,
    @param:DrawableRes val iconRes: Int
)

/**
 * Sliding 3-option segmented control matching `.segmented-track` in the redesign HTML.
 */
@Composable
fun SlidingSegmentedControl(
    items: List<SegmentItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalBentoTokens.current
    val count = items.size.coerceAtLeast(1)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tokens.inset)
            .border(0.5.dp, tokens.borderHairline, RoundedCornerShape(16.dp))
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / count
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex.coerceIn(0, count - 1),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "segThumbOffset"
        )

        // Sliding active thumb
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .height(54.dp)
                .shadow(
                    elevation = if (tokens.isLight) 2.dp else 4.dp,
                    shape = RoundedCornerShape(12.dp),
                    clip = false
                )
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.cardElevated)
                .border(0.5.dp, tokens.borderStrong, RoundedCornerShape(12.dp))
        )

        Row(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                val active = index == selectedIndex
                val fg by animateColorAsState(
                    targetValue = if (active) tokens.accentPrimary else tokens.textSecondary,
                    animationSpec = tween(200),
                    label = "segFg$index"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                ) {
                    Icon(
                        painter = painterResource(item.iconRes),
                        contentDescription = item.label,
                        tint = fg,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = item.label,
                        color = fg,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Progressive bottom scroll fade matching `.bottom-fade` in the redesign HTML.
 */
@Composable
fun BottomScrollFade(
    modifier: Modifier = Modifier
) {
    val tokens = LocalBentoTokens.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(104.dp)
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.42f to tokens.canvas.copy(alpha = 0.65f),
                    0.82f to tokens.canvas.copy(alpha = 0.96f),
                    1.0f to tokens.canvas
                )
            )
    )
}

/**
 * Computes responsive horizontal padding so layouts never feel cramped on
 * narrow phones or overly stretched on tablets and foldables.
 */
@Composable
fun AdaptiveCenteredColumn(
    modifier: Modifier = Modifier,
    verticalSpacing: Dp = 14.dp,
    bottomPadding: Dp = 112.dp,
    content: @Composable ColumnScope.(isCompactPhone: Boolean, isWideLayout: Boolean) -> Unit
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isCompact = maxWidth < 360.dp
        val isWide = maxWidth >= 600.dp
        val horizontalPad = if (isCompact) 12.dp else 16.dp

        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(
                    start = horizontalPad,
                    end = horizontalPad,
                    top = 12.dp,
                    bottom = bottomPadding
                ),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing)
        ) {
            content(isCompact, isWide)
        }
    }
}
