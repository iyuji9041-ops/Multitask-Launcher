package com.multitask.work.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private fun buildColorScheme(tokens: BentoThemeTokens): ColorScheme {
    return if (tokens.isLight) {
        lightColorScheme(
            primary = tokens.accentPrimary,
            onPrimary = tokens.accentPrimaryInk,
            primaryContainer = tokens.accentSoft,
            onPrimaryContainer = tokens.accentPrimary,
            secondary = tokens.accentSecondary,
            onSecondary = tokens.accentPrimaryInk,
            secondaryContainer = tokens.inset,
            onSecondaryContainer = tokens.textPrimary,
            tertiary = tokens.accentPrimary,
            background = tokens.canvas,
            onBackground = tokens.textPrimary,
            surface = tokens.canvas,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.inset,
            onSurfaceVariant = tokens.textSecondary,
            surfaceContainerLowest = tokens.canvas,
            surfaceContainerLow = tokens.card,
            surfaceContainer = tokens.card,
            surfaceContainerHigh = tokens.cardElevated,
            surfaceContainerHighest = tokens.cardElevated,
            outline = tokens.borderStrong,
            outlineVariant = tokens.borderHairline,
            error = tokens.dangerText,
            onError = tokens.accentPrimaryInk
        )
    } else {
        darkColorScheme(
            primary = tokens.accentPrimary,
            onPrimary = tokens.accentPrimaryInk,
            primaryContainer = tokens.accentSoft,
            onPrimaryContainer = tokens.accentPrimary,
            secondary = tokens.accentSecondary,
            onSecondary = tokens.accentPrimaryInk,
            secondaryContainer = tokens.inset,
            onSecondaryContainer = tokens.textPrimary,
            tertiary = tokens.accentPrimary,
            background = tokens.canvas,
            onBackground = tokens.textPrimary,
            surface = tokens.canvas,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.inset,
            onSurfaceVariant = tokens.textSecondary,
            surfaceContainerLowest = tokens.canvas,
            surfaceContainerLow = tokens.card,
            surfaceContainer = tokens.card,
            surfaceContainerHigh = tokens.cardElevated,
            surfaceContainerHighest = tokens.cardElevated,
            outline = tokens.borderStrong,
            outlineVariant = tokens.borderHairline,
            error = tokens.dangerText,
            onError = tokens.accentPrimaryInk
        )
    }
}

@Composable
fun MyApplicationTheme(
    appTheme: AppTheme = AppTheme.FROSTED_GLASS,
    content: @Composable () -> Unit
) {
    val target = remember(appTheme) { tokensFor(appTheme) }
    val animSpec = remember { tween<androidx.compose.ui.graphics.Color>(durationMillis = 260, easing = FastOutSlowInEasing) }

    val canvas by animateColorAsState(target.canvas, animSpec, label = "themeCanvas")
    val topBarBg by animateColorAsState(target.topBarBg, animSpec, label = "themeTopBar")
    val card by animateColorAsState(target.card, animSpec, label = "themeCard")
    val cardElevated by animateColorAsState(target.cardElevated, animSpec, label = "themeCardElev")
    val inset by animateColorAsState(target.inset, animSpec, label = "themeInset")
    val textPrimary by animateColorAsState(target.textPrimary, animSpec, label = "themeTextPrimary")
    val textSecondary by animateColorAsState(target.textSecondary, animSpec, label = "themeTextSec")
    val textMuted by animateColorAsState(target.textMuted, animSpec, label = "themeTextMuted")
    val accentPrimary by animateColorAsState(target.accentPrimary, animSpec, label = "themeAccent")
    val accentPrimaryInk by animateColorAsState(target.accentPrimaryInk, animSpec, label = "themeAccentInk")
    val accentSoft by animateColorAsState(target.accentSoft, animSpec, label = "themeAccentSoft")
    val dockBg by animateColorAsState(target.dockBg, animSpec, label = "themeDockBg")
    val dockPill by animateColorAsState(target.dockPill, animSpec, label = "themeDockPill")

    val animatedTokens = target.copy(
        canvas = canvas,
        topBarBg = topBarBg,
        card = card,
        cardElevated = cardElevated,
        inset = inset,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textMuted = textMuted,
        accentPrimary = accentPrimary,
        accentPrimaryInk = accentPrimaryInk,
        accentSoft = accentSoft,
        dockBg = dockBg,
        dockPill = dockPill
    )
    val colorScheme = remember(animatedTokens.theme, canvas, card, accentPrimary, textPrimary) {
        buildColorScheme(animatedTokens)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = target.isLight
                isAppearanceLightNavigationBars = target.isLight
            }
        }
    }

    CompositionLocalProvider(LocalBentoTokens provides animatedTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
