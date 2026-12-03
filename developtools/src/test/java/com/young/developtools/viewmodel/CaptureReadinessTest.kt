package com.young.developtools.viewmodel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureReadinessTest {

    private val readiness = CaptureReadiness(maxDrift = 0.02f, sharpnessRatio = 0.85f, unmarkedHoldFrames = 6)

    private fun corners(dx: Float = 0f) =
        floatArrayOf(0.3f + dx, 0.3f, 0.7f + dx, 0.3f, 0.7f + dx, 0.55f, 0.3f + dx, 0.55f)

    @Test
    fun `a marked card is ready once it has held still for a frame`() {
        assertFalse(readiness.observe(corners(), sharpness = 100f, marksFound = true))
        assertTrue(readiness.observe(corners(0.005f), sharpness = 100f, marksFound = true))
    }

    @Test
    fun `a moving card is never ready`() {
        assertFalse(readiness.observe(corners(), 100f, true))
        assertFalse(readiness.observe(corners(0.05f), 100f, true))
        assertFalse(readiness.observe(corners(0.10f), 100f, true))
    }

    @Test
    fun `a frame clearly blurrier than the hold's best is not ready`() {
        readiness.observe(corners(), 100f, true)
        assertTrue(readiness.observe(corners(), 120f, true))
        assertFalse(readiness.observe(corners(), 80f, true))
        assertTrue(readiness.observe(corners(), 115f, true))
    }

    @Test
    fun `without marks the card has to hold longer`() {
        assertFalse(readiness.observe(corners(), 100f, false))
        repeat(5) { assertFalse(readiness.observe(corners(), 100f, false)) }
        assertTrue(readiness.observe(corners(), 100f, false))
    }

    @Test
    fun `losing the card starts the hold again`() {
        readiness.observe(corners(), 100f, true)
        assertTrue(readiness.observe(corners(), 100f, true))

        assertFalse(readiness.observe(null, 0f, false))
        assertFalse(readiness.observe(corners(), 100f, true))
        assertTrue(readiness.observe(corners(), 100f, true))
    }
}
