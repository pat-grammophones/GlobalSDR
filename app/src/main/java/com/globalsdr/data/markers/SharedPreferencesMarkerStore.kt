/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.markers

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.ServerBookmark
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Persistent marker cache, one JSON array in SharedPreferences. A failed
 * network read never erases a server's previous markers: [MarkerRepository]
 * only calls [replaceServer] after a successful read.
 */
class SharedPreferencesMarkerStore(
    context: Context,
    private val prefsName: String = "global_sdr_markers",
) : MarkerStore {
    private val prefs = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val lock = Any()

    override fun load(): List<MarkerRecord> = synchronized(lock) {
        val raw = prefs.getString(KEY_MARKERS, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull()
        if (array == null) {
            // Keep the unreadable blob for recovery instead of silently dropping it.
            prefs.edit().putString(KEY_CORRUPT, raw).apply()
            Log.w("Markers", "marker cache was not valid JSON; kept a copy under $KEY_CORRUPT")
            return emptyList()
        }
        val records = buildList {
            for (i in 0 until array.length()) {
                array.optJSONObject(i)?.let { obj -> MarkerRecord.fromJson(obj) }?.let { add(it) }
            }
        }
        records.distinctBy { it.key }.sortedWith(compareBy({ it.serverKey }, { it.frequencyHz }, { it.name.lowercase() }))
    }

    override fun markersFor(serverKey: String): List<MarkerRecord> = synchronized(lock) {
        load().filter { it.serverKey == serverKey }
            .sortedWith(compareBy({ it.frequencyHz }, { it.name.lowercase() }))
    }

    override fun replaceServer(
        receiver: SdrReceiver,
        bookmarks: List<ServerBookmark>,
        capturedAt: Long,
    ): List<MarkerRecord> = synchronized(lock) {
        val kept = load().filterNot { it.serverKey == receiver.urlHash }
        val incoming = MarkerRecord.fromBookmarks(receiver, bookmarks, capturedAt)
            .distinctBy { it.key }
            .sortedWith(compareBy({ it.frequencyHz }, { it.name.lowercase() }))
        val updated = (kept + incoming)
            .sortedWith(compareBy({ it.serverKey }, { it.frequencyHz }, { it.name.lowercase() }))
        prefs.edit { putString(KEY_MARKERS, MarkerRecord.toJson(updated)) }
        updated
    }

    override fun removeServer(serverKey: String) = synchronized(lock) {
        val updated = load().filterNot { it.serverKey == serverKey }
        prefs.edit { putString(KEY_MARKERS, MarkerRecord.toJson(updated)) }
    }

    private companion object {
        private const val KEY_MARKERS = "markers_json"
        private const val KEY_CORRUPT = "markers_json_corrupt"
    }
}