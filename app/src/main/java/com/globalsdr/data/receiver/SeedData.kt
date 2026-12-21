/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.receiver

import android.content.Context
import com.globalsdr.domain.model.Band
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import org.json.JSONArray

object SeedData {
    fun load(context: Context): List<SdrReceiver> {
        val json = runCatching {
            context.assets.open("receivers_seed.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return emptyList()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val url = item.optString("url")
                if (url.isEmpty()) continue
                val protocol = when (item.optString("protocol").uppercase()) {
                    "WEB888" -> SdrProtocol.WEB888
                    "OPENWEBRX" -> SdrProtocol.OPENWEBRX
                    "WEBSDR" -> SdrProtocol.WEBSDR
                    "FMDX" -> SdrProtocol.FMDX
                    else -> SdrProtocol.KIWI
                }
                val band = when (item.optString("band").uppercase()) {
                    "VHF" -> Band.VHF
                    "UHF" -> Band.UHF
                    "FM" -> Band.FM
                    else -> Band.HF
                }
                add(
                    SdrReceiver(
                        id = "${protocol.name.lowercase()}-${url.hashCode()}",
                        name = item.optString("name").ifEmpty { url },
                        url = url,
                        host = item.optString("host").ifEmpty { parseUrl(url).host },
                        port = if (item.has("port")) item.optInt("port") else parseUrl(url).port,
                        protocol = protocol,
                        lat = if (item.has("lat")) item.optDouble("lat") else null,
                        lon = if (item.has("lon")) item.optDouble("lon") else null,
                        country = item.optString("country").ifEmpty { null },
                        city = item.optString("city").ifEmpty { null },
                        band = band,
                        swVersion = item.optString("sw_version").ifEmpty { null },
                        source = "seed",
                        defaultFrequencyHz = if (item.has("defaultFreq")) item.optLong("defaultFreq") else null,
                        defaultMode = item.optString("defaultMode").ifEmpty { null }
                            ?.let { runCatching { DemodMode.valueOf(it.uppercase()) }.getOrNull() },
                    ),
                )
            }
        }
    }
}
