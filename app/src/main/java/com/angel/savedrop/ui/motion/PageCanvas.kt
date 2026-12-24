package com.angel.savedrop.ui.motion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs

// One camera, not independent entrance/exit animations. Critically damped: no blank edge bounce.
internal val PageCameraSpec = MotionSpec(
    durationMillis = 400, kind = MotionKind.SPRING, dampingRatio = 1f, stiffness = 400f,
)

internal fun pageCanvasOffset(page: Int, camera: Float, width: Float, count: Int): Float =
    (page - camera.coerceIn(0f, (count - 1).coerceAtLeast(0).toFloat())) * width

/** A single wide layer moves all pages together, including their background/capture coordinates. */
@Composable
internal fun ContinuousPageCanvas(count: Int, camera: MotionValue, content: @Composable (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageWidth = maxWidth
        Row(
            Modifier.fillMaxHeight()
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .requiredWidth(pageWidth * count)
                .graphicsLayer {
                    translationX = pageCanvasOffset(0, camera.value, size.width / count, count)
                },
        ) {
            repeat(count) { index ->
                Box(Modifier.width(pageWidth).fillMaxHeight().clipToBounds()) { content(index) }
            }
        }
    }
}

/** Pages remain mounted at fixed world coordinates; only the camera changes per frame. */
@Composable
internal fun CanvasPage(
    index: Int,
    count: Int,
    camera: MotionValue,
    active: Boolean,
    content: @Composable () -> Unit,
) {
    val inViewport = remember(index, count, camera) {
        derivedStateOf {
            abs(index - camera.value.coerceIn(0f, (count - 1).toFloat())) < 1f
        }
    }
    val parent = LocalLifecycleOwner.current
    val owner = remember(parent) { CanvasPageLifecycle() }
    DisposableEffect(parent, owner) {
        val observer = LifecycleEventObserver { _, _ -> owner.update(parent.lifecycle.currentState) }
        parent.lifecycle.addObserver(observer)
        onDispose {
            parent.lifecycle.removeObserver(observer)
            owner.destroy()
        }
    }
    SideEffect {
        owner.active = active
        owner.update(parent.lifecycle.currentState)
    }
    val interaction = if (active) Modifier else Modifier
        .clearAndSetSemantics { }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    Box(
        Modifier.fillMaxSize()
            .then(interaction)
            .drawWithContent {
                // Retain state but don't render glass/images on pages outside the viewport.
                if (inViewport.value) {
                    drawContent()
                }
            },
    ) {
        CompositionLocalProvider(LocalLifecycleOwner provides owner, content = content)
    }
}

private class CanvasPageLifecycle : LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry
    var active = false

    fun update(parent: Lifecycle.State) {
        registry.currentState = if (active || parent < Lifecycle.State.CREATED) parent
        else Lifecycle.State.CREATED
    }

    fun destroy() { registry.currentState = Lifecycle.State.DESTROYED }
}
