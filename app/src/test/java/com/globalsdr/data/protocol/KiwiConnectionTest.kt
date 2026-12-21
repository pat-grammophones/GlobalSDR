/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KiwiConnectionTest {

    private fun receiver(port: Int) = SdrReceiver(
        id = "test",
        name = "Test Kiwi",
        url = "http://localhost:$port/",
        host = "localhost",
        port = port,
        protocol = SdrProtocol.KIWI,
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
    fun connectsSendsHandshakeAndForwardsLittleEndianPcmAudio() {
        runBlocking {
            val server = MockWebServer()
            val audioDeferred = CompletableDeferred<ByteArray>()

            val listener = object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                    // Kiwi requires text SET commands, not JSON.
                    webSocket.send("SET auth t=kiwi p=")
                    webSocket.send("MSG cfg_loaded=1")
                    webSocket.send("MSG sample_rate=12000")
                    val pcmBe = byteArrayOf(0x00, 0x10, 0x00, 0x20)
                    webSocket.send(audioFrame(1, pcmBe).toByteString())
                }
            }
            val response = MockResponse().withWebSocketUpgrade(listener)
            server.start()
            server.enqueue(response)
            server.enqueue(response)

            val conn = KiwiConnection(receiver(server.port), OkHttpClient())

            // Subscribe BEFORE connecting so the first frame cannot be missed.
            val job = launch { conn.audioStream.collect { audioDeferred.complete(it) } }

            withTimeout(10_000) { conn.connect() }

            val pcm = withTimeout(5_000) { audioDeferred.await() }
            assertNotNull(pcm)
            assertTrue(pcm.size >= 4)
            // Big-endian 0x0010, 0x0020 becomes little-endian 0x1000, 0x2000.
            assertArrayEquals(byteArrayOf(0x10, 0x00, 0x20, 0x00), pcm)
            assertEquals("STREAMING", conn.connectionState.value.name)
            assertEquals(12000, conn.audioSampleRate.value)

            job.cancel()
            conn.disconnect()
            runCatching { server.shutdown() }
        }
    }
}
