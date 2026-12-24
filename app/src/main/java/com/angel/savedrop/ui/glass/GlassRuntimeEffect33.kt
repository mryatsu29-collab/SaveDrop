package com.angel.savedrop.ui.glass

import android.graphics.Color as AndroidColor
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect

/**
 * GPU material for Android 13+. The output remains partially transparent so
 * the original scene and the refracted copy blend like clear glass instead of
 * becoming an opaque dark card.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class GlassRuntimeEffect33 {
    private val shader = RuntimeShader(LIQUID_GLASS_SHADER)

    val renderEffect: RenderEffect = AndroidRenderEffect
        .createRuntimeShaderEffect(shader, "content")
        .asComposeRenderEffect()

    fun update(
        size: Size,
        touch: Offset,
        tilt: Offset,
        timeSeconds: Float,
        pressed: Float,
        strength: Float,
        tint: Color,
        isDark: Boolean,
    ) {
        shader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
        shader.setFloatUniform("touch", touch.x, touch.y)
        shader.setFloatUniform("tilt", tilt.x, tilt.y)
        shader.setFloatUniform("time", timeSeconds)
        shader.setFloatUniform("pressed", pressed.coerceIn(0f, 1f))
        shader.setFloatUniform("strength", strength.coerceIn(0f, 1.4f))
        shader.setFloatUniform("darkMode", if (isDark) 1f else 0f)
        shader.setColorUniform(
            "tint",
            AndroidColor.valueOf(tint.red, tint.green, tint.blue, tint.alpha),
        )
    }
}

private const val LIQUID_GLASS_SHADER = """
    uniform shader content;
    uniform float2 resolution;
    uniform float2 touch;
    uniform float2 tilt;
    uniform float time;
    uniform float pressed;
    uniform float strength;
    uniform float darkMode;
    layout(color) uniform half4 tint;

    float sdRoundedRect(float2 p, float2 halfSize, float radius) {
        float2 q = abs(p) - halfSize + radius;
        return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
    }

    float2 roundedRectNormal(float2 p, float2 halfSize, float radius) {
        float e = 1.0;
        float dx = sdRoundedRect(p + float2(e, 0.0), halfSize, radius)
                 - sdRoundedRect(p - float2(e, 0.0), halfSize, radius);
        float dy = sdRoundedRect(p + float2(0.0, e), halfSize, radius)
                 - sdRoundedRect(p - float2(0.0, e), halfSize, radius);
        return normalize(float2(dx, dy) + float2(0.0001));
    }

    half4 main(float2 fragCoord) {
        float2 center = resolution * 0.5;
        float2 p = fragCoord - center;
        float radius = min(resolution.y * 0.47, 35.0);
        float2 halfSize = max(center - float2(1.5), float2(radius + 1.0));
        float signedDistance = sdRoundedRect(p, halfSize, radius);
        float insideDepth = max(-signedDistance, 0.0);
        float edgeBand = 1.0 - smoothstep(0.0, 21.0, insideDepth);
        float meniscus = smoothstep(0.0, 3.0, insideDepth)
                       * (1.0 - smoothstep(3.0, 14.0, insideDepth));
        float2 normal = roundedRectNormal(p, halfSize, radius);

        float2 uv = fragCoord / max(resolution, float2(1.0));
        float2 centeredUv = uv - 0.5;
        float2 touchUv = touch / max(resolution, float2(1.0));
        float touchDistance = distance(uv, touchUv);
        float touchLens = exp(-touchDistance * touchDistance * 24.0) * pressed;
        float touchRipple = sin(touchDistance * 40.0 - time * 10.0)
                          * exp(-touchDistance * 10.0) * pressed;

        // Refraction is strongest through the rounded meniscus and remains
        // visible across the center as a subtle lens.
        float2 refraction = -normal * (edgeBand * 10.0 + meniscus * 4.3) * strength;
        refraction += centeredUv * (-2.45 * (1.0 - edgeBand)) * strength;
        refraction += tilt * (2.2 + edgeBand * 5.1) * strength;
        refraction += normalize((uv - touchUv) + float2(0.0001))
                    * (touchLens * 2.7 + touchRipple * 3.1) * strength;

        float drift = sin(uv.y * 5.2 + time * 0.25) * cos(uv.x * 4.4 - time * 0.21);
        refraction += float2(drift, -drift) * 0.22 * strength;

        float2 samplePoint = clamp(
            fragCoord + refraction,
            float2(3.0),
            resolution - float2(3.0)
        );

        float blurRadius = 1.05 + edgeBand * 1.45 + pressed * 0.30;
        float2 dx = float2(blurRadius, 0.0);
        float2 dy = float2(0.0, blurRadius);
        float2 dd = float2(blurRadius * 0.72);

        half4 c0 = content.eval(samplePoint);
        half4 c1 = content.eval(samplePoint + dx);
        half4 c2 = content.eval(samplePoint - dx);
        half4 c3 = content.eval(samplePoint + dy);
        half4 c4 = content.eval(samplePoint - dy);
        half4 c5 = content.eval(samplePoint + dd);
        half4 c6 = content.eval(samplePoint - dd);
        half4 c7 = content.eval(samplePoint + float2(dd.x, -dd.y));
        half4 c8 = content.eval(samplePoint + float2(-dd.x, dd.y));

        half4 base = (c0 * 4.0 + c1 + c2 + c3 + c4 + c5 + c6 + c7 + c8) / 12.0;
        float luma = float(base.r) * 0.2126 + float(base.g) * 0.7152 + float(base.b) * 0.0722;

        // Polished glass separates wavelengths only at the thick edge. Keep it
        // restrained so it reads as optics, not a neon effect.
        float chromaOffset = (0.35 + edgeBand * 0.85) * strength;
        half redSample = content.eval(samplePoint + normal * chromaOffset).r;
        half blueSample = content.eval(samplePoint - normal * chromaOffset).b;
        base.r = mix(base.r, redSample, half(edgeBand * 0.13));
        base.b = mix(base.b, blueSample, half(edgeBand * 0.12));

        float2 lightDirection = normalize(float2(-0.56 + tilt.x * 0.68, -0.83 + tilt.y * 0.68));
        float highlightFacing = max(0.0, dot(-normal, lightDirection));
        float shadowFacing = max(0.0, dot(normal, lightDirection));
        float specular = pow(highlightFacing, 20.0) * edgeBand;
        float caustic = pow(highlightFacing, 5.5) * meniscus;
        float oppositeShade = pow(shadowFacing, 6.0) * edgeBand;
        float touchGlow = exp(-touchDistance * touchDistance * 13.0) * pressed;

        half3 color = base.rgb;

        // In dark mode the sampled scene is lifted and washed with a very light
        // blue-white neutral. That is what prevents a black translucent slab.
        float shadowLift = darkMode * (0.055 + edgeBand * 0.035) * (1.0 - luma);
        color += half3(shadowLift);
        half3 neutral = mix(half3(1.0), half3(0.74, 0.86, 1.0), half(darkMode));
        float neutralWash = mix(0.035, 0.125, darkMode) + meniscus * 0.026;
        color = mix(color, neutral, half(neutralWash));

        float tintDensity = clamp(float(tint.a), 0.025, 0.14);
        color = mix(color, tint.rgb, half(tintDensity));
        color += half3(specular * 0.17 + caustic * 0.055);
        color -= half3(oppositeShade * 0.025);
        color += mix(tint.rgb, half3(1.0), half(0.78)) * half(touchGlow * 0.055);

        float contrast = 1.01 + edgeBand * 0.014;
        color = (color - half3(0.5)) * half(contrast) + half3(0.5);

        // Partial alpha keeps the original pixels underneath visible while the
        // warped copy floats above them. This is the key clear-glass behavior.
        float glassAlpha = mix(0.69, 0.79, darkMode) + edgeBand * 0.045;
        return half4(color, half(clamp(glassAlpha, 0.66, 0.86)));
    }
"""
