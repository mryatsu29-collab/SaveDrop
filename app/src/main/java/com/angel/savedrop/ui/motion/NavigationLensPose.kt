package com.angel.savedrop.ui.motion

import kotlin.math.abs

/** Shared by the glass layer and its optical mask; preserves the 4.4.0 drag physics. */
internal data class NavigationLensPose(val position: Float, val pivot: Float,
    val scaleX: Float, val scaleY: Float, val rotation: Float)

internal fun navigationLensPose(position: Float, velocity: Float, pressure: Float, elastic: Boolean): NavigationLensPose {
    val growth = if (elastic) pressure.coerceIn(-0.08f, 1.10f) else 0f
    val flow = if (elastic) (velocity / 12f).coerceIn(-1f, 1f) else 0f
    val stretch = abs(flow) * 0.16f
    val edge = if (elastic) (abs(position - position.coerceIn(0f, 2f)) / 0.10f).coerceIn(0f, 1f) else 0f
    return NavigationLensPose(position.coerceIn(-0.12f, 2.12f),
        0.18f + 0.64f * (position / 2f).coerceIn(0f, 1f),
        1f + growth * 0.24f + stretch - edge * 0.08f,
        1f + growth * 0.34f - stretch * 0.50f + edge * 0.08f, -flow * 2.5f)
}
