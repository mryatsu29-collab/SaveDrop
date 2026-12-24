package com.angel.savedrop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.angel.savedrop.data.ThemeMode

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8EDFF),
    onPrimaryContainer = Color(0xFF193A77),
    secondary = BrandTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDF7F1),
    onSecondaryContainer = Color(0xFF0E5148),
    tertiary = BrandCoral,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4E8),
    onTertiaryContainer = Color(0xFF7E2635),
    background = CanvasLight,
    onBackground = TextPrimaryLight,
    surface = SurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceSoftLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = BorderLight,
    outlineVariant = Color(0xFFE7ECF4),
    error = Color(0xFFB42318),
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF7A271A),
    scrim = Color(0xFF07101F),
)

private val DarkColors = darkColorScheme(
    primary = BrandBlueDark,
    onPrimary = Color(0xFF102A59),
    primaryContainer = Color(0xFF273C70),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = BrandTealDark,
    onSecondary = Color(0xFF063D35),
    secondaryContainer = Color(0xFF123F39),
    onSecondaryContainer = Color(0xFFCBF8EF),
    tertiary = BrandCoralDark,
    onTertiary = Color(0xFF5B1420),
    tertiaryContainer = Color(0xFF5F2630),
    onTertiaryContainer = Color(0xFFFFD9DF),
    background = CanvasDark,
    onBackground = TextPrimaryDark,
    surface = SurfaceDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceSoftDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = BorderDark,
    outlineVariant = Color(0xFF243040),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF5F1D17),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color.Black,
)

private val SaveDropShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
)

@Composable
fun isSaveDropDarkTheme(mode: ThemeMode): Boolean {
    return when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
}

/**
 * La paleta se sustituye de manera atómica. SaveDropApp cubre la pantalla con una única capa
 * durante el cambio para que toda la interfaz llegue al nuevo tema al mismo tiempo.
 */
@Composable
fun SaveDropTheme(
    mode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val darkTheme = isSaveDropDarkTheme(mode)

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = SaveDropTypography,
        shapes = SaveDropShapes,
        content = content,
    )
}
