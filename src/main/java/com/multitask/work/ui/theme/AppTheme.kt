package com.multitask.work.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Four curated design systems faithfully matching the Multitask Launcher redesign:
 * - Obsidian Glass (default — glacier blue mist)
 * - Tonal Bento (slate & sage mint)
 * - Monolith Studio (noir & warm ivory)
 * - Soft Daylight (alabaster & teal; key kept as "neumorph" for prefs compatibility)
 */
enum class AppTheme(
    val key: String,
    val title: String,
    val subtitle: String,
    val dotColor: Color,
    val swatchCanvas: Color,
    val swatchCard: Color,
    val swatchBar: Color
) {
    FROSTED_GLASS(
        key = "glass",
        title = "Obsidian Glass",
        subtitle = "Glacier blue mist",
        dotColor = Color(0xFF8BB4F8),
        swatchCanvas = Color(0xFF090B0E),
        swatchCard = Color(0x14FFFFFF),
        swatchBar = Color(0x33FFFFFF)
    ),
    TONAL_BENTO(
        key = "bento",
        title = "Tonal Bento",
        subtitle = "Slate & sage mint",
        dotColor = Color(0xFF83CDB9),
        swatchCanvas = Color(0xFF101417),
        swatchCard = Color(0xFF1F262C),
        swatchBar = Color(0xFF2E3840)
    ),
    MONOLITH_STUDIO(
        key = "monolith",
        title = "Monolith Studio",
        subtitle = "Noir & warm ivory",
        dotColor = Color(0xFFEDE8DF),
        swatchCanvas = Color(0xFF070707),
        swatchCard = Color(0xFF1C1C1E),
        swatchBar = Color(0xFF2D2D30)
    ),
    SOFT_NEUMORPH(
        key = "neumorph",
        title = "Soft Daylight",
        subtitle = "Alabaster & teal",
        dotColor = Color(0xFF1B6E68),
        swatchCanvas = Color(0xFFEFF1F5),
        swatchCard = Color(0xFFFFFFFF),
        swatchBar = Color(0xFFDCE2EA)
    );

    companion object {
        fun fromKey(key: String?): AppTheme {
            if (key == "daylight") return SOFT_NEUMORPH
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
    val topBarBg: Color,
    val card: Color,
    val cardElevated: Color,
    val cardPressed: Color,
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
    val dockPill: Color,
    val overlayPanelSolid: Color,
    val overlayScrimCard: Color,
    val dangerBg: Color,
    val dangerText: Color,
    val warningBg: Color,
    val warningText: Color,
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
    val cardElevatedArgb: Int get() = cardElevated.toArgb()
    val warningBgArgb: Int get() = warningBg.toArgb()
    val warningTextArgb: Int get() = warningText.toArgb()
}

fun tokensFor(theme: AppTheme): BentoThemeTokens = when (theme) {
    AppTheme.FROSTED_GLASS -> BentoThemeTokens(
        theme = theme,
        isLight = false,
        hasAmbientGlow = true,
        canvas = Color(0xFF090B0E),
        topBarBg = Color(0xCC090B0E),
        card = Color(0x0CFFFFFF),          // rgba(255,255,255,0.045)
        cardElevated = Color(0x13FFFFFF),  // rgba(255,255,255,0.075)
        cardPressed = Color(0x1CFFFFFF),   // rgba(255,255,255,0.11)
        inset = Color(0x47000000),         // rgba(0,0,0,0.28)
        borderHairline = Color(0x13FFFFFF),// rgba(255,255,255,0.075)
        borderStrong = Color(0x21FFFFFF),  // rgba(255,255,255,0.13)
        textPrimary = Color(0xFFF2F4F7),
        textSecondary = Color(0xFF8A94A3),
        textMuted = Color(0xFF626C7A),
        accentPrimary = Color(0xFF8BB4F8),
        accentPrimaryInk = Color(0xFF0B1220),
        accentSoft = Color(0x248BB4F8),
        accentSecondary = Color(0xFFB8C7DE),
        dockBg = Color(0xC712161C),        // rgba(18,22,28,0.78)
        dockPill = Color(0x1CFFFFFF),      // rgba(255,255,255,0.11)
        overlayPanelSolid = Color(0xE80E1218),
        overlayScrimCard = Color(0x17FFFFFF),
        dangerBg = Color(0x24F87171),
        dangerText = Color(0xFFF87171),
        warningBg = Color(0x24FBBF24),
        warningText = Color(0xFFFBBF24),
        cardRadius = 24.dp,
        innerRadius = 16.dp,
        cardShadow = 0.dp
    )

    AppTheme.TONAL_BENTO -> BentoThemeTokens(
        theme = theme,
        isLight = false,
        hasAmbientGlow = false,
        canvas = Color(0xFF101417),
        topBarBg = Color(0xD1101417),
        card = Color(0xFF181E23),
        cardElevated = Color(0xFF20272E),
        cardPressed = Color(0xFF262F37),
        inset = Color(0xFF0C1013),
        borderHairline = Color(0x0EFFFFFF),
        borderStrong = Color(0x1CFFFFFF),
        textPrimary = Color(0xFFECF1EF),
        textSecondary = Color(0xFF8B9A96),
        textMuted = Color(0xFF606F6B),
        accentPrimary = Color(0xFF83CDB9),
        accentPrimaryInk = Color(0xFF0C1C18),
        accentSoft = Color(0x2483CDB9),
        accentSecondary = Color(0xFFD6C2A3),
        dockBg = Color(0xE6181E23),
        dockPill = Color(0xFF28323B),
        overlayPanelSolid = Color(0xF214191D),
        overlayScrimCard = Color(0xFF1C2328),
        dangerBg = Color(0x24F87171),
        dangerText = Color(0xFFF87171),
        warningBg = Color(0x24FBBF24),
        warningText = Color(0xFFFBBF24),
        cardRadius = 24.dp,
        innerRadius = 16.dp,
        cardShadow = 0.dp
    )

    AppTheme.MONOLITH_STUDIO -> BentoThemeTokens(
        theme = theme,
        isLight = false,
        hasAmbientGlow = false,
        canvas = Color(0xFF070707),
        topBarBg = Color(0xD1070707),
        card = Color(0xFF131314),
        cardElevated = Color(0xFF1C1C1E),
        cardPressed = Color(0xFF252528),
        inset = Color(0xFF000000),
        borderHairline = Color(0x11FFFFFF),
        borderStrong = Color(0x24FFFFFF),
        textPrimary = Color(0xFFEDE8DF),
        textSecondary = Color(0xFF8E8A82),
        textMuted = Color(0xFF63605A),
        accentPrimary = Color(0xFFEDE8DF),
        accentPrimaryInk = Color(0xFF0B0B0B),
        accentSoft = Color(0x24EDE8DF),
        accentSecondary = Color(0xFFC5B9A5),
        dockBg = Color(0xE0131314),
        dockPill = Color(0xFF28282B),
        overlayPanelSolid = Color(0xF20F0F10),
        overlayScrimCard = Color(0xFF19191B),
        dangerBg = Color(0x24F87171),
        dangerText = Color(0xFFF87171),
        warningBg = Color(0x24FBBF24),
        warningText = Color(0xFFFBBF24),
        cardRadius = 24.dp,
        innerRadius = 16.dp,
        cardShadow = 0.dp
    )

    AppTheme.SOFT_NEUMORPH -> BentoThemeTokens(
        theme = theme,
        isLight = true,
        hasAmbientGlow = false,
        canvas = Color(0xFFEFF1F5),
        topBarBg = Color(0xCCEFF1F5),
        card = Color(0xFFFFFFFF),
        cardElevated = Color(0xFFF7F8FA),
        cardPressed = Color(0xFFEBEEF3),
        inset = Color(0xFFE4E8EE),
        borderHairline = Color(0x10161C24),
        borderStrong = Color(0x1F161C24),
        textPrimary = Color(0xFF161C24),
        textSecondary = Color(0xFF5A6574),
        textMuted = Color(0xFF8490A0),
        accentPrimary = Color(0xFF1B6E68),
        accentPrimaryInk = Color(0xFFFFFFFF),
        accentSoft = Color(0x1C1B6E68),
        accentSecondary = Color(0xFF4F5A69),
        dockBg = Color(0xDBFFFFFF),
        dockPill = Color(0xFFE8ECEF),
        overlayPanelSolid = Color(0xF5FFFFFF),
        overlayScrimCard = Color(0xFFF2F4F8),
        dangerBg = Color(0x1ADC2626),
        dangerText = Color(0xFFDC2626),
        warningBg = Color(0x1CD97706),
        warningText = Color(0xFFB45309),
        cardRadius = 24.dp,
        innerRadius = 16.dp,
        cardShadow = 2.dp
    )
}

val LocalBentoTokens = staticCompositionLocalOf { tokensFor(AppTheme.FROSTED_GLASS) }
