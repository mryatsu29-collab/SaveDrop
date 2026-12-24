package com.angel.savedrop.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.angel.savedrop.data.ThemeMode

private val LightColors = lightColorScheme(
    primary = AppleBlueLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7F2FF),
    onPrimaryContainer = Color(0xFF003B70),
    secondary = AppleCyan,
    onSecondary = Color(0xFF002D39),
    tertiary = AppleIndigo,
    background = CanvasLight,
    onBackground = LabelLight,
    surface = SurfaceLight,
    onSurface = LabelLight,
    surfaceVariant = SurfaceSoftLight,
    onSurfaceVariant = SecondaryLabelLight,
    outline = SeparatorLight,
    outlineVariant = SeparatorLight,
    error = AppleRed,
    errorContainer = Color(0xFFFFE9E7),
    onErrorContainer = Color(0xFF650006),
)

private val DarkColors = darkColorScheme(
    primary = AppleBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0B365D),
    onPrimaryContainer = Color(0xFFC9E5FF),
    secondary = AppleCyan,
    onSecondary = Color(0xFF003542),
    tertiary = Color(0xFFBFBCFF),
    background = CanvasDark,
    onBackground = LabelDark,
    surface = SurfaceDark,
    onSurface = LabelDark,
    surfaceVariant = SurfaceSoftDark,
    onSurfaceVariant = SecondaryLabelDark,
    outline = SeparatorDark,
    outlineVariant = SeparatorDark,
    error = Color(0xFFFF6961),
    errorContainer = Color(0xFF4A1517),
    onErrorContainer = Color(0xFFFFDAD7),
)

@Composable
fun SaveDropTheme(
    mode: ThemeMode,
    motionEnabled: Boolean,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val target = if (darkTheme) DarkColors else LightColors
    val spec = tween<Color>(
        durationMillis = if (motionEnabled) 420 else 0,
        easing = FastOutSlowInEasing,
    )

    val primary by animateColorAsState(target.primary, spec, label = "themePrimary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "themeOnPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "themePrimaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "themeOnPrimaryContainer")
    val secondary by animateColorAsState(target.secondary, spec, label = "themeSecondary")
    val onSecondary by animateColorAsState(target.onSecondary, spec, label = "themeOnSecondary")
    val tertiary by animateColorAsState(target.tertiary, spec, label = "themeTertiary")
    val background by animateColorAsState(target.background, spec, label = "themeBackground")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "themeOnBackground")
    val surface by animateColorAsState(target.surface, spec, label = "themeSurface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "themeOnSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "themeSurfaceVariant")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "themeOnSurfaceVariant")
    val outline by animateColorAsState(target.outline, spec, label = "themeOutline")
    val error by animateColorAsState(target.error, spec, label = "themeError")
    val errorContainer by animateColorAsState(target.errorContainer, spec, label = "themeErrorContainer")
    val onErrorContainer by animateColorAsState(target.onErrorContainer, spec, label = "themeOnErrorContainer")

    val animatedScheme = target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        tertiary = tertiary,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        outlineVariant = outline,
        error = error,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
    )

    MaterialTheme(
        colorScheme = animatedScheme,
        typography = SaveDropTypography,
        content = content,
    )
}
