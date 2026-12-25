/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.markers

import com.globalsdr.data.protocol.OpenWebRxProtocol
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import okhttp3.OkHttpClient
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking

class MarkerFetcherTest {
    private fun receiver(server: MockWebServer) = SdrReceiver(
        id = "test",
        name = "Test OWRX",
        url = "http://${server.url("/").host}:${server.url("/").port}/",
        host = server.url("/").host,
        port = server.url("/").port,
        protocol = SdrProtocol.OPENWEBRX,
    )

    @Test
    fun `reads bookmarks pushed over websocket and keeps raw modulation`() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().withWebSocketUpgrade(
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: okhttp3.WebSocket, response: okhttp3.Response) {
                            webSocket.send(
                                """{"type":"bookmarks","value":[
                                    {"name":"FT8 Summit","frequency":14074000,"modulation":"ft8"},
                                    {"name":"DMR Club","frequency":145000000,"modulation":"dmr"},
                                    {"name":"Bad","frequency":0,"modulation":"usb"}
                                ]}""",
                            )
                            webSocket.close(1000, "done")
                        }
                    },
                ),
            )
            val result = runBlocking { MarkerFetcher(OkHttpClient()).fetch(receiver(server)) }
            assertTrue("expected success, was $result", result is MarkerFetchResult.Success)
            val bookmarks = (result as MarkerFetchResult.Success).bookmarks
            assertEquals(2, bookmarks.size)
            assertEquals(DemodMode.FT8, bookmarks[0].modulation)
            assertEquals("ft8", bookmarks[0].modulationRaw)
            assertEquals(DemodMode.DMR, bookmarks[1].modulation)
            assertEquals("dmr", bookmarks[1].modulationRaw)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `kiwi is unsupported without opening a socket`() {
        val server = MockWebServer()
        server.start()
        try {
            val kiwi = SdrReceiver(
                id = "k",
                name = "Kiwi",
                url = "http://${server.url("/").host}:${server.url("/").port}/",
                host = server.url("/").host,
                port = server.url("/").port,
                protocol = SdrProtocol.KIWI,
            )
            val result = runBlocking { MarkerFetcher(OkHttpClient()).fetch(kiwi) }
            assertTrue(result is MarkerFetchResult.Unsupported)
            assertEquals(0, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `bookmark parser skips entries without a usable name or frequency`() {
        val root = JSONObject(
            """{"type":"bookmarks","value":[
                {"name":"Good","frequency":7000000,"modulation":"usb"},
                {"frequency":7000001,"modulation":"usb"},
                {"name":"NoFreq","modulation":"usb"},
                {"name":"Zero","frequency":0,"modulation":"usb"}
            ]}""",
        )
        val parsed = OpenWebRxProtocol.parseBookmarks(root)
        assertTrue(parsed != null)
        assertEquals(1, parsed!!.size)
        assertEquals("Good", parsed[0].name)
        assertEquals("usb", parsed[0].modulationRaw)
    }
}