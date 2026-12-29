package com.kubodrift.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class CubePalette(
    val isDark: Boolean,
    val background: Color,
    val backgroundDeep: Color,
    val backgroundTop: Color,
    val surfaceCard: Color,
    val surfaceGlass: Color,
    val surfaceElevated: Color,
    val borderHairline: Color,
    val borderBright: Color,
    val accentCyan: Color,
    val accentIndigo: Color,
    val accentEmerald: Color,
    val accentAmber: Color,
    val accentRose: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    // Semantic surface/text tokens for clean Light & Dark contrast
    val badgeBg: Color,
    val pillSelectedBg: Color,
    val pillSelectedText: Color,
    val subMenuBg: Color,
    val bannerInfoBg: Color,
    val bannerInfoBorder: Color,
    val bannerInfoText: Color,
    val bannerErrorBg: Color,
    val bannerErrorBorder: Color,
    val bannerErrorText: Color,
    val bannerWarnBg: Color,
    val bannerWarnBorder: Color,
    val bannerWarnText: Color,
    val bannerSuccessBg: Color,
    val bannerSuccessBorder: Color,
    val bannerSuccessText: Color,
    val cubeNetFrameBg: Color,
    val cubeNetFrameBorder: Color,
    val blankStickerBg: Color,
    val blankStickerBorder: Color,
    val progressTrack: Color
)

val DarkCubePalette = CubePalette(
    isDark = true,
    background = Color(0xFF090D16),
    backgroundDeep = Color(0xFF060910),
    backgroundTop = Color(0xFF0C1425),
    surfaceCard = Color(0xFF131B2D),
    surfaceGlass = Color(0xCC121A2B),
    surfaceElevated = Color(0xFF1A253C),
    borderHairline = Color(0x2894A3B8),
    borderBright = Color(0x4538BDF8),
    accentCyan = Color(0xFF38BDF8),
    accentIndigo = Color(0xFF6366F1),
    accentEmerald = Color(0xFF10B981),
    accentAmber = Color(0xFFF59E0B),
    accentRose = Color(0xFFF43F5E),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    badgeBg = Color(0x2638BDF8),
    pillSelectedBg = Color(0x2E38BDF8),
    pillSelectedText = Color(0xFFBAE6FD),
    subMenuBg = Color(0x33090D16),
    bannerInfoBg = Color(0xCC0F223A),
    bannerInfoBorder = Color(0x4038BDF8),
    bannerInfoText = Color(0xFFBAE6FD),
    bannerErrorBg = Color(0xCC3B111C),
    bannerErrorBorder = Color(0x66F43F5E),
    bannerErrorText = Color(0xFFFDA4AF),
    bannerWarnBg = Color(0x22F59E0B),
    bannerWarnBorder = Color(0x55F59E0B),
    bannerWarnText = Color(0xFFFDE68A),
    bannerSuccessBg = Color(0x2E10B981),
    bannerSuccessBorder = Color(0x6610B981),
    bannerSuccessText = Color(0xFFA7F3D0),
    cubeNetFrameBg = Color(0xFF0A0F1A),
    cubeNetFrameBorder = Color(0x3394A3B8),
    blankStickerBg = Color(0xFF1E293B),
    blankStickerBorder = Color(0x4494A3B8),
    progressTrack = Color(0x2894A3B8)
)

val LightCubePalette = CubePalette(
    isDark = false,
    background = Color(0xFFF1F5FA),
    backgroundDeep = Color(0xFFE7EEF7),
    backgroundTop = Color(0xFFF8FAFE),
    surfaceCard = Color(0xFFFFFFFF),
    surfaceGlass = Color(0xE6FFFFFF),
    surfaceElevated = Color(0xFFF3F6FB),
    borderHairline = Color(0x260F172A),
    borderBright = Color(0x660284C7),
    accentCyan = Color(0xFF0284C7),
    accentIndigo = Color(0xFF4F46E5),
    accentEmerald = Color(0xFF059669),
    accentAmber = Color(0xFFD97706),
    accentRose = Color(0xFFE11D48),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    badgeBg = Color(0x1A0284C7),
    pillSelectedBg = Color(0x1F0284C7),
    pillSelectedText = Color(0xFF0369A1),
    subMenuBg = Color(0xFFEAF0F8),
    bannerInfoBg = Color(0xE6E0F2FE),
    bannerInfoBorder = Color(0x660284C7),
    bannerInfoText = Color(0xFF0C4A6E),
    bannerErrorBg = Color(0xE6FFE4E6),
    bannerErrorBorder = Color(0x66E11D48),
    bannerErrorText = Color(0xFF881337),
    bannerWarnBg = Color(0xE6FEF3C7),
    bannerWarnBorder = Color(0x77D97706),
    bannerWarnText = Color(0xFF78350F),
    bannerSuccessBg = Color(0xE6D1FAE5),
    bannerSuccessBorder = Color(0x66059669),
    bannerSuccessText = Color(0xFF064E3B),
    cubeNetFrameBg = Color(0xFF1E293B),
    cubeNetFrameBorder = Color(0x550F172A),
    blankStickerBg = Color(0xFFE2E8F0),
    blankStickerBorder = Color(0x55475569),
    progressTrack = Color(0x220F172A)
)

val LocalCubePalette = staticCompositionLocalOf { DarkCubePalette }

object CubeColors {
    val isDark: Boolean @Composable @ReadOnlyComposable get() = LocalCubePalette.current.isDark
    val Background: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.background
    val BackgroundDeep: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.backgroundDeep
    val BackgroundTop: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.backgroundTop
    val SurfaceCard: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.surfaceCard
    val SurfaceGlass: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.surfaceGlass
    val SurfaceElevated: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.surfaceElevated
    val BorderHairline: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.borderHairline
    val BorderBright: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.borderBright

    val AccentCyan: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.accentCyan
    val AccentIndigo: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.accentIndigo
    val AccentEmerald: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.accentEmerald
    val AccentAmber: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.accentAmber
    val AccentRose: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.accentRose

    val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.textPrimary
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.textSecondary
    val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.textMuted

    val BadgeBg: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.badgeBg
    val PillSelectedBg: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.pillSelectedBg
    val PillSelectedText: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.pillSelectedText
    val SubMenuBg: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.subMenuBg
    val BannerInfoBg: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerInfoBg
    val BannerInfoBorder: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerInfoBorder
    val BannerInfoText: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerInfoText
    val BannerErrorBg: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerErrorBg
    val BannerErrorBorder: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerErrorBorder
    val BannerErrorText: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerErrorText
    val BannerWarnBg: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerWarnBg
    val BannerWarnBorder: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerWarnBorder
    val BannerWarnText: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerWarnText
    val BannerSuccessBg: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerSuccessBg
    val BannerSuccessBorder: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerSuccessBorder
    val BannerSuccessText: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.bannerSuccessText
    val CubeNetFrameBg: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.cubeNetFrameBg
    val CubeNetFrameBorder: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.cubeNetFrameBorder
    val BlankStickerBg: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.blankStickerBg
    val BlankStickerBorder: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.blankStickerBorder
    val ProgressTrack: Color @Composable @ReadOnlyComposable get() = LocalCubePalette.current.progressTrack
}

private fun cubeTypography(palette: CubePalette) = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        letterSpacing = (-0.4).sp,
        color = palette.textPrimary
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        letterSpacing = (-0.2).sp,
        color = palette.textPrimary
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = palette.textPrimary
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = palette.textSecondary
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        color = palette.textPrimary
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        color = palette.textSecondary
    )
)

@Composable
fun KuboDriftTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkCubePalette else LightCubePalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accentCyan,
            onPrimary = Color(0xFF06131F),
            secondary = palette.accentIndigo,
            onSecondary = Color.White,
            tertiary = palette.accentEmerald,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surfaceCard,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            error = palette.accentRose,
            onError = Color.White,
            outline = palette.borderHairline
        )
    } else {
        lightColorScheme(
            primary = palette.accentCyan,
            onPrimary = Color.White,
            secondary = palette.accentIndigo,
            onSecondary = Color.White,
            tertiary = palette.accentEmerald,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surfaceCard,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            error = palette.accentRose,
            onError = Color.White,
            outline = palette.borderHairline
        )
    }
    CompositionLocalProvider(LocalCubePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = cubeTypography(palette),
            content = content
        )
    }
}
