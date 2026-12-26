package com.globalsdr.data.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiverSettingsCodecTest {

    @Test
    fun bandwidthAndModeRoundTrip() {
        val original = ReceiverRepository.ReceiverSettings(
            volume = 0.7f,
            squelch = -80,
            zoomCenterHz = 95_000_000L,
            zoomSpanHz = 2_000_000L,
            waterfallMinDb = -90f,
            waterfallMaxDb = -30f,
            spectrumEnabled = false,
            bandwidthHz = 6000,
            bandwidthMode = "NFM",
        )
        val decoded = ReceiverSettingsCodec.decode(ReceiverSettingsCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun missingOrInvalidJsonFallsBackToDefaults() {
        assertEquals(ReceiverRepository.ReceiverSettings(), ReceiverSettingsCodec.decode(null))
        assertEquals(ReceiverRepository.ReceiverSettings(), ReceiverSettingsCodec.decode("{}"))
        assertEquals(ReceiverRepository.ReceiverSettings(), ReceiverSettingsCodec.decode("not json"))
    }

    @Test
    fun nonPositiveBandwidthIsDropped() {
        val decoded = ReceiverSettingsCodec.decode(
            """{"bandwidthHz":0,"bandwidthMode":"NFM"}""",
        )
        assertNull(decoded.bandwidthHz)
        assertEquals("NFM", decoded.bandwidthMode)
    }

    @Test
    fun invertedWaterfallWindowIsRepaired() {
        val decoded = ReceiverSettingsCodec.decode(
            """{"waterfallMinDb":-30,"waterfallMaxDb":-60}""",
        )
        assertEquals(-30f, decoded.waterfallMinDb, 0f)
        assertEquals(-20f, decoded.waterfallMaxDb, 0f)
    }
}