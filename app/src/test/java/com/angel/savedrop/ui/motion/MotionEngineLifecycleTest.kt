package com.angel.savedrop.ui.motion

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class MotionEngineLifecycleTest {
    @Test fun fingerMotionRetainsVelocityForRelease() = runBlocking {
        val engine = MotionEngineController()
        val value = MotionValue(0f, engine)
        repeat(6) { value.dragTo(value.value + 0.08f, 0.016f) }
        assertTrue(value.velocity > 1f)
        val velocity = value.velocity
        value.releaseDrag(0.016f)
        assertTrue(value.velocity > 0f && value.velocity < velocity)
        val released = launch(start = CoroutineStart.UNDISPATCHED) {
            value.animateTo(1f, MotionSpec(300, kind = MotionKind.SPRING, dampingRatio = 0.74f, stiffness = 620f))
        }
        repeat(90) { engine.advanceFrame(0.016f) }
        yield()
        assertTrue(released.isCompleted)
        assertEquals(1f, value.value, 0.001f)
        engine.cancelAll()
    }

    @Test fun holdingBeforeReleaseDoesNotKeepOldFlingVelocity() {
        val engine = MotionEngineController()
        val value = MotionValue(0f, engine)
        value.dragTo(0.2f, 0.016f)
        value.releaseDrag(1f)
        assertEquals(0f, value.velocity, 0.001f)
        value.dragTo(Float.NaN, 0f)
        assertEquals(0.2f, value.value, 0f)
        engine.cancelAll()
    }

    @Test fun delayedFrameUsesElapsedTimeWithoutSlowMotion() = runBlocking {
        val engine = MotionEngineController()
        val value = MotionValue(0f, engine)
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            value.animateTo(1f, motionTween(durationMillis = 170))
        }
        engine.advanceFrame(0.20f)
        yield()
        assertTrue(job.isCompleted)
        assertEquals(1f, value.value, 0f)
        engine.cancelAll()
    }

    @Test fun interruptedSpringKeepsPositionAndVelocity() = runBlocking {
        val engine = MotionEngineController()
        val value = MotionValue(0f, engine)
        val spec = MotionSpec(300, kind = MotionKind.SPRING, dampingRatio = 0.68f, stiffness = 750f)
        launch(start = CoroutineStart.UNDISPATCHED) { value.animateTo(2f, spec) }
        repeat(5) { engine.advanceFrame(0.016f) }
        val position = value.value
        val velocity = value.velocity
        val latest = launch(start = CoroutineStart.UNDISPATCHED) { value.animateTo(0f, spec) }
        assertEquals(position, value.value, 0f)
        assertEquals(velocity, value.velocity, 0f)
        repeat(90) { engine.advanceFrame(0.016f) }
        yield()
        assertTrue(latest.isCompleted)
        assertEquals(0f, value.value, 0.0001f)
        engine.cancelAll()
    }

    @Test fun replacementSettlesAndCancelsPreviousAwaiter() = runBlocking {
        val engine = MotionEngineController()
        val value = MotionValue(0f, engine)
        val first = launch(start = CoroutineStart.UNDISPATCHED) { value.animateTo(1f, motionTween()) }
        repeat(4) { engine.advanceFrame(0.016f) }
        val second = launch(start = CoroutineStart.UNDISPATCHED) { value.animateTo(2f, motionTween()) }
        repeat(40) { engine.advanceFrame(0.016f) }
        yield()
        assertTrue(first.isCancelled)
        assertTrue(second.isCompleted)
        assertEquals(2f, value.value, 0.0001f)
        engine.cancelAll()
    }

    @Test fun snapAndDisposeReleaseAwaiters() = runBlocking {
        val engine = MotionEngineController()
        val value = MotionValue(0f, engine)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { value.animateTo(1f, motionTween()) }
        value.snapTo(0.5f)
        yield()
        assertTrue(job.isCancelled)
        assertEquals(0.5f, value.value, 0f)
        val another = launch(start = CoroutineStart.UNDISPATCHED) { value.animateTo(2f, motionTween()) }
        engine.cancelAll()
        yield()
        assertTrue(another.isCancelled)
    }

    @Test fun rapidNavigationAlwaysReachesLatestDestination() = runBlocking {
        val engine = MotionEngineController()
        val value = MotionValue(0f, engine)
        val jobs = (0..60).map { index ->
            launch(start = CoroutineStart.UNDISPATCHED) {
                value.animateTo((index % 3).toFloat(), MotionSpec(280,
                    kind = MotionKind.SPRING, dampingRatio = 0.82f, stiffness = 850f))
            }.also { engine.advanceFrame(0.016f) }
        }
        repeat(60) { engine.advanceFrame(0.016f) }
        yield()
        assertTrue(jobs.all { it.isCompleted })
        assertEquals(0f, value.value, 0.0001f)
        engine.cancelAll()
    }

    @Test fun disabledEngineSnapsWithoutFrameDriver() = runBlocking {
        val engine = MotionEngineController(0f)
        val value = MotionValue(0f, engine)
        value.animateTo(2f, motionTween())
        assertEquals(2f, value.value, 0f)
        engine.cancelAll()
    }
}
