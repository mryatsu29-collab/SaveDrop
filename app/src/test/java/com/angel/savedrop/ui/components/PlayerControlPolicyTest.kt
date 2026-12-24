package com.angel.savedrop.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerControlPolicyTest {
    @Test
    fun playingVideoCanHideControlsUntilTheNextInteraction() {
        assertFalse(
            shouldDisplayPlayerControls(
                controlsRequested = false,
                hasError = false,
                isBuffering = false,
            ),
        )
        assertTrue(
            shouldDisplayPlayerControls(
                controlsRequested = true,
                hasError = false,
                isBuffering = false,
            ),
        )
    }

    @Test
    fun bufferingAndErrorStatesAlwaysExposeControls() {
        assertTrue(shouldDisplayPlayerControls(false, true, false))
        assertTrue(shouldDisplayPlayerControls(false, false, true))
    }

    @Test
    fun pausedControlsCanBeHiddenManually() {
        assertFalse(shouldDisplayPlayerControls(false, false, false))
    }
}
