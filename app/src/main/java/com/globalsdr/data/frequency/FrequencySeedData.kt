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
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val mode = runCatching { DemodMode.valueOf(item.optString("mode").uppercase()) }
                    .getOrDefault(DemodMode.USB)
                add(
                    FrequencyEntry(
                        freq = item.optLong("freq"),
                        mode = mode,
                        label = item.optString("label"),
                    ),
                )
            }
        }
    }
}
