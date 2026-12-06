package com.multitask.work.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multitask.work.ui.theme.LocalBentoTokens

/**
 * Ambient radial glow backdrop rendered only when the active theme enables subtle glass depth.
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
                            tokens.accentPrimary.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.18f, size.height * 0.22f),
                        radius = size.maxDimension * 0.45f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF7898CC).copy(alpha = 0.11f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.82f, size.height * 0.72f),
                        radius = size.maxDimension * 0.50f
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
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalBentoTokens.current
    val shape = RoundedCornerShape(tokens.cardRadius)
    val clickableMod = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        shape = shape,
        color = tokens.card,
        border = BorderStroke(1.dp, tokens.borderHairline),
        shadowElevation = tokens.cardShadow,
        modifier = modifier
            .fillMaxWidth()
            .then(clickableMod)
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
        Modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }
    Surface(
        shape = shape,
        color = tokens.inset,
        border = BorderStroke(1.dp, if (accentBorder) tokens.accentPrimary else tokens.borderHairline),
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
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    tint: Color? = null,
    containerColor: Color? = null,
    borderColor: Color? = null
) {
    val tokens = LocalBentoTokens.current
    val finalTint = tint ?: tokens.accentPrimary
    val finalContainer = containerColor ?: tokens.accentSoft
    val finalBorder = borderColor ?: tokens.borderHairline
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(11.dp))
            .background(finalContainer)
            .border(1.dp, finalBorder, RoundedCornerShape(11.dp)),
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
    backgroundColor: Color? = null,
    textColor: Color? = null,
    borderColor: Color? = null
) {
    val tokens = LocalBentoTokens.current
    val bg = backgroundColor ?: tokens.accentSoft
    val fg = textColor ?: tokens.accentPrimary
    val borderMod = if (borderColor != null) {
        Modifier.border(1.dp, borderColor, RoundedCornerShape(7.dp))
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .then(borderMod)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Tactile pill switch closely matching the prototype UI slider toggle.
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
        animationSpec = tween(durationMillis = 160),
        label = "switchTrack"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) tokens.accentPrimary else tokens.borderStrong,
        animationSpec = tween(durationMillis = 160),
        label = "switchBorder"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) tokens.accentPrimaryInk else tokens.textSecondary,
        animationSpec = tween(durationMillis = 160),
        label = "switchThumb"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "switchOffset"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .width(44.dp)
            .height(24.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onCheckedChange(!checked) }
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(18.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

/**
 * Computes responsive horizontal padding & column counts so layouts never feel cramped on
 * narrow ~320dp phones or overly stretched on tablets and foldables.
 */
@Composable
fun AdaptiveCenteredColumn(
    modifier: Modifier = Modifier,
    verticalSpacing: Dp = 12.dp,
    bottomPadding: Dp = 96.dp,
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
