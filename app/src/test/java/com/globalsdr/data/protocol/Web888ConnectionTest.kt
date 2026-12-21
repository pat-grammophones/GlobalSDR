/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class Web888ConnectionTest {

    private fun receiver(port: Int, swVersion: String?) = SdrReceiver(
        id = "test",
        name = "Web-888 Test",
        url = "http://localhost:$port/",
        host = "localhost",
        port = port,
        protocol = SdrProtocol.KIWI,
        swVersion = swVersion,
        lat = 0.0,
        lon = 0.0,
    )

    private fun audioFrame(seq: Int, pcm: ByteArray): ByteArray {
        val header = ByteArray(10)
        header[0] = 'S'.code.toByte()
        header[1] = 'N'.code.toByte()
        header[2] = 'D'.code.toByte()
        header[3] = 0
        header[4] = seq.toByte()
        header[5] = (seq shr 8).toByte()
        header[6] = (seq shr 16).toByte()
        header[7] = (seq shr 24).toByte()
        header[8] = 0
        header[9] = 0
        return header + pcm
    }

    @Test
    fun web888UsesKiwiPathsWithoutWsPrefix() {
        runBlocking {
        val server = MockWebServer()

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                webSocket.send("SET auth t=kiwi p=")
                webSocket.send("MSG cfg_loaded=1")
                webSocket.send("MSG sample_rate=12000")
                val pcm = byteArrayOf(0x00, 0x10, 0x00, 0x20)
                webSocket.send(audioFrame(1, pcm).toByteString())
            }
        }
        val response = MockResponse().withWebSocketUpgrade(listener)
        server.start()
        server.enqueue(response)
        server.enqueue(response)

        val conn = ProtocolConnectionFactory.create(
            receiver(server.port, "Web888_v2026.205"),
            OkHttpClient(),
        )
        assertTrue(conn is Web888Connection)
        withTimeout(10_000) { conn.connect() }
        Thread.sleep(500)

        val audioPath = server.takeRequest(2, TimeUnit.SECONDS)?.path ?: ""
        assertTrue("audio path should be /kiwi/<ts>/SND, was: $audioPath", audioPath.startsWith("/kiwi/"))
        assertFalse("must NOT use /ws/kiwi/", audioPath.startsWith("/ws/kiwi/"))

            conn.disconnect()
            runCatching { server.shutdown() }
        }
    }

    @Test
    fun plainKiwiIsNotRoutedToWeb888() {
        val receiver = receiver(8073, "KiwiSDR 2.0.19")
        assertTrue(!receiver.isWeb888)
        val conn = ProtocolConnectionFactory.create(receiver, OkHttpClient())
        assertTrue(conn is KiwiConnection)
    }
}
