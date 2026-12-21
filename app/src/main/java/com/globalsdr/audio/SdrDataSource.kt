/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import android.net.Uri
import androidx.core.net.toUri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DataSource
import java.io.IOException

/**
 * ExoPlayer DataSource that serves a mono 48 kHz/16-bit WAV stream assembled
 * from the active receiver's resampled PCM. The data length is unbounded so a
 * long-running receiver session does not need a pre-known byte count.
 */
@UnstableApi
class SdrDataSource(private val buffer: AudioBuffer) : DataSource {
    private var headerWritten = false
    private var reads = 0
    private var emptySince = 0L
    private var stalls = 0

    class Factory(private val buffer: AudioBuffer) : DataSource.Factory {
        override fun createDataSource(): DataSource = SdrDataSource(buffer)
    }

    private val header = run {
        val bytes = ByteArray(44)
        fun putLe(offset: Int, value: Int) {
            bytes[offset] = value.toByte()
            bytes[offset + 1] = (value shr 8).toByte()
            bytes[offset + 2] = (value shr 16).toByte()
            bytes[offset + 3] = (value shr 24).toByte()
        }
        bytes[0] = 'R'.code.toByte()
        bytes[1] = 'I'.code.toByte()
        bytes[2] = 'F'.code.toByte()
        bytes[3] = 'F'.code.toByte()
        putLe(4, 0xFFFFFFFF.toInt()) // RIFF size, unknown/streaming
        bytes[8] = 'W'.code.toByte()
        bytes[9] = 'A'.code.toByte()
        bytes[10] = 'V'.code.toByte()
        bytes[11] = 'E'.code.toByte()
        bytes[12] = 'f'.code.toByte()
        bytes[13] = 'm'.code.toByte()
        bytes[14] = 't'.code.toByte()
        bytes[15] = ' '.code.toByte()
        putLe(16, 16)
        bytes[20] = 1
        bytes[21] = 0
        putLe(22, 1) // mono
        putLe(24, AudioRates.OUTPUT)
        putLe(28, AudioRates.OUTPUT * 2) // byte rate
        bytes[32] = 2
        bytes[33] = 0
        putLe(34, 16)
        bytes[36] = 'd'.code.toByte()
        bytes[37] = 'a'.code.toByte()
        bytes[38] = 't'.code.toByte()
        bytes[39] = 'a'.code.toByte()
        putLe(40, 0xFFFFFFFF.toInt()) // data size, unknown/streaming
        bytes
    }

    override fun getUri(): Uri = "sdr://live".toUri()

    override fun open(dataSpec: DataSpec): Long {
        headerWritten = false
        return -1L
    }

    override fun read(out: ByteArray, offset: Int, length: Int): Int {
        if (!headerWritten) {
            System.arraycopy(header, 0, out, offset, minOf(header.size, length))
            headerWritten = true
            return minOf(header.size, length)
        }
        val deadline = System.currentTimeMillis() + 30_000L
        while (true) {
            val chunk = buffer.read(200)
            if (chunk != null) {
                if (emptySince != 0L) {
                    if (stalls < 20) Log.w("AudioDiag", "underrun resolved after ${System.currentTimeMillis() - emptySince} ms")
                    emptySince = 0L
                }
                val n = minOf(chunk.size, length - offset)
                if (n <= 0) return -1
                System.arraycopy(chunk, 0, out, offset, n)
                if (++reads % 20 == 0) Log.d("Audio", "ds reads=$reads n=$n buffer=${buffer.size}")
                return n
            }
            if (emptySince == 0L) emptySince = System.currentTimeMillis()
            else if (System.currentTimeMillis() - emptySince > 500L && stalls < 20) {
                stalls++
                Log.w("AudioDiag", "UNDERRUN stall ${System.currentTimeMillis() - emptySince} ms buffer=${buffer.size}")
            }
            if (System.currentTimeMillis() > deadline) return -1
        }
    }

    override fun close() = Unit

    override fun addTransferListener(listener: androidx.media3.datasource.TransferListener) {
        // No transfer statistics required for this local stream.
    }
}
