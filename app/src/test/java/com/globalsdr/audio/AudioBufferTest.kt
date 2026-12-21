/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioBufferTest {
    @Test
    fun `drops oldest chunks when buffered bytes exceed cap`() {
        val buffer = AudioBuffer(capacity = 64, maxBufferedBytes = 4096)
        for (i in 0 until 10) {
            val chunk = ByteArray(1000) { if (it == 0) i.toByte() else 0 }
            buffer.write(chunk)
        }
        // cap 4096 with 1000-byte chunks: the queue must stay at or below 4 chunks
        assertTrue("queue bounded at ${buffer.size}", buffer.size <= 4)
        val oldest = buffer.read()
        assertNotNull(oldest)
        assertTrue("oldest chunk should have been dropped, first byte=${oldest!![0]}", oldest[0] != 0.toByte())
    }
}
