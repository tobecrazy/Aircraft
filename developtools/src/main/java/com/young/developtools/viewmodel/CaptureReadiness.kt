package com.young.developtools.viewmodel

/**
 * Decides whether the current live frame is a good moment for the still:
 * the card has held still (its corners moved less than [maxDrift] of the
 * frame since the last frame) and is about as sharp as it has been while held
 * ([sharpnessRatio] of the recent peak), so the still is not taken mid-motion
 * or before focus settles. Sharpness is compared only within one hold of the
 * same card, so no absolute blur threshold has to fit every card and camera.
 *
 * Bank-card marks (UnionPay logo, chip) confirm the card at once; without
 * them (a back side, a card without either) the card must hold for
 * [unmarkedHoldFrames] frames first.
 *
 * Fed from the frame coroutine and reset from the still's, hence synchronized.
 */
internal class CaptureReadiness(
    private val maxDrift: Float = 0.02f,
    private val sharpnessRatio: Float = 0.85f,
    private val historySize: Int = 8,
    private val unmarkedHoldFrames: Int = 6,
) {
    private var lastCorners: FloatArray? = null
    private val recentSharpness = ArrayDeque<Float>()
    private var heldFrames = 0

    /**
     * Records one frame. [corners] are the card's corners as fractions of the
     * frame (x0, y0, ... x3, y3), or null when no card was located.
     */
    @Synchronized
    fun observe(corners: FloatArray?, sharpness: Float, marksFound: Boolean): Boolean {
        if (corners == null) {
            reset()
            return false
        }
        val previous = lastCorners
        lastCorners = corners
        if (previous == null || drift(previous, corners) > maxDrift) {
            // A new hold starts: earlier sharpness belongs to another position.
            heldFrames = 0
            recentSharpness.clear()
            recentSharpness.addLast(sharpness)
            return false
        }
        heldFrames++
        recentSharpness.addLast(sharpness)
        while (recentSharpness.size > historySize) recentSharpness.removeFirst()
        val peak = recentSharpness.max()
        val sharpEnough = sharpness >= peak * sharpnessRatio
        return sharpEnough && (marksFound || heldFrames >= unmarkedHoldFrames)
    }

    @Synchronized
    fun reset() {
        lastCorners = null
        recentSharpness.clear()
        heldFrames = 0
    }

    private fun drift(first: FloatArray, second: FloatArray): Float {
        var worst = 0f
        for (index in first.indices step 2) {
            val dx = first[index] - second[index]
            val dy = first[index + 1] - second[index + 1]
            worst = maxOf(worst, kotlin.math.hypot(dx, dy))
        }
        return worst
    }
}
