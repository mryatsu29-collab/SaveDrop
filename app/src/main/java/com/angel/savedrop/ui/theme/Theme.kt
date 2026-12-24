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
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF173B72),
    secondary = BrandTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD7F3EF),
    onSecondaryContainer = Color(0xFF124B46),
    tertiary = Color(0xFF7C3AED),
    background = CanvasLight,
    onBackground = TextPrimaryLight,
    surface = SurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceSoftLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = BorderLight,
    outlineVariant = BorderLight,
    error = Color(0xFFB42318),
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF7A271A),
)

private val DarkColors = darkColorScheme(
    primary = BrandBlueDark,
    onPrimary = Color(0xFF082A56),
    primaryContainer = Color(0xFF173A68),
    onPrimaryContainer = Color(0xFFD8E7FF),
    secondary = BrandTealDark,
    onSecondary = Color(0xFF073B37),
    secondaryContainer = Color(0xFF164B47),
    onSecondaryContainer = Color(0xFFC4F1EC),
    tertiary = Color(0xFFC4B5FD),
    background = CanvasDark,
    onBackground = TextPrimaryDark,
    surface = SurfaceDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceSoftDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = BorderDark,
    outlineVariant = BorderDark,
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF5F1D17),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val SaveDropShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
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
 * The palette changes atomically. The visible transition is handled once at the app root, where
 * the complete interface fades as a single GPU layer. This avoids recomposing every Material
 * component on every animation frame and prevents cards, text and controls from changing at
 * slightly different moments.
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
