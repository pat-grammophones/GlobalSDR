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
    private fun receiver(
        url: String,
        name: String,
        lat: Double? = null,
        lon: Double? = null,
        online: Boolean = false,
        source: String = "seed",
    ) = SdrReceiver(
        id = name,
        name = name,
        url = url,
        host = "example",
        port = 80,
        protocol = SdrProtocol.KIWI,
        lat = lat,
        lon = lon,
        online = online,
        source = source,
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

    @Test
    fun `merge refresh keeps user entries and restores online state`() {
        val remote = receiver("http://remote.test:8073/", "Remote")
        val existing = listOf(
            remote.copy(online = true),
            receiver("http://user.test:8080/", "User", source = "user"),
        )
        val merged = mergeRefreshResults(listOf(remote), emptyList(), existing)
        assertEquals(2, merged.size)
        assertTrue("online state should be restored", merged.first { it.url == remote.url }.online)
        assertTrue(merged.any { it.source == "user" && it.name == "User" })
    }

    @Test
    fun `online alternatives exclude self and respect radius`() {
        val self = receiver("http://self.test:8073/", "Self", lat = 52.0, lon = 5.0, online = true)
        val near = receiver("http://near.test:8073/", "Near", lat = 52.01, lon = 5.01, online = true)
        val offline = receiver("http://offline.test:8073/", "Offline", lat = 52.02, lon = 5.02, online = false)
        val noCoords = receiver("http://noc.test:8073/", "NoCoords", online = true)
        val far = receiver("http://far.test:8073/", "Far", lat = 53.0, lon = 10.0, online = true)

        val result = selectOnlineAlternatives(
            listOf(self, near, offline, noCoords, far),
            receiver = self,
            limit = 3,
            maxRadiusKm = 50.0,
        )
        assertEquals(listOf("Near"), result.map { it.name })
    }

    @Test
    fun `online alternatives without location exclude self`() {
        val self = receiver("http://self.test:8073/", "Self", online = true)
        val other = receiver("http://other.test:8073/", "Other", online = true)
        val result = selectOnlineAlternatives(
            listOf(self, other),
            receiver = self,
            limit = 3,
            maxRadiusKm = 50.0,
        )
        assertEquals(listOf("Other"), result.map { it.name })
    }

    @Test
    fun `receiver names with html markup are stripped`() {
        assertEquals("De Tester", cleanReceiverName("<span style=\"color: #FFFF00;\">De Tester</span>"))
        assertEquals(
            "3.5mtr MOXON antenne 2 el op 10 meter meestal richting oost",
            cleanReceiverName("<span style=\"color: #FF0000;\">3.5mtr MOXON antenne 2 el op 10 meter meestal richting oost</span>"),
        )
        assertEquals("A & B < C", cleanReceiverName("A &amp; B &lt; C"))
        assertEquals("it's", cleanReceiverName("it&#39;s"))
        assertEquals("De Tester", cleanReceiverName("  De\n\t Tester  "))
    }

    @Test
    fun `empty receiver name stays empty`() {
        assertEquals("", cleanReceiverName(""))
        assertEquals("", cleanReceiverName(null))
        assertEquals("", cleanReceiverName("<>"))
    }
}
