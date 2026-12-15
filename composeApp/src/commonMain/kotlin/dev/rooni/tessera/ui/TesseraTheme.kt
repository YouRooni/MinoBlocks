package dev.rooni.tessera.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rooni.tessera.engine.ThemeMode
import dev.rooni.tessera.platform.platformDynamicColorScheme
import kotlin.math.abs

@Immutable
data class BlockSwatch(
    val fill: Color,
    val border: Color,
    val glow: Color
)

@Immutable
data class TesseraGameColors(
    val boardSurface: Color,
    val boardBorder: Color,
    val emptyCell: Color,
    val comboAccent: Color,
    val blocks: List<BlockSwatch>
)

val LocalGameColors = staticCompositionLocalOf { buildGameColors(DarkColorScheme, true) }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFBAC3FF),
    onPrimary = Color(0xFF1E265B),
    primaryContainer = Color(0xFF343D74),
    onPrimaryContainer = Color(0xFFDEE1FF),
    secondary = Color(0xFFFFB59D),
    onSecondary = Color(0xFF561F0E),
    secondaryContainer = Color(0xFF723522),
    onSecondaryContainer = Color(0xFFFFDBD0),
    tertiary = Color(0xFF8CD6B9),
    onTertiary = Color(0xFF003828),
    tertiaryContainer = Color(0xFF00513B),
    onTertiaryContainer = Color(0xFFA8F2D4),
    background = Color(0xFF11131C),
    onBackground = Color(0xFFE4E6F2),
    surface = Color(0xFF151824),
    onSurface = Color(0xFFE4E6F2),
    surfaceVariant = Color(0xFF232738),
    onSurfaceVariant = Color(0xFFC2C6D9),
    surfaceContainerLowest = Color(0xFF0C0E16),
    surfaceContainerLow = Color(0xFF191C2A),
    surfaceContainer = Color(0xFF1F2334),
    surfaceContainerHigh = Color(0xFF282D42),
    surfaceContainerHighest = Color(0xFF323850),
    outline = Color(0xFF474E6B),
    outlineVariant = Color(0xFF2E334B)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF4B57A8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDEE1FF),
    onPrimaryContainer = Color(0xFF0E185C),
    secondary = Color(0xFFB55132),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBD0),
    onSecondaryContainer = Color(0xFF3D0E02),
    tertiary = Color(0xFF1E6D54),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFA8F2D4),
    onTertiaryContainer = Color(0xFF002116),
    background = Color(0xFFF6F7FC),
    onBackground = Color(0xFF171B2A),
    surface = Color(0xFFF9FAFE),
    onSurface = Color(0xFF171B2A),
    surfaceVariant = Color(0xFFE4E7F4),
    onSurfaceVariant = Color(0xFF454B64),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEEF0F9),
    surfaceContainer = Color(0xFFE7EAF5),
    surfaceContainerHigh = Color(0xFFDFE3F0),
    surfaceContainerHighest = Color(0xFFD6DBEA),
    outline = Color(0xFF747B96),
    outlineVariant = Color(0xFFC7CDE0)
)

private fun rgbChroma(c: Color): Float {
    val max = maxOf(c.red, c.green, c.blue)
    val min = minOf(c.red, c.green, c.blue)
    return max - min
}

private fun hslToColor(h: Float, s: Float, l: Float): Color {
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r + m).coerceIn(0f, 1f),
        green = (g + m).coerceIn(0f, 1f),
        blue = (b + m).coerceIn(0f, 1f)
    )
}

private fun buildGameColors(scheme: ColorScheme, darkTheme: Boolean): TesseraGameColors {
    val primaryChroma = rgbChroma(scheme.primary)
    val isMonochrome = primaryChroma < 0.14f

    val hues = listOf(232f, 12f, 158f, 38f, 274f, 200f)

    val blocks = hues.mapIndexed { idx, hue ->
        val fill = when {
            isMonochrome && darkTheme -> {
                hslToColor(hue, s = 0.28f, l = 0.68f)
            }
            isMonochrome && !darkTheme -> {
                hslToColor(hue, s = 0.30f, l = 0.48f)
            }
            darkTheme -> {
                val pastel = hslToColor(hue, s = 0.56f, l = 0.72f)
                val blendWeight = if (idx == 0) 0.42f else 0.16f
                lerp(pastel, scheme.primary, blendWeight)
            }
            else -> {
                val vibrant = hslToColor(hue, s = 0.64f, l = 0.54f)
                val blendWeight = if (idx == 0) 0.36f else 0.12f
                lerp(vibrant, scheme.primary, blendWeight)
            }
        }
        val border = if (darkTheme) {
            lerp(fill, Color.White, 0.22f)
        } else {
            lerp(fill, Color.Black, 0.14f)
        }
        val glow = lerp(fill, Color.White, if (darkTheme) 0.38f else 0.26f)
        BlockSwatch(fill = fill, border = border, glow = glow)
    }

    return TesseraGameColors(
        boardSurface = scheme.surfaceContainerLow,
        boardBorder = lerp(scheme.outlineVariant, scheme.primary, if (isMonochrome) 0.08f else 0.18f),
        emptyCell = scheme.surfaceContainerHigh,
        comboAccent = scheme.tertiary,
        blocks = blocks
    )
}

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

private val ExpressiveTypography = Typography(
    displayLarge = TextStyle(
        fontWeight = FontWeight.Black,
        fontSize = 48.sp,
        lineHeight = 52.sp,
        letterSpacing = (-1.4).sp
    ),
    displayMedium = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 42.sp,
        lineHeight = 46.sp,
        letterSpacing = (-1.2).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontFeatureSettings = "tnum"
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TesseraTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val dynamicScheme = if (dynamicColor) platformDynamicColorScheme(darkTheme) else null
    val colorScheme = dynamicScheme ?: if (darkTheme) DarkColorScheme else LightColorScheme
    val gameColors = buildGameColors(colorScheme, darkTheme)

    CompositionLocalProvider(LocalGameColors provides gameColors) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = ExpressiveShapes,
            typography = ExpressiveTypography,
            content = content
        )
    }
}
