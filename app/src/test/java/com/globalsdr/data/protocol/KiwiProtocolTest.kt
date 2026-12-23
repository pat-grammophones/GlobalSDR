/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.DemodMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KiwiProtocolTest {
    @Test
    fun `cuts follow the requested bandwidth symmetrically`() {
        assertEquals(-1_200 to 1_200, KiwiProtocol.cuts(DemodMode.USB, 2_400))
        assertEquals(-6_250 to 6_250, KiwiProtocol.cuts(DemodMode.NFM, 12_500))
        assertEquals(-100_000 to 100_000, KiwiProtocol.cuts(DemodMode.WFM, 200_000))
        assertEquals(-1_500 to 1_500, KiwiProtocol.cuts(DemodMode.USB, 0))
        assertEquals(-500_000 to 500_000, KiwiProtocol.cuts(DemodMode.USB, 2_000_000))
    }

    @Test
    fun `tune command carries the symmetric cuts`() {
        val cmd = KiwiProtocol.tuneCommand(145_000_000L, DemodMode.USB, 2_400)
        assertTrue(cmd.contains("low_cut=-1200"))
        assertTrue(cmd.contains("high_cut=1200"))
    }
}