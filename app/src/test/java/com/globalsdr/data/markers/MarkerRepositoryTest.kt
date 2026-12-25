/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.markers

import com.globalsdr.data.protocol.OpenWebRxProtocol
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkerRepositoryTest {
    private fun receiver(name: String, host: String) = SdrReceiver(
        id = name,
        name = name,
        url = "http://$host:8073/",
        host = host,
        port = 8073,
        protocol = SdrProtocol.OPENWEBRX,
    )

    private fun bookmark(freq: Long, mode: String, name: String) =
        com.globalsdr.domain.model.ServerBookmark(
            frequencyHz = freq,
            modulation = OpenWebRxProtocol.parseMode(mode),
            name = name,
            description = "",
            underlying = "",
            modulationRaw = mode,
        )

    private fun fetcher(vararg results: Pair<String, MarkerFetchResult>) = object : MarkerFetcher(OkHttpClient()) {
        override suspend fun fetch(receiver: SdrReceiver): MarkerFetchResult =
            results.firstOrNull { it.first == receiver.host }?.second
                ?: MarkerFetchResult.Failure("unexpected ${receiver.host}")
    }

    @Test
    fun `failed read keeps previous markers and successful read replaces them`() {
        val store = InMemoryMarkerStore()
        val oldServer = receiver("Old", "old.test")
        val newServer = receiver("New", "new.test")
        val failing = receiver("Failing", "bad.test")
        store.replaceServer(failing, listOf(bookmark(7_000_000, "usb", "Old")), 1L)

        val repo = MarkerRepository(
            store,
            fetcher(
                "old.test" to MarkerFetchResult.Success(listOf(bookmark(7_000_000, "usb", "New"), bookmark(14_000_000, "fm", "New2"))),
                "bad.test" to MarkerFetchResult.Failure("timeout"),
            ),
        )

        val result = runBlocking {
            repo.refresh(
                listOf(oldServer, failing),
                onProgress = {},
            )
        }

        assertEquals(listOf("New", "New2"), repo.markersFor(oldServer.urlHash).map { it.name })
        assertEquals(1, repo.markersFor(failing.urlHash).size)
        assertEquals("Old", repo.markersFor(failing.urlHash).single().name)
        assertEquals(1, result.serversRead)
        assertEquals(1, result.failedServers)
        assertEquals(0, result.skippedServers)
        assertEquals(3, repo.markers.value.size)
        assertTrue(result.durationMs >= 0)
    }

    @Test
    fun `unsupported servers are skipped and do not erase markers`() {
        val store = InMemoryMarkerStore()
        val owrx = receiver("OWRX", "owrx.test")
        val kiwi = receiver("Kiwi", "kiwi.test").copy(protocol = SdrProtocol.KIWI)
        store.replaceServer(owrx, listOf(bookmark(7_000_000, "usb", "Keep")), 1L)

        val repo = MarkerRepository(store, fetcher("owrx.test" to MarkerFetchResult.Success(listOf(bookmark(7_000_000, "usb", "New")))))
        val result = runBlocking { repo.refresh(listOf(owrx, kiwi), onProgress = {}) }

        assertEquals(1, result.serversRead)
        assertEquals(1, result.skippedServers)
        assertEquals(listOf("New"), repo.markersFor(owrx.urlHash).map { it.name })
        assertTrue(repo.markers.value.none { it.serverKey == kiwi.urlHash })
    }

    @Test
    fun `combined view is sorted by frequency and grouped server map is complete`() {
        val store = InMemoryMarkerStore()
        val a = receiver("A", "a.test")
        val b = receiver("B", "b.test")
        store.replaceServer(a, listOf(bookmark(14_000_000, "usb", "HF"), bookmark(7_000_000, "usb", "Low")), 1L)
        store.replaceServer(b, listOf(bookmark(28_000_000, "fm", "VHF")), 2L)

        val repo = MarkerRepository(store, fetcher())
        assertEquals(listOf("Low", "HF", "VHF"), repo.combined().map { it.name })
        assertEquals(2, repo.groupedByServer().size)
        assertEquals(2, repo.markersFor(a.urlHash).size)
    }

    @Test
    fun `empty successful read replaces a server list`() {
        val store = InMemoryMarkerStore()
        val a = receiver("A", "a.test")
        store.replaceServer(a, listOf(bookmark(7_000_000, "usb", "Gone")), 1L)
        val repo = MarkerRepository(store, fetcher("a.test" to MarkerFetchResult.Success(emptyList())))
        runBlocking { repo.refresh(listOf(a), onProgress = {}) }
        assertTrue(repo.markersFor(a.urlHash).isEmpty())
    }
}