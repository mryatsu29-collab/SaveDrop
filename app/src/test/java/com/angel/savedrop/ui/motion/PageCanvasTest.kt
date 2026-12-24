package com.angel.savedrop.ui.motion

import org.junit.Assert.*
import org.junit.Test

class PageCanvasTest {
    @Test fun adjacentPagesShareExactlyOneEdgeAtEveryCameraPosition() {
        for (width in listOf(360f, 411f, 1220f)) {
            repeat(241) { step ->
                val camera = step / 120f
                val left = pageCanvasOffset(0, camera, width, 3)
                val middle = pageCanvasOffset(1, camera, width, 3)
                val right = pageCanvasOffset(2, camera, width, 3)
                assertEquals(left + width, middle, 0.001f)
                assertEquals(middle + width, right, 0.001f)
            }
        }
    }

    @Test fun outerEdgesNeverExposeEmptyCanvasEvenWithResidualVelocity() {
        assertEquals(0f, pageCanvasOffset(0, -0.05f, 411f, 3), 0f)
        assertEquals(0f, pageCanvasOffset(2, 2.05f, 411f, 3), 0f)
    }

    @Test fun rapidRetargetingPreservesCameraPositionAndReachesLastPage() {
        val engine = MotionEngineController()
        val camera = MotionValue(0f, engine)
        for (target in listOf(1f, 0f, 1f, 0f, 2f, 1f, 0f)) {
            val before = camera.value
            camera.retargetTo(target, PageCameraSpec)
            assertEquals(before, camera.value, 0f)
            repeat(4) { engine.advanceFrame(1f / 120f) }
        }
        repeat(180) { engine.advanceFrame(1f / 120f) }
        assertEquals(0f, camera.value, 0.001f)
        engine.cancelAll()
    }

    @Test fun disabledMotionArrivesImmediately() {
        val engine = MotionEngineController(0f)
        val camera = MotionValue(0f, engine)
        camera.retargetTo(2f, PageCameraSpec)
        assertEquals(2f, camera.value, 0f)
        engine.cancelAll()
    }
}
