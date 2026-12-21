/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import android.util.Log
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

class AudioBuffer(
    capacity: Int = 256,
    private val maxBufferedBytes: Int = 44_100, // ~500 ms at 44.1 kHz / 16-bit mono
) {
    constructor(capacity: Int) : this(capacity, 44_100)
    private val queue = ArrayBlockingQueue<ByteArray>(capacity)
    @Volatile private var closed = false
    private var writes = 0
    private var queuedBytes = 0

    @Synchronized
    fun write(chunk: ByteArray) {
        if (closed) return
        while (queuedBytes + chunk.size > maxBufferedBytes && queue.isNotEmpty()) {
            val old = queue.poll() ?: break
            queuedBytes -= old.size
        }
        while (!queue.offer(chunk)) {
            val old = queue.poll() ?: break
            queuedBytes -= old.size
        }
        queuedBytes += chunk.size
        if (++writes % 20 == 0) Log.d("Audio", "buf writes=$writes size=${queue.size} bytes=$queuedBytes")
    }

    fun read(timeoutMillis: Long = 500): ByteArray? {
        if (closed) return null
        val chunk = queue.poll(timeoutMillis, TimeUnit.MILLISECONDS) ?: return null
        queuedBytes -= chunk.size
        return chunk
    }

    @Synchronized
    fun clear() {
        queue.clear()
        queuedBytes = 0
    }

    @Synchronized
    fun close() {
        closed = true
        queue.clear()
        queuedBytes = 0
    }

    val size: Int get() = queue.size
}
