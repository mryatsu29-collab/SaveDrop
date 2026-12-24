package com.angel.savedrop.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.angel.savedrop.ui.motion.MotionPreference
import kotlin.math.abs
import kotlin.math.exp

/** One small GPU layer for the navigation contents, not one shader per icon. */
@Composable
internal fun Modifier.liquidContentDeformation(
    center: () -> Float, flow: () -> Float, pressure: () -> Float,
): Modifier {
    val settings = LocalVisualSettings.current ?: VisualSettings()
    if (Build.VERSION.SDK_INT < 33 || settings.reduceEffects ||
        LocalGlassQuality.current == LiquidGlassQuality.POWER_SAVER || settings.motionPreference != MotionPreference.FULL) return this
    return deformContent(center, flow, pressure)
}

@RequiresApi(33)
@Composable
private fun Modifier.deformContent(center: () -> Float, flow: () -> Float, pressure: () -> Float): Modifier {
    val shader = remember { RuntimeShader(CONTENT_WARP) }
    return graphicsLayer {
        val movement = flow().coerceIn(-1f, 1f)
        val touch = pressure().coerceIn(0f, 1.1f)
        if (abs(movement) + touch < 0.002f || size.width < 1f || size.height < 1f) {
            renderEffect = null
        } else {
            shader.setFloatUniform("size", size.width, size.height)
            shader.setFloatUniform("center", center().coerceIn(-0.1f, 1.1f))
            shader.setFloatUniform("flow", movement)
            shader.setFloatUniform("pressure", touch)
            renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    }
}

// Non-affine displacement: top/bottom and leading/trailing pixels bend differently.
// A smooth compact field goes to zero away from the drop and at the outer boundary.
private const val CONTENT_WARP = """
uniform shader content;
uniform float2 size;
uniform float center;
uniform float flow;
uniform float pressure;
half4 main(float2 xy) {
    float2 uv = xy / size;
    float x = (uv.x - center) / 0.27;
    float field = 1.0 - smoothstep(0.0, 1.0, abs(x));
    float y = (uv.y - 0.5) * 2.0;
    float envelope = max(0.0, 1.0 - y*y);
    float boundary = smoothstep(0.0, 0.035, uv.x) * (1.0 - smoothstep(0.965, 1.0, uv.x));
    float bend = flow * (y*y - 0.32) * 0.045 + pressure * x * 0.012;
    float2 delta = float2(bend, -y * (pressure * 0.025 + flow * x * 0.04));
    float2 sampleAt = xy + delta * size.y * field * envelope * boundary;
    return content.eval(sampleAt);
}
"""

/** Diffuse rim follows the same transformed layer as the drop; no extra backdrop capture. */
@Composable
internal fun Modifier.liquidDragGlow(pressure: () -> Float, flow: () -> Float): Modifier {
    val settings = LocalVisualSettings.current ?: VisualSettings()
    val budget = glassBudget(LocalGlassQuality.current)
    return drawWithCache {
        // Reuse geometry/brush inputs; animate only alpha, on the drop's existing moving layer.
        val rings = (budget.glowRings downTo 1).map { i ->
            val spread = i * 1.4.dp.toPx()
            GlowRing(Offset(-spread / 2f, -spread / 2f),
                Size(size.width + spread, size.height + spread),
                CornerRadius((size.height + spread) / 2f), Stroke(spread),
                0.075f * exp(-i * i / 40f))
        }
        val rimStroke = Stroke(1.2.dp.toPx())
        val radius = CornerRadius(size.height / 2f)
        val leading = Brush.linearGradient(listOf(Color.White, Color.White.copy(alpha = 0.12f)),
            Offset.Zero, Offset(size.width, size.height))
        val trailing = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White),
            Offset.Zero, Offset(size.width, size.height))
        onDrawBehind {
        val energy = pressure().coerceIn(0f, 1f) * (0.7f + abs(flow()).coerceIn(0f, 1f) * 0.3f)
        val strength = energy * settings.illumination * budget.light * if (settings.reduceEffects) 0.3f else 1f
        if (strength > 0.001f) {
            for (ring in rings) {
                drawRoundRect(Color.White.copy(alpha = strength * ring.alpha),
                    topLeft = ring.offset, size = ring.size,
                    cornerRadius = ring.radius, style = ring.stroke)
            }
            // Two cached lights cross-fade with velocity; no brush allocation per frame.
            val direction = (flow().coerceIn(-1f, 1f) + 1f) * 0.5f
            drawRoundRect(leading, cornerRadius = radius, style = rimStroke,
                alpha = strength * settings.reflections * (1f - direction) * 0.65f)
            drawRoundRect(trailing, cornerRadius = radius, style = rimStroke,
                alpha = strength * settings.reflections * direction * 0.65f)
        }
        }
    }
}

private data class GlowRing(val offset: Offset, val size: Size, val radius: CornerRadius,
    val stroke: Stroke, val alpha: Float)
