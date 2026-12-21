/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.frequency

import android.content.Context
import androidx.core.content.edit
import com.globalsdr.domain.model.DemodMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class FrequencyRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("global_sdr", Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(buildEntries())
    val entries: StateFlow<List<FrequencyEntry>> = _entries.asStateFlow()

    suspend fun addCustom(freq: Long, mode: DemodMode, label: String) = withContext(Dispatchers.IO) {
        val custom = loadCustom().toMutableList()
        custom.add(CustomFrequency(System.currentTimeMillis(), freq, mode.name, label))
        saveCustom(custom)
        _entries.value = buildEntries()
    }

    suspend fun deleteCustom(id: Long) = withContext(Dispatchers.IO) {
        saveCustom(loadCustom().filterNot { it.id == id })
        _entries.value = buildEntries()
    }

    private fun buildEntries(): List<FrequencyEntry> {
        val custom = loadCustom().map {
            FrequencyEntry(it.freq, runCatching { DemodMode.valueOf(it.mode) }.getOrDefault(DemodMode.USB), it.label, true)
        }
        return (FrequencySeedData.load(context) + custom)
            .distinctBy { it.freq to it.mode.name }
            .sortedBy { it.freq }
    }

    private fun loadCustom(): List<CustomFrequency> {
        val raw = prefs.getString(KEY_CUSTOM, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                add(CustomFrequency(o.optLong("id"), o.optLong("freq"), o.optString("mode"), o.optString("label")))
            }
        }
    }

    private fun saveCustom(list: List<CustomFrequency>) {
        val array = JSONArray()
        list.forEach {
            array.put(JSONObject().put("id", it.id).put("freq", it.freq).put("mode", it.mode).put("label", it.label))
        }
        prefs.edit { putString(KEY_CUSTOM, array.toString()) }
    }

    data class CustomFrequency(val id: Long, val freq: Long, val mode: String, val label: String)

    companion object {
        private const val KEY_CUSTOM = "custom_frequencies_json"
    }
}
