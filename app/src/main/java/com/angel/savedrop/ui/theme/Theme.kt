package com.angel.savedrop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.ui.motion.MotionEngineHost
import com.angel.savedrop.ui.motion.MotionPreference
import com.angel.savedrop.ui.motion.MotionRuntime
import com.angel.savedrop.i18n.AppLocaleHost
import ui.feice.mochi.anim.LocalMochiReduceMotion
import ui.feice.mochi.anim.MochiMotions
import ui.feice.mochi.ios.IosPalette
import ui.feice.mochi.ios.LocalIosPalette
import ui.feice.mochi.ios.iosColorScheme
import ui.feice.mochi.ios.iosMaterials
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.MochiGraphicsLevel
import ui.feice.mochi.theme.MochiMotionScheme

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
 * Switch semantic colors atomically. Rebuilding every shader and surface color every animation
 * frame made theme changes unnecessarily expensive; local icon/press motion remains animated.
 */
@Composable
fun SaveDropTheme(
    mode: ThemeMode,
    content: @Composable () -> Unit,
) {
    AppLocaleHost {
        MotionEngineHost {
            SaveDropMaterialTheme(mode = mode, content = content)
        }
    }
}

@Composable
private fun SaveDropMaterialTheme(
    mode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val darkTheme = isSaveDropDarkTheme(mode)
    val target = if (darkTheme) DarkColors else LightColors
    val visualSettings = rememberVisualSettingsPreference()
    val effectiveQuality = rememberEffectiveGlassQuality(visualSettings)
    SideEffect {
        MotionRuntime.preference = visualSettings.motionPreference
        MochiGraphics.level = when (effectiveQuality) {
            LiquidGlassQuality.POWER_SAVER,
            LiquidGlassQuality.BALANCED -> MochiGraphicsLevel.Mid
            LiquidGlassQuality.HIGH,
            LiquidGlassQuality.AUTO -> MochiGraphicsLevel.High
            LiquidGlassQuality.ULTRA -> MochiGraphicsLevel.Extra
        }
    }

    val glassActive = effectiveQuality != LiquidGlassQuality.POWER_SAVER
    ui.feice.mochi.theme.MochiTheme(
        colors = iosColorScheme(darkTheme),
        motionScheme = MochiMotionScheme(menu = MochiMotions.Ios26),
        systemBarAppearance = false,
        materials = iosMaterials(glassActive, glassActive),
    ) {
        CompositionLocalProvider(
            LocalIosPalette provides if (darkTheme) IosPalette.Dark else IosPalette.Light,
            LocalMochiReduceMotion provides (visualSettings.motionPreference != MotionPreference.FULL),
            LocalVisualSettings provides visualSettings,
            LocalGlassQuality provides effectiveQuality,
        ) {
            MaterialTheme(
                colorScheme = target,
                typography = SaveDropTypography,
                shapes = SaveDropShapes,
                content = content,
            )
        }
    }
}
