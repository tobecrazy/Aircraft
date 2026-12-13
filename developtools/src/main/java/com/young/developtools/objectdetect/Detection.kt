package com.young.developtools.objectdetect

/**
 * One detected object in normalized, upright frame coordinates.
 *
 * Edges are fractions of the rotated camera frame in [0, 1]; (0, 0) is the
 * top-left corner the user sees, so the overlay can draw without knowing the
 * frame resolution.
 */
data class Detection(
    val label: String,
    val classId: Int,
    val confidence: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}
