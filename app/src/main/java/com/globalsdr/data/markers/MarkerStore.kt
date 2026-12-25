/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.markers

import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.ServerBookmark

/** Persists marker observations per server. Never touches user favourites. */
interface MarkerStore {
    fun load(): List<MarkerRecord>
    fun markersFor(serverKey: String): List<MarkerRecord>
    fun replaceServer(receiver: SdrReceiver, bookmarks: List<ServerBookmark>, capturedAt: Long): List<MarkerRecord>
    fun removeServer(serverKey: String)
}

class InMemoryMarkerStore : MarkerStore {
    private val lock = Any()
    private var records: List<MarkerRecord> = emptyList()

    override fun load(): List<MarkerRecord> = synchronized(lock) { records }

    override fun markersFor(serverKey: String): List<MarkerRecord> = synchronized(lock) {
        records.filter { it.serverKey == serverKey }
            .sortedWith(compareBy({ it.frequencyHz }, { it.name.lowercase() }))
    }

    override fun replaceServer(
        receiver: SdrReceiver,
        bookmarks: List<ServerBookmark>,
        capturedAt: Long,
    ): List<MarkerRecord> = synchronized(lock) {
        val kept = records.filterNot { it.serverKey == receiver.urlHash }
        val incoming = MarkerRecord.fromBookmarks(receiver, bookmarks, capturedAt)
            .distinctBy { it.key }
            .sortedWith(compareBy({ it.frequencyHz }, { it.name.lowercase() }))
        records = (kept + incoming).sortedWith(compareBy({ it.serverKey }, { it.frequencyHz }, { it.name.lowercase() }))
        records
    }

    override fun removeServer(serverKey: String) = synchronized(lock) {
        records = records.filterNot { it.serverKey == serverKey }
    }
}