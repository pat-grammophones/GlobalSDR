/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.webradio

import com.globalsdr.domain.model.Band
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.FilterBandwidth
import org.json.JSONArray
import org.json.JSONObject

/**
 * A saved receiver preset: tune the existing SDR to a frequency/mode/bandwidth.
 * Profiles never open a second receiver or a second tuning engine.
 */
data class WebradioProfile(
    val id: String,
    val name: String,
    val frequencyHz: Long,
    val band: Band,
    val mode: DemodMode,
    val bandwidthHz: Int? = null,
    val category: String,
    val description: String = "",
    val favorite: Boolean = false,
    val source: String = "user",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val isSeed: Boolean get() = source == "seed"
}

fun profileBand(frequencyHz: Long, mode: DemodMode): Band = when {
    mode == DemodMode.FM || mode == DemodMode.WFM -> Band.FM
    frequencyHz < 30_000_000L -> Band.HF
    frequencyHz < 300_000_000L -> Band.VHF
    else -> Band.UHF
}

/** Categories are user-facing; the bundled data is mapped to these. */
fun profileCategory(frequencyHz: Long, mode: DemodMode, label: String): String = when {
    label.contains("broadcast", ignoreCase = true) -> "International Broadcasting"
    frequencyHz < 300_000L -> "Longwave"
    frequencyHz < 1_700_000L -> "Medium Wave"
    frequencyHz < 30_000_000L ->
        if (mode in setOf(DemodMode.CW, DemodMode.USB, DemodMode.LSB)) "HF Digital Modes" else "Shortwave"
    else -> "Amateur Radio"
}

object WebradioProfileCodec {

    fun encode(profile: WebradioProfile): String = JSONObject().apply {
        put("id", profile.id)
        put("name", profile.name)
        put("frequencyHz", profile.frequencyHz)
        put("band", profile.band.name)
        put("mode", profile.mode.name)
        put("bandwidthHz", profile.bandwidthHz ?: JSONObject.NULL)
        put("category", profile.category)
        put("description", profile.description)
        put("favorite", profile.favorite)
        put("source", profile.source)
        put("createdAt", profile.createdAt)
        put("updatedAt", profile.updatedAt)
    }.toString()

    fun decode(raw: String?): WebradioProfile? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val o = JSONObject(raw)
            val mode = runCatching { DemodMode.valueOf(o.optString("mode")) }.getOrNull() ?: return null
            val band = runCatching { Band.valueOf(o.optString("band")) }.getOrNull() ?: return null
            val bandwidth = if (o.isNull("bandwidthHz")) null else o.optInt("bandwidthHz", 0).takeIf { it > 0 }
            WebradioProfile(
                id = o.optString("id").ifEmpty { java.util.UUID.randomUUID().toString() },
                name = o.optString("name").ifEmpty { "Profiel" },
                frequencyHz = o.optLong("frequencyHz", 0L),
                band = band,
                mode = mode,
                bandwidthHz = bandwidth?.let { FilterBandwidth.clamp(it) },
                category = o.optString("category").ifEmpty { "Shortwave" },
                description = o.optString("description"),
                favorite = o.optBoolean("favorite", false),
                source = o.optString("source").ifEmpty { "user" },
                createdAt = o.optLong("createdAt", 0L),
                updatedAt = o.optLong("updatedAt", 0L),
            )
        }.getOrNull()
    }

    fun encodeList(profiles: List<WebradioProfile>): String =
        JSONArray(profiles.map { encode(it) }).toString()

    fun decodeList(raw: String?): List<WebradioProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) WebradioProfileCodec.decode(array.optString(i))?.let { add(it) }
        }
    }

    /**
     * The app's bundled frequencies.json stores frequencies in kHz (1610 = 1610 kHz).
     * It is the only seeded source; no station frequencies are invented here.
     */
    fun fromFrequencyJson(json: String): List<WebradioProfile> {
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        val now = System.currentTimeMillis()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val freqKhz = o.optLong("freq", 0L)
                if (freqKhz <= 0L) continue
                val mode = runCatching { DemodMode.valueOf(o.optString("mode").uppercase()) }.getOrNull()
                    ?: continue
                val label = o.optString("label").ifEmpty { "Profiel $i" }
                val hz = freqKhz * 1000L
                if (hz <= 0L || hz > 1_000_000_000L) continue
                add(
                    WebradioProfile(
                        id = "seed-$i",
                        name = label,
                        frequencyHz = hz,
                        band = profileBand(hz, mode),
                        mode = mode,
                        bandwidthHz = FilterBandwidth.defaultFor(mode),
                        category = profileCategory(hz, mode, label),
                        description = "Ingebouwd profiel uit frequencies.json",
                        source = "seed",
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }
        }
    }
}