package com.multitask.work.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The four curated non-neon design systems matching the Multitask Launcher redesign:
 * - Tonal Bento Dark (Slate + Mint)
 * - Frosted Obsidian Glass (Translucent Slate + Soft Blue)
 * - Soft Daylight Neumorph (Daylight Neutral + Deep Teal)
 * - Monolith Studio (Minimal Noir + Warm Ivory)
 */
enum class AppTheme(
    val key: String,
    val title: String,
    val subtitle: String,
    val dotColor: Color
) {
    TONAL_BENTO(
        key = "bento",
        title = "Tonal Bento Dark",
        subtitle = "Slate canvas • Mint accent",
        dotColor = Color(0xFF78C6B5)
    ),
    FROSTED_GLASS(
        key = "glass",
        title = "Frosted Obsidian Glass",
        subtitle = "Obsidian tint • Soft blue",
        dotColor = Color(0xFF88B2E8)
    ),
    SOFT_NEUMORPH(
        key = "neumorph",
        title = "Soft Daylight Neumorph",
        subtitle = "Daylight soft • Deep teal",
        dotColor = Color(0xFF2E6F65)
    ),
    MONOLITH_STUDIO(
        key = "monolith",
        title = "Monolith Studio",
        subtitle = "Studio noir • Warm ivory",
        dotColor = Color(0xFFF0EDE6)
    );

    companion object {
        fun fromKey(key: String?): AppTheme {
            return entries.firstOrNull { it.key == key } ?: FROSTED_GLASS
        }
    }
}

@Immutable
data class BentoThemeTokens(
    val theme: AppTheme,
    val isLight: Boolean,
    val hasAmbientGlow: Boolean,
    val canvas: Color,
    val card: Color,
    val cardElevated: Color,
    val inset: Color,
    val borderHairline: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentPrimary: Color,
    val accentPrimaryInk: Color,
    val accentSoft: Color,
    val accentSecondary: Color,
    val dockBg: Color,
    val overlayPanelSolid: Color,
    val overlayScrimCard: Color,
    val dangerBg: Color,
    val dangerText: Color,
    val cardRadius: Dp,
    val innerRadius: Dp,
    val cardShadow: Dp
) {
    val overlayPanelArgb: Int get() = overlayPanelSolid.toArgb()
    val overlayInsetArgb: Int get() = overlayScrimCard.toArgb()
    val borderHairlineArgb: Int get() = borderHairline.toArgb()
    val borderStrongArgb: Int get() = borderStrong.toArgb()
    val textPrimaryArgb: Int get() = textPrimary.toArgb()
    val textSecondaryArgb: Int get() = textSecondary.toArgb()
    val textMutedArgb: Int get() = textMuted.toArgb()
    val accentPrimaryArgb: Int get() = accentPrimary.toArgb()
    val accentPrimaryInkArgb: Int get() = accentPrimaryInk.toArgb()
    val accentSoftArgb: Int get() = accentSoft.toArgb()
    val accentSecondaryArgb: Int get() = accentSecondary.toArgb()
}

fun tokensFor(theme: AppTheme): BentoThemeTokens = when (theme) {
    AppTheme.TONAL_BENTO -> BentoThemeTokens(
        theme = theme,
        isLight = false,
        hasAmbientGlow = false,
        canvas = Color(0xFF101216),
        card = Color(0xFF191C22),
        cardElevated = Color(0xFF21252E),
        inset = Color(0xFF13151A),
        borderHairline = Color(0xFF262A33),
        borderStrong = Color(0xFF353B47),
        textPrimary = Color(0xFFF2F4F8),
        textSecondary = Color(0xFF98A1B2),
        textMuted = Color(0xFF656E80),
        accentPrimary = Color(0xFF78C6B5),
        accentPrimaryInk = Color(0xFF0B1916),
        accentSoft = Color(0x2478C6B5),
        accentSecondary = Color(0xFFD6C2A3),
        dockBg = Color(0xEB181B22),
        overlayPanelSolid = Color(0xF5191C22),
        overlayScrimCard = Color(0xFF13151A),
        dangerBg = Color(0x33D66E6E),
        dangerText = Color(0xFFE88888),
        cardRadius = 20.dp,
        innerRadius = 14.dp,
        cardShadow = 2.dp
    )

    AppTheme.FROSTED_GLASS -> BentoThemeTokens(
        theme = theme,
        isLight = false,
        hasAmbientGlow = true,
        canvas = Color(0xFF0D1119),
        card = Color(0xB8181E2A),
        cardElevated = Color(0xD9222A3A),
        inset = Color(0xA60E121A),
        borderHairline = Color(0x1CFFFFFF),
        borderStrong = Color(0x33FFFFFF),
        textPrimary = Color(0xFFF4F7FC),
        textSecondary = Color(0xFFA4B0C6),
        textMuted = Color(0xFF6C7890),
        accentPrimary = Color(0xFF88B2E8),
        accentPrimaryInk = Color(0xFF0C1524),
        accentSoft = Color(0x2988B2E8),
        accentSecondary = Color(0xFFB8C4D9),
        dockBg = Color(0xDB161C28),
        overlayPanelSolid = Color(0xEB181E2A),
        overlayScrimCard = Color(0xD90E121A),
        dangerBg = Color(0x33D66E6E),
        dangerText = Color(0xFFE88888),
        cardRadius = 22.dp,
        innerRadius = 14.dp,
        cardShadow = 0.dp
    )

    AppTheme.SOFT_NEUMORPH -> BentoThemeTokens(
        theme = theme,
        isLight = true,
        hasAmbientGlow = false,
        canvas = Color(0xFFE9EDF2),
        card = Color(0xFFEFF2F6),
        cardElevated = Color(0xFFF6F8FB),
        inset = Color(0xFFE0E5EC),
        borderHairline = Color(0xFFD2DAE5),
        borderStrong = Color(0xFFBCC7D6),
        textPrimary = Color(0xFF1A1E24),
        textSecondary = Color(0xFF535D6E),
        textMuted = Color(0xFF707C8E),
        accentPrimary = Color(0xFF2E6F65),
        accentPrimaryInk = Color(0xFFF5F9F8),
        accentSoft = Color(0x212E6F65),
        accentSecondary = Color(0xFF7C6548),
        dockBg = Color(0xF2EFF2F6),
        overlayPanelSolid = Color(0xF5EFF2F6),
        overlayScrimCard = Color(0xFFE0E5EC),
        dangerBg = Color(0x26C44545),
        dangerText = Color(0xFFB33232),
        cardRadius = 22.dp,
        innerRadius = 14.dp,
        cardShadow = 4.dp
    )

    AppTheme.MONOLITH_STUDIO -> BentoThemeTokens(
        theme = theme,
        isLight = false,
        hasAmbientGlow = false,
        canvas = Color(0xFF0C0C0D),
        card = Color(0xFF141416),
        cardElevated = Color(0xFF1D1D20),
        inset = Color(0xFF0E0E10),
        borderHairline = Color(0xFF242428),
        borderStrong = Color(0xFF3A3A40),
        textPrimary = Color(0xFFF4F2ED),
        textSecondary = Color(0xFF9A9892),
        textMuted = Color(0xFF6A6862),
        accentPrimary = Color(0xFFF0EDE6),
        accentPrimaryInk = Color(0xFF0C0C0D),
        accentSoft = Color(0x1FF0EDE6),
        accentSecondary = Color(0xFFC5B9A5),
        dockBg = Color(0xF5141416),
        overlayPanelSolid = Color(0xF5141416),
        overlayScrimCard = Color(0xFF0E0E10),
        dangerBg = Color(0x33D66E6E),
        dangerText = Color(0xFFE88888),
        cardRadius = 14.dp,
        innerRadius = 10.dp,
        cardShadow = 0.dp
    )
}

val LocalBentoTokens = staticCompositionLocalOf { tokensFor(AppTheme.FROSTED_GLASS) }
