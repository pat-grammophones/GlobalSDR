/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import com.globalsdr.data.protocol.SdrConnection
import com.globalsdr.domain.model.ConnectionState
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SpectrumFrame
import com.globalsdr.domain.model.WaterfallFrame
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPipelineTest {

    private class FakeConnection(
        override val receiver: SdrReceiver,
        private val rate: MutableStateFlow<Int> = MutableStateFlow(48_000),
        private val audio: MutableSharedFlow<ByteArray> = MutableSharedFlow(extraBufferCapacity = 256),
    ) : SdrConnection {
        override val connectionState = MutableStateFlow(ConnectionState.STREAMING)
        override val audioStream: Flow<ByteArray> = audio
        override val waterfallFrames = emptyFlow<WaterfallFrame>()
        override val spectrumFrames = emptyFlow<SpectrumFrame>()
        override val currentFrequency = MutableStateFlow(0L)
        override val demodMode = MutableStateFlow(DemodMode.NFM)
        override val audioSampleRate = rate
        override val reportedModes = MutableStateFlow(emptySet<String>())

        override suspend fun connect() = Unit
        override suspend fun disconnect() = Unit
        override suspend fun tune(frequencyHz: Long, mode: DemodMode, bandwidthHz: Int) = Unit
        override suspend fun setBandwidth(hz: Int) = Unit
        override suspend fun setVolume(percent: Int) = Unit
    }

    private fun receiver() = SdrReceiver(
        id = "test",
        name = "Test receiver",
        url = "http://127.0.0.1:8073/",
        host = "127.0.0.1",
        port = 8073,
        protocol = SdrProtocol.OPENWEBRX,
    )

    /** Polls [condition] for up to [timeoutMs]; the pipeline runs on Dispatchers.IO. */
    private fun await(timeoutMs: Long = 2_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("condition not met within ${timeoutMs}ms")
    }

    @Test
    fun `start drops samples buffered from the previous stream`() = runBlocking {
        val buffer = AudioBuffer()
        buffer.write(ByteArray(1024) { 1 })
        assertEquals(1, buffer.size)
        val pipeline = AudioPipeline(buffer)
        val connection = FakeConnection(receiver())

        pipeline.start(connection)
        // No audio from the new connection yet: the stale block must be gone.
        await { buffer.size == 0 }
        pipeline.stop()
    }

    @Test
    fun `rate change drops samples buffered at the old rate`() = runBlocking {
        val rate = MutableStateFlow(48_000)
        val audio = MutableSharedFlow<ByteArray>(extraBufferCapacity = 256)
        val buffer = AudioBuffer()
        val pipeline = AudioPipeline(buffer)
        val connection = FakeConnection(receiver(), rate, audio)

        pipeline.start(connection)
        // Let the collector subscribe before emitting: an earlier emission would
        // have no subscriber and be dropped (replay is intentionally zero).
        Thread.sleep(200)
        audio.emit(ByteArray(2048) { 2 })
        await { buffer.size > 0 }

        rate.value = 44_100
        await { buffer.size == 0 }
        // Give any late frame from the cancelled old-rate stream a chance to show
        // up; the buffer must still be empty once the new rate is active.
        Thread.sleep(200)
        assertEquals(0, buffer.size)

        pipeline.stop()
    }
}