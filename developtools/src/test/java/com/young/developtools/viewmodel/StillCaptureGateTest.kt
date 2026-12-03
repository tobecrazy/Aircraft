package com.young.developtools.viewmodel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StillCaptureGateTest {

    private val gate = StillCaptureGate(triggerFrames = 2, cooldownMs = 2_500, requestTimeoutMs = 6_000)

    @Test
    fun `two consecutive sharp card frames trigger one capture`() {
        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 0))
        assertTrue(gate.onFrame(cardFound = true, sharp = true, now = 180))
        // In flight: further card frames do not request a second still.
        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 360))
        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 540))
    }

    @Test
    fun `a missed or blurry frame restarts the count`() {
        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 0))
        assertFalse(gate.onFrame(cardFound = false, sharp = true, now = 180))
        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 360))
        assertFalse(gate.onFrame(cardFound = true, sharp = false, now = 540))
        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 720))
        assertTrue(gate.onFrame(cardFound = true, sharp = true, now = 900))
    }

    @Test
    fun `the next capture waits for the cooldown after the previous one finished`() {
        gate.onFrame(cardFound = true, sharp = true, now = 0)
        assertTrue(gate.onFrame(cardFound = true, sharp = true, now = 180))
        gate.onAnswered()
        gate.finish(now = 1_000)

        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 1_200))
        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 3_000))
        assertTrue(gate.onFrame(cardFound = true, sharp = true, now = 3_600))
    }

    @Test
    fun `an unanswered request expires so scanning cannot stall`() {
        gate.onFrame(cardFound = true, sharp = true, now = 0)
        assertTrue(gate.onFrame(cardFound = true, sharp = true, now = 180))

        assertTrue(gate.isInFlight)
        // Expired at 7 000, then the cooldown runs from there.
        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 7_000))
        assertFalse(gate.isInFlight)
        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 7_200))
        assertTrue(gate.onFrame(cardFound = true, sharp = true, now = 9_600))
    }

    @Test
    fun `an answered still is never expired while it is being read`() {
        gate.onFrame(cardFound = true, sharp = true, now = 0)
        assertTrue(gate.onFrame(cardFound = true, sharp = true, now = 180))
        gate.onAnswered()

        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 20_000))
        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 20_200))
    }

    @Test
    fun `reset clears the cooldown and any request in flight`() {
        gate.onFrame(cardFound = true, sharp = true, now = 0)
        assertTrue(gate.onFrame(cardFound = true, sharp = true, now = 180))

        gate.reset()

        assertFalse(gate.onFrame(cardFound = true, sharp = true, now = 200))
        assertTrue(gate.onFrame(cardFound = true, sharp = true, now = 380))
    }
}
