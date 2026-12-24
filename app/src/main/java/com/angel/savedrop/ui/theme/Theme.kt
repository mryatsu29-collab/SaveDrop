package com.angel.savedrop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
    outlineVariant = Color(0xFF1F1F1F),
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
    val target = if (darkTheme) DarkColors else LightColors
    val motionRuntime = rememberMotionRuntime()
    val themeProgress = animateFloatAsState(
        targetValue = if (darkTheme) 1f else 0f,
        animationSpec = tween(
            durationMillis = motionRuntime.duration(320),
            easing = MotionEasingStandard,
        ),
        label = "themeProgress",
    ).value
    val animatedScheme = remember(target, themeProgress) {
        interpolateScheme(
            target = target,
            progress = themeProgress,
        )
    }

    CompositionLocalProvider(LocalMotionRuntime provides motionRuntime) {
        MaterialTheme(
            colorScheme = animatedScheme,
            typography = SaveDropTypography,
            shapes = SaveDropShapes,
            content = content,
        )
    }
}

/**
 * A single animation clock drives the palette. The previous implementation kept more than
 * twenty independent animation states alive and woke the theme host repeatedly per frame.
 */
private fun interpolateScheme(
    target: ColorScheme,
    progress: Float,
): ColorScheme {
    val amount = progress.coerceIn(0f, 1f)
    return target.copy(
        primary = lerp(LightColors.primary, DarkColors.primary, amount),
        onPrimary = lerp(LightColors.onPrimary, DarkColors.onPrimary, amount),
        primaryContainer = lerp(LightColors.primaryContainer, DarkColors.primaryContainer, amount),
        onPrimaryContainer = lerp(
            LightColors.onPrimaryContainer,
            DarkColors.onPrimaryContainer,
            amount,
        ),
        secondary = lerp(LightColors.secondary, DarkColors.secondary, amount),
        onSecondary = lerp(LightColors.onSecondary, DarkColors.onSecondary, amount),
        secondaryContainer = lerp(
            LightColors.secondaryContainer,
            DarkColors.secondaryContainer,
            amount,
        ),
        onSecondaryContainer = lerp(
            LightColors.onSecondaryContainer,
            DarkColors.onSecondaryContainer,
            amount,
        ),
        tertiary = lerp(LightColors.tertiary, DarkColors.tertiary, amount),
        onTertiary = lerp(LightColors.onTertiary, DarkColors.onTertiary, amount),
        tertiaryContainer = lerp(
            LightColors.tertiaryContainer,
            DarkColors.tertiaryContainer,
            amount,
        ),
        onTertiaryContainer = lerp(
            LightColors.onTertiaryContainer,
            DarkColors.onTertiaryContainer,
            amount,
        ),
        background = lerp(LightColors.background, DarkColors.background, amount),
        onBackground = lerp(LightColors.onBackground, DarkColors.onBackground, amount),
        surface = lerp(LightColors.surface, DarkColors.surface, amount),
        onSurface = lerp(LightColors.onSurface, DarkColors.onSurface, amount),
        surfaceVariant = lerp(LightColors.surfaceVariant, DarkColors.surfaceVariant, amount),
        onSurfaceVariant = lerp(
            LightColors.onSurfaceVariant,
            DarkColors.onSurfaceVariant,
            amount,
        ),
        outline = lerp(LightColors.outline, DarkColors.outline, amount),
        outlineVariant = lerp(LightColors.outlineVariant, DarkColors.outlineVariant, amount),
        error = lerp(LightColors.error, DarkColors.error, amount),
        errorContainer = lerp(LightColors.errorContainer, DarkColors.errorContainer, amount),
        onErrorContainer = lerp(
            LightColors.onErrorContainer,
            DarkColors.onErrorContainer,
            amount,
        ),
        scrim = lerp(LightColors.scrim, DarkColors.scrim, amount),
    )
}
