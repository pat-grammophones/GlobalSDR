/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.markers

import com.globalsdr.data.protocol.OpenWebRxProtocol
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.ServerBookmark
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkerStoreTest {
    private fun receiver(name: String, port: Int) = SdrReceiver(
        id = "id-$name",
        name = name,
        url = "http://server$port.test:8073/",
        host = "server$port.test",
        port = 8073,
        protocol = SdrProtocol.OPENWEBRX,
    )

    private fun bookmark(freq: Long, mode: String, name: String) = ServerBookmark(
        frequencyHz = freq,
        modulation = OpenWebRxProtocol.parseMode(mode),
        name = name,
        description = "",
        underlying = "",
        modulationRaw = mode,
    )

    @Test
    fun `replaces one server and keeps others apart`() {
        val store = InMemoryMarkerStore()
        val a = receiver("A", 1)
        val b = receiver("B", 2)
        store.replaceServer(a, listOf(bookmark(7_000_000, "usb", "One"), bookmark(14_000_000, "lsb", "Two")), 100L)
        store.replaceServer(b, listOf(bookmark(9_000_000, "fm", "B mark")), 200L)

        store.replaceServer(a, listOf(bookmark(7_000_000, "usb", "One"), bookmark(14_000_000, "lsb", "Three")), 300L)

        val aMarks = store.markersFor(a.urlHash)
        assertEquals(2, aMarks.size)
        assertEquals("Three", aMarks.first { it.frequencyHz == 14_000_000L }.name)
        assertEquals(300L, aMarks.first { it.frequencyHz == 14_000_000L }.capturedAt)
        assertEquals(1, store.markersFor(b.urlHash).size)
        assertEquals(3, store.load().size)
    }

    @Test
    fun `deduplicates within a server by frequency mode and name`() {
        val store = InMemoryMarkerStore()
        val a = receiver("A", 1)
        store.replaceServer(
            a,
            listOf(
                bookmark(7_000_000, "usb", "Same"),
                bookmark(7_000_000, "usb", "Same"),
                bookmark(7_000_000, "dmr", "Same"),
                bookmark(7_000_001, "usb", "Other"),
            ),
            1L,
        )
        assertEquals(3, store.markersFor(a.urlHash).size)
    }

    @Test
    fun `records include server metadata and raw modulation`() {
        val store = InMemoryMarkerStore()
        val a = receiver("A", 1)
        store.replaceServer(a, listOf(bookmark(145_000_000, "dmr", "DMR talk")), 42L)
        val record = store.markersFor(a.urlHash).single()
        assertEquals("A", record.serverName)
        assertEquals("server1.test", record.host)
        assertEquals(8073, record.port)
        assertEquals("dmr", record.modulationRaw)
        assertEquals(DemodMode.DMR, record.modulation)
        assertEquals(42L, record.capturedAt)
    }

    @Test
    fun `json round trip keeps every field`() {
        val record = MarkerRecord(
            serverKey = "key",
            serverName = "<b>Server & Co</b>",
            host = "h",
            port = 1234,
            frequencyHz = 1_234_567L,
            modulationRaw = "ft8",
            modulation = DemodMode.FT8,
            name = "FT8 call",
            description = "desc",
            underlying = "u",
            scannable = true,
            capturedAt = 99L,
        )
        val parsed = MarkerRecord.fromJson(JSONObject(record.toJson().toString()))
        assertEquals(record, parsed)
    }

    @Test
    fun `invalid json entries are skipped`() {
        val json = """[{"serverKey":"k","frequencyHz":1,"name":"ok"},{"serverKey":"","frequencyHz":2,"name":"bad"}]"""
        val array = org.json.JSONArray(json)
        val records = buildList {
            for (i in 0 until array.length()) MarkerRecord.fromJson(array.optJSONObject(i) ?: continue)?.let { add(it) }
        }
        assertEquals(1, records.size)
    }
}