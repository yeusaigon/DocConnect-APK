package vn.connectopen.doc.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.ThemeMode

@Immutable
data class BrandPalette(
    val isDark: Boolean,
    val bgPrimary: Color,
    val surfaceLowest: Color,
    val surfaceLow: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceStroke: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val brandSky: Color,
    val brandBright: Color,
    val brandCobalt: Color,
    val brandDeep: Color,
    val brandContainer: Color,
    val onBrandContainer: Color,
    val navSurface: Color,
    val tonalButtonBg: Color,
    val dividerSep: Color,
    val badgePdf: Color,
    val badgePdfBg: Color,
    val badgeWord: Color,
    val badgeWordBg: Color,
    val badgeExcel: Color,
    val badgeExcelBg: Color,
    val badgeSlides: Color,
    val badgeSlidesBg: Color,
    val badgeOther: Color,
    val badgeOtherBg: Color,
    val bannerSuccessBg: Color,
    val bannerSuccessText: Color,
    val bannerSuccessBorder: Color
)

private val NightBrandPalette = BrandPalette(
    isDark = true,
    bgPrimary = Color(0xFF000000),
    surfaceLowest = Color(0xFF0B0F19),
    surfaceLow = Color(0xFF121826),
    surface = Color(0xFF1A2236),
    surfaceHigh = Color(0xFF232E47),
    surfaceStroke = Color(0x26FFFFFF),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    brandSky = Color(0xFF38BDF8),
    brandBright = Color(0xFF3B82F6),
    brandCobalt = Color(0xFF2563EB),
    brandDeep = Color(0xFF1D4ED8),
    brandContainer = Color(0xFF0F2B6B),
    onBrandContainer = Color(0xFFDBEAFE),
    navSurface = Color(0xF20B0F19),
    tonalButtonBg = Color(0xFF1A2236),
    dividerSep = Color(0x18FFFFFF),
    badgePdf = Color(0xFFFB7185),
    badgePdfBg = Color(0x29FB7185),
    badgeWord = Color(0xFF60A5FA),
    badgeWordBg = Color(0x2960A5FA),
    badgeExcel = Color(0xFF34D399),
    badgeExcelBg = Color(0x2934D399),
    badgeSlides = Color(0xFFFBBF24),
    badgeSlidesBg = Color(0x29FBBF24),
    badgeOther = Color(0xFFA78BFA),
    badgeOtherBg = Color(0x29A78BFA),
    bannerSuccessBg = Color(0x2910B981),
    bannerSuccessText = Color(0xFF34D399),
    bannerSuccessBorder = Color(0x5934D399)
)

private val DaylightBrandPalette = BrandPalette(
    isDark = false,
    bgPrimary = Color(0xFFF3F6FB),
    surfaceLowest = Color(0xFFFFFFFF),
    surfaceLow = Color(0xFFF7FAFF),
    surface = Color(0xFFEAF1FC),
    surfaceHigh = Color(0xFFDCE7F9),
    surfaceStroke = Color(0x1A0F172A),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    brandSky = Color(0xFF06ACFF),
    brandBright = Color(0xFF0172FC),
    brandCobalt = Color(0xFF004BE5),
    brandDeep = Color(0xFF002CCB),
    brandContainer = Color(0xFFDCEBFF),
    onBrandContainer = Color(0xFF00257A),
    navSurface = Color(0xF7FFFFFF),
    tonalButtonBg = Color(0xFFE5ECF6),
    dividerSep = Color(0x140F172A),
    badgePdf = Color(0xFFE11D48),
    badgePdfBg = Color(0xFFFFE4E6),
    badgeWord = Color(0xFF004BE5),
    badgeWordBg = Color(0xFFDBEAFE),
    badgeExcel = Color(0xFF059669),
    badgeExcelBg = Color(0xFFD1FAE5),
    badgeSlides = Color(0xFFD97706),
    badgeSlidesBg = Color(0xFFFEF3C7),
    badgeOther = Color(0xFF6D28D9),
    badgeOtherBg = Color(0xFFEDE9FE),
    bannerSuccessBg = Color(0xFFDCFCE7),
    bannerSuccessText = Color(0xFF065F46),
    bannerSuccessBorder = Color(0xFF86EFAC)
)

private val BrandDarkScheme = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0F2B6B),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF001B4D),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0B0F19),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF1A2236),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0x26FFFFFF),
    outlineVariant = Color(0x18FFFFFF)
)

private val BrandLightScheme = lightColorScheme(
    primary = Color(0xFF004BE5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF00257A),
    secondary = Color(0xFF06ACFF),
    onSecondary = Color.White,
    background = Color(0xFFF3F6FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEAF1FC),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0)
)

val LocalBrandPalette = staticCompositionLocalOf { DaylightBrandPalette }

@Immutable
data class ReaderSurfaceColors(
    val background: Color,
    val cardBackground: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    val isDarkSurface: Boolean
)

fun resolveReaderSurfaceColors(
    canvasTheme: ReaderCanvasTheme,
    palette: BrandPalette
): ReaderSurfaceColors = when (canvasTheme) {
    ReaderCanvasTheme.FOLLOW_APP -> ReaderSurfaceColors(
        background = if (palette.isDark) Color(0xFF000000) else Color(0xFFFFFFFF),
        cardBackground = palette.surfaceLow,
        textPrimary = palette.textPrimary,
        textSecondary = palette.textSecondary,
        border = palette.surfaceStroke,
        isDarkSurface = palette.isDark
    )
    ReaderCanvasTheme.PAPER_LIGHT -> ReaderSurfaceColors(
        background = Color(0xFFFFFFFF),
        cardBackground = Color(0xFFF8FAFC),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        border = Color(0x1F0F172A),
        isDarkSurface = false
    )
    ReaderCanvasTheme.SEPIA -> ReaderSurfaceColors(
        background = Color(0xFFFBF6EA),
        cardBackground = Color(0xFFF4ECDA),
        textPrimary = Color(0xFF2D2418),
        textSecondary = Color(0xFF6B5B45),
        border = Color(0x246B5B45),
        isDarkSurface = false
    )
    ReaderCanvasTheme.OLED_NIGHT -> ReaderSurfaceColors(
        background = Color(0xFF000000),
        cardBackground = Color(0xFF121826),
        textPrimary = Color(0xFFF1F5F9),
        textSecondary = Color(0xFF94A3B8),
        border = Color(0x26FFFFFF),
        isDarkSurface = true
    )
}

@Composable
fun DocConnectTheme(
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val context = LocalContext.current
    val baseScheme = if (dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (useDark) BrandDarkScheme else BrandLightScheme
    }
    val palette = if (useDark) NightBrandPalette else DaylightBrandPalette

    CompositionLocalProvider(LocalBrandPalette provides palette) {
        MaterialTheme(
            colorScheme = baseScheme,
            content = content
        )
    }
}
