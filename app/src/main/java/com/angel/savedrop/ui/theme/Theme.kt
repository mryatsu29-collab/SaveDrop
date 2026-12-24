package com.angel.savedrop.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
 * Interpolates the colors that are visible throughout SaveDrop instead of swapping the entire
 * palette in one frame. Keeping a single composition also avoids duplicating the player or the
 * active download observers during a theme change.
 */
@Composable
private fun animatedSaveDropColors(target: ColorScheme): ColorScheme {
    fun animationSpec() = tween<Color>(
        durationMillis = MotionTheme,
        easing = MotionEasingTheme,
    )

    val primary by animateColorAsState(target.primary, animationSpec(), label = "themePrimary")
    val onPrimary by animateColorAsState(target.onPrimary, animationSpec(), label = "themeOnPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, animationSpec(), label = "themePrimaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, animationSpec(), label = "themeOnPrimaryContainer")
    val inversePrimary by animateColorAsState(target.inversePrimary, animationSpec(), label = "themeInversePrimary")

    val secondary by animateColorAsState(target.secondary, animationSpec(), label = "themeSecondary")
    val onSecondary by animateColorAsState(target.onSecondary, animationSpec(), label = "themeOnSecondary")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, animationSpec(), label = "themeSecondaryContainer")
    val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, animationSpec(), label = "themeOnSecondaryContainer")

    val tertiary by animateColorAsState(target.tertiary, animationSpec(), label = "themeTertiary")
    val onTertiary by animateColorAsState(target.onTertiary, animationSpec(), label = "themeOnTertiary")
    val tertiaryContainer by animateColorAsState(target.tertiaryContainer, animationSpec(), label = "themeTertiaryContainer")
    val onTertiaryContainer by animateColorAsState(target.onTertiaryContainer, animationSpec(), label = "themeOnTertiaryContainer")

    val background by animateColorAsState(target.background, animationSpec(), label = "themeBackground")
    val onBackground by animateColorAsState(target.onBackground, animationSpec(), label = "themeOnBackground")
    val surface by animateColorAsState(target.surface, animationSpec(), label = "themeSurface")
    val onSurface by animateColorAsState(target.onSurface, animationSpec(), label = "themeOnSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, animationSpec(), label = "themeSurfaceVariant")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, animationSpec(), label = "themeOnSurfaceVariant")
    val surfaceTint by animateColorAsState(target.surfaceTint, animationSpec(), label = "themeSurfaceTint")
    val inverseSurface by animateColorAsState(target.inverseSurface, animationSpec(), label = "themeInverseSurface")
    val inverseOnSurface by animateColorAsState(target.inverseOnSurface, animationSpec(), label = "themeInverseOnSurface")

    val error by animateColorAsState(target.error, animationSpec(), label = "themeError")
    val onError by animateColorAsState(target.onError, animationSpec(), label = "themeOnError")
    val errorContainer by animateColorAsState(target.errorContainer, animationSpec(), label = "themeErrorContainer")
    val onErrorContainer by animateColorAsState(target.onErrorContainer, animationSpec(), label = "themeOnErrorContainer")

    val outline by animateColorAsState(target.outline, animationSpec(), label = "themeOutline")
    val outlineVariant by animateColorAsState(target.outlineVariant, animationSpec(), label = "themeOutlineVariant")
    val scrim by animateColorAsState(target.scrim, animationSpec(), label = "themeScrim")

    return target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        inversePrimary = inversePrimary,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        surfaceTint = surfaceTint,
        inverseSurface = inverseSurface,
        inverseOnSurface = inverseOnSurface,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        outline = outline,
        outlineVariant = outlineVariant,
        scrim = scrim,
    )
}

@Composable
fun SaveDropTheme(
    mode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val darkTheme = isSaveDropDarkTheme(mode)
    val targetColors = if (darkTheme) DarkColors else LightColors
    val animatedColors = animatedSaveDropColors(targetColors)

    MaterialTheme(
        colorScheme = animatedColors,
        typography = SaveDropTypography,
        shapes = SaveDropShapes,
        content = content,
    )
}
