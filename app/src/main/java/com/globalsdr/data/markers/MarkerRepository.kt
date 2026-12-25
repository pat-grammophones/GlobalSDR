/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.markers

import com.globalsdr.domain.model.SdrReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class MarkerRefreshProgress(
    val done: Int,
    val total: Int,
    val serverName: String,
)

data class MarkerRefreshResult(
    val serversRead: Int,
    val markerCount: Int,
    val failedServers: Int,
    val skippedServers: Int,
    val durationMs: Long,
    val finishedAt: Long,
)

/**
 * Coordinates marker collection. Only servers that speak the OpenWebRX/FMDX
 * bookmarks message are contacted; each read is a short read-only WebSocket
 * exchange. The store is the single source of truth, so a failed refresh keeps
 * the last good markers instead of blanking the overview.
 */
class MarkerRepository(
    private val store: MarkerStore,
    private val fetcher: MarkerFetcher,
) {
    private val _markers = MutableStateFlow(store.load())
    val markers: StateFlow<List<MarkerRecord>> = _markers.asStateFlow()

    private val _lastResult = MutableStateFlow<MarkerRefreshResult?>(null)
    val lastResult: StateFlow<MarkerRefreshResult?> = _lastResult.asStateFlow()

    val lastUpdated: Long
        get() = _markers.value.maxOfOrNull { it.capturedAt } ?: 0L

    suspend fun refresh(
        receivers: List<SdrReceiver>,
        concurrency: Int = 4,
        onProgress: (MarkerRefreshProgress) -> Unit = {},
    ): MarkerRefreshResult {
        val targets = receivers.filter { fetcher.supports(it) }
        val skipped = receivers.size - targets.size
        val startedAt = System.currentTimeMillis()
        var done = 0
        var failed = 0
        var current: List<MarkerRecord> = _markers.value

        coroutineScope {
            // Read-only polling: a short pause between batches keeps the
            // refresh polite to shared servers (the user's rule: do not burden).
            targets.chunked(concurrency.coerceAtLeast(1)).forEach { chunk ->
                val outcomes = chunk.map { receiver ->
                    async(Dispatchers.IO) {
                        val result = fetcher.fetch(receiver)
                        receiver to result
                    }
                }.awaitAll()

                outcomes.forEach { (receiver, result) ->
                    when (result) {
                        is MarkerFetchResult.Success -> {
                            current = store.replaceServer(receiver, result.bookmarks, System.currentTimeMillis())
                            _markers.value = current
                        }
                        is MarkerFetchResult.Failure -> failed++
                        MarkerFetchResult.Unsupported -> Unit
                    }
                    done++
                    onProgress(MarkerRefreshProgress(done, targets.size, receiver.name))
                }
                delay(250)
            }
        }

        val total = current.size
        val final = MarkerRefreshResult(
            serversRead = targets.size - failed,
            markerCount = total,
            failedServers = failed,
            skippedServers = skipped,
            durationMs = System.currentTimeMillis() - startedAt,
            finishedAt = System.currentTimeMillis(),
        )
        _lastResult.value = final
        return final
    }

    fun combined(): List<MarkerRecord> = _markers.value
        .sortedWith(compareBy({ it.frequencyHz }, { it.serverName.lowercase() }, { it.name.lowercase() }))

    fun groupedByServer(): Map<String, List<MarkerRecord>> = _markers.value
        .groupBy { it.serverKey }
        .mapValues { (_, records) ->
            records.sortedWith(compareBy({ it.frequencyHz }, { it.name.lowercase() }))
        }
        .toSortedMap(compareBy { key -> _markers.value.firstOrNull { it.serverKey == key }?.serverName.orEmpty().lowercase() })

    fun markersFor(serverKey: String): List<MarkerRecord> = _markers.value
        .filter { it.serverKey == serverKey }
        .sortedBy { it.frequencyHz }
}