package com.young.aircraft.gui

import org.junit.Assert.assertEquals
import org.junit.Test

class VictoryVideoOverlayTest {

    private val videoRatio = 9f / 16f

    @Test
    fun `cover size fills a taller portrait screen and crops the sides`() {
        val (width, height) = coverVideoSize(1080f, 2400f, videoRatio)

        assertEquals(1350f, width, 0.01f)
        assertEquals(2400f, height, 0.01f)
    }

    @Test
    fun `cover size fills a wider screen and crops the top and bottom`() {
        val (width, height) = coverVideoSize(1920f, 1080f, videoRatio)

        assertEquals(1920f, width, 0.01f)
        assertEquals(3413.33f, height, 0.01f)
    }

    @Test
    fun `cover size keeps matching aspect ratio unchanged`() {
        val (width, height) = coverVideoSize(540f, 960f, videoRatio)

        assertEquals(540f, width, 0.01f)
        assertEquals(960f, height, 0.01f)
    }
}
