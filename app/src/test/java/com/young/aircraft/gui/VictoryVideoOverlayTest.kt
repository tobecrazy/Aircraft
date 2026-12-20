package com.young.aircraft.gui

import org.junit.Assert.assertEquals
import org.junit.Test

class VictoryVideoOverlayTest {

    private val videoRatio = 9f / 16f

    @Test
    fun `fit size keeps the full video visible on a taller portrait screen`() {
        val (width, height) = fitVideoSize(1080f, 2400f, videoRatio)

        assertEquals(1080f, width, 0.01f)
        assertEquals(1920f, height, 0.01f)
    }

    @Test
    fun `fit size keeps full video visible on a wide screen`() {
        val (width, height) = fitVideoSize(1920f, 1080f, videoRatio)

        assertEquals(607.5f, width, 0.01f)
        assertEquals(1080f, height, 0.01f)
    }

    @Test
    fun `fit size keeps matching aspect ratio unchanged`() {
        val (width, height) = fitVideoSize(540f, 960f, videoRatio)

        assertEquals(540f, width, 0.01f)
        assertEquals(960f, height, 0.01f)
    }

    @Test
    fun `fit size returns zero for invalid bounds`() {
        assertEquals(0f to 0f, fitVideoSize(0f, 960f, videoRatio))
    }
}
