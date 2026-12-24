package com.angel.savedrop.ui.glass

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

internal class GlassScene(
    val layer: GraphicsLayer,
    val rootPosition: State<Offset>,
    val pointer: State<Offset>,
    val pointerDown: State<Float>,
    val tilt: State<Offset>,
    val timeSeconds: State<Float>,
)

private val LocalGlassScene = compositionLocalOf<GlassScene?> { null }

/**
 * Separates the app's content layer from its floating controls. The content is
 * recorded once into a reusable GPU layer. Glass controls then sample that
 * exact layer at their own screen coordinates, so the pixels underneath them
 * are genuinely warped rather than replaced with a generic translucent fill.
 */
@Composable
fun GlassHost(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val sceneLayer = rememberGraphicsLayer()
    val rootPosition = remember { mutableStateOf(Offset.Zero) }
    val pointer = remember { mutableStateOf(Offset(-10_000f, -10_000f)) }
    val pointerIsDown = remember { mutableStateOf(false) }
    val tilt = rememberDeviceTiltState()
    val timeSeconds = remember { mutableFloatStateOf(0f) }

    val animatedPress = animateFloatAsState(
        targetValue = if (pointerIsDown.value) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 320f),
        label = "glassPress",
    )

    LaunchedEffect(Unit) {
        var startNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) startNanos = frameNanos
                timeSeconds.floatValue = (frameNanos - startNanos) / 1_000_000_000f
            }
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                rootPosition.value = coordinates.positionInWindow()
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val change = event.changes.firstOrNull()
                        if (change != null) {
                            pointer.value = change.position
                            pointerIsDown.value = event.changes.any { it.pressed }
                        }
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithSceneCapture(sceneLayer),
            content = content,
        )

        CompositionLocalProvider(
            LocalGlassScene provides GlassScene(
                layer = sceneLayer,
                rootPosition = rootPosition,
                pointer = pointer,
                pointerDown = animatedPress,
                tilt = tilt,
                timeSeconds = timeSeconds,
            ),
        ) {
            overlay()
        }
    }
}

private fun Modifier.drawWithSceneCapture(sceneLayer: GraphicsLayer): Modifier =
    this.then(
        Modifier.drawWithContent {
            sceneLayer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(sceneLayer)
        },
    )

/**
 * Optical glass surface. Android 13+ uses an AGSL RuntimeShader for true
 * per-pixel refraction. Android 12 uses a native RenderEffect blur fallback;
 * older versions retain the material's layering and highlights without blur.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    tint: Color,
    strength: Float = 1f,
    elevation: Float = 18f,
    content: @Composable BoxScope.() -> Unit,
) {
    val scene = LocalGlassScene.current
    val localLayer = rememberGraphicsLayer()
    var positionInScene by remember { mutableStateOf(Offset.Zero) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f

    val runtimeEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        remember { runCatching { GlassRuntimeEffect33() }.getOrNull() }
    } else {
        null
    }
    val nativeBlurEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        remember { createNativeBlurEffect31(18f) }
    } else {
        null
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                positionInScene = coordinates.positionInWindow() - (scene?.rootPosition?.value ?: Offset.Zero)
            }
            .graphicsLayer {
                val localTouch = scene?.pointer?.value?.minus(positionInScene) ?: Offset.Unspecified
                val isTouchSpecified = !localTouch.x.isNaN() && !localTouch.y.isNaN()
                val isTouchNear = isTouchSpecified &&
                    localTouch.x >= -64f && localTouch.x <= size.width + 64f &&
                    localTouch.y >= -64f && localTouch.y <= size.height + 64f
                val response = (scene?.pointerDown?.value ?: 0f) * if (isTouchNear) 1f else 0.12f

                this.shape = shape
                clip = true
                scaleX = 1f + response * 0.0035f
                scaleY = 1f - response * 0.0015f
                translationY = -response * 0.45.dp.toPx()
                shadowElevation = (elevation + response * 1.5f).dp.toPx()
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                val outline = shape.createOutline(size, layoutDirection, this)
                val hasScene = scene != null && scene.layer.size.width > 0 && scene.layer.size.height > 0

                if (hasScene) {
                    localLayer.record(
                        size = IntSize(
                            width = size.width.roundToInt().coerceAtLeast(1),
                            height = size.height.roundToInt().coerceAtLeast(1),
                        ),
                    ) {
                        translate(-positionInScene.x, -positionInScene.y) {
                            drawLayer(scene!!.layer)
                        }
                    }
                    when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeEffect != null -> {
                            val localTouch = scene!!.pointer.value - positionInScene
                            runtimeEffect.update(
                                size = size,
                                touch = localTouch,
                                tilt = scene.tilt.value,
                                timeSeconds = scene.timeSeconds.value,
                                pressed = scene.pointerDown.value,
                                strength = strength,
                                tint = tint,
                                isDark = isDark,
                            )
                            localLayer.renderEffect = runtimeEffect.renderEffect
                        }

                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && nativeBlurEffect != null -> {
                            localLayer.renderEffect = nativeBlurEffect
                        }

                        else -> localLayer.renderEffect = null
                    }
                    drawLayer(localLayer)
                } else {
                    drawGlassOutline(outline, color = tint.copy(alpha = 0.82f))
                }

                // A very light neutral wash keeps dark-mode glass luminous
                // without replacing the refracted pixels with an opaque fill.
                val glassWash = if (isDark) Color(0xFFD6E9FF) else Color.White
                drawGlassOutline(
                    outline = outline,
                    color = glassWash.copy(alpha = if (hasScene) {
                        if (isDark) 0.085f else 0.055f
                    } else {
                        if (isDark) 0.28f else 0.22f
                    }),
                )

                // Soft directional sheen: no thick white stripes, only a thin
                // change in light along the polished edge.
                drawGlassOutline(
                    outline = outline,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.16f else 0.24f),
                            Color.White.copy(alpha = 0.045f),
                            Color.Transparent,
                            Color.White.copy(alpha = 0.035f),
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                )
                drawGlassOutline(
                    outline = outline,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.34f else 0.48f),
                            Color.White.copy(alpha = 0.11f),
                            Color.White.copy(alpha = 0.18f),
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                    style = Stroke(width = 0.75.dp.toPx()),
                )
                drawGlassOutline(
                    outline = outline,
                    color = Color.White.copy(alpha = if (isDark) 0.045f else 0.07f),
                    style = Stroke(width = 1.35.dp.toPx()),
                )

                drawContent()
            }
            .padding(contentPadding),
        content = content,
    )
}


/**
 * Compose versions differ in whether DrawScope.drawOutline is exposed as a
 * public extension. Drawing each Outline subtype explicitly keeps this
 * project compatible with the Compose BOM used by the app.
 */
private fun DrawScope.drawGlassOutline(
    outline: Outline,
    color: Color,
    style: DrawStyle = Fill,
) {
    when (outline) {
        is Outline.Rectangle -> drawRect(
            color = color,
            topLeft = outline.rect.topLeft,
            size = outline.rect.size,
            style = style,
        )

        is Outline.Rounded -> drawPath(
            path = Path().apply { addRoundRect(outline.roundRect) },
            color = color,
            style = style,
        )

        is Outline.Generic -> drawPath(
            path = outline.path,
            color = color,
            style = style,
        )
    }
}

private fun DrawScope.drawGlassOutline(
    outline: Outline,
    brush: Brush,
    style: DrawStyle = Fill,
) {
    when (outline) {
        is Outline.Rectangle -> drawRect(
            brush = brush,
            topLeft = outline.rect.topLeft,
            size = outline.rect.size,
            style = style,
        )

        is Outline.Rounded -> drawPath(
            path = Path().apply { addRoundRect(outline.roundRect) },
            brush = brush,
            style = style,
        )

        is Outline.Generic -> drawPath(
            path = outline.path,
            brush = brush,
            style = style,
        )
    }
}

@Composable
private fun rememberDeviceTiltState(): State<Offset> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gravity = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        val listener = object : SensorEventListener {
            private var filteredX = 0f
            private var filteredY = 0f

            override fun onSensorChanged(event: SensorEvent) {
                val alpha = 0.16f
                val rawX = (-event.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
                val rawY = (event.values[1] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
                filteredX += (rawX - filteredX) * alpha
                filteredY += (rawY - filteredY) * alpha
                tilt.value = Offset(filteredX, filteredY)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (gravity != null) {
            manager.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_GAME)
        }

        onDispose {
            manager.unregisterListener(listener)
        }
    }

    return tilt
}
