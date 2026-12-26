package com.globalsdr.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModeSupportTest {
    private val owxr = SdrProtocol.OPENWEBRX
    private val kiwi = SdrProtocol.KIWI

    @Test
    fun oWrxReportsAnalogAndExtraModes() {
        val report = setOf("am", "lsb", "usb", "cw", "nfm", "fm", "wfm", "sam", "bcfm", "iq", "dmr", "dstar", "nxdn", "ysf", "p25", "dab", "hdr")
        assertEquals(7, ModeSupport.analogModes(report, owxr).size)
        assertEquals(10, ModeSupport.extraModes(report, owxr).size)
        assertTrue(ModeSupport.supports(DemodMode.DMR, report, owxr))
        assertTrue(ModeSupport.supports(DemodMode.HDR, report, owxr))
    }

    @Test
    fun unsupportedExtrasAreListedNotOffered() {
        val report = setOf("am", "usb", "lsb", "cw")
        val unsupported = ModeSupport.unsupportedExtras(report, owxr)
        assertEquals(10, unsupported.size)
        assertFalse(ModeSupport.supports(DemodMode.SAM, report, owxr))
        assertTrue(unsupported.contains(DemodMode.SAM))
    }

    @Test
    fun kiwiOnlyOffersItsAnalogModes() {
        val report = emptySet<String>()
        val analog = ModeSupport.analogModes(report, kiwi)
        assertEquals(6, analog.size)
        assertFalse(analog.contains(DemodMode.WFM))
        assertFalse(ModeSupport.supports(DemodMode.DMR, report, kiwi))
        // A Kiwi server that somehow reports a mode still gets the fixed Kiwi set.
        assertFalse(ModeSupport.supports(DemodMode.SAM, setOf("sam"), kiwi))
    }

    @Test
    fun emptyReportOnOWrxStillAllowsAnalogButNotExtras() {
        val analog = ModeSupport.analogModes(emptySet(), owxr)
        assertEquals(7, analog.size)
        assertTrue(ModeSupport.extraModes(emptySet(), owxr).isEmpty())
    }

    @Test
    fun decodersAreOnlyReportedOnes() {
        val report = setOf("adsb", "ft8", "aprs")
        assertEquals(listOf("ADS-B"), ModeSupport.unsupportedDecoders(report))
        assertTrue(ModeSupport.decoderSupported("ADS-B", report))
        assertFalse(ModeSupport.decoderSupported("HFDL", report))
    }

    @Test
    fun normalizationHandlesDisplayNames() {
        assertEquals("d-star", ModeSupport.normalize("D-STAR"))
        assertEquals("dstar", ModeSupport.normalize("DSTAR"))
        assertEquals("bcfm", ModeSupport.normalize(" BCFM "))
        assertFalse(ModeSupport.decoderSupported("ADS-B", setOf("hfdl")))
    }
}