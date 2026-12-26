package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrequencyInputTest {
    private val vhf = frequencyRangeFor(com.globalsdr.domain.model.Band.VHF)

    @Test
    fun formatsMHzWithoutTrailingZeros() {
        assertEquals("94.997", formatMHz(94_997_000L))
        assertEquals("145.5", formatMHz(145_500_000L))
        assertEquals("0.000001", formatMHz(1L))
    }

    @Test
    fun parsesMHzExamples() {
        assertEquals(94_997_000L, (parseMHz("94.997", vhf) as FrequencyParseResult.Ok).hz)
        assertEquals(145_500_000L, (parseMHz("145.500", vhf) as FrequencyParseResult.Ok).hz)
        assertEquals(94_997_000L, (parseMHz(" 94.997 ", vhf) as FrequencyParseResult.Ok).hz)
    }

    @Test
    fun rejectsEmptyGarbageZeroAndNegative() {
        assertTrue(parseMHz("", vhf) is FrequencyParseResult.Invalid)
        assertTrue(parseMHz("abc", vhf) is FrequencyParseResult.Invalid)
        assertTrue(parseMHz("0", vhf) is FrequencyParseResult.Invalid)
        assertTrue(parseMHz("-100", vhf) is FrequencyParseResult.Invalid)
        assertTrue(parseMHz("1e20", vhf) is FrequencyParseResult.Invalid)
    }

    @Test
    fun rejectsOutsideBandRange() {
        assertTrue(parseMHz("300.001", vhf) is FrequencyParseResult.Invalid)
        assertTrue(parseMHz("29.999", vhf) is FrequencyParseResult.Invalid)
    }

    @Test
    fun rangeHelpUsesBand() {
        assertEquals(30_000_000L, frequencyRangeFor(com.globalsdr.domain.model.Band.VHF).minHz)
        assertEquals(87_500_000L, frequencyRangeFor(com.globalsdr.domain.model.Band.FM).minHz)
    }
}
class ParseFrequencyInputTest {
    private val vhf = frequencyRangeFor(com.globalsdr.domain.model.Band.VHF)

    @Test
    fun plainNumberIsMHz() {
        assertEquals(145_500_000L, (parseFrequencyInput("145.5", vhf) as FrequencyParseResult.Ok).hz)
    }

    @Test
    fun suffixIsHonoured() {
        assertEquals(89_100_000L, (parseFrequencyInput("89100 kHz", vhf) as FrequencyParseResult.Ok).hz)
        assertEquals(145_500_000L, (parseFrequencyInput("145500000 Hz", vhf) as FrequencyParseResult.Ok).hz)
        assertEquals(145_500_000L, (parseFrequencyInput("145.5 MHz", vhf) as FrequencyParseResult.Ok).hz)
    }

    @Test
    fun rejectsBadSuffixAndRange() {
        assertTrue(parseFrequencyInput("abc kHz", vhf) is FrequencyParseResult.Invalid)
        assertTrue(parseFrequencyInput("300.001 MHz", vhf) is FrequencyParseResult.Invalid)
        assertTrue(parseFrequencyInput("0 Hz", vhf) is FrequencyParseResult.Invalid)
    }
}
