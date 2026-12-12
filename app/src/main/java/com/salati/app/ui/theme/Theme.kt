package com.salati.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salati.app.R
import com.salati.app.domain.model.ThemeMode

// Direction B — "Dark luxury": deep navy, refined gold, ivory. Tokens from the design team's theme.json.
val Navy = Color(0xFF0B1426)
val NavyDeep = Color(0xFF090E1A)
val Gold = Color(0xFFE2C47F)
val GoldDeep = Color(0xFFA07B2C)
val Ivory = Color(0xFFFAF7F0)

// Legacy names still referenced by some screens.
val Emerald = Navy
val EmeraldLight = Gold
val GoldLight = Color(0xFFF7E5B8)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B2A4E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDE3F2),
    onPrimaryContainer = Color(0xFF0B1630),
    secondary = Color(0xFF7A5B16),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF4E6C3),
    onSecondaryContainer = Color(0xFF2E2104),
    tertiary = Color(0xFF2C6A5C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCDEBE2),
    onTertiaryContainer = Color(0xFF062A22),
    background = Color(0xFFFAF7F0),
    onBackground = Color(0xFF141A2A),
    surface = Color(0xFFFFFCF6),
    onSurface = Color(0xFF141A2A),
    surfaceVariant = Color(0xFFE9E3D5),
    onSurfaceVariant = Color(0xFF474C5A),
    surfaceContainer = Color(0xFFF3EEE3),
    surfaceContainerHigh = Color(0xFFECE6D8),
    outline = Color(0xFF787C88),
    outlineVariant = Color(0xFFD6CFBF),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE2C47F),
    onPrimary = Color(0xFF2D2104),
    primaryContainer = Color(0xFF3B2F14),
    onPrimaryContainer = Color(0xFFF7E5B8),
    secondary = Color(0xFFB7C4E2),
    onSecondary = Color(0xFF1B2944),
    secondaryContainer = Color(0xFF25324E),
    onSecondaryContainer = Color(0xFFDAE3F8),
    tertiary = Color(0xFF8ED2BF),
    onTertiary = Color(0xFF00382D),
    tertiaryContainer = Color(0xFF164F43),
    onTertiaryContainer = Color(0xFFC4F0E3),
    background = Color(0xFF090E1A),
    onBackground = Color(0xFFE8E4DA),
    surface = Color(0xFF0C1322),
    onSurface = Color(0xFFE8E4DA),
    surfaceVariant = Color(0xFF232D44),
    onSurfaceVariant = Color(0xFFBAC0CF),
    surfaceContainer = Color(0xFF131B2E),
    surfaceContainerHigh = Color(0xFF1A2339),
    outline = Color(0xFF7A839A),
    outlineVariant = Color(0xFF2E3850),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
)

/** Extra design tokens that Material 3 has no role for. */
@androidx.compose.runtime.Immutable
data class QuranColors(
    val accent: Color,
    val mushafPaper: Color,
    val onMushafPaper: Color,
    val mushafFrame: Color,
    val heroCard: Color,
    val isDark: Boolean,
)

private val LightQuranColors = QuranColors(
    accent = Color(0xFFA07B2C), mushafPaper = Color(0xFFFBF5E6), onMushafPaper = Color(0xFF1E1A12),
    mushafFrame = Color(0xFFA07B2C), heroCard = Color(0xFFDDE3F2), isDark = false,
)
private val DarkQuranColors = QuranColors(
    accent = Color(0xFFC9A75E), mushafPaper = Color(0xFF14120D), onMushafPaper = Color(0xFFEADFC4),
    mushafFrame = Color(0xFF8E7440), heroCard = Color(0xFF0F1830), isDark = true,
)

val LocalQuranColors = androidx.compose.runtime.staticCompositionLocalOf { DarkQuranColors }

val PlexArabic = FontFamily(
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
    Font(R.font.plex_arabic_bold, FontWeight.Bold),
)

/** Uthmani script font for Quran text. */
val QuranFont = FontFamily(Font(R.font.amiri_quran, FontWeight.Normal))

private val base = Typography()
private val AppTypography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = PlexArabic),
    displayMedium = base.displayMedium.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Bold),
    displaySmall = base.displaySmall.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Bold),
    headlineLarge = base.headlineLarge.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Medium),
    titleLarge = base.titleLarge.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Medium),
    titleSmall = base.titleSmall.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Medium),
    bodyLarge = base.bodyLarge.copy(fontFamily = PlexArabic),
    bodyMedium = base.bodyMedium.copy(fontFamily = PlexArabic),
    bodySmall = base.bodySmall.copy(fontFamily = PlexArabic),
    labelLarge = base.labelLarge.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Medium),
    labelMedium = base.labelMedium.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Medium),
    labelSmall = base.labelSmall.copy(fontFamily = PlexArabic),
)

private val AppShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
)

val QuranTextStyle = TextStyle(fontFamily = QuranFont, fontSize = 26.sp, lineHeight = 52.sp)

@Composable
fun SalatiTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalQuranColors provides if (dark) DarkQuranColors else LightQuranColors) {
        MaterialTheme(colorScheme = colors, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
