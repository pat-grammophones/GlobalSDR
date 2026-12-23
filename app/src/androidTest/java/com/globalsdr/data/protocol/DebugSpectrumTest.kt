/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.SpectrumFrame
import org.junit.Test
import java.util.concurrent.TimeUnit

class DebugSpectrumTest {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    @Test
    fun dumpSpectrumBins() = runBlocking {
        val receiver = SdrReceiver(
            id = "debug-owrx",
            name = "Debug",
            url = "http://62.194.22.38:8073/",
            host = "62.194.22.38",
            port = 8073,
            protocol = SdrProtocol.OPENWEBRX,
        )
        val conn = OpenWebRxConnection(receiver, client)
        val frames = mutableListOf<SpectrumFrame>()
        val job = launch { conn.spectrumFrames.collect { if (frames.size < 30) frames.add(it) } }
        try {
            withTimeout(15_000) { conn.connect() }
            delay(6_000)
        } finally {
            job.cancel()
            runCatching { conn.disconnect() }
        }
        println("DEBUG_FRAMES=${frames.size}")
        frames.take(10).forEachIndexed { i, f ->
            val b = f.binsCentidB.toList()
            val min = b.min(); val max = b.max()
            var sum = 0.0; var sumSq = 0.0
            b.forEach { v -> val d = v / 100.0; sum += d; sumSq += d * d }
            val mean = sum / b.size
            val std = kotlin.math.sqrt(sumSq / b.size - mean * mean)
            println("DEBUG_F$i n=${b.size} min=$min max=$max mean=${"%.1f".format(mean)} std=${"%.1f".format(std)} first=${b.take(16).toList()}")
        }
    }
}