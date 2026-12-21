package com.liteform.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// LiteForm Design System — inspired by precision exam/print tools.
// One cobalt accent, quiet neutral surfaces, yellow highlighter reserved for the Size Ruler.
object AppTokens {
    // Shape scale (mixed radii: smaller controls sit inside larger containers)
    val RadiusTile = 12.dp
    val RadiusButton = 14.dp
    val RadiusField = 14.dp
    val RadiusCard = 20.dp
    val RadiusSheet = 28.dp

    val TileShape = RoundedCornerShape(RadiusTile)
    val ButtonShape = RoundedCornerShape(RadiusButton)
    val FieldShape = RoundedCornerShape(RadiusField)
    val CardShape = RoundedCornerShape(RadiusCard)
    val SheetShape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet)

    // Light palette
    val BgLight = Color(0xFFF3F5F7)
    val SurfaceLight = Color(0xFFFFFFFF)
    val Surface2Light = Color(0xFFEAEEF2)
    val Surface3Light = Color(0xFFDCE2E9)
    val LineLight = Color(0xFFDDE3E9)
    val TextLight = Color(0xFF0F1722)
    val Text2Light = Color(0xFF46536A)
    val Text3Light = Color(0xFF667385)
    val AccentLight = Color(0xFF2442C6)
    val AccentSoftLight = Color(0xFFE3E9FB)
    val AccentLineLight = Color(0xFFBFCBF3)
    val HighlighterLight = Color(0xFFFFD84D)
    val HighlighterInkLight = Color(0xFF5C4700)
    val OkLight = Color(0xFF167A4A)
    val OkSoftLight = Color(0xFFDDF2E6)
    val WarnLight = Color(0xFF8A5A00)
    val WarnSoftLight = Color(0xFFFFF0CC)
    val ErrLight = Color(0xFFB3261E)
    val ErrSoftLight = Color(0xFFFCE4E1)

    // Dark palette
    val BgDark = Color(0xFF0C1018)
    val SurfaceDark = Color(0xFF141A25)
    val Surface2Dark = Color(0xFF1B2331)
    val Surface3Dark = Color(0xFF2A3548)
    val LineDark = Color(0xFF243044)
    val TextDark = Color(0xFFE9EEF7)
    val Text2Dark = Color(0xFFA5B0C4)
    val Text3Dark = Color(0xFF8490A6)
    val AccentDark = Color(0xFF8CA2FF)
    val OnAccentDark = Color(0xFF0A1230)
    val AccentSoftDark = Color(0xFF1C2754)
    val AccentLineDark = Color(0xFF2E3E86)
    val HighlighterDark = Color(0xFFE3BE3A)
    val HighlighterInkDark = Color(0xFF2B2200)
    val OkDark = Color(0xFF5CD08F)
    val OkSoftDark = Color(0xFF12301F)
    val WarnDark = Color(0xFFF0C25A)
    val WarnSoftDark = Color(0xFF33270B)
    val ErrDark = Color(0xFFFF8D84)
    val ErrSoftDark = Color(0xFF3A1714)

    val PdfTileBg = Color(0xFFC8452B)
}

@Composable
fun isDarkTheme(): Boolean = isSystemInDarkTheme()

@Composable
fun appLineColor(): Color = if (isDarkTheme()) AppTokens.LineDark else AppTokens.LineLight

@Composable
fun appSurface2Color(): Color = if (isDarkTheme()) AppTokens.Surface2Dark else AppTokens.Surface2Light

@Composable
fun appSurface3Color(): Color = if (isDarkTheme()) AppTokens.Surface3Dark else AppTokens.Surface3Light

@Composable
fun appText2Color(): Color = if (isDarkTheme()) AppTokens.Text2Dark else AppTokens.Text2Light

@Composable
fun appText3Color(): Color = if (isDarkTheme()) AppTokens.Text3Dark else AppTokens.Text3Light

@Composable
fun appAccentLineColor(): Color = if (isDarkTheme()) AppTokens.AccentLineDark else AppTokens.AccentLineLight

@Composable
fun appOkColor(): Color = if (isDarkTheme()) AppTokens.OkDark else AppTokens.OkLight

@Composable
fun appOkSoftColor(): Color = if (isDarkTheme()) AppTokens.OkSoftDark else AppTokens.OkSoftLight

@Composable
fun appWarnColor(): Color = if (isDarkTheme()) AppTokens.WarnDark else AppTokens.WarnLight

@Composable
fun appWarnSoftColor(): Color = if (isDarkTheme()) AppTokens.WarnSoftDark else AppTokens.WarnSoftLight

@Composable
fun appHighlighterColor(): Color = if (isDarkTheme()) AppTokens.HighlighterDark else AppTokens.HighlighterLight

@Composable
fun appHighlighterInkColor(): Color = if (isDarkTheme()) AppTokens.HighlighterInkDark else AppTokens.HighlighterInkLight

private val LightColorScheme = lightColorScheme(
    primary = AppTokens.AccentLight,
    onPrimary = Color.White,
    primaryContainer = AppTokens.AccentSoftLight,
    onPrimaryContainer = AppTokens.AccentLight,
    secondary = AppTokens.Text2Light,
    onSecondary = Color.White,
    secondaryContainer = AppTokens.Surface2Light,
    onSecondaryContainer = AppTokens.TextLight,
    background = AppTokens.BgLight,
    onBackground = AppTokens.TextLight,
    surface = AppTokens.SurfaceLight,
    onSurface = AppTokens.TextLight,
    surfaceVariant = AppTokens.Surface2Light,
    onSurfaceVariant = AppTokens.Text3Light,
    outline = AppTokens.Text3Light,
    outlineVariant = AppTokens.LineLight,
    error = AppTokens.ErrLight,
    errorContainer = AppTokens.ErrSoftLight,
    onErrorContainer = AppTokens.ErrLight
)

private val DarkColorScheme = darkColorScheme(
    primary = AppTokens.AccentDark,
    onPrimary = AppTokens.OnAccentDark,
    primaryContainer = AppTokens.AccentSoftDark,
    onPrimaryContainer = AppTokens.AccentDark,
    secondary = AppTokens.Text2Dark,
    onSecondary = AppTokens.BgDark,
    secondaryContainer = AppTokens.Surface2Dark,
    onSecondaryContainer = AppTokens.TextDark,
    background = AppTokens.BgDark,
    onBackground = AppTokens.TextDark,
    surface = AppTokens.SurfaceDark,
    onSurface = AppTokens.TextDark,
    surfaceVariant = AppTokens.Surface2Dark,
    onSurfaceVariant = AppTokens.Text3Dark,
    outline = AppTokens.Text3Dark,
    outlineVariant = AppTokens.LineDark,
    error = AppTokens.ErrDark,
    errorContainer = AppTokens.ErrSoftDark,
    onErrorContainer = AppTokens.ErrDark
)

private val AppTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontFeatureSettings = "tnum"
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun LiteFormTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content
    )
}
