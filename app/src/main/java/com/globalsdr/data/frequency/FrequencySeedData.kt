/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.frequency

import android.content.Context
import com.globalsdr.domain.model.DemodMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray

data class FrequencyEntry(
    val freq: Long,
    val mode: DemodMode,
    val label: String,
    val custom: Boolean = false,
)

object FrequencySeedData {
    fun load(context: Context): List<FrequencyEntry> {
        val json = runCatching {
            context.assets.open("frequencies.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return emptyList()
        return parse(json)
    }

    /**
     * The seed file mixes units: most entries are kHz (1610 = 1.610 MHz), a
     * handful of band examples are MHz (100 = 100 MHz). The explicit `unit`
     * field wins; without it the historical default is kHz. Everything is
     * converted to Hz here so the dial, the list and the markers agree.
     */
    internal fun parse(json: String): List<FrequencyEntry> {
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val mode = runCatching { DemodMode.valueOf(item.optString("mode").uppercase()) }
                    .getOrDefault(DemodMode.USB)
                val unit = item.optString("unit").lowercase()
                val factor = when (unit) {
                    "mhz" -> 1_000_000.0
                    "hz" -> 1.0
                    else -> 1_000.0 // kHz (historical default)
                }
                val freq = Math.round(item.optDouble("freq") * factor).toLong()
                add(
                    FrequencyEntry(
                        freq = freq,
                        mode = mode,
                        label = item.optString("label"),
                    ),
                )
            }
        }
    }
}
