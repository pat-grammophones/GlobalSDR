/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import com.globalsdr.data.protocol.SdrConnection
import android.util.Log
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class AudioPipeline(
    private val buffer: AudioBuffer,
    private val processor: RadioProcessor = RadioProcessor(),
) {
    private val squelchGate = SquelchGate()
    private val scope = CoroutineScope(Dispatchers.IO)
    private var job: Job? = null

    fun start(connection: SdrConnection) {
        job?.cancel()
        // Drop samples buffered from the previous stream: a stale block would be
        // played as if it belonged to the new connection (and at the wrong rate).
        buffer.clear()
        AudioDiagnostics.reset(AudioRates.OUTPUT)
        squelchGate.reset()
        job = scope.launch {
            connection.audioSampleRate
                .flatMapLatest { rate ->
                    Log.d("AudioDiag", "audio rate=$rate output=${AudioRates.OUTPUT}")
                    // Reaching a new rate discards whatever was buffered for the
                    // old one, so the first output block matches the new rate.
                    buffer.clear()
                    squelchGate.reset()
                    val resampler = if (rate == AudioRates.OUTPUT) null else Resampler(rate, AudioRates.OUTPUT)
                    connection.audioStream
                        .map { frame ->
                            if (resampler == null) frame else resampler.process(frame)
                        }
                        .flowOn(Dispatchers.Default)
                }
                .collect { frame ->
                    squelchGate.process(frame)
                    val processed = processor.process(frame)
                    softLimit(processed)
                    val volume = AudioControl.volume
                    if (volume < 0.999f) scaleInPlace(processed, volume)
                    writeChunked(processed)
                    AudioDiagnostics.accept(processed, AudioRates.OUTPUT, buffer.size)
                }
        }
    }

    private fun softLimit(chunk: ByteArray, threshold: Int = 31_000) {
        var i = 0
        while (i + 1 < chunk.size) {
            val sample = (chunk[i].toInt() and 0xFF) or (chunk[i + 1].toInt() shl 8)
            val v = if (abs(sample) > threshold) {
                val sign = if (sample >= 0) 1 else -1
                // Compress only the part above the threshold into the remaining
                // headroom, so a louder input never comes out quieter.
                val over = (abs(sample) - threshold).toDouble()
                val headroom = 32_767.0 - threshold
                val limited = (threshold + over / (1.0 + over / headroom)).toInt()
                (sign * limited).coerceIn(-32768, 32767)
            } else sample
            chunk[i] = v.toByte()
            chunk[i + 1] = (v shr 8).toByte()
            i += 2
        }
    }

    private fun writeChunked(chunk: ByteArray) {
        var off = 0
        while (off < chunk.size) {
            val len = min(2048, chunk.size - off)
            buffer.write(chunk.copyOfRange(off, off + len))
            off += len
        }
    }

    private fun scaleInPlace(chunk: ByteArray, volume: Float) {
        var i = 0
        while (i + 1 < chunk.size) {
            val sample = (chunk[i].toInt() and 0xFF) or (chunk[i + 1].toInt() shl 8)
            val scaled = (sample * volume).toInt().coerceIn(-32768, 32767)
            chunk[i] = scaled.toByte()
            chunk[i + 1] = (scaled shr 8).toByte()
            i += 2
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        buffer.clear()
    }
}
