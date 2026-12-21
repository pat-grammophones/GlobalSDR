/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.receiver

import com.globalsdr.domain.model.ReceiverUrl
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiverRepositoryTest {
    private fun receiver(url: String, name: String) = SdrReceiver(
        id = name,
        name = name,
        url = url,
        host = "example",
        port = 80,
        protocol = SdrProtocol.KIWI,
    )

    @Test
    fun `deduplicates by normalized url hash across sources`() {
        val a = receiver("http://example.test:8073/", "A")
        val b = receiver("http://example.test:8073", "B")
        val c = receiver("http://other.test:8073/", "C")
        val merged = ReceiverMerge.merge(listOf(a, b), listOf(c))
        assertEquals(2, merged.size)
        assertTrue(merged.any { it.name == "A" || it.name == "B" })
        assertTrue(merged.any { it.name == "C" })
    }

    @Test
    fun `normalized url ignores default ports and trailing slash`() {
        val normalized = ReceiverUrl.normalize("https://example.test:443/path/")
        assertEquals("https://example.test/path", normalized)
        assertEquals(ReceiverUrl.hash("https://example.test/path"), ReceiverUrl.hash("https://example.test:443/path/"))
    }
}
