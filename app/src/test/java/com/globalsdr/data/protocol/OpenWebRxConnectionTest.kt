/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenWebRxConnectionTest {
    @Test
    fun `connection message serializes frequency mode and bandwidth`() {
        val json = OpenWebRxProtocol.connectionJson(16_000_000L, com.globalsdr.domain.model.DemodMode.USB, 3_000)
        val root = JSONObject(json)
        assertEquals("connection", root.getString("type"))
        val params = root.getJSONObject("params")
        assertEquals(16_000_000L, params.getLong("frequency"))
        assertEquals("usb", params.getString("modulation"))
        assertEquals(3_000, params.getInt("bandwidth"))
    }

    @Test
    fun `connection properties request 48 kHz audio regardless of samp_rate`() {
        val params = JSONObject(OpenWebRxProtocol.connectionPropertiesJson()).getJSONObject("params")
        assertEquals(48_000, params.getInt("output_rate"))
        assertEquals(48_000, params.getInt("hd_output_rate"))
    }

    @Test
    fun `dsp control includes cuts and offset`() {
        val json = OpenWebRxProtocol.dspcontrolJson(123_000, com.globalsdr.domain.model.DemodMode.USB, 150, 2700, null)
        val root = JSONObject(json)
        assertEquals("dspcontrol", root.getString("type"))
        val params = root.getJSONObject("params")
        assertEquals(123_000, params.getInt("offset_freq"))
        assertEquals("usb", params.getString("mod"))
        assertEquals(150, params.getInt("low_cut"))
        assertEquals(2700, params.getInt("high_cut"))
        assertTrue(root.toString().contains("start").not())
    }
}
