/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.receiver

import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ShareLinkParserTest {
    @Test
    fun parsesCommaFragment() {
        val target = ShareLinkParser.parse("http://62.194.22.38:8073/#freq=89000000,mod=wfm,sql=-150")
        assertNotNull(target)
        assertEquals("62.194.22.38", target!!.host)
        assertEquals(8073, target.port)
        assertEquals(SdrProtocol.OPENWEBRX, target.protocol)
        assertEquals(89_000_000L, target.frequencyHz)
        assertEquals(DemodMode.WFM, target.mode)
        assertEquals(-150, target.squelch)
    }

    @Test
    fun parsesAmpersandFragmentAndDefaults() {
        val target = ShareLinkParser.parse("https://host.example.org:8443/#freq=12345678&mod=usb&sql=0")
        assertNotNull(target)
        assertEquals("host.example.org", target!!.host)
        assertEquals(8443, target.port)
        assertEquals("https", target.scheme)
        assertEquals(SdrProtocol.OPENWEBRX, target.protocol)
        assertEquals(12_345_678L, target.frequencyHz)
        assertEquals(DemodMode.USB, target.mode)
        assertEquals(0, target.squelch)
    }

    @Test
    fun worksWithoutScheme() {
        val target = ShareLinkParser.parse("62.194.22.38:8073/#freq=1000000,mod=am")
        assertNotNull(target)
        assertEquals("62.194.22.38", target!!.host)
        assertEquals("http", target.scheme)
        assertEquals(1_000_000L, target.frequencyHz)
        assertEquals(DemodMode.AM, target.mode)
    }

    @Test
    fun detectsKiwiHost() {
        val target = ShareLinkParser.parse("http://kiwisdr.example.org:8073/#freq=7000000,mod=nfm")
        assertNotNull(target)
        assertEquals(SdrProtocol.KIWI, target!!.protocol)
    }

    @Test
    fun returnsNullWithoutHost() {
        assertNull(ShareLinkParser.parse(""))
        assertNull(ShareLinkParser.parse("http://"))
    }
}
