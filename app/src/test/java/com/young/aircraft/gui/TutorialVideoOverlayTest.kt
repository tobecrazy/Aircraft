package com.young.aircraft.gui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorialVideoOverlayTest {

    @Test
    fun `tutorial plays on first entry into level one`() {
        assertTrue(shouldShowTutorialVideo(startLevel = 1, tutorialShown = false))
    }

    @Test
    fun `tutorial stays hidden once it has been shown`() {
        assertFalse(shouldShowTutorialVideo(startLevel = 1, tutorialShown = true))
    }

    @Test
    fun `tutorial does not play on later levels`() {
        assertFalse(shouldShowTutorialVideo(startLevel = 2, tutorialShown = false))
    }
}
