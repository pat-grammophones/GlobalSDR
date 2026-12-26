/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.receiver

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.pow

/** Waterfall heights are stored as a fraction of the scope; keep old or hand-edited
 * values inside the range the UI can actually render. */
internal fun clampWaterfallFraction(value: Float): Float = value.coerceIn(0.12f, 0.88f)

class ReceiverRepository(
    private val context: Context,
    private val api: ReceiverApi,
) {
    private val prefs = context.getSharedPreferences("global_sdr", Context.MODE_PRIVATE)
    private val healthClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .callTimeout(3, TimeUnit.SECONDS)
        .build()
    private val _receivers = MutableStateFlow(load())
    val receivers: StateFlow<List<SdrReceiver>> = _receivers.asStateFlow()
    private val _favorites = MutableStateFlow(loadFavorites())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    fun lastRefreshMillis(): Long = prefs.getLong(LAST_REFRESH, 0L)

    suspend fun refresh(force: Boolean = false): Result<List<SdrReceiver>> = withContext(Dispatchers.IO) {
        val last = prefs.getLong(LAST_REFRESH, 0L)
        val existing = _receivers.value
        if (!force && last > 0 && System.currentTimeMillis() - last < 30 * 60 * 1000L && existing.isNotEmpty()) {
            return@withContext Result.success(existing)
        }

        val results = coroutineScope {
            listOf(
                async { runCatching { api.kiwi() }.getOrDefault(emptyList()) },
                async { runCatching { api.receiverBook() }.getOrDefault(emptyList()) },
                async { runCatching { api.webSdr() }.getOrDefault(emptyList()) },
            ).awaitAll()
        }
        val remote = results.filter { it.isNotEmpty() }.flatMap { it }
        val seed = SeedData.load(context)
        val mergedWithUsers = mergeRefreshResults(remote, seed, existing)
        Log.d(
            "ReceiverRefresh",
            "kiwi=${results[0].size} receiverbook=${results[1].size} websdr=${results[2].size} " +
                "remote=${remote.size} merged=${mergedWithUsers.size}",
        )
        _receivers.value = mergedWithUsers
        save(mergedWithUsers)
        if (remote.isNotEmpty()) {
            prefs.edit { putLong(LAST_REFRESH, System.currentTimeMillis()) }
        }
        Result.success(mergedWithUsers)
    }

    suspend fun initialize() {
        // Names cached from an earlier version may contain HTML markup; clean
        // them in memory and persist so the list/map/top bar never show it.
        val cleaned = _receivers.value.map {
            val name = cleanReceiverName(it.name)
            if (name == it.name) it else it.copy(name = name)
        }
        if (cleaned != _receivers.value) {
            _receivers.value = cleaned
            save(cleaned)
        }
        if (_receivers.value.isEmpty()) {
            val seed = SeedData.load(context)
            _receivers.value = seed
            save(seed)
        }
    }

    suspend fun healthCheck(receiver: SdrReceiver): Boolean = withContext(Dispatchers.IO) {
        val client = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(3, TimeUnit.SECONDS)
            .build()
        val scheme = if (receiver.url.startsWith("https://", true)) "https" else "http"
        val base = "$scheme://${receiver.host}:${receiver.port}"
        val url = when (receiver.protocol) {
            SdrProtocol.KIWI, SdrProtocol.WEB888 -> "$base/status"
            SdrProtocol.OPENWEBRX, SdrProtocol.FMDX -> "$base/status.json"
            SdrProtocol.WEBSDR -> "$base/"
        }
        runCatching {
            healthClient.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
                if (!response.isSuccessful) return@use false
                when (receiver.protocol) {
                    SdrProtocol.OPENWEBRX, SdrProtocol.FMDX -> {
                        val body = response.body?.string().orEmpty()
                        val root = runCatching { JSONObject(body) }.getOrNull()
                        root != null && root.has("receiver")
                    }
                    else -> true
                }
            }
        }.getOrDefault(false)
    }

    /** Saves a batch of check results, keyed by receiver URL, with a single write. */
    suspend fun markOnline(results: Map<String, Boolean>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val updated = _receivers.updateAndGet { list ->
            list.map { receiver ->
                val online = results[receiver.url] ?: return@map receiver
                receiver.copy(online = online, lastChecked = now)
            }
        }
        save(updated)
    }

    suspend fun markOnline(receiver: SdrReceiver, online: Boolean) {
        val updated = _receivers.value.map {
            if (it.urlHash == receiver.urlHash) it.copy(online = online, lastChecked = System.currentTimeMillis()) else it
        }
        _receivers.value = updated
        save(updated)
    }

    /**
     * Adds (or updates) a receiver the user added themselves. User entries are
     * re-added by refresh() so they can't disappear from the live list/cache.
     */
    suspend fun addUserReceiver(
        name: String,
        host: String,
        port: Int,
        protocol: SdrProtocol,
        scheme: String = "http",
        frequencyHz: Long? = null,
        mode: DemodMode? = null,
        squelch: Int? = null,
    ): SdrReceiver = withContext(Dispatchers.IO) {
        val existing = _receivers.value.firstOrNull {
            it.source == "user" && it.host == host && it.port == port
        }
        val url = existing?.url ?: "http://$host:$port/"
        val cleanName = cleanReceiverName(name)
        val receiver = if (existing != null) {
            existing.copy(
                name = cleanName.ifEmpty { existing.name },
                protocol = protocol,
                source = "user",
                online = false,
                squelch = squelch ?: existing.squelch,
            )
        } else {
            SdrReceiver(
                id = "user-$host-$port",
                name = cleanName.ifEmpty { host },
                url = url,
                host = host,
                port = port,
                protocol = protocol,
                source = "user",
                squelch = squelch,
            )
        }
        val updated = _receivers.value.map { if (it.urlHash == receiver.urlHash) receiver else it }
        val list = if (updated.any { it.urlHash == receiver.urlHash }) updated else _receivers.value + receiver
        _receivers.value = list
        save(list)
        if (frequencyHz != null && mode != null) saveTuning(receiver.urlHash, frequencyHz, mode)
        val online = healthCheck(receiver)
        markOnline(receiver, online)
        receiver
    }

    suspend fun removeUserReceiver(urlHash: String) = withContext(Dispatchers.IO) {
        val list = _receivers.value.filterNot { it.urlHash == urlHash && it.source == "user" }
        _receivers.value = list
        save(list)
    }

    suspend fun toggleFavorite(urlHash: String) = withContext(Dispatchers.IO) {
        val current = _favorites.value
        val updated = if (urlHash in current) current - urlHash else current + urlHash
        _favorites.value = updated
        prefs.edit { putStringSet(FAVORITES, updated) }
    }

    private fun loadFavorites(): Set<String> =
        prefs.getStringSet(FAVORITES, null)?.toSet() ?: emptySet()

    suspend fun saveTuning(urlHash: String, frequencyHz: Long, mode: DemodMode) = withContext(Dispatchers.IO) {
        prefs.edit {
            putString("tune_freq_$urlHash", frequencyHz.toString())
            putString("tune_mode_$urlHash", mode.name)
        }
    }

    fun loadTuning(urlHash: String): Pair<Long, DemodMode>? {
        val frequency = prefs.getString("tune_freq_$urlHash", null)?.toLongOrNull() ?: return null
        val mode = prefs.getString("tune_mode_$urlHash", null)
            ?.let { runCatching { DemodMode.valueOf(it) }.getOrNull() } ?: return null
        return frequency to mode
    }

    /** Persisted waterfall height as a fraction of the available scope height. */
    fun loadWaterfallFraction(urlHash: String): Float? {
        val value = prefs.getFloat("waterfall_frac_$urlHash", Float.NaN)
        return value.takeIf { !it.isNaN() && it > 0f && it < 1f }?.let(::clampWaterfallFraction)
    }

    suspend fun saveWaterfallFraction(urlHash: String, fraction: Float) = withContext(Dispatchers.IO) {
        prefs.edit { putFloat("waterfall_frac_$urlHash", clampWaterfallFraction(fraction)) }
    }

    // ---- Per-receiver settings and local bookmarks -------------------------

    data class ReceiverSettings(
        val volume: Float = 1f,
        val squelch: Int = -150,
        val zoomCenterHz: Long? = null,
        val zoomSpanHz: Long? = null,
        val waterfallMinDb: Float = -120f,
        val waterfallMaxDb: Float = -20f,
        val spectrumEnabled: Boolean = true,
        val remember: Boolean = true,
    )

    data class AppBookmark(
        val id: String,
        val frequencyHz: Long,
        val mode: DemodMode,
        val label: String,
    )

    private fun settingsKey(hash: String) = "settings_$hash"
    private fun bookmarksKey(hash: String) = "bookmarks_$hash"

    fun loadSettings(urlHash: String): ReceiverSettings {
        val raw = prefs.getString(settingsKey(urlHash), null) ?: return ReceiverSettings()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return ReceiverSettings()
        return ReceiverSettings(
            volume = root.optDouble("volume", 1.0).toFloat().coerceIn(0f, 1f),
            squelch = root.optInt("squelch", -150).coerceIn(-150, 0),
            zoomCenterHz = if (root.isNull("zoomCenterHz")) null else root.optLong("zoomCenterHz", 0L).takeIf { it > 0L },
            zoomSpanHz = if (root.isNull("zoomSpanHz")) null else root.optLong("zoomSpanHz", 0L).takeIf { it > 0L },
            waterfallMinDb = root.optDouble("waterfallMinDb", -120.0).toFloat(),
            waterfallMaxDb = root.optDouble("waterfallMaxDb", -20.0).toFloat(),
            spectrumEnabled = root.optBoolean("spectrumEnabled", true),
            remember = root.optBoolean("remember", true),
        )
    }

    suspend fun saveSettings(urlHash: String, settings: ReceiverSettings) = withContext(Dispatchers.IO) {
        if (!settings.remember) {
            prefs.edit { remove(settingsKey(urlHash)) }
            return@withContext
        }
        val json = JSONObject()
            .put("volume", settings.volume)
            .put("squelch", settings.squelch)
            .put("zoomCenterHz", settings.zoomCenterHz ?: JSONObject.NULL)
            .put("zoomSpanHz", settings.zoomSpanHz ?: JSONObject.NULL)
            .put("waterfallMinDb", settings.waterfallMinDb)
            .put("waterfallMaxDb", settings.waterfallMaxDb)
            .put("spectrumEnabled", settings.spectrumEnabled)
            .put("remember", true)
        prefs.edit { putString(settingsKey(urlHash), json.toString()) }
    }

    fun clearSettings(urlHash: String) {
        prefs.edit { remove(settingsKey(urlHash)) }
    }

    fun loadBookmarks(urlHash: String): List<AppBookmark> {
        val raw = prefs.getString(bookmarksKey(urlHash), null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val mode = runCatching { DemodMode.valueOf(o.optString("mode")) }.getOrNull() ?: continue
                add(
                    AppBookmark(
                        id = o.optString("id"),
                        frequencyHz = o.optLong("frequencyHz", 0L),
                        mode = mode,
                        label = o.optString("label", "Bookmark"),
                    ),
                )
            }
        }
    }

    private fun saveBookmarks(urlHash: String, bookmarks: List<AppBookmark>) {
        val array = JSONArray()
        bookmarks.forEach { b ->
            array.put(
                JSONObject()
                    .put("id", b.id)
                    .put("frequencyHz", b.frequencyHz)
                    .put("mode", b.mode.name)
                    .put("label", b.label),
            )
        }
        prefs.edit { putString(bookmarksKey(urlHash), array.toString()) }
    }

    suspend fun addBookmark(urlHash: String, frequencyHz: Long, mode: DemodMode, label: String) = withContext(Dispatchers.IO) {
        val bookmarks = loadBookmarks(urlHash).toMutableList()
        if (bookmarks.none { it.frequencyHz == frequencyHz && it.mode == mode }) {
            bookmarks.add(AppBookmark(java.util.UUID.randomUUID().toString(), frequencyHz, mode, label))
        }
        saveBookmarks(urlHash, bookmarks)
    }

    suspend fun renameBookmark(urlHash: String, id: String, label: String) = withContext(Dispatchers.IO) {
        saveBookmarks(
            urlHash,
            loadBookmarks(urlHash).map { if (it.id == id) it.copy(label = label) else it },
        )
    }

    suspend fun deleteBookmark(urlHash: String, id: String) = withContext(Dispatchers.IO) {
        saveBookmarks(urlHash, loadBookmarks(urlHash).filterNot { it.id == id })
    }

    fun lastReceiverHash(): String? = prefs.getString(LAST_RECEIVER, null)

    suspend fun setLastReceiver(urlHash: String) = withContext(Dispatchers.IO) {
        prefs.edit { putString(LAST_RECEIVER, urlHash) }
    }

    suspend fun nearestOnlineAlternatives(
        receiver: SdrReceiver,
        limit: Int = 3,
        maxRadiusKm: Double = 500.0,
    ): List<SdrReceiver> =
        selectOnlineAlternatives(_receivers.value, receiver, limit, maxRadiusKm)

    private fun save(list: List<SdrReceiver>) {
        val array = JSONArray()
        list.forEach { r ->
            array.put(JSONObject()
                .put("id", r.id)
                .put("name", r.name)
                .put("url", r.url)
                .put("host", r.host)
                .put("port", r.port)
                .put("protocol", r.protocol.name)
                .put("lat", r.lat ?: JSONObject.NULL)
                .put("lon", r.lon ?: JSONObject.NULL)
                .put("country", r.country ?: JSONObject.NULL)
                .put("city", r.city ?: JSONObject.NULL)
                .put("band", r.band?.name ?: JSONObject.NULL)
                .put("swVersion", r.swVersion ?: JSONObject.NULL)
                .put("online", r.online)
                .put("lastChecked", r.lastChecked ?: 0L)
                .put("source", r.source)
                .put("squelch", r.squelch ?: JSONObject.NULL))
        }
        prefs.edit { putString(KEY_RECEIVERS, array.toString()) }
    }

    private fun load(): List<SdrReceiver> {
        val raw = prefs.getString(KEY_RECEIVERS, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val protocol = runCatching { SdrProtocol.valueOf(o.optString("protocol")) }.getOrDefault(SdrProtocol.KIWI)
                val band = runCatching { com.globalsdr.domain.model.Band.valueOf(o.optString("band")) }.getOrDefault(com.globalsdr.domain.model.Band.HF)
                add(
                    SdrReceiver(
                        id = o.optString("id"),
                        name = cleanReceiverName(o.optString("name")),
                        url = o.optString("url"),
                        host = o.optString("host"),
                        port = o.optInt("port"),
                        protocol = protocol,
                        lat = if (o.isNull("lat")) null else o.optDouble("lat"),
                        lon = if (o.isNull("lon")) null else o.optDouble("lon"),
                        country = if (o.isNull("country")) null else o.optString("country"),
                        city = if (o.isNull("city")) null else o.optString("city"),
                        band = band,
                        swVersion = if (o.isNull("swVersion")) null else o.optString("swVersion"),
                        online = o.optBoolean("online"),
                        lastChecked = if (o.isNull("lastChecked")) null else o.optLong("lastChecked"),
                        source = o.optString("source"),
                        squelch = if (o.isNull("squelch")) null else o.optInt("squelch"),
                    ),
                )
            }
        }
    }

    companion object {
        private const val KEY_RECEIVERS = "receivers_json"
        private const val LAST_REFRESH = "last_refresh_ms"
        private const val LAST_RECEIVER = "last_receiver_hash"
        private const val FAVORITES = "favorite_hashes"
        fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = Math.sin(dLat / 2).pow(2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2).pow(2)
            return 2 * r * Math.asin(Math.sqrt(a))
        }
    }
}

/**
 * Merges live/seed receivers with the cached list, restoring online flags and
 * keeping user entries that are not present in the remote/seed data.
 */
internal fun mergeRefreshResults(
    remote: List<SdrReceiver>,
    seed: List<SdrReceiver>,
    existing: List<SdrReceiver>,
): List<SdrReceiver> {
    val onlineStatus = existing.associate { it.urlHash to it.online }
    val merged = ReceiverMerge.merge(remote, seed)
        .map { it.copy(online = onlineStatus[it.urlHash] ?: false) }
    val userEntries = existing.filter { it.source == "user" }
    return merged + userEntries.filter { candidate ->
        merged.none { it.urlHash == candidate.urlHash }
    }
}

/** Online alternatives within [maxRadiusKm], excluding [receiver] itself. */
internal fun selectOnlineAlternatives(
    all: List<SdrReceiver>,
    receiver: SdrReceiver,
    limit: Int,
    maxRadiusKm: Double,
): List<SdrReceiver> {
    val receiverLat = receiver.lat
    val receiverLon = receiver.lon
    if (receiverLat == null || receiverLon == null) {
        return all.filter { it.online && it.urlHash != receiver.urlHash }.take(limit)
    }
    return all
        .filter { it.online && it.urlHash != receiver.urlHash }
        .filter { it.lat != null && it.lon != null }
        .mapNotNull { candidate ->
            val lat = candidate.lat
            val lon = candidate.lon
            if (lat == null || lon == null) null
            else candidate to ReceiverRepository.distanceKm(receiverLat, receiverLon, lat, lon)
        }
        .filter { it.second <= maxRadiusKm }
        .sortedBy { it.second }
        .take(limit)
        .map { it.first }
}
