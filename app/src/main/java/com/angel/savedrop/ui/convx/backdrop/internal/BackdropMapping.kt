package com.angel.savedrop.ui.convx.backdrop.internal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.layout.LayoutCoordinates

/** Source pixels -> lens-local pixels, including ancestors and separate popup/dialog windows. */
internal data class BackdropMapping(val origin: Offset, val x: Offset, val y: Offset) {
    fun writeTo(matrix: Matrix) {
        matrix.reset()
        matrix[0, 0] = x.x
        matrix[0, 1] = x.y
        matrix[1, 0] = y.x
        matrix[1, 1] = y.y
        matrix[3, 0] = origin.x
        matrix[3, 1] = origin.y
    }
}

internal fun backdropMapping(source: LayoutCoordinates, target: LayoutCoordinates): BackdropMapping? {
    if (!source.isAttached || !target.isAttached) return null
    // Screen space is shared by Android windows; window-local origins are not.
    val origin = target.screenToLocal(source.localToScreen(Offset.Zero))
    val x = target.screenToLocal(source.localToScreen(Offset(128f, 0f)))
    val y = target.screenToLocal(source.localToScreen(Offset(0f, 128f)))
    if (!origin.x.isFinite() || !origin.y.isFinite() || !x.x.isFinite() || !x.y.isFinite() ||
        !y.x.isFinite() || !y.y.isFinite()) return null
    return BackdropMapping(origin, (x - origin) / 128f, (y - origin) / 128f)
}
