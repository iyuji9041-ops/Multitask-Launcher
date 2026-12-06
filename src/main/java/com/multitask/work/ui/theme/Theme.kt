package com.multitask.work.ui.theme

import android.app.Activity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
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
            error = Color(0xFFB33232),
            onError = Color.White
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
            error = Color(0xFFE88888),
            onError = Color(0xFF440A0A)
        )
    }
}

@Composable
fun MyApplicationTheme(
    appTheme: AppTheme = AppTheme.FROSTED_GLASS,
    content: @Composable () -> Unit
) {
    val tokens = remember(appTheme) { tokensFor(appTheme) }
    val colorScheme = remember(tokens) { buildColorScheme(tokens) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = tokens.isLight
                isAppearanceLightNavigationBars = tokens.isLight
            }
        }
    }

    CompositionLocalProvider(LocalBentoTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
