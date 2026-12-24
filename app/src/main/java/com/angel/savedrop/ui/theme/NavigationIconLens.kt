package com.angel.savedrop.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.angel.savedrop.ui.motion.NavigationLensPose

/** Sample real navigation pixels through the exact transformed capsule, not a whole-icon animation. */
@Composable
internal fun Modifier.navigationIconLens(pose: () -> NavigationLensPose, dragAmount: () -> Float): Modifier {
    val settings = LocalVisualSettings.current ?: VisualSettings()
    if (Build.VERSION.SDK_INT < 33 || LocalGlassQuality.current == LiquidGlassQuality.POWER_SAVER || settings.refraction <= 0f) return this
    return iconLens(pose, dragAmount, settings.refraction * if (settings.reduceEffects) 0.45f else 1f)
}

@RequiresApi(33)
@Composable
private fun Modifier.iconLens(pose: () -> NavigationLensPose, dragAmount: () -> Float, strength: Float): Modifier {
    val shader = remember { RuntimeShader(ICON_LENS) }
    return graphicsLayer {
        val p = pose()
        val cell = size.width / 3f
        shader.setFloatUniform("cellSize", cell, size.height)
        shader.setFloatUniform("pivot", cell * p.pivot, size.height * 0.5f)
        shader.setFloatUniform("translation", p.position * cell)
        shader.setFloatUniform("scale", p.scaleX, p.scaleY)
        shader.setFloatUniform("angle", p.rotation * 0.0174532925f)
        shader.setFloatUniform("inset", 4.dp.toPx())
        shader.setFloatUniform("strength", strength)
        shader.setFloatUniform("dragAmount", dragAmount().coerceIn(0f, 1f))
        shader.setFloatUniform("dispersionPx", 0.65.dp.toPx())
        renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
}

private const val ICON_LENS = """
uniform shader content;
uniform float2 cellSize;
uniform float2 pivot;
uniform float translation;
uniform float2 scale;
uniform float angle;
uniform float inset;
uniform float strength;
uniform float dragAmount;
uniform float dispersionPx;
float2 rotatePoint(float2 p, float a) {
    return float2(cos(a)*p.x - sin(a)*p.y, sin(a)*p.x + cos(a)*p.y);
}
half4 main(float2 xy) {
    half4 original = content.eval(xy);
    float2 local = rotatePoint(xy - float2(translation, 0.0) - pivot, -angle) / scale + pivot;
    float2 center = cellSize * 0.5;
    float2 halfSize = max(cellSize * 0.5 - inset, float2(1.0));
    float radius = min(halfSize.x, halfSize.y);
    float2 offset = local - center;
    float2 q = abs(offset) - halfSize + radius;
    float sdf = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
    if (sdf >= 0.0) return original;
    float rim = 1.0 - smoothstep(0.0, radius, -sdf);
    // Magnification plus a curved, stronger displacement near the lens edge.
    float amount = strength * (0.035 + 0.09 * rim * rim + dragAmount * 0.012 * rim);
    float2 refracted = center + offset * (1.0 - amount);
    float2 sampleAt = rotatePoint((refracted - pivot) * scale, angle) + pivot + float2(translation, 0.0);
    float coverage = smoothstep(0.0, 1.5, -sdf);
    half4 lens = content.eval(sampleAt);
    // Preserve the existing lens exactly for automatic motion; extra samples only during drag.
    if (dragAmount > 0.001) {
        float2 direction = rotatePoint(offset / max(length(offset), 1.0), angle);
        float2 separation = direction * dispersionPx * strength * dragAmount * (0.3 + 0.7 * rim);
        half4 red = content.eval(sampleAt + separation);
        half4 blue = content.eval(sampleAt - separation);
        // Inputs are premultiplied: retain coverage from all three channels at glyph edges.
        lens = half4(red.r, lens.g, blue.b, max(lens.a, max(red.a, blue.a)));
    }
    return mix(original, lens, coverage);
}
"""
