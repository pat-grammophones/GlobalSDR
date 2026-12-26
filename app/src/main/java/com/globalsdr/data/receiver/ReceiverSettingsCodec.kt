package com.globalsdr.data.receiver

import org.json.JSONObject

/**
 * Pure JSON codec for per-receiver settings, kept separate from SharedPreferences
 * so it can be unit-tested without an Android runtime.
 */
internal object ReceiverSettingsCodec {

    fun encode(settings: ReceiverRepository.ReceiverSettings): String {
        val json = JSONObject()
            .put("volume", settings.volume)
            .put("squelch", settings.squelch)
            .put("zoomCenterHz", settings.zoomCenterHz ?: JSONObject.NULL)
            .put("zoomSpanHz", settings.zoomSpanHz ?: JSONObject.NULL)
            .put("waterfallMinDb", settings.waterfallMinDb)
            .put("waterfallMaxDb", settings.waterfallMaxDb)
            .put("spectrumEnabled", settings.spectrumEnabled)
            .put("bandwidthHz", settings.bandwidthHz ?: JSONObject.NULL)
            .put("bandwidthMode", settings.bandwidthMode ?: JSONObject.NULL)
            .put("remember", true)
        return json.toString()
    }

    fun decode(raw: String?): ReceiverRepository.ReceiverSettings {
        if (raw == null) return ReceiverRepository.ReceiverSettings()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return ReceiverRepository.ReceiverSettings()
        val volume = root.optDouble("volume", 1.0).toFloat().coerceIn(0f, 1f)
        val squelch = root.optInt("squelch", -150).coerceIn(-150, 0)
        val minDb = root.optDouble("waterfallMinDb", -120.0).toFloat().coerceIn(-120f, 0f)
        val requestedMax = root.optDouble("waterfallMaxDb", -20.0).toFloat().coerceIn(-120f, 0f)
        val maxDb = if (requestedMax <= minDb) (minDb + 10f).coerceAtMost(0f) else requestedMax
        return ReceiverRepository.ReceiverSettings(
            volume = volume,
            squelch = squelch,
            zoomCenterHz = if (root.isNull("zoomCenterHz")) null else root.optLong("zoomCenterHz", 0L).takeIf { it > 0L },
            zoomSpanHz = if (root.isNull("zoomSpanHz")) null else root.optLong("zoomSpanHz", 0L).takeIf { it > 0L },
            waterfallMinDb = minDb,
            waterfallMaxDb = maxDb,
            spectrumEnabled = root.optBoolean("spectrumEnabled", true),
            bandwidthHz = if (root.isNull("bandwidthHz")) null else root.optInt("bandwidthHz", 0).takeIf { it > 0 },
            bandwidthMode = if (root.isNull("bandwidthMode")) null else root.optString("bandwidthMode"),
            remember = root.optBoolean("remember", true),
        )
    }
}