package com.globalsdr.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioServiceStartPolicyTest {
    @Test
    fun resumesRunningService() {
        assertEquals(AudioStartAction.RESUME, AudioServiceStartPolicy.decide(true, false, true))
    }

    @Test
    fun startsWhenForegroundAndConnected() {
        assertEquals(AudioStartAction.START, AudioServiceStartPolicy.decide(false, true, true))
    }

    @Test
    fun waitsWhenBackgroundAndConnected() {
        assertEquals(AudioStartAction.WAIT, AudioServiceStartPolicy.decide(false, false, true))
    }

    @Test
    fun waitsWithoutConnection() {
        assertEquals(AudioStartAction.WAIT, AudioServiceStartPolicy.decide(false, true, false))
    }
}