/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.markers

import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.ServerBookmark
import org.json.JSONArray
import org.json.JSONObject

/**
 * One marker from one server, including where/when it was read. Server
 * bookmarks are read-only observations: this model is deliberately separate
 * from the user's frequency favourites and receiver favourites.
 */
data class MarkerRecord(
    val serverKey: String,
    val serverName: String,
    val host: String,
    val port: Int,
    val frequencyHz: Long,
    val modulationRaw: String,
    val modulation: DemodMode,
    val name: String,
    val description: String,
    val underlying: String,
    val scannable: Boolean,
    val capturedAt: Long,
) {
    /** Stable identity for de-duplication within a server. */
    val key: String
        get() = listOf(
            serverKey,
            frequencyHz,
            modulationRaw.ifEmpty { modulation.name.lowercase() },
            name.trim().lowercase(),
            underlying.trim().lowercase(),
        ).joinToString("\u001f")

    fun toJson(): JSONObject = JSONObject()
        .put("serverKey", serverKey)
        .put("serverName", serverName)
        .put("host", host)
        .put("port", port)
        .put("frequencyHz", frequencyHz)
        .put("modulationRaw", modulationRaw)
        .put("modulation", modulation.name)
        .put("name", name)
        .put("description", description)
        .put("underlying", underlying)
        .put("scannable", scannable)
        .put("capturedAt", capturedAt)

    companion object {
        fun fromJson(o: JSONObject): MarkerRecord? = runCatching {
            MarkerRecord(
                serverKey = o.optString("serverKey"),
                serverName = o.optString("serverName"),
                host = o.optString("host"),
                port = o.optInt("port"),
                frequencyHz = o.optLong("frequencyHz", 0L),
                modulationRaw = o.optString("modulationRaw", ""),
                modulation = runCatching { DemodMode.valueOf(o.optString("modulation")) }
                    .getOrDefault(DemodMode.USB),
                name = o.optString("name"),
                description = o.optString("description"),
                underlying = o.optString("underlying"),
                scannable = o.optBoolean("scannable", false),
                capturedAt = o.optLong("capturedAt", 0L),
            )
        }.getOrNull()?.takeIf { it.serverKey.isNotEmpty() && it.frequencyHz > 0L && it.name.isNotEmpty() }

        fun fromBookmarks(
            receiver: SdrReceiver,
            bookmarks: List<ServerBookmark>,
            capturedAt: Long,
        ): List<MarkerRecord> = bookmarks.map { bm ->
            MarkerRecord(
                serverKey = receiver.urlHash,
                serverName = receiver.name,
                host = receiver.host,
                port = receiver.port,
                frequencyHz = bm.frequencyHz,
                modulationRaw = bm.modulationRaw,
                modulation = bm.modulation,
                name = bm.name,
                description = bm.description,
                underlying = bm.underlying,
                scannable = bm.scannable,
                capturedAt = capturedAt,
            )
        }

        fun toJson(records: List<MarkerRecord>): String = JSONArray().apply {
            records.forEach { put(it.toJson()) }
        }.toString()
    }
}