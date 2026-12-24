package com.angel.savedrop.ui.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import com.angel.savedrop.ui.convx.backdrop.internal.BackdropMapping
import org.junit.Assert.*
import org.junit.Test

class BackdropMappingTest {
    @Test fun dialogScreenOffsetMapsSourcePixelToExactSurfaceOrigin() {
        val matrix = Matrix()
        BackdropMapping(Offset(-72f, -540f), Offset(1f, 0f), Offset(0f, 1f)).writeTo(matrix)
        assertEquals(Offset.Zero, matrix.map(Offset(72f, 540f)))
    }

    @Test fun pressedThumbCompensatesNonUniformScaleWithoutMovingBackground() {
        val matrix = Matrix()
        BackdropMapping(Offset(-100f, -200f), Offset(0.8f, 0f), Offset(0f, 1.25f)).writeTo(matrix)
        assertEquals(Offset.Zero, matrix.map(Offset(125f, 160f)))
        assertEquals(Offset(8f, 12.5f), matrix.map(Offset(135f, 170f)))
    }

    @Test fun rotatedSurfaceKeepsBothBasisDirections() {
        val matrix = Matrix()
        BackdropMapping(Offset(10f, 20f), Offset(0f, -1f), Offset(1f, 0f)).writeTo(matrix)
        assertEquals(Offset(40f, 0f), matrix.map(Offset(20f, 30f)))
    }

    @Test fun geometryCacheDetectsScaleChangeEvenAtSameOrigin() {
        val first = BackdropMapping(Offset.Zero, Offset(1f, 0f), Offset(0f, 1f))
        assertNotEquals(first, first.copy(x = Offset(0.8f, 0f)))
    }
}
