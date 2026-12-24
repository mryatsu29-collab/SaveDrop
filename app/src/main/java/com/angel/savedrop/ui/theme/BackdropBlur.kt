package com.angel.savedrop.ui.theme

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * Shared state used to sample the live Compose layer behind translucent surfaces.
 *
 * This is a real background effect: every [backdropBlur] reads the current pixels drawn by a
 * [backdropBlurSource]. It does not use a saved bitmap or a generated decorative texture.
 */
internal val LocalBackdropBlurState = compositionLocalOf<HazeState?> { null }

/**
 * Explicit color treatment for a blurred surface.
 *
 * Background blur is contextual: a theme surface and controls placed over a video must not use
 * the same opaque background or fallback tint. Keeping those colors together prevents a light
 * theme surface from turning media controls white while their icons remain white.
 */
@Immutable
internal data class BackdropBlurStyle(
    val backgroundColor: Color,
    val tintColor: Color,
    val tintAlpha: Float,
    val fallbackTintColor: Color,
    val fallbackTintAlpha: Float,
    val borderColor: Color,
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
        val baseTint = if (selected) scheme.primaryContainer else scheme.surface
        val darkness = (1f - scheme.surface.luminance()).coerceIn(0f, 1f)
        val resolvedTintAlpha = tintAlpha ?: if (selected) {
            lerp(0.64f, 0.56f, darkness)
        } else {
            lerp(0.58f, 0.52f, darkness)
        }
        val fallbackAlpha = if (selected) {
            lerp(0.94f, 0.92f, darkness)
        } else {
            lerp(0.90f, 0.88f, darkness)
        }
        val borderColor = if (selected) {
            scheme.primary.copy(alpha = lerp(0.26f, 0.34f, darkness))
        } else {
            scheme.outlineVariant.copy(alpha = lerp(0.56f, 0.42f, darkness))
        }
        return BackdropBlurStyle(
            backgroundColor = scheme.surface,
            tintColor = baseTint,
            tintAlpha = resolvedTintAlpha,
            fallbackTintColor = baseTint,
            fallbackTintAlpha = fallbackAlpha,
            borderColor = borderColor,
        )
    }

    /**
     * Stable dark-neutral chrome for controls over moving media.
     *
     * It deliberately does not inherit the app surface color: white controls stay readable over
     * both black and bright frames, and the fallback cannot flash white while the source starts.
     */
    fun media(tintAlpha: Float = 0.54f): BackdropBlurStyle = BackdropBlurStyle(
        backgroundColor = MediaBackground,
        tintColor = MediaTint,
        tintAlpha = tintAlpha,
        fallbackTintColor = MediaTint,
        fallbackTintAlpha = 0.88f,
        borderColor = Color.White.copy(alpha = 0.14f),
    )

    private fun lerp(start: Float, stop: Float, fraction: Float): Float =
        start + ((stop - start) * fraction)
}

@Composable
internal fun rememberAppBackdropBlurState(): HazeState {
    // RenderEffect is the fast path on Android 12+. Haze supplies its asynchronous RenderScript
    // path on Android 10/11 so the minimum supported version still receives live blur.
    return rememberHazeState(blurEnabled = true)
}

internal fun Modifier.backdropBlurSource(
    state: HazeState,
    zIndex: Float = 0f,
    key: Any? = null,
): Modifier = hazeSource(state = state, zIndex = zIndex, key = key)

/**
 * Flat, reusable background blur with a uniform tint and a restrained outline.
 *
 * The radius and input scale are adapted once per device profile. Noise, gradients and
 * non-uniform light treatments are intentionally disabled.
 */
@Composable
@OptIn(ExperimentalHazeApi::class)
internal fun Modifier.backdropBlur(
    shape: Shape,
    interactionSource: MutableInteractionSource? = null,
    selected: Boolean = false,
    blurRadius: Dp = 20.dp,
    tintAlpha: Float? = null,
    showBorder: Boolean = true,
    style: BackdropBlurStyle? = null,
    liveContent: Boolean = false,
): Modifier = composed {
    val profile = LocalMotionRuntime.current.profile
    val state = LocalBackdropBlurState.current
    val resolvedStyle = style ?: BackdropBlurDefaults.themed(
        selected = selected,
        tintAlpha = tintAlpha,
    )
    val scale = if (interactionSource != null) {
        val pressed by interactionSource.collectIsPressedAsState()
        val reduceMotion = reducedMotionEnabled()
        animateFloatAsState(
            targetValue = if (pressed) 0.985f else 1f,
            animationSpec = if (reduceMotion) {
                snap()
            } else {
                spring(dampingRatio = 0.92f, stiffness = 540f)
            },
            label = "backdropSurfaceScale",
        ).value
    } else {
        1f
    }
    val effectiveRadius = when {
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.R -> minOf(blurRadius, 14.dp)
        profile.isLowRam -> minOf(blurRadius, 16.dp)
        else -> blurRadius
    }
    val inputScale = when {
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.R -> HazeInputScale.Fixed(0.5f)
        profile.isLowRam -> HazeInputScale.Fixed(0.55f)
        else -> HazeInputScale.Fixed(0.66f)
    }
    val resolvedTints = remember(resolvedStyle.tintColor, resolvedStyle.tintAlpha) {
        listOf(HazeTint(resolvedStyle.tintColor.copy(alpha = resolvedStyle.tintAlpha)))
    }
    val resolvedFallbackTint = remember(
        resolvedStyle.fallbackTintColor,
        resolvedStyle.fallbackTintAlpha,
    ) {
        HazeTint(
            resolvedStyle.fallbackTintColor.copy(alpha = resolvedStyle.fallbackTintAlpha),
        )
    }

    val clipped = graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.shape = shape
        clip = true
    }
    val blurred = if (state != null) {
        clipped.hazeEffect(state = state) {
            backgroundColor = resolvedStyle.backgroundColor
            this.blurRadius = effectiveRadius
            blurEnabled = true
            tints = resolvedTints
            fallbackTint = resolvedFallbackTint
            noiseFactor = 0f
            this.inputScale = inputScale
            forceInvalidateOnPreDraw = liveContent
        }
    } else {
        clipped.background(
            resolvedStyle.fallbackTintColor.copy(alpha = resolvedStyle.fallbackTintAlpha),
            shape,
        )
    }

    if (showBorder) {
        blurred.border(width = 1.dp, color = resolvedStyle.borderColor, shape = shape)
    } else {
        blurred
    }
}
