/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.webradio

import android.content.Context
import androidx.core.content.edit
import com.globalsdr.domain.model.Band
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.FilterBandwidth
import java.util.UUID

/**
 * Persistent profiles in the existing SharedPreferences "global_sdr" store.
 * The first run seeds them from the app's bundled frequencies.json (kHz values);
 * user edits and deletions persist across restarts.
 */
class WebradioProfileStore(context: Context) {
    private val appContext: Context = context.applicationContext
    private val prefs = appContext.getSharedPreferences("global_sdr", Context.MODE_PRIVATE)
    private val listKey = "webradio_profiles_v1"
    private val seededKey = "webradio_profiles_seeded_v1"
    private val exampleId = "openwebrx-ad-example"
    private val openwebrxReferenceId = "openwebrx-94199950-reference"
    private val exampleMigratedKey = "webradio_ad_example_migrated_v1"

    @Volatile
    private var cache: List<WebradioProfile>? = null

    /**
     * OpenWebRX's own example profile (ADS-B at 1090 MHz, FM). It is added once
     * to existing installations so users see a concrete, documented example
     * instead of only the bundled frequency list.
     */
    private fun builtInExamples(): List<WebradioProfile> {
        val now = System.currentTimeMillis()
        val ad = WebradioProfile(
            id = exampleId,
            name = "AD — ADS-B 1090",
            frequencyHz = 1_090_000_000L,
            band = Band.UHF,
            mode = DemodMode.FM,
            bandwidthHz = 200_000,
            category = "Utility Stations",
            description = "OpenWebRX example profile: ADS-B at 1090 MHz, FM.",
            favorite = false,
            source = "seed",
            createdAt = now,
            updatedAt = now,
        )
        val reference = WebradioProfile(
            id = openwebrxReferenceId,
            name = "OpenWebRX 94.200 (reference)",
            frequencyHz = 94_199_950L,
            band = Band.VHF,
            mode = DemodMode.WFM,
            bandwidthHz = 200_000,
            category = "Utility Stations",
            description = "Reference OpenWebRX radio: http://62.194.22.38:8073/#freq=94199950,mod=wfm,sql=-150",
            favorite = false,
            source = "seed",
            createdAt = now,
            updatedAt = now,
        )
        return listOf(ad, reference)
    }

    private fun loadStored(): List<WebradioProfile> {
        val stored = prefs.getString(listKey, null)
        if (stored != null) return WebradioProfileCodec.decodeList(stored)
        val seeded = runCatching {
            appContext.assets.open("frequencies.json")
                .bufferedReader().use { it.readText() }
        }.getOrNull()?.let(WebradioProfileCodec::fromFrequencyJson).orEmpty()
        if (seeded.isNotEmpty()) {
            prefs.edit {
                putString(listKey, WebradioProfileCodec.encodeList(seeded))
                putBoolean(seededKey, true)
            }
        }
        return seeded
    }

    fun all(): List<WebradioProfile> {
        cache?.let { return it }
        val base = loadStored()
        val result = if (prefs.getBoolean(exampleMigratedKey, false)) {
            base
        } else {
            val withExamples = builtInExamples().filter { ex -> base.none { it.id == ex.id } }
            val resultList = if (withExamples.isEmpty()) base else base + withExamples
            prefs.edit {
                putString(listKey, WebradioProfileCodec.encodeList(resultList))
                putBoolean(exampleMigratedKey, true)
            }
            resultList
        }
        cache = result
        return result
    }

    fun add(profile: WebradioProfile): WebradioProfile {
        val now = System.currentTimeMillis()
        val clean = profile.copy(
            id = profile.id.ifEmpty { UUID.randomUUID().toString() },
            name = profile.name.ifEmpty { "Profiel" },
            bandwidthHz = profile.bandwidthHz?.let { FilterBandwidth.clamp(it) },
            createdAt = profile.createdAt.takeIf { it > 0 } ?: now,
            updatedAt = now,
        )
        val list = all().toMutableList()
        list.removeAll { it.id == clean.id }
        list.add(clean)
        save(list)
        return clean
    }

    fun update(id: String, transform: (WebradioProfile) -> WebradioProfile): WebradioProfile? {
        val list = all().toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return null
        val updated = transform(list[index]).copy(id = id, updatedAt = System.currentTimeMillis())
        list[index] = updated
        save(list)
        return updated
    }

    fun delete(id: String) {
        val list = all().filterNot { it.id == id }
        save(list)
    }

    fun setFavorite(id: String, favorite: Boolean) {
        update(id) { it.copy(favorite = favorite) }
    }

    private fun save(list: List<WebradioProfile>) {
        prefs.edit { putString(listKey, WebradioProfileCodec.encodeList(list)) }
        cache = list
    }
}