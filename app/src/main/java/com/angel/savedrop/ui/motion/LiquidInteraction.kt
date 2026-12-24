package com.angel.savedrop.ui.motion

import kotlin.math.abs

internal data class MorphBounds(val left: Float, val top: Float, val right: Float, val bottom: Float)

internal fun menuMorphBounds(left: Float, top: Float, right: Float, bottom: Float,
    width: Float, height: Float, progress: Float, maxOvershoot: Float): MorphBounds {
    val p = progress.coerceIn(0f, 1f)
    val extra = ((progress - 1f).coerceAtLeast(0f) * 0.4f)
    val dx = (width * extra).coerceAtMost(maxOvershoot)
    val dy = (height * extra * 0.75f).coerceAtMost(maxOvershoot)
    val anchorX = ((left + right) / 2f / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val anchorY = ((top + bottom) / 2f / height.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return MorphBounds(left * (1f - p) - dx * anchorX,
        top * (1f - p) - dy * anchorY,
        right + (width - right) * p + dx * (1f - anchorX),
        bottom + (height - bottom) * p + dy * (1f - anchorY))
}

internal fun menuMorphRadius(sourceHeight: Float, targetRadius: Float, progress: Float): Float =
    sourceHeight / 2f + (targetRadius - sourceHeight / 2f) * progress.coerceIn(0f, 1f)

/** Finger distance stays raw; only its presentation is resisted at the edge. */
internal fun resistedTabPosition(raw: Float, last: Float = 2f): Float {
    if (!raw.isFinite()) return 0f
    val bound = raw.coerceIn(0f, last)
    val excess = raw - bound
    return bound + excess * 0.28f / (1f + abs(excess) * 2.8f)
}

internal fun liquidInfluence(distance: Float): Float {
    val proximity = (1f - abs(distance) / 0.9f).coerceIn(0f, 1f)
    return proximity * proximity * (3f - 2f * proximity)
}
