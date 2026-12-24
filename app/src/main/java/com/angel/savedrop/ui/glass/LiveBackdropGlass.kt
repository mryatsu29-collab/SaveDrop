package com.angel.savedrop.ui.glass

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BlendMode
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.isActive
import androidx.core.content.ContextCompat
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import kotlin.math.roundToInt

/**
 * Owns a native RenderNode containing only the app content ComposeView.
 *
 * The overlay is hosted in a separate ComposeView, so the captured node never
 * contains the glass itself. This avoids the static/recursive copy that made
 * older versions look like a translucent gradient instead of live glass.
 */
internal enum class GlassQuality(val frameIntervalNanos: Long) {
    HIGH(16_666_667L),
    BALANCED(33_333_333L),
    LITE(83_333_333L),
}

class LiveBackdropController(
    val sourceView: View,
    private val lifecycle: Lifecycle,
) : DefaultLifecycleObserver, SensorEventListener {
    private val context = sourceView.context.applicationContext
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    internal val quality = mutableStateOf(GlassQuality.LITE)
    internal val motionEnabled = mutableStateOf(false)
    internal val tilt = mutableStateOf(Offset.Zero)

    internal val sceneNode = RenderNode("SaveDrop live backdrop").apply {
        setUseCompositingLayer(true, null)
    }
    private var lastFrameNanos: Long = Long.MIN_VALUE
    private var recordedWidth = 0
    private var recordedHeight = 0
    private var sensorRegistered = false
    private var receiverRegistered = false
    private var filteredTiltX = 0f
    private var filteredTiltY = 0f

    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshPerformanceProfile()
        }
    }

    init {
        lifecycle.addObserver(this)
        refreshPerformanceProfile()
    }

    override fun onStart(owner: LifecycleOwner) {
        refreshPerformanceProfile()
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                context,
                powerSaveReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true
        }
        updateSensorRegistration()
    }

    override fun onStop(owner: LifecycleOwner) {
        if (receiverRegistered) {
            context.unregisterReceiver(powerSaveReceiver)
            receiverRegistered = false
        }
        unregisterSensor()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        onStop(owner)
        lifecycle.removeObserver(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val alpha = 0.115f
        val nextX = (-event.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
        val nextY = (event.values[1] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
        filteredTiltX += (nextX - filteredTiltX) * alpha
        filteredTiltY += (nextY - filteredTiltY) * alpha
        tilt.value = Offset(filteredTiltX, filteredTiltY)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun refreshPerformanceProfile() {
        val animatorScale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        val allowMotion = animatorScale > 0f && !powerManager.isPowerSaveMode
        val lowMemory = activityManager.isLowRamDevice || activityManager.memoryClass < 192

        motionEnabled.value = allowMotion
        quality.value = when {
            Build.VERSION.SDK_INT < 31 -> GlassQuality.LITE
            !allowMotion || lowMemory -> GlassQuality.LITE
            Build.VERSION.SDK_INT < 33 || activityManager.memoryClass < 256 -> GlassQuality.BALANCED
            else -> GlassQuality.HIGH
        }
        updateSensorRegistration()
    }

    private fun updateSensorRegistration() {
        val shouldRegister = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
            motionEnabled.value && quality.value != GlassQuality.LITE && motionSensor != null
        if (shouldRegister && !sensorRegistered) {
            sensorRegistered = sensorManager.registerListener(
                this,
                motionSensor,
                SensorManager.SENSOR_DELAY_GAME,
            )
        } else if (!shouldRegister) {
            unregisterSensor()
        }
    }

    private fun unregisterSensor() {
        if (sensorRegistered) sensorManager.unregisterListener(this)
        sensorRegistered = false
        filteredTiltX = 0f
        filteredTiltY = 0f
        tilt.value = Offset.Zero
    }

    internal fun capture(frameNanos: Long): Boolean {
        val width = sourceView.width
        val height = sourceView.height
        if (!sourceView.isAttachedToWindow || width <= 0 || height <= 0) return false

        if (
            lastFrameNanos == frameNanos &&
            recordedWidth == width &&
            recordedHeight == height &&
            sceneNode.hasDisplayList()
        ) {
            return true
        }

        sceneNode.setPosition(0, 0, width, height)
        val recordingCanvas = sceneNode.beginRecording(width, height)
        sourceView.draw(recordingCanvas)
        sceneNode.endRecording()

        recordedWidth = width
        recordedHeight = height
        lastFrameNanos = frameNanos
        return true
    }
}

/**
 * A glass surface that samples a fresh native RenderNode every display frame.
 * On Android 13+ the sampled pixels are displaced by an AGSL RuntimeShader;
 * Android 12 keeps a live blurred duplicate as a fallback.
 */
@Composable
fun LiveBackdropGlassSurface(
    controller: LiveBackdropController,
    modifier: Modifier = Modifier,
    cornerRadius: Dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    tint: Color,
    strength: Float = 1f,
    elevation: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val renderer = remember(controller) { LiveGlassRenderer(controller) }
    val quality by controller.quality
    val motionEnabled by controller.motionEnabled

    var frameNanos by remember { mutableLongStateOf(0L) }
    var positionInWindow by remember { mutableStateOf(Offset.Zero) }
    var touch by remember { mutableStateOf(Offset(-100_000f, -100_000f)) }
    var pointerDown by remember { mutableStateOf(false) }

    val pressed by animateFloatAsState(
        targetValue = if (pointerDown) 1f else 0f,
        animationSpec = spring(
            dampingRatio = if (motionEnabled) 0.82f else 1f,
            stiffness = if (motionEnabled) 360f else 10_000f,
        ),
        label = "liveGlassPress",
    )

    LaunchedEffect(quality) {
        var lastFrame = Long.MIN_VALUE
        while (isActive) {
            withFrameNanos { currentFrame ->
                if (
                    lastFrame == Long.MIN_VALUE ||
                    currentFrame - lastFrame >= quality.frameIntervalNanos
                ) {
                    frameNanos = currentFrame
                    lastFrame = currentFrame
                }
            }
        }
    }

    val radiusPx = with(density) { cornerRadius.toPx() }
    val overscanPx = with(density) { 76.dp.toPx() }
    val isDark = androidx.compose.material3.MaterialTheme.colorScheme.background.luminance() < 0.25f

    val shape = androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .shadow(elevation, shape, clip = false)
            .graphicsLayer {
                scaleX = 1f + pressed * 0.004f
                scaleY = 1f - pressed * 0.0015f
                translationY = -pressed * 0.8f
            }
            .onGloballyPositioned { coordinates ->
                positionInWindow = coordinates.positionInWindow()
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val first = event.changes.firstOrNull()
                        if (first != null) touch = first.position
                        pointerDown = event.changes.any { it.pressed }
                    }
                }
            }
            .clip(shape),
    ) {
        Canvas(Modifier.matchParentSize()) {
            renderer.draw(
                canvas = drawContext.canvas.nativeCanvas,
                frameNanos = frameNanos,
                glassPositionInWindow = positionInWindow,
                glassSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                cornerRadiusPx = radiusPx,
                overscanPx = overscanPx.roundToInt(),
                touch = touch,
                pressed = pressed,
                tilt = controller.tilt.value,
                strength = strength,
                tint = tint,
                isDark = isDark,
                quality = quality,
            )
        }

        // This child must participate in measurement. Using matchParentSize()
        // here makes it explicitly NOT define the parent Box size; because the
        // Canvas also uses matchParentSize(), the whole glass surface can measure
        // to 0 px tall inside a WRAP_CONTENT ComposeView. Padding the content
        // directly gives the bar its real height, while the Canvas still matches it.
        Box(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

private class LiveGlassRenderer(
    private val controller: LiveBackdropController,
) {
    private val cropNode = RenderNode("SaveDrop refractive crop").apply {
        setUseCompositingLayer(true, null)
    }
    private val sourceLocation = IntArray(2)
    private val glassLocation = IntArray(2)
    private val clipPath = Path()
    private val clipRect = RectF()

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        blendMode = BlendMode.SCREEN
    }

    private val runtimeEffect: RuntimeGlassEffect33? = if (Build.VERSION.SDK_INT >= 33) {
        RuntimeGlassEffect33.createOrNull()
    } else {
        null
    }

    fun draw(
        canvas: AndroidCanvas,
        frameNanos: Long,
        glassPositionInWindow: Offset,
        glassSize: IntSize,
        cornerRadiusPx: Float,
        overscanPx: Int,
        touch: Offset,
        pressed: Float,
        tilt: Offset,
        strength: Float,
        tint: Color,
        isDark: Boolean,
        quality: GlassQuality,
    ) {
        val width = glassSize.width
        val height = glassSize.height
        if (width <= 0 || height <= 0) return

        val captured = controller.capture(frameNanos)
        if (!captured || !canvas.isHardwareAccelerated) {
            drawFallback(canvas, width, height, cornerRadiusPx, tint, isDark)
            return
        }

        val expandedWidth = width + overscanPx * 2
        val expandedHeight = height + overscanPx * 2

        controller.sourceView.getLocationInWindow(sourceLocation)
        glassLocation[0] = glassPositionInWindow.x.roundToInt()
        glassLocation[1] = glassPositionInWindow.y.roundToInt()

        cropNode.setPosition(0, 0, expandedWidth, expandedHeight)
        val cropCanvas = cropNode.beginRecording(expandedWidth, expandedHeight)
        cropCanvas.withTranslation(
            (sourceLocation[0] - glassLocation[0] + overscanPx).toFloat(),
            (sourceLocation[1] - glassLocation[1] + overscanPx).toFloat(),
        ) {
            drawRenderNode(controller.sceneNode)
        }
        cropNode.endRecording()

        when {
            Build.VERSION.SDK_INT >= 33 && runtimeEffect != null && quality != GlassQuality.LITE -> {
                runtimeEffect.update(
                    bufferWidth = expandedWidth.toFloat(),
                    bufferHeight = expandedHeight.toFloat(),
                    glassOriginX = overscanPx.toFloat(),
                    glassOriginY = overscanPx.toFloat(),
                    glassWidth = width.toFloat(),
                    glassHeight = height.toFloat(),
                    cornerRadius = cornerRadiusPx,
                    touchX = touch.x + overscanPx,
                    touchY = touch.y + overscanPx,
                    tiltX = tilt.x,
                    tiltY = tilt.y,
                    timeSeconds = (frameNanos % 60_000_000_000L) / 1_000_000_000f,
                    pressed = pressed,
                    strength = strength,
                    tint = tint,
                    darkMode = isDark,
                    highQuality = quality == GlassQuality.HIGH,
                )
                cropNode.setRenderEffect(runtimeEffect.renderEffect)
            }

            Build.VERSION.SDK_INT >= 31 -> {
                cropNode.setRenderEffect(
                    RenderEffect.createBlurEffect(
                        if (quality == GlassQuality.LITE) 11f else 18f,
                        if (quality == GlassQuality.LITE) 11f else 18f,
                        Shader.TileMode.CLAMP,
                    ),
                )
            }

            else -> Unit
        }

        clipRect.set(0f, 0f, width.toFloat(), height.toFloat())
        clipPath.reset()
        clipPath.addRoundRect(clipRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

        canvas.withClip(clipPath) {
            translate(-overscanPx.toFloat(), -overscanPx.toFloat())
            drawRenderNode(cropNode)
        }

        drawOpticalEdges(
            canvas = canvas,
            width = width,
            height = height,
            radius = cornerRadiusPx,
            tint = tint,
            isDark = isDark,
            tilt = tilt,
            pressed = pressed,
        )
    }

    private fun drawFallback(
        canvas: AndroidCanvas,
        width: Int,
        height: Int,
        radius: Float,
        tint: Color,
        isDark: Boolean,
    ) {
        fallbackPaint.color = tint.copy(alpha = if (isDark) 0.22f else 0.42f).toArgb()
        canvas.drawRoundRect(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            radius,
            radius,
            fallbackPaint,
        )
    }

    private fun drawOpticalEdges(
        canvas: AndroidCanvas,
        width: Int,
        height: Int,
        radius: Float,
        tint: Color,
        isDark: Boolean,
        tilt: Offset,
        pressed: Float,
    ) {
        val rect = RectF(0.75f, 0.75f, width - 0.75f, height - 0.75f)
        val diagonal = LinearGradient(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            intArrayOf(
                AndroidColor.argb(if (isDark) 142 else 190, 255, 255, 255),
                AndroidColor.argb(if (isDark) 28 else 48, 255, 255, 255),
                AndroidColor.argb(8, 255, 255, 255),
                AndroidColor.argb(if (isDark) 54 else 70, 190, 226, 255),
            ),
            floatArrayOf(0f, 0.28f, 0.63f, 1f),
            Shader.TileMode.CLAMP,
        )
        borderPaint.shader = diagonal
        borderPaint.strokeWidth = 1.35f + pressed * 0.45f
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
        borderPaint.shader = null

        val innerAlpha = if (isDark) 38 else 28
        innerPaint.color = AndroidColor.argb(innerAlpha, 0, 0, 0)
        innerPaint.strokeWidth = 1.15f
        canvas.drawRoundRect(
            RectF(2.4f, 2.4f, width - 2.4f, height - 2.4f),
            (radius - 1.8f).coerceAtLeast(0f),
            (radius - 1.8f).coerceAtLeast(0f),
            innerPaint,
        )

        highlightPaint.shader = LinearGradient(
            width * (0.12f + tilt.x * 0.08f),
            -height * 0.1f,
            width * (0.62f + tilt.x * 0.10f),
            height * 0.72f,
            intArrayOf(
                AndroidColor.TRANSPARENT,
                AndroidColor.argb(if (isDark) 24 else 36, 255, 255, 255),
                AndroidColor.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.withClip(clipPath) {
            drawRoundRect(
                -width * 0.05f,
                -height * 0.42f,
                width * 0.72f,
                height * 0.52f,
                radius,
                radius,
                highlightPaint,
            )
        }
        highlightPaint.shader = null

        // Tiny cool environmental lift only; the body is always the refracted scene.
        fallbackPaint.color = tint.copy(alpha = if (isDark) 0.035f else 0.018f).toArgb()
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, fallbackPaint)
    }
}

@RequiresApi(33)
private class RuntimeGlassEffect33 private constructor(
    private val shader: RuntimeShader,
) {
    val renderEffect: RenderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")

    fun update(
        bufferWidth: Float,
        bufferHeight: Float,
        glassOriginX: Float,
        glassOriginY: Float,
        glassWidth: Float,
        glassHeight: Float,
        cornerRadius: Float,
        touchX: Float,
        touchY: Float,
        tiltX: Float,
        tiltY: Float,
        timeSeconds: Float,
        pressed: Float,
        strength: Float,
        tint: Color,
        darkMode: Boolean,
        highQuality: Boolean,
    ) {
        shader.setFloatUniform("bufferSize", bufferWidth, bufferHeight)
        shader.setFloatUniform("glassOrigin", glassOriginX, glassOriginY)
        shader.setFloatUniform("glassSize", glassWidth, glassHeight)
        shader.setFloatUniform("cornerRadius", cornerRadius)
        shader.setFloatUniform("touch", touchX, touchY)
        shader.setFloatUniform("tilt", tiltX.coerceIn(-1f, 1f), tiltY.coerceIn(-1f, 1f))
        shader.setFloatUniform("time", timeSeconds)
        shader.setFloatUniform("pressed", pressed.coerceIn(0f, 1f))
        shader.setFloatUniform("strength", strength.coerceIn(0.65f, 2.2f))
        shader.setFloatUniform("darkMode", if (darkMode) 1f else 0f)
        shader.setFloatUniform("highQuality", if (highQuality) 1f else 0f)
        shader.setFloatUniform("tintColor", tint.red, tint.green, tint.blue, tint.alpha)
    }

    companion object {
        fun createOrNull(): RuntimeGlassEffect33? = try {
            RuntimeGlassEffect33(RuntimeShader(LIVE_GLASS_SHADER))
        } catch (error: Throwable) {
            Log.e("SaveDropLiveGlass", "Could not create AGSL live glass shader", error)
            null
        }
    }
}

private const val LIVE_GLASS_SHADER = """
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
    uniform float highQuality;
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
        float2 d = float2(blur * 0.7071, blur * 0.7071);
        half4 result = content.eval(p) * 4.0;
        result += content.eval(p + x);
        result += content.eval(p - x);
        result += content.eval(p + y);
        result += content.eval(p - y);
        if (highQuality > 0.5) {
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

        // Real magnification of the live pixels behind the bar.
        float lensScale = 1.0 - (0.060 + pressed * 0.012) * lens * strength;
        float2 samplePoint = center + p * lensScale;

        // Strong rounded-edge refraction. It intentionally pulls pixels from
        // the overscan outside the bar, so text/cards visibly bend while scrolling.
        float bend = (18.0 + edge * 30.0 + meniscus * 12.0) * edge * strength;
        samplePoint -= normal * bend;

        // Live parallax from device movement.
        samplePoint += tilt * (9.0 + edge * 14.0) * strength;

        float2 localUv = (fragCoord - glassOrigin) / max(glassSize, float2(1.0));
        float2 touchUv = (touch - glassOrigin) / max(glassSize, float2(1.0));
        float touchDistance = distance(localUv, touchUv);
        float touchField = exp(-touchDistance * touchDistance * 20.0) * pressed;
        float wave = sin(touchDistance * 42.0 - time * 13.0)
                   * exp(-touchDistance * 7.2) * pressed;
        float2 touchDirection = localUv - touchUv;
        touchDirection /= max(length(touchDirection), 0.0001);
        samplePoint += touchDirection * (touchField * 13.0 + wave * 8.0) * strength;

        // Subtle liquid motion only changes sampling coordinates; it never
        // paints a replacement gradient.
        float flowX = sin(localUv.y * 9.0 + time * 0.72)
                    * cos(localUv.x * 5.0 - time * 0.41);
        float flowY = cos(localUv.x * 8.0 - time * 0.61)
                    * sin(localUv.y * 6.0 + time * 0.36);
        samplePoint += float2(flowX, flowY) * (0.75 + edge * 1.2) * strength;

        samplePoint = clamp(samplePoint, float2(2.0), bufferSize - float2(2.0));
        float blur = 1.15 + edge * 2.0;
        half4 base = softSample(samplePoint, blur);

        float dispersion = (1.0 + edge * 2.0) * strength;
        half red = content.eval(clamp(samplePoint + normal * dispersion, float2(2.0), bufferSize - float2(2.0))).r;
        half blue = content.eval(clamp(samplePoint - normal * dispersion, float2(2.0), bufferSize - float2(2.0))).b;
        base.r = mix(base.r, red, half(edge * 0.30));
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

        half3 color = base.rgb;
        float tintAmount = clamp(tintColor.a, 0.0, 0.085);
        color = mix(color, half3(tintColor.rgb), half(tintAmount));
        color += half3(specular * 0.30 + caustic * 0.085);
        color += half3(0.72, 0.88, 1.0) * half(touchField * 0.075);
        color -= half3(innerShade * 0.035);

        float darkLift = darkMode * (1.0 - luminance) * 0.035;
        color += half3(darkLift);
        color = clamp(color, half3(0.0), half3(1.0));
        return half4(color, 1.0);
    }
"""
