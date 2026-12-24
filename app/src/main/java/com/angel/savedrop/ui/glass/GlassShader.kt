package com.angel.savedrop.ui.glass

internal const val LIVE_GLASS_SHADER = """
    uniform shader content;
    uniform float2 bufferSize;
    uniform float2 glassOrigin;
    uniform float2 glassSize;
    uniform float cornerRadius;
    uniform float2 touch;
    uniform float2 tilt;
    uniform float time;
    uniform float pressed;
    uniform float strength;
    uniform float darkMode;
    uniform float motionAmount;
    uniform float sampleQuality;
    uniform float4 tintColor;

    float sdRoundRect(float2 p, float2 halfSize, float radius) {
        float2 q = abs(p) - halfSize + radius;
        return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
    }

    float2 surfaceNormal(float2 p, float2 halfSize, float radius) {
        float e = 1.2;
        float dx = sdRoundRect(p + float2(e, 0.0), halfSize, radius)
                 - sdRoundRect(p - float2(e, 0.0), halfSize, radius);
        float dy = sdRoundRect(p + float2(0.0, e), halfSize, radius)
                 - sdRoundRect(p - float2(0.0, e), halfSize, radius);
        float2 n = float2(dx, dy);
        return n / max(length(n), 0.0001);
    }

    half4 softSample(float2 p, float blur) {
        float2 x = float2(blur, 0.0);
        float2 y = float2(0.0, blur);
        half4 result = content.eval(p) * 4.0;
        result += content.eval(p + x);
        result += content.eval(p - x);
        result += content.eval(p + y);
        result += content.eval(p - y);

        if (sampleQuality > 0.5) {
            float2 d = float2(blur * 0.7071, blur * 0.7071);
            result += content.eval(p + d);
            result += content.eval(p - d);
            result += content.eval(p + float2(d.x, -d.y));
            result += content.eval(p + float2(-d.x, d.y));
            return result / 12.0;
        }
        return result / 8.0;
    }

    half4 main(float2 fragCoord) {
        float2 center = glassOrigin + glassSize * 0.5;
        float2 p = fragCoord - center;
        float2 halfSize = max(glassSize * 0.5 - float2(1.0), float2(2.0));
        float radius = min(cornerRadius, min(halfSize.x, halfSize.y));

        float signedDistance = sdRoundRect(p, halfSize, radius);
        float depth = max(-signedDistance, 0.0);
        float edgeWidth = min(42.0, glassSize.y * 0.42);
        float edge = 1.0 - smoothstep(0.0, edgeWidth, depth);
        float meniscus = smoothstep(0.0, 4.0, depth)
                       * (1.0 - smoothstep(4.0, 24.0, depth));
        float2 normal = surfaceNormal(p, halfSize, radius);

        float2 normalized = p / max(halfSize, float2(1.0));
        float radial = clamp(length(normalized), 0.0, 1.5);
        float lens = pow(clamp(1.0 - radial * radial, 0.0, 1.0), 0.62);

        float lensScale = 1.0 - (0.056 + pressed * 0.012) * lens * strength;
        float2 samplePoint = center + p * lensScale;

        float bend = (16.0 + edge * 28.0 + meniscus * 11.0) * edge * strength;
        samplePoint -= normal * bend;
        samplePoint += tilt * (8.0 + edge * 13.0) * strength;

        float2 localUv = (fragCoord - glassOrigin) / max(glassSize, float2(1.0));
        float2 touchUv = (touch - glassOrigin) / max(glassSize, float2(1.0));
        float touchDistance = distance(localUv, touchUv);
        float touchField = exp(-touchDistance * touchDistance * 20.0) * pressed;
        float wave = sin(touchDistance * 42.0 - time * 13.0)
                   * exp(-touchDistance * 7.2) * pressed * motionAmount;
        float2 touchDirection = localUv - touchUv;
        touchDirection /= max(length(touchDirection), 0.0001);
        samplePoint += touchDirection * (touchField * 13.0 + wave * 8.0) * strength;

        float flowX = sin(localUv.y * 9.0 + time * 0.72)
                    * cos(localUv.x * 5.0 - time * 0.41);
        float flowY = cos(localUv.x * 8.0 - time * 0.61)
                    * sin(localUv.y * 6.0 + time * 0.36);
        samplePoint += float2(flowX, flowY)
                     * (0.72 + edge * 1.15) * strength * motionAmount;

        samplePoint = clamp(samplePoint, float2(2.0), bufferSize - float2(2.0));
        float blur = 1.05 + edge * (sampleQuality > 0.5 ? 2.0 : 1.35);
        half4 base = softSample(samplePoint, blur);

        float dispersion = (0.9 + edge * 2.15) * strength;
        half red = content.eval(
            clamp(samplePoint + normal * dispersion, float2(2.0), bufferSize - float2(2.0))
        ).r;
        half blue = content.eval(
            clamp(samplePoint - normal * dispersion, float2(2.0), bufferSize - float2(2.0))
        ).b;
        base.r = mix(base.r, red, half(edge * 0.29));
        base.b = mix(base.b, blue, half(edge * 0.27));

        float luminance = float(base.r) * 0.2126
                        + float(base.g) * 0.7152
                        + float(base.b) * 0.0722;
        float2 light = normalize(float2(-0.58 + tilt.x * 0.72, -0.82 + tilt.y * 0.72));
        float facing = max(0.0, dot(-normal, light));
        float opposite = max(0.0, dot(normal, light));
        float fresnel = pow(edge, 1.45);
        float specular = pow(facing, 20.0) * fresnel;
        float caustic = pow(facing, 4.0) * meniscus;
        float innerShade = pow(opposite, 4.5) * edge;
        float iridescence = (normal.x * 0.5 + normal.y * 0.5 + 0.5) * fresnel;

        half3 color = base.rgb;
        float tintAmount = clamp(tintColor.a, 0.0, 0.085);
        color = mix(color, half3(tintColor.rgb), half(tintAmount));
        color += half3(specular * 0.30 + caustic * 0.085);
        color += half3(0.72, 0.88, 1.0) * half(touchField * 0.075);
        color += half3(0.035, 0.018, 0.052) * half(iridescence);
        color -= half3(innerShade * 0.035);

        float contrast = 1.018 + darkMode * 0.014;
        color = (color - half3(0.5)) * half(contrast) + half3(0.5);
        float darkLift = darkMode * (1.0 - luminance) * 0.035;
        color += half3(darkLift);
        color = clamp(color, half3(0.0), half3(1.0));
        return half4(color, 1.0);
    }
"""
