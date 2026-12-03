package com.young.developtools.viewmodel

/**
 * Decides when the live scanner takes a full-resolution still: after
 * [triggerFrames] consecutive analysis frames found a sharp card, one capture
 * at a time, and not again until [cooldownMs] after the previous one
 * finished. A request the camera never answers (the preview was unbound
 * meanwhile) expires after [requestTimeoutMs] so scanning cannot stall.
 *
 * Called from the analysis coroutine and the still's recognition coroutine,
 * hence synchronized.
 */
internal class StillCaptureGate(
    private val triggerFrames: Int = 2,
    private val cooldownMs: Long = 2_500,
    private val requestTimeoutMs: Long = 6_000,
) {
    private var cardFrames = 0
    private var inFlight = false
    private var answered = false
    private var requestedAt = 0L
    private var finishedAt: Long? = null

    /** Records one analysed frame; true when it should trigger a capture now. */
    @Synchronized
    fun onFrame(cardFound: Boolean, sharp: Boolean, now: Long): Boolean {
        if (inFlight && !answered && now - requestedAt > requestTimeoutMs) finish(now)
        cardFrames = if (cardFound && sharp) cardFrames + 1 else 0
        if (inFlight || cardFrames < triggerFrames) return false
        val last = finishedAt
        if (last != null && now - last < cooldownMs) return false
        inFlight = true
        answered = false
        requestedAt = now
        cardFrames = 0
        return true
    }

    /** The camera delivered the still (or reported failure); recognition may still run. */
    @Synchronized
    fun onAnswered() {
        answered = true
    }

    /** The still was read (or dropped); the cooldown starts now. */
    @Synchronized
    fun finish(now: Long) {
        inFlight = false
        answered = false
        finishedAt = now
        cardFrames = 0
    }

    /** A still was requested and has not finished (expired requests included). */
    val isInFlight: Boolean
        @Synchronized get() = inFlight

    @Synchronized
    fun reset() {
        cardFrames = 0
        inFlight = false
        answered = false
        finishedAt = null
    }
}
