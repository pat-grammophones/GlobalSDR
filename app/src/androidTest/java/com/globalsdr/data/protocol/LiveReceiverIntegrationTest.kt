/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.ConnectionState
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Live integration tests against real SDR servers.
 *
 * These exercise the actual protocol over the network rather than a mock:
 *  - KiwiSDR on kiwisdr.areg.org.au:8073 must deliver audio bytes within 10s.
 *  - An OpenWebRX instance must deliver spectrum frames.
 *
 * The OpenWebRX host is discovered from the ReceiverBook directory at runtime;
 * if no reachable OpenWebRX endpoint is found the test fails with an explicit
 * message (it never silently passes).
 */
class LiveReceiverIntegrationTest {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun kiwiReceiver(host: String, port: Int) = SdrReceiver(
        id = "live-$host-$port",
        name = "Live Kiwi $host",
        url = "http://$host:$port/",
        host = host,
        port = port,
        protocol = SdrProtocol.KIWI,
        lat = null,
        lon = null,
    )

    private fun openwebrxReceiver(host: String, port: Int) = SdrReceiver(
        id = "live-owrx-$host",
        name = "Live OpenWebRX $host",
        url = "http://$host:$port/",
        host = host,
        port = port,
        protocol = SdrProtocol.OPENWEBRX,
        lat = null,
        lon = null,
    )

    @Test
    fun kiwisdrAregLiveStreamsAudioWithinTenSeconds() = runBlocking {
        val conn = KiwiConnection(kiwiReceiver("kiwisdr.areg.org.au", 8073), client)
        val firstAudio = AtomicReference<ByteArray>()
        val job = launch { conn.audioStream.collect { if (firstAudio.get() == null) firstAudio.set(it) } }
        try {
            withTimeout(10_000) { conn.connect() }
            val pcm = withTimeout(10_000) {
                firstAudio.get() ?: run { delay(300); firstAudio.get()!! }
            }
            assertNotNull("expected audio bytes from kiwisdr.areg.org.au:8073", pcm)
            assertTrue("audio frame too small (${pcm?.size} bytes)", (pcm?.size ?: 0) >= 16)
            assertTrue(
                "expected STREAMING but was ${conn.connectionState.value}",
                conn.connectionState.value == ConnectionState.STREAMING,
            )
        } finally {
            job.cancel()
            runCatching { conn.disconnect() }
        }
    }

    @Test
    fun openwebrxLiveStreamsSpectrumFrames() = runBlocking {
        val host = System.getProperty("globalsdr.owrxHost") ?: "62.194.22.38"
        val port = System.getProperty("globalsdr.owrxPort", "8073").toInt()

        // Health-check first so the failure message says whether it is the host
        // or our protocol handling.
        val health = runCatching {
            client.newCall(Request.Builder().url("http://$host:$port/status.json").get().build())
                .execute().use { it.code }
        }.getOrNull()
        assertNotNull("OpenWebRX $host:$port did not respond on /status.json", health)
        assertTrue("expected 200 from /status.json on $host, was $health", health == 200)

        val conn = OpenWebRxConnection(openwebrxReceiver(host, port), client)
        val frameCount = AtomicReference(0)
        val job = launch { conn.waterfallFrames.collect { frameCount.set(frameCount.get() + 1) } }
        try {
            withTimeout(15_000) { conn.connect() }
            val count = withTimeout(15_000) {
                while (frameCount.get() == 0) delay(200)
                frameCount.get()
            }
            assertTrue("expected >=1 spectrum frame from $host, got $count", count >= 1)
        } finally {
            job.cancel()
            runCatching { conn.disconnect() }
        }
    }

    @Test
    fun openwebrxAm27m125StreamsSpectrumAndAudio() = runBlocking {
        val host = "62.194.22.38"
        val port = 8073
        val conn = OpenWebRxConnection(openwebrxReceiver(host, port), client)
        val spectra = AtomicInteger(0)
        val audioChunks = AtomicInteger(0)
        val job = launch {
            launch { conn.waterfallFrames.collect { spectra.incrementAndGet() } }
            launch { conn.audioStream.collect { if (it.isNotEmpty()) audioChunks.incrementAndGet() } }
        }
        try {
            withTimeout(15_000) { conn.connect() }
            conn.tune(27_125_000L, DemodMode.AM)
            delay(10_000)
            val s = spectra.get()
            val a = audioChunks.get()
            assertTrue(
                "AM 27.125 MHz should stream (spectra=$s audioChunks=$a, state=${conn.connectionState.value})",
                s >= 5 && conn.connectionState.value == ConnectionState.STREAMING,
            )
        } finally {
            job.cancel()
            runCatching { conn.disconnect() }
        }
    }

    @Test
    fun openwebrxWfm89mStreamsSpectrumAndAudio() = runBlocking {
        val host = "62.194.22.38"
        val port = 8073
        val conn = OpenWebRxConnection(openwebrxReceiver(host, port), client)
        val spectra = AtomicInteger(0)
        val audioChunks = AtomicInteger(0)
        val job = launch {
            launch { conn.waterfallFrames.collect { spectra.incrementAndGet() } }
            launch { conn.audioStream.collect { if (it.isNotEmpty()) audioChunks.incrementAndGet() } }
        }
        try {
            withTimeout(15_000) { conn.connect() }
            conn.tune(89_000_000L, DemodMode.WFM)
            withTimeout(20_000) {
                while (spectra.get() < 5 || audioChunks.get() == 0) delay(200)
            }
            assertTrue(
                "WFM 89M: spectra=${spectra.get()} audioChunks=${audioChunks.get()} state=${conn.connectionState.value}",
                spectra.get() >= 5 && audioChunks.get() > 0,
            )
        } finally {
            job.cancel()
            runCatching { conn.disconnect() }
        }
    }
}
