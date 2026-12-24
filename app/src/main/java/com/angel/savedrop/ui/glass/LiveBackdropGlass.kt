package com.angel.savedrop.ui.glass

import android.content.Context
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
import android.util.Log
import android.view.Surface
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.angel.savedrop.performance.GlassQuality
import com.angel.savedrop.performance.VisualCapabilities
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

class BackdropContentTracker {
    @Volatile
    internal var generation: Long = 0L
        private set

    @Volatile
    private var captureInProgress = false

    fun markDrawn() {
        if (!captureInProgress) generation++
    }

    internal fun beginCapture() {
        captureInProgress = true
    }

    internal fun endCapture() {
        captureInProgress = false
    }
}

class LiveBackdropController(
    val sourceView: View,
    private val lifecycle: Lifecycle,
    private val contentTracker: BackdropContentTracker,
) : DefaultLifecycleObserver {
    internal val sceneNode = RenderNode("SaveDrop live backdrop").apply {
        setUseCompositingLayer(true, null)
    }

    @Volatile
    internal var currentTilt: Offset = Offset.Zero
        private set

    private val sensorManager = sourceView.context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var lifecycleStarted = false
    private var motionEnabled = false
    private var highRateSensor = false
    private var sensorRegistered = false
    private var filteredX = 0f
    private var filteredY = 0f

    private var capturedGeneration = Long.MIN_VALUE
    private var recordedWidth = 0
    private var recordedHeight = 0

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.size < 2) return
            val rawX = (-event.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
            val rawY = (event.values[1] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
            val mapped = mapForDisplayRotation(rawX, rawY)
            val alpha = if (highRateSensor) 0.115f else 0.16f
            filteredX += (mapped.x - filteredX) * alpha
            filteredY += (mapped.y - filteredY) * alpha
            currentTilt = Offset(filteredX, filteredY)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    init {
        lifecycle.addObserver(this)
    }

    fun setMotionEnabled(enabled: Boolean, highRate: Boolean) {
        val rateChanged = highRateSensor != highRate
        motionEnabled = enabled
        highRateSensor = highRate
        if (rateChanged && sensorRegistered) unregisterSensor()
        updateSensorRegistration()
    }

    override fun onStart(owner: LifecycleOwner) {
        lifecycleStarted = true
        updateSensorRegistration()
    }

    override fun onStop(owner: LifecycleOwner) {
        lifecycleStarted = false
        updateSensorRegistration()
        currentTilt = Offset.Zero
        filteredX = 0f
        filteredY = 0f
    }

    override fun onDestroy(owner: LifecycleOwner) {
        unregisterSensor()
        lifecycle.removeObserver(this)
    }

    internal fun capture(): Boolean {
        val width = sourceView.width
        val height = sourceView.height
        if (!sourceView.isAttachedToWindow || width <= 0 || height <= 0) return false

        val sourceGeneration = contentTracker.generation
        if (
            capturedGeneration == sourceGeneration &&
            recordedWidth == width &&
            recordedHeight == height &&
            sceneNode.hasDisplayList()
        ) {
            return true
        }

        sceneNode.setPosition(0, 0, width, height)
        val recordingCanvas = sceneNode.beginRecording(width, height)
        contentTracker.beginCapture()
        try {
            sourceView.draw(recordingCanvas)
        } finally {
            contentTracker.endCapture()
            sceneNode.endRecording()
        }

        recordedWidth = width
        recordedHeight = height
        capturedGeneration = contentTracker.generation
        return true
    }

    private fun updateSensorRegistration() {
        val shouldRegister = lifecycleStarted && motionEnabled && motionSensor != null
        if (shouldRegister && !sensorRegistered) {
            val delay = if (highRateSensor) SensorManager.SENSOR_DELAY_GAME else SensorManager.SENSOR_DELAY_UI
            sensorRegistered = sensorManager.registerListener(sensorListener, motionSensor, delay)
        } else if (!shouldRegister && sensorRegistered) {
            unregisterSensor()
        }
    }

    private fun unregisterSensor() {
        if (sensorRegistered) sensorManager.unregisterListener(sensorListener)
        sensorRegistered = false
    }

    private fun mapForDisplayRotation(x: Float, y: Float): Offset {
        return when (sourceView.display?.rotation ?: Surface.ROTATION_0) {
            Surface.ROTATION_90 -> Offset(y, -x)
            Surface.ROTATION_180 -> Offset(-x, -y)
            Surface.ROTATION_270 -> Offset(-y, x)
            else -> Offset(x, y)
        }
    }
}

@Composable
fun LiveBackdropGlassSurface(
    controller: LiveBackdropController,
    capabilities: VisualCapabilities,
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

    var frameNanos by remember { mutableLongStateOf(0L) }
    var positionInWindow by remember { mutableStateOf(Offset.Zero) }
    var touch by remember { mutableStateOf(Offset(-100_000f, -100_000f)) }
    var pointerDown by remember { mutableStateOf(false) }

    val pressed by animateFloatAsState(
        targetValue = if (pointerDown) 1f else 0f,
        animationSpec = if (capabilities.motionEnabled) {
            spring(dampingRatio = 0.82f, stiffness = 360f)
        } else {
            snap()
        },
        label = "liveGlassPress",
    )

    LaunchedEffect(capabilities.frameIntervalNanos, capabilities.glassQuality) {
        if (capabilities.glassQuality == GlassQuality.STATIC) return@LaunchedEffect
        var lastPublished = Long.MIN_VALUE
        while (isActive) {
            withFrameNanos { now ->
                if (
                    lastPublished == Long.MIN_VALUE ||
                    now - lastPublished + FRAME_TOLERANCE_NANOS >= capabilities.frameIntervalNanos
                ) {
                    frameNanos = now
                    lastPublished = now
                }
            }
        }
    }

    val radiusPx = with(density) { cornerRadius.toPx() }
    val overscanPx = when (capabilities.glassQuality) {
        GlassQuality.REFRACTIVE_HIGH -> 72
        GlassQuality.REFRACTIVE_BALANCED -> 54
        GlassQuality.LIVE_BLUR -> 36
        GlassQuality.STATIC -> 0
    }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .shadow(elevation, shape, clip = false)
            .graphicsLayer {
                if (capabilities.motionEnabled) {
                    scaleX = 1f + pressed * 0.004f
                    scaleY = 1f - pressed * 0.0015f
                    translationY = -pressed * 0.8f
                }
            }
            .onGloballyPositioned { coordinates ->
                positionInWindow = coordinates.positionInWindow()
            }
            .pointerInput(capabilities.motionEnabled) {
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
                overscanPx = overscanPx,
                touch = touch,
                pressed = pressed,
                tilt = controller.currentTilt,
                strength = strength,
                tint = tint,
                isDark = isDark,
                capabilities = capabilities,
            )
        }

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
    private val borderRect = RectF()
    private val innerRect = RectF()

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        blendMode = BlendMode.SCREEN
    }

    private var borderWidth = -1
    private var borderHeight = -1
    private var borderDark = false
    private var highlightWidth = -1
    private var highlightHeight = -1
    private var highlightDark = false
    private var highlightTiltX = Int.MIN_VALUE
    private var highlightTiltY = Int.MIN_VALUE

    private var runtimeEffect: RuntimeGlassEffect33? = if (Build.VERSION.SDK_INT >= 33) {
        RuntimeGlassEffect33.createOrNull()
    } else {
        null
    }
    private val blurEffects: BlurEffects31? = if (Build.VERSION.SDK_INT >= 31) {
        runCatching { BlurEffects31() }
            .onFailure { Log.e(TAG, "Could not create blur effects", it) }
            .getOrNull()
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
        capabilities: VisualCapabilities,
    ) {
        val width = glassSize.width
        val height = glassSize.height
        if (width <= 0 || height <= 0) return

        updateClip(width, height, cornerRadiusPx)
        if (
            capabilities.glassQuality == GlassQuality.STATIC ||
            !canvas.isHardwareAccelerated ||
            Build.VERSION.SDK_INT < 31
        ) {
            drawStaticFallback(canvas, width, height, cornerRadiusPx, tint, isDark, tilt, pressed)
            return
        }

        val captured = controller.capture()
        if (!captured) {
            drawStaticFallback(canvas, width, height, cornerRadiusPx, tint, isDark, tilt, pressed)
            return
        }

        val expandedWidth = width + overscanPx * 2
        val expandedHeight = height + overscanPx * 2
        recordCrop(
            glassPositionInWindow = glassPositionInWindow,
            expandedWidth = expandedWidth,
            expandedHeight = expandedHeight,
            overscanPx = overscanPx,
        )

        var runtimeShaderApplied = false

        if (
            Build.VERSION.SDK_INT >= 33 &&
            (capabilities.glassQuality == GlassQuality.REFRACTIVE_HIGH ||
                capabilities.glassQuality == GlassQuality.REFRACTIVE_BALANCED)
        ) {
            val activeRuntimeEffect = runtimeEffect
            if (activeRuntimeEffect != null) {
                runtimeShaderApplied = runCatching {
                    activeRuntimeEffect.update(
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
                        motionAmount = if (capabilities.motionEnabled) 1f else 0f,
                        sampleQuality = capabilities.shaderSampleQuality,
                    )
                    activeRuntimeEffect.applyTo(cropNode)
                    true
                }.onFailure {
                    Log.e(TAG, "Runtime glass failed; switching to compatible fallback", it)
                    runtimeEffect = null
                }.getOrDefault(false)
            }
        }

        if (!runtimeShaderApplied) {
            runCatching {
                blurEffects?.applyTo(
                    node = cropNode,
                    strong = capabilities.glassQuality == GlassQuality.LIVE_BLUR,
                )
            }.onFailure {
                Log.e(TAG, "Blur fallback failed; drawing unfiltered backdrop", it)
            }
        }

        drawCropNode(canvas, overscanPx)
        if (!runtimeShaderApplied) {
            drawFallbackRefractionBands(canvas, width, height, overscanPx, tilt)
        }
        drawOpticalEdges(canvas, width, height, cornerRadiusPx, tint, isDark, tilt, pressed)
    }

    private fun recordCrop(
        glassPositionInWindow: Offset,
        expandedWidth: Int,
        expandedHeight: Int,
        overscanPx: Int,
    ) {
        controller.sourceView.getLocationInWindow(sourceLocation)
        glassLocation[0] = glassPositionInWindow.x.roundToInt()
        glassLocation[1] = glassPositionInWindow.y.roundToInt()

        cropNode.setPosition(0, 0, expandedWidth, expandedHeight)
        val cropCanvas = cropNode.beginRecording(expandedWidth, expandedHeight)
        cropCanvas.save()
        cropCanvas.translate(
            (sourceLocation[0] - glassLocation[0] + overscanPx).toFloat(),
            (sourceLocation[1] - glassLocation[1] + overscanPx).toFloat(),
        )
        cropCanvas.drawRenderNode(controller.sceneNode)
        cropCanvas.restore()
        cropNode.endRecording()
    }

    private fun drawCropNode(canvas: AndroidCanvas, overscanPx: Int) {
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.translate(-overscanPx.toFloat(), -overscanPx.toFloat())
        canvas.drawRenderNode(cropNode)
        canvas.restore()
    }

    private fun drawFallbackRefractionBands(
        canvas: AndroidCanvas,
        width: Int,
        height: Int,
        overscanPx: Int,
        tilt: Offset,
    ) {
        val horizontalBand = (height * 0.18f).coerceIn(7f, 18f)
        val verticalBand = (width * 0.035f).coerceIn(7f, 16f)
        val shiftX = 2.4f + tilt.x * 2.2f
        val shiftY = 2.4f + tilt.y * 2.2f

        fun drawBand(left: Float, top: Float, right: Float, bottom: Float, dx: Float, dy: Float) {
            val layer = canvas.saveLayerAlpha(left, top, right, bottom, 92)
            canvas.clipPath(clipPath)
            canvas.clipRect(left, top, right, bottom)
            canvas.translate(-overscanPx + dx, -overscanPx + dy)
            canvas.drawRenderNode(cropNode)
            canvas.restoreToCount(layer)
        }

        drawBand(0f, 0f, width.toFloat(), horizontalBand, 0f, shiftY)
        drawBand(0f, height - horizontalBand, width.toFloat(), height.toFloat(), 0f, -shiftY)
        drawBand(0f, 0f, verticalBand, height.toFloat(), shiftX, 0f)
        drawBand(width - verticalBand, 0f, width.toFloat(), height.toFloat(), -shiftX, 0f)
    }

    private fun updateClip(width: Int, height: Int, radius: Float) {
        clipRect.set(0f, 0f, width.toFloat(), height.toFloat())
        clipPath.reset()
        clipPath.addRoundRect(clipRect, radius, radius, Path.Direction.CW)
    }

    private fun drawStaticFallback(
        canvas: AndroidCanvas,
        width: Int,
        height: Int,
        radius: Float,
        tint: Color,
        isDark: Boolean,
        tilt: Offset,
        pressed: Float,
    ) {
        fallbackPaint.shader = LinearGradient(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            intArrayOf(
                if (isDark) AndroidColor.argb(230, 24, 34, 46) else AndroidColor.argb(238, 255, 255, 255),
                if (isDark) AndroidColor.argb(220, 11, 21, 33) else AndroidColor.argb(224, 235, 244, 252),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, fallbackPaint)
        fallbackPaint.shader = null
        fallbackPaint.color = tint.copy(alpha = if (isDark) 0.10f else 0.08f).toArgb()
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, fallbackPaint)
        drawOpticalEdges(canvas, width, height, radius, tint, isDark, tilt, pressed)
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
        borderRect.set(0.75f, 0.75f, width - 0.75f, height - 0.75f)
        if (borderWidth != width || borderHeight != height || borderDark != isDark) {
            borderWidth = width
            borderHeight = height
            borderDark = isDark
            borderPaint.shader = LinearGradient(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                intArrayOf(
                    AndroidColor.argb(if (isDark) 150 else 205, 255, 255, 255),
                    AndroidColor.argb(if (isDark) 34 else 58, 255, 255, 255),
                    AndroidColor.argb(10, 255, 255, 255),
                    AndroidColor.argb(if (isDark) 66 else 82, 183, 224, 255),
                    AndroidColor.argb(if (isDark) 34 else 46, 235, 194, 255),
                ),
                floatArrayOf(0f, 0.24f, 0.57f, 0.82f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        borderPaint.strokeWidth = 1.35f + pressed * 0.45f
        canvas.drawRoundRect(borderRect, radius, radius, borderPaint)

        innerPaint.color = AndroidColor.argb(if (isDark) 42 else 28, 0, 0, 0)
        innerPaint.strokeWidth = 1.15f
        innerRect.set(2.4f, 2.4f, width - 2.4f, height - 2.4f)
        canvas.drawRoundRect(
            innerRect,
            (radius - 1.8f).coerceAtLeast(0f),
            (radius - 1.8f).coerceAtLeast(0f),
            innerPaint,
        )

        val tiltBucketX = (tilt.x * 12f).roundToInt()
        val tiltBucketY = (tilt.y * 12f).roundToInt()
        if (
            highlightWidth != width ||
            highlightHeight != height ||
            highlightDark != isDark ||
            highlightTiltX != tiltBucketX ||
            highlightTiltY != tiltBucketY
        ) {
            highlightWidth = width
            highlightHeight = height
            highlightDark = isDark
            highlightTiltX = tiltBucketX
            highlightTiltY = tiltBucketY
            highlightPaint.shader = LinearGradient(
                width * (0.12f + tiltBucketX / 150f),
                -height * 0.1f,
                width * (0.62f + tiltBucketX / 120f),
                height * (0.72f + tiltBucketY / 160f),
                intArrayOf(
                    AndroidColor.TRANSPARENT,
                    AndroidColor.argb(if (isDark) 29 else 43, 255, 255, 255),
                    AndroidColor.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRoundRect(
            -width * 0.05f,
            -height * 0.42f,
            width * 0.72f,
            height * 0.52f,
            radius,
            radius,
            highlightPaint,
        )
        canvas.restore()

        fallbackPaint.color = tint.copy(alpha = if (isDark) 0.035f else 0.018f).toArgb()
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, fallbackPaint)
    }
}

private const val FRAME_TOLERANCE_NANOS = 1_500_000L
private const val TAG = "SaveDropLiveGlass"

@RequiresApi(31)
private class BlurEffects31 {
    private val strongEffect = RenderEffect.createBlurEffect(16f, 16f, Shader.TileMode.CLAMP)
    private val subtleEffect = RenderEffect.createBlurEffect(13f, 13f, Shader.TileMode.CLAMP)

    fun applyTo(node: RenderNode, strong: Boolean) {
        node.setRenderEffect(if (strong) strongEffect else subtleEffect)
    }
}

@RequiresApi(33)
private class RuntimeGlassEffect33 private constructor(
    private val shader: RuntimeShader,
) {
    private val renderEffect: RenderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")

    fun applyTo(node: RenderNode) {
        node.setRenderEffect(renderEffect)
    }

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
        motionAmount: Float,
        sampleQuality: Float,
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
        shader.setFloatUniform("motionAmount", motionAmount.coerceIn(0f, 1f))
        shader.setFloatUniform("sampleQuality", sampleQuality.coerceIn(0f, 1f))
        shader.setFloatUniform("tintColor", tint.red, tint.green, tint.blue, tint.alpha)
    }

    companion object {
        fun createOrNull(): RuntimeGlassEffect33? = try {
            RuntimeGlassEffect33(RuntimeShader(LIVE_GLASS_SHADER))
        } catch (error: Throwable) {
            Log.e(TAG, "Could not create AGSL live glass shader", error)
            null
        }
    }
}
