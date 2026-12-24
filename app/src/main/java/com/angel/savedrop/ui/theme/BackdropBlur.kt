package com.angel.savedrop.ui.theme

import com.angel.savedrop.ui.convx.backdrop.BackdropEffectScope
import com.angel.savedrop.ui.convx.backdrop.backdrops.LayerBackdrop
import com.angel.savedrop.ui.convx.backdrop.backdrops.rememberLayerBackdrop
import com.angel.savedrop.ui.convx.backdrop.backdrops.layerBackdrop
import com.angel.savedrop.ui.convx.backdrop.drawBackdrop
import com.angel.savedrop.ui.convx.backdrop.effects.blur
import com.angel.savedrop.ui.convx.backdrop.effects.lens
import com.angel.savedrop.ui.convx.backdrop.effects.vibrancy
import com.angel.savedrop.ui.convx.backdrop.highlight.Highlight
import com.angel.savedrop.ui.convx.backdrop.shadow.Shadow
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.CornerBasedShape
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.angel.savedrop.performance.DevicePerformance
import com.angel.savedrop.performance.DeviceTier
import com.angel.savedrop.ui.motion.MotionPreference
import com.angel.savedrop.ui.motion.MotionRuntime
import ui.feice.mochi.anim.MochiSprings

/**
 * Runtime quality policy for the GPU effect.
 *
 * The three levels are intentionally public to the UI module: hosts can override a surface or a
 * whole subtree without changing shader code. [recommendedLiquidGlassQuality] is the automatic
 * default used by SaveDrop.
 */
internal fun recommendedLiquidGlassQuality(): LiquidGlassQuality = when {
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> LiquidGlassQuality.POWER_SAVER
    DevicePerformance.current.tier == DeviceTier.LOW -> LiquidGlassQuality.POWER_SAVER
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        DevicePerformance.current.tier == DeviceTier.HIGH -> LiquidGlassQuality.HIGH
    else -> LiquidGlassQuality.BALANCED
}

private const val LIQUID_GLASS_PREFERENCES = "liquid_glass"
private const val LIQUID_GLASS_QUALITY_KEY = "quality"
private const val LIQUID_GLASS_BLUR_KEY = "blur"
private const val LIQUID_GLASS_REFRACTION_KEY = "refraction"
private const val LIQUID_GLASS_TRANSPARENCY_KEY = "transparency"
private const val LIQUID_GLASS_REDUCE_EFFECTS_KEY = "reduce_effects"
private const val MOTION_PREFERENCE_KEY = "motion"

@Immutable
internal data class VisualSettings(
    val quality: LiquidGlassQuality = LiquidGlassQuality.AUTO,
    val blur: Float = 0.32f,
    val refraction: Float = 0.82f,
    val transparency: Float = 0.82f,
    val reduceEffects: Boolean = false,
    val motionPreference: MotionPreference = MotionPreference.FULL,
    val reflections: Float = 0.75f,
    val illumination: Float = 0.80f,
    val shadows: Float = 0.65f,
) {
    fun normalized(): VisualSettings = copy(
        reflections = reflections.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.75f,
        illumination = illumination.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.80f,
        shadows = shadows.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.65f,
        blur = blur.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.32f,
        refraction = refraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.82f,
        transparency = transparency.takeIf { it.isFinite() }?.coerceIn(0.50f, 0.96f) ?: 0.82f,
    )
}

private fun SharedPreferences.readVisualSettings(): VisualSettings {
    val quality = getString(LIQUID_GLASS_QUALITY_KEY, null)
        ?.let { value -> LiquidGlassQuality.entries.firstOrNull { it.name == value } }
        ?: LiquidGlassQuality.AUTO
    val motion = getString(MOTION_PREFERENCE_KEY, null)
        ?.let { value -> MotionPreference.entries.firstOrNull { it.name == value } }
        ?: MotionPreference.FULL
    return VisualSettings(
        quality = quality,
        blur = getFloat(LIQUID_GLASS_BLUR_KEY, 0.32f),
        refraction = getFloat(LIQUID_GLASS_REFRACTION_KEY, 0.82f),
        transparency = getFloat(LIQUID_GLASS_TRANSPARENCY_KEY, 0.82f),
        reduceEffects = getBoolean(LIQUID_GLASS_REDUCE_EFFECTS_KEY, false),
        motionPreference = motion,
        reflections = getFloat("reflections", 0.75f),
        illumination = getFloat("illumination", 0.80f),
        shadows = getFloat("shadows", 0.65f),
    ).normalized()
}

@Composable
internal fun rememberVisualSettingsPreference(): VisualSettings {
    val context = LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences(LIQUID_GLASS_PREFERENCES, Context.MODE_PRIVATE)
    }
    var settings by remember(preferences) { mutableStateOf(preferences.readVisualSettings()) }

    DisposableEffect(preferences) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key in VISUAL_PREFERENCE_KEYS) settings = preferences.readVisualSettings()
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return settings
}

internal fun setVisualSettings(context: Context, settings: VisualSettings) {
    val resolved = settings.normalized()
    context.getSharedPreferences(LIQUID_GLASS_PREFERENCES, Context.MODE_PRIVATE).edit {
        putString(LIQUID_GLASS_QUALITY_KEY, resolved.quality.name)
        putFloat(LIQUID_GLASS_BLUR_KEY, resolved.blur)
        putFloat(LIQUID_GLASS_REFRACTION_KEY, resolved.refraction)
        putFloat(LIQUID_GLASS_TRANSPARENCY_KEY, resolved.transparency)
        putBoolean(LIQUID_GLASS_REDUCE_EFFECTS_KEY, resolved.reduceEffects)
        putString(MOTION_PREFERENCE_KEY, resolved.motionPreference.name)
        putFloat("reflections", resolved.reflections)
        putFloat("illumination", resolved.illumination)
        putFloat("shadows", resolved.shadows)
    }
}

internal val LocalVisualSettings = compositionLocalOf<VisualSettings?> { null }

private val VISUAL_PREFERENCE_KEYS = setOf(
    "reflections", "illumination", "shadows",
    LIQUID_GLASS_QUALITY_KEY,
    LIQUID_GLASS_BLUR_KEY,
    LIQUID_GLASS_REFRACTION_KEY,
    LIQUID_GLASS_TRANSPARENCY_KEY,
    LIQUID_GLASS_REDUCE_EFFECTS_KEY,
    MOTION_PREFERENCE_KEY,
)

/**
 * Shared capture state. Kyant Backdrop records pixels from [backdropBlurSource] and passes them to
 * the RuntimeShader used by [backdropBlur]; it is not a saved bitmap or a decorative gradient.
 *
 * The facade keeps callers stable while the renderer uses the components imported from Convx.
 */
internal val LocalBackdropBlurState = compositionLocalOf<LayerBackdrop?> { null }

@Immutable
internal data class BackdropBlurStyle(
    val backgroundColor: Color,
    val tintColor: Color,
    val tintAlpha: Float,
    val fallbackTintColor: Color,
    val fallbackTintAlpha: Float,
    val borderColor: Color,
    val depthBoost: Float = 1f,
    val opacityMultiplier: Float = 1f,
)

internal object BackdropBlurDefaults {
    private val MediaBackground = Color(0xFF0A0F18)
    private val MediaTint = Color(0xFF111827)

    @Composable
    fun themed(
        selected: Boolean = false,
        tintAlpha: Float? = null,
    ): BackdropBlurStyle {
        val scheme = androidx.compose.material3.MaterialTheme.colorScheme
        val darkness = (1f - scheme.surface.luminance()).coerceIn(0f, 1f)
        val resolvedTintAlpha = tintAlpha ?: if (selected) {
            lerp(0.20f, 0.24f, darkness)
        } else {
            lerp(0.16f, 0.20f, darkness)
        }
        val fallbackAlpha = if (selected) {
            lerp(0.70f, 0.76f, darkness)
        } else {
            lerp(0.64f, 0.72f, darkness)
        }
        val borderColor = if (selected) {
            scheme.primary.copy(alpha = lerp(0.30f, 0.38f, darkness))
        } else {
            scheme.outlineVariant.copy(alpha = lerp(0.58f, 0.46f, darkness))
        }
        return BackdropBlurStyle(
            backgroundColor = scheme.surface,
            tintColor = if (darkness > 0.5f) Color.Black else Color.White,
            tintAlpha = resolvedTintAlpha,
            fallbackTintColor = if (darkness > 0.5f) Color(0xFF080B11) else Color.White,
            fallbackTintAlpha = fallbackAlpha,
            borderColor = borderColor,
        )
    }

    fun media(tintAlpha: Float = 0.26f): BackdropBlurStyle = BackdropBlurStyle(
        backgroundColor = MediaBackground,
        tintColor = MediaTint,
        tintAlpha = tintAlpha,
        fallbackTintColor = MediaTint,
        fallbackTintAlpha = 0.44f,
        borderColor = Color.White.copy(alpha = 0.34f),
        depthBoost = 1.28f,
    )

    private fun lerp(start: Float, stop: Float, fraction: Float): Float =
        start + ((stop - start) * fraction)
}

@Composable
internal fun rememberAppBackdropBlurState(): LayerBackdrop = rememberLayerBackdrop()

/**
 * Records only the content layer. Effect nodes must remain siblings, never descendants, because
 * Liquid would otherwise recursively capture its own output.
 */
@Composable
internal fun Modifier.backdropBlurSource(
    state: LayerBackdrop,
    @Suppress("UNUSED_PARAMETER") zIndex: Float = 0f,
    @Suppress("UNUSED_PARAMETER") key: Any? = null,
    enabled: Boolean = false,
    frozen: () -> Boolean = { false },
): Modifier {
    return if (!enabled || LocalGlassQuality.current == LiquidGlassQuality.POWER_SAVER ||
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    ) this else layerBackdrop(state, frozen = frozen)
}

/**
 * GPU Liquid Glass with a deliberate compatibility ladder:
 *
 * - API 33+: live AGSL refraction, spherical lens curve, dispersion, frost and illuminated rim.
 * - API 31-32: live RenderEffect frost and rim; unsupported lens uniforms are disabled.
 * - API 29-30 or POWER_SAVER: opaque-enough tint plus outline, without backdrop capture work.
 *
 * Scale and translation stay in a graphics layer. Shape clipping is delegated to Liquid/Surface
 * so rounded edges are rasterized once instead of accumulating two aliased clip passes.
 */
@Composable
internal fun Modifier.backdropBlur(
    shape: Shape,
    interactionSource: MutableInteractionSource? = null,
    selected: Boolean = false,
    blurRadius: Dp = 14.dp,
    tintAlpha: Float? = null,
    showBorder: Boolean = true,
    style: BackdropBlurStyle? = null,
    @Suppress("UNUSED_PARAMETER") liveContent: Boolean = false,
    quality: LiquidGlassQuality? = null,
    glassEnabled: Boolean = liveContent,
    continuousSurface: Boolean = false,
    gesture: () -> Float = { 0f },
    flow: () -> Float = { 0f },
    frozen: () -> Boolean = { false },
): Modifier {
    val state = LocalBackdropBlurState.current
    val visualSettings = LocalVisualSettings.current
    val settings = visualSettings ?: VisualSettings()
    val level = quality?.takeUnless { it == LiquidGlassQuality.AUTO } ?: LocalGlassQuality.current
    val budget = remember(level) { glassBudget(level) }
    val surface = style ?: BackdropBlurDefaults.themed(selected, tintAlpha)
    val transformed = if (interactionSource != null &&
        (visualSettings?.motionPreference ?: MotionRuntime.preference) != MotionPreference.OFF
    ) {
        val pressed by interactionSource.collectIsPressedAsState()
        val spring = remember { MochiSprings.crisp(visibilityThreshold = 0.001f) }
        val pressScale by animateFloatAsState(
            targetValue = if (pressed) 0.96f else 1f,
            animationSpec = spring,
            label = "backdropPressScale",
        )
        graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }
    } else {
        this
    }
    val opacity = ((1f - settings.transparency) / 0.18f).coerceIn(0.18f, 2.8f)
    val chromeOpacity = ((0.96f - settings.transparency) / 0.46f).coerceIn(0f, 1f)
    val resolvedTintAlpha = if (continuousSurface) {
        surface.tintAlpha + (0.9f - surface.tintAlpha) * chromeOpacity
    } else {
        (surface.tintAlpha * opacity).coerceIn(0.025f, 0.78f)
    }
    val tint = if (glassEnabled) surface.tintColor.copy(alpha = resolvedTintAlpha * surface.opacityMultiplier)
        else surface.backgroundColor.copy(alpha = if (surface.depthBoost > 1f) 0.48f else 0.82f)
    val lighting = remember(continuousSurface, settings.illumination) {
        if (continuousSurface && settings.illumination > 0f) {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f * settings.illumination), Color.Transparent))
        } else {
            null
        }
    }
    if (state == null || level == LiquidGlassQuality.POWER_SAVER || Build.VERSION.SDK_INT < 31) {
        val fallbackAlpha = if (continuousSurface) 0.7f + 0.27f * chromeOpacity
            else (surface.fallbackTintAlpha * opacity).coerceIn(0.5f, 0.95f)
        val base = if (continuousSurface && settings.shadows > 0f) {
            transformed.shadow((8f * settings.shadows).dp, shape, clip = false)
        } else {
            transformed
        }
        val fallback = base.background(surface.fallbackTintColor.copy(alpha = fallbackAlpha), shape)
        val lit = if (lighting != null) fallback.background(lighting, shape) else fallback
        val borderAlpha = if (continuousSurface) surface.borderColor.alpha * settings.reflections else surface.borderColor.alpha
        return if (showBorder) lit.border(1.dp, surface.borderColor.copy(alpha = borderAlpha), shape) else lit
    }
    val reduction = if (settings.reduceEffects) 0.55f else 1f
    val frostStrength = if (continuousSurface) settings.blur * reduction else 0.18f + settings.blur * 0.82f
    val frost = (blurRadius.value * frostStrength).coerceAtMost(budget.blurCap)
    val samplingScale = if (continuousSurface) when (level) {
        LiquidGlassQuality.BALANCED -> 0.65f
        LiquidGlassQuality.HIGH -> 0.85f
        else -> 1f
    } else 1f
    val shapeBlock = remember(shape) { { shape } }
    val effectsBlock: BackdropEffectScope.() -> Unit = remember(
        frost,
        samplingScale,
        glassEnabled,
        shape,
        settings.refraction,
        reduction,
        continuousSurface,
        budget,
        level,
        gesture,
    ) {
        {
            vibrancy()
            blur(frost.dp.toPx() * samplingScale)
            if (glassEnabled && shape is CornerBasedShape) {
                val activity = gesture().coerceIn(0f, 1f)
                val strength = settings.refraction * reduction
                lens(
                    (if (continuousSurface) 12.dp else 20.dp).toPx() * strength * samplingScale,
                    (12f + budget.lens * 20f).dp.toPx() * strength * samplingScale * (1f + activity * 0.12f),
                    depthEffect = level == LiquidGlassQuality.ULTRA,
                    chromaticAberration = budget.dispersion > 0f && activity > 0.01f,
                )
            }
        }
    }
    val highlightBlock: () -> Highlight? = remember(showBorder, glassEnabled, settings.reflections, settings.illumination, gesture) {
        {
            if (!showBorder || !glassEnabled) null else Highlight.Default.copy(
                alpha = (settings.reflections * (0.65f + gesture().coerceIn(0f, 1f) *
                    settings.illumination * 0.35f)).coerceIn(0f, 1f)
            )
        }
    }
    val shadowBlock: (() -> Shadow?)? = remember(continuousSurface, settings.shadows) {
        if (continuousSurface) {
            { settings.shadows.takeIf { it > 0f }?.let { Shadow(radius = 14.dp, alpha = it) } }
        } else {
            null
        }
    }
    // Kyant Backdrop, as shipped in Convx: actual captured content is blurred and
    // refracted through the rounded lens. No second decorative glass overlay.
    return transformed.drawBackdrop(
        backdrop = state,
        shape = shapeBlock,
        effects = effectsBlock,
        highlight = highlightBlock,
        shadow = shadowBlock,
        backdropScale = samplingScale,
        frozen = frozen,
        onDrawSurface = {
            drawRect(tint)
            if (lighting != null) drawRect(lighting)
        },
    ).then(
        if (showBorder && !glassEnabled) Modifier.border(1.dp, surface.borderColor, shape)
        else Modifier
    )
}
