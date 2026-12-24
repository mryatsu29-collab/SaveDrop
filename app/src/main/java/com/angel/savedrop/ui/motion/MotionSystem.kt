package com.angel.savedrop.ui.motion

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CancellableContinuation
import java.util.IdentityHashMap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** Global, consistent timings; physics and interpolation are owned by AndroidX Animation Core. */
internal object MotionTokens {
    const val Quick = 105
    const val Standard = 170
    const val Emphasized = 240
    const val Theme = 220
    // Reference roles: critically damped selection, press and appearance.
    const val SelectStiffness = 750f
    const val PressStiffness = 650f
    const val AppearStiffness = 450f
    const val Exit = 240
    const val PressDamping = 0.68f
    const val MenuDamping = 0.72f
    const val MenuStiffness = 680f

    val StandardEasing = MotionCurve.STANDARD
    val EmphasizedEasing = MotionCurve.EMPHASIZED
}

internal enum class MotionPreference {
    FULL,
    REDUCED,
    OFF,
}

/** Runtime policy shared by the animation engine. It also applies to newly started springs. */
internal object MotionRuntime {
    @Volatile
    var preference: MotionPreference = MotionPreference.FULL

    val durationScale: Float
        get() = when (preference) {
            MotionPreference.FULL -> 1f
            MotionPreference.REDUCED -> 0.55f
            MotionPreference.OFF -> 0f
        }
}

internal enum class MotionCurve {
    LINEAR,
    STANDARD,
    EMPHASIZED,
    DECELERATE,
}

internal enum class MotionKind {
    TWEEN,
    SPRING,
    INERTIA,
}

@Stable
internal data class MotionSpec(
    val durationMillis: Int,
    val delayMillis: Int = 0,
    val kind: MotionKind = MotionKind.TWEEN,
    val curve: MotionCurve = MotionCurve.STANDARD,
    val dampingRatio: Float = 1f,
    val stiffness: Float = 400f,
    val friction: Float = 7.5f,
)

internal fun motionTween(
    durationMillis: Int = MotionTokens.Standard,
    delayMillis: Int = 0,
    easing: MotionCurve = MotionTokens.StandardEasing,
): MotionSpec = MotionSpec(
    durationMillis = durationMillis,
    delayMillis = delayMillis,
    curve = easing,
)

/**
 * A physically solved, interruptible spring. Current velocity is carried into the new solve, so a
 * repeated press, a changed destination or a gesture reversal does not jump or restart from rest.
 */
@Composable
internal fun <T> motionSpring(
    dampingRatio: Float = 1f,
    stiffness: Float = MotionTokens.AppearStiffness,
): MotionSpec {
    val constrained = MotionRuntime.preference == MotionPreference.REDUCED
    val resolvedDamping = if (constrained) max(dampingRatio, 0.94f) else dampingRatio
    val resolvedStiffness = if (constrained) max(stiffness, 480f) else stiffness
    return remember(resolvedDamping, resolvedStiffness) {
        MotionSpec(
            durationMillis = springSettlingDurationMillis(resolvedDamping, resolvedStiffness),
            kind = MotionKind.SPRING,
            dampingRatio = resolvedDamping,
            stiffness = resolvedStiffness,
        )
    }
}

/** Exponential momentum curve available for gesture-driven surfaces and fling hand-off. */
internal fun motionInertia(
    durationMillis: Int = 420,
    friction: Float = 7.5f,
): MotionSpec = MotionSpec(
    durationMillis = durationMillis,
    kind = MotionKind.INERTIA,
    friction = friction,
)

private fun springSettlingDurationMillis(dampingRatio: Float, stiffness: Float): Int {
    val angularFrequency = sqrt(stiffness.coerceAtLeast(1f))
    val seconds = -ln(0.001f) / (dampingRatio.coerceAtLeast(0.2f) * angularFrequency)
    return (seconds * 1_000f).toInt().coerceIn(170, 520)
}

private val LocalMotionEngine = compositionLocalOf<MotionEngineController?> { null }

/**
 * One AndroidX-backed controller and one frame driver per composition. It sleeps when no tween is active,
 * avoiding the permanent 60 Hz loop used by many hand-written animation systems.
 */
@Composable
internal fun MotionEngineHost(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val applicationContext = context.applicationContext
    val controller = remember(applicationContext) { MotionEngineController(applicationContext) }
    LaunchedEffect(controller) { controller.driveFrames() }
    DisposableEffect(controller) {
        val resolver = applicationContext.contentResolver
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                controller.updateSystemScale(readAnimatorDurationScale(applicationContext))
            }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer); controller.cancelAll() }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalMotionEngine provides controller) {
        content()
    }
}

@Stable
internal class MotionValue internal constructor(
    initialValue: Float,
    private val controller: MotionEngineController,
    private val onUpdate: ((Float) -> Unit)? = null,
) : State<Float> {
    private val mutableValue = mutableFloatStateOf(initialValue)
    internal var velocity: Float by mutableFloatStateOf(0f)

    override val value: Float
        get() = mutableValue.floatValue

    internal fun update(next: Float, deltaSeconds: Float) {
        if (deltaSeconds > 0f) velocity = (next - mutableValue.floatValue) / deltaSeconds
        mutableValue.floatValue = next
        onUpdate?.invoke(next)
    }

    fun snapTo(target: Float) {
        controller.cancel(this)
        velocity = 0f
        mutableValue.floatValue = target
        onUpdate?.invoke(target)
    }

    /** Direct finger tracking, retaining a filtered velocity for release and lens deformation. */
    fun dragTo(target: Float, elapsedSeconds: Float) {
        if (!target.isFinite()) return
        controller.cancel(this)
        val dt = elapsedSeconds.takeIf { it.isFinite() }?.coerceIn(1f / 240f, 0.1f) ?: (1f / 60f)
        val measured = ((target - value) / dt).coerceIn(-12f, 12f)
        velocity += (measured - velocity) * (1f - exp(-dt / 0.04f))
        update(target, 0f)
    }

    fun releaseDrag(idleSeconds: Float) {
        velocity *= exp(-idleSeconds.coerceIn(0f, 1f) / 0.06f)
    }

    suspend fun animateTo(target: Float, spec: MotionSpec) {
        controller.animate(this, target, spec)
    }

    /** UI events retarget synchronously, before recomposition, without queued coroutine jobs. */
    fun retargetTo(target: Float, spec: MotionSpec) = controller.retarget(this, target, spec)

    fun cancel() = controller.cancel(this)
}

@Composable
internal fun rememberMotionValue(
    initialValue: Float,
    restartKey: Any? = Unit,
): MotionValue {
    val controller = checkNotNull(LocalMotionEngine.current) {
        "Motion values must be hosted inside MotionEngineHost"
    }
    val value = remember(controller, restartKey) { MotionValue(initialValue, controller) }
    DisposableEffect(value) {
        onDispose(value::cancel)
    }
    return value
}

@Composable
internal fun rememberMotionFloatAsState(
    targetValue: Float,
    animationSpec: MotionSpec = motionTween(),
    initialValue: Float = targetValue,
    restartKey: Any? = Unit,
): State<Float> {
    val motionValue = rememberMotionValue(initialValue, restartKey)
    LaunchedEffect(motionValue, targetValue, animationSpec) {
        motionValue.animateTo(targetValue, animationSpec)
    }
    return motionValue
}

@Composable
internal fun rememberPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f,
): State<Float> {
    val isPressed by interactionSource.collectIsPressedAsState()
    val spec = motionSpring<Float>(dampingRatio = MotionTokens.PressDamping, stiffness = MotionTokens.PressStiffness)
    return rememberMotionFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spec,
        initialValue = 1f,
    )
}

@Composable
internal fun Modifier.motionPress(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f,
): Modifier {
    val scale = rememberPressScale(interactionSource, pressedScale)
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** Standalone bridge for the platform splash, before the main composition host exists. */
internal suspend fun runMotion(
    context: Context,
    from: Float,
    to: Float,
    spec: MotionSpec,
    onFrame: (Float) -> Unit,
) {
    val controller = MotionEngineController(context.applicationContext)
    val value = MotionValue(from, controller, onFrame)
    try {
        kotlinx.coroutines.coroutineScope {
            val driver = launch { controller.driveFrames() }
            value.animateTo(to, spec)
            driver.cancel()
        }
    } finally {
        controller.cancelAll()
    }
}

/** Latest target wins. AndroidX provides exact value/velocity; no tween pool or time clipping. */
internal class MotionEngineController(private var durationScale: Float = 1f) {
    constructor(context: Context) : this(readAnimatorDurationScale(context))

    private class Running(
        val animation: TargetBasedAnimation<Float, AnimationVector1D>,
        val continuation: CancellableContinuation<Unit>?,
        val spec: MotionSpec,
        val scale: Float,
        val delayNanos: Long,
        var elapsedNanos: Long = 0L,
        var firstFrameNanos: Long? = null,
    )
    private val pending = IdentityHashMap<MotionValue, Running>()
    private val wakeUp = Channel<Unit>(Channel.CONFLATED)

    internal fun updateSystemScale(next: Float) {
        durationScale = next.takeIf { it.isFinite() }?.coerceIn(0f, 10f) ?: 1f
        if (durationScale == 0f) {
            val active = pending.entries.map { it.key to it.value }
            pending.clear()
            active.forEach { (value, running) ->
                value.snapTo(running.animation.targetValue)
                if (running.continuation?.isActive == true) running.continuation.resume(Unit)
            }
        }
    }

    suspend fun animate(value: MotionValue, target: Float, spec: MotionSpec) {
        suspendCancellableCoroutine<Unit> { continuation ->
            start(value, target, spec, continuation)
        }
    }

    fun retarget(value: MotionValue, target: Float, spec: MotionSpec) {
        val current = pending[value]
        // A repeated tap must not restart an already-correct spring's clock.
        if (current?.animation?.targetValue == target && current.spec == spec) return
        start(value, target, spec, null)
    }

    private fun start(
        value: MotionValue,
        target: Float,
        spec: MotionSpec,
        continuation: CancellableContinuation<Unit>?,
    ) {
        if (continuation?.isActive == false) return
        cancel(value)
        val scale = durationScale * MotionRuntime.durationScale
        if (scale <= 0f || spec.durationMillis <= 0 ||
            (abs(target - value.value) < 0.0001f && abs(value.velocity) < 0.001f)) {
            value.snapTo(target)
            continuation?.resume(Unit)
            return
        }
        val animation = TargetBasedAnimation(
            animationSpec = spec.androidXSpec(),
            typeConverter = Float.VectorConverter,
            initialValue = value.value,
            targetValue = target,
            initialVelocityVector = AnimationVector1D(value.velocity * scale),
        )
        val running = Running(animation, continuation, spec, scale, spec.delayMillis * 1_000_000L)
        pending[value] = running
        continuation?.invokeOnCancellation {
            if (pending[value] === running) pending.remove(value)
        }
        wakeUp.trySend(Unit)
    }

    fun cancel(value: MotionValue) {
        pending.remove(value)?.continuation?.cancel()
    }

    fun cancelAll() {
        val running = pending.values.toList()
        pending.clear()
        running.forEach { it.continuation?.cancel() }
        wakeUp.close()
    }

    suspend fun driveFrames() {
        while (currentCoroutineContext().isActive) {
            wakeUp.receiveCatching().getOrNull() ?: return
            while (pending.isNotEmpty()) {
                withFrameNanos(::advanceToFrame)
            }
        }
    }

    /** Each replacement starts on its first displayed frame, never on its predecessor's clock. */
    internal fun advanceToFrame(frameNanos: Long) {
        renderFrame { running ->
            val first = running.firstFrameNanos ?: frameNanos.also { running.firstFrameNanos = it }
            ((frameNanos - first).coerceAtLeast(0L) / running.scale.toDouble()).toLong()
        }
    }

    // Deterministic delta-time bridge for physics unit tests; runtime uses absolute frame time.
    internal fun advanceFrame(deltaSeconds: Float) {
        if (!deltaSeconds.isFinite() || deltaSeconds <= 0f) return
        renderFrame { running ->
            running.elapsedNanos + (deltaSeconds * 1_000_000_000.0 / running.scale).toLong()
        }
    }

    private inline fun renderFrame(crossinline elapsed: (Running) -> Long) {
        var completed: MutableList<CancellableContinuation<Unit>>? = null
        // Publish position and velocity together. Glass and optical mask cannot see half a frame.
        Snapshot.withMutableSnapshot {
        val iterator = pending.entries.iterator()
        while (iterator.hasNext()) {
            val (value, running) = iterator.next()
            running.elapsedNanos = elapsed(running)
            val playTime = (running.elapsedNanos - running.delayNanos).coerceAtLeast(0L)
            val animation = running.animation
            value.update(animation.getValueFromNanos(playTime), 0f)
            value.velocity = animation.getVelocityVectorFromNanos(playTime).value / running.scale
            if (animation.isFinishedFromNanos(playTime)) {
                iterator.remove()
                value.velocity = 0f
                running.continuation?.let { continuation ->
                    val completions = completed ?: mutableListOf<CancellableContinuation<Unit>>().also { completed = it }
                    completions.add(continuation)
                }
            }
        }
        }
        // Resuming can start another animation immediately; do it outside map iteration.
        completed?.forEach { if (it.isActive) it.resume(Unit) }
    }
}

private fun MotionSpec.androidXSpec(): AnimationSpec<Float> = when (kind) {
    MotionKind.SPRING -> spring(
        dampingRatio = dampingRatio,
        stiffness = stiffness,
        visibilityThreshold = 0.001f,
    )
    else -> tween(
        durationMillis = durationMillis,
        easing = if (kind == MotionKind.INERTIA) {
            val decay = friction.coerceIn(0.5f, 20f)
            Easing { (1f - exp(-decay * it)) / (1f - exp(-decay)) }
        } else when (curve) {
            MotionCurve.LINEAR -> LinearEasing
            MotionCurve.STANDARD -> CubicBezierEasing(0.2f, 0f, 0f, 1f)
            MotionCurve.EMPHASIZED -> CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
            MotionCurve.DECELERATE -> CubicBezierEasing(0f, 0f, 0.2f, 1f)
        },
    )
}

/** Tests the same AndroidX specs used at runtime, normalized to their actual settling time. */
internal fun evaluateMotionSpecForTest(spec: MotionSpec, progress: Float): Float {
    val animation = TargetBasedAnimation(spec.androidXSpec(), Float.VectorConverter, 0f, 1f)
    return animation.getValueFromNanos((animation.durationNanos * progress.coerceIn(0f, 1f)).toLong())
}

private fun readAnimatorDurationScale(context: Context): Float = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ).coerceIn(0f, 10f)
}.getOrDefault(1f)
