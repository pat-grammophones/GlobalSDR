/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.receiver

import android.content.Context
import android.util.Log
import com.globalsdr.domain.model.Band
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import com.globalsdr.domain.model.ReceiverUrl
import kotlin.text.RegexOption
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.regex.Pattern

interface ReceiverApi {
    suspend fun kiwi(): List<SdrReceiver>
    suspend fun receiverBook(): List<SdrReceiver>
    suspend fun webSdr(): List<SdrReceiver>
}

data class ParsedUrl(val scheme: String, val host: String, val port: Int)

fun parseUrl(url: String): ParsedUrl {
    val normalized = url.trim()
        .replaceFirst("^wss://", "https://")
        .replaceFirst("^ws://", "http://")
    val uri = runCatching { URI(normalized) }.getOrNull()
        ?: return ParsedUrl("http", "localhost", 80)
    val scheme = uri.scheme?.lowercase() ?: "http"
    val host = uri.host ?: "localhost"
    val port = when {
        uri.port > 0 -> uri.port
        scheme == "https" -> 443
        else -> 80
    }
    return ParsedUrl(scheme, host, port)
}

fun bandFromUrl(url: String): Band? = when {
    Regex("""(160|90|75|60|49|41|31|25|20|17|15|12|10)\d{3}""", RegexOption.IGNORE_CASE).containsMatchIn(url) -> Band.HF
    else -> null
}

class RemoteReceiverApi(
    private val client: OkHttpClient,
    private val context: Context,
) : ReceiverApi {

    override suspend fun kiwi(): List<SdrReceiver> =
        fetchText("http://rx.linkfanel.net/kiwisdr_com.js") { body ->
            val arrayText = extractJsArray(body, "kiwisdr_com")
            if (arrayText == null) {
                Log.d("ReceiverFetch", "kiwi array not found")
                emptyList()
            } else {
                Log.d("ReceiverFetch", "kiwi array bytes=${arrayText.length}")
                parseKiwi(arrayText)
            }
        }

    override suspend fun receiverBook(): List<SdrReceiver> {
        // The live map page embeds the full receiver list as a JS array; the
        // /api/v1/receivers endpoint returns 404, so parse the map page first.
        val fromMap = fetchText("https://www.receiverbook.de/map") { html ->
            parseReceiverBookMapPage(html)
        }
        if (fromMap.isNotEmpty()) return fromMap
        return fetchJson("https://www.receiverbook.de/api/v1/receivers") { body -> parseReceiverBook(body) }
    }

    override suspend fun webSdr(): List<SdrReceiver> {
        val direct = fetchText("https://www.websdr.org/") { html -> parseWebSdrPage(html, "https://www.websdr.org") }
        if (direct.isNotEmpty()) return direct
        // websdr.org is a frames page; follow the frame and parse its receiver list.
        val frameUrls = Regex("""(?:src|href)=["']([^"']+\.(?:php|asp|html?)(?:\?[^"']*)?)["']""", RegexOption.IGNORE_CASE)
            .findAll(fetchTextRaw("https://www.websdr.org/"))
            .map { it.groupValues[1] }
            .filter { it.contains("websdr", ignoreCase = true) || it.startsWith("/") }
            .map { if (it.startsWith("http")) it else "https://www.websdr.org$it" }
            .distinct()
            .take(8)
        val combined = mutableListOf<SdrReceiver>()
        for (url in frameUrls) {
            combined += fetchText(url) { html -> parseWebSdrPage(html, url) }
        }
        return if (combined.isNotEmpty()) combined.distinctBy { it.urlHash } else SeedData.load(context)
    }

    private suspend fun fetchJson(url: String, mapper: (String) -> List<SdrReceiver>): List<SdrReceiver> =
        fetchText(url) { body -> mapper(body) }

    private suspend fun fetchText(url: String, mapper: (String) -> List<SdrReceiver>): List<SdrReceiver> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Android) GlobalSDR/1.0")
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                Log.d("ReceiverFetch", "$url -> ${response.code} bytes=${body.length}")
                if (!response.isSuccessful) return@withContext emptyList<SdrReceiver>()
                mapper(body)
            }
            }.getOrDefault(emptyList())
        }

    private suspend fun fetchTextRaw(url: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android) GlobalSDR/1.0")
                .get()
                .build()
            client.newCall(request).execute().use { it.body?.string().orEmpty() }
        }.getOrDefault("")
    }

    private fun parseKiwi(body: String): List<SdrReceiver> {
        // The published list has a trailing comma before the closing bracket,
        // which org.json rejects; tolerate it.
        val cleaned = Regex(",(\\s*\\])").replace(body, "$1")
        val array = runCatching { JSONArray(body) }.getOrNull()
            ?: runCatching { JSONArray(cleaned) }.getOrNull()
            ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val url = item.optString("url").ifEmpty { item.optString("web") }
                if (url.isEmpty()) continue
                if (item.optString("offline").equals("yes", ignoreCase = true)) continue
                val sw = item.optString("sw_version").ifEmpty { item.optString("revision") }
                val protocol = if (sw.contains("Web888", ignoreCase = true)) SdrProtocol.WEB888 else SdrProtocol.KIWI
                add(toReceiver(item, url, protocol, "kiwi"))
            }
        }
    }

    /** Extracts the largest [name] = [ ... ] JS array from a page. */
    private fun extractJsArray(html: String, name: String): String? {
        val best: String? = null
        var found: String? = null
        val regex = Regex("""(?:window\.)?$name\s*=\s*(\[)""", RegexOption.IGNORE_CASE)
        for (m in regex.findAll(html)) {
            val start = m.groups[1]?.range?.first ?: continue
            var depth = 0
            var i = start
            var instr: Char? = null
            var esc = false
            while (i < html.length) {
                val c = html[i]
                if (instr != null) {
                    if (esc) esc = false
                    else if (c == '\\') esc = true
                    else if (c == instr) instr = null
                } else {
                    when (c) {
                        '\'', '\"', '`' -> instr = c
                        '[' -> depth++
                        ']' -> {
                            depth--
                            if (depth == 0) {
                                val candidate = html.substring(start, i + 1)
                                if (found == null || candidate.length > found.length) found = candidate
                                break
                            }
                        }
                    }
                }
                i++
            }
        }
        return found ?: best
    }

    /** Parses the receiverbook map page: parents each hold a nested "receivers" array. */
    private fun parseReceiverBookMapPage(html: String): List<SdrReceiver> {
        val raw = extractJsArray(html, "receivers") ?: return emptyList()
        val parents = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<SdrReceiver>()
        for (p in 0 until parents.length()) {
            val parent = parents.optJSONObject(p) ?: continue
            val coords = parent.optJSONObject("location")?.optJSONArray("coordinates")
            val lat = coords?.optDouble(1) ?: if (parent.has("lat")) parent.optDouble("lat") else null
            val lon = coords?.optDouble(0) ?: if (parent.has("lon")) parent.optDouble("lon") else null
            val nested = parent.optJSONArray("receivers") ?: JSONArray()
            for (r in 0 until nested.length()) {
                val item = nested.optJSONObject(r) ?: continue
                val url = item.optString("url").ifEmpty { parent.optString("url") }
                if (url.isEmpty()) continue
                val type = item.optString("type").ifEmpty { parent.optString("type") }
                val protocol = when {
                    type.contains("Kiwi", ignoreCase = true) -> SdrProtocol.KIWI
                    type.contains("WebSDR", ignoreCase = true) -> SdrProtocol.WEBSDR
                    type.contains("Web888", ignoreCase = true) -> SdrProtocol.WEB888
                    else -> SdrProtocol.OPENWEBRX
                }
                out += SdrReceiver(
                    id = "receiverbook-${ReceiverUrl.hash(url)}",
                    name = cleanReceiverName(item.optString("label").ifEmpty { parent.optString("label") }),
                    url = url,
                    host = parseUrl(url).host,
                    port = parseUrl(url).port,
                    protocol = protocol,
                    lat = lat,
                    lon = lon,
                    band = bandFromUrl(url),
                    swVersion = item.optString("version").ifEmpty { null },
                    source = "receiverbook",
                    hardware = item.optString("hardware").ifEmpty { parent.optString("hardware") }.ifEmpty { null },
                    frequencyRanges = item.optString("bands").ifEmpty { parent.optString("bands") }.ifEmpty { null },
                    callsign = item.optString("callsign").ifEmpty { null },
                    description = item.optString("description").ifEmpty { null },
                )
            }
        }
        return out.distinctBy { it.urlHash }
    }

    private fun parseReceiverBook(body: String): List<SdrReceiver> {
        val root = runCatching { JSONObject(body) }.getOrNull()
        val array = when {
            root == null -> runCatching { JSONArray(body) }.getOrNull() ?: return emptyList()
            root.has("items") -> root.optJSONArray("items") ?: return emptyList()
            root.has("receivers") -> root.optJSONArray("receivers") ?: return emptyList()
            else -> JSONArray()
        }
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                if (item.optString("type").ifEmpty { "openwebrx" }.lowercase() != "openwebrx") continue
                val url = item.optString("url").ifEmpty { item.optString("web") }
                if (url.isEmpty()) continue
                add(toReceiver(item, url, SdrProtocol.OPENWEBRX, "receiverbook"))
            }
        }
    }

    private fun parseWebSdrPage(html: String, baseUrl: String): List<SdrReceiver> {
        val linkPattern = Pattern.compile(
            """href=["']([^"']*?)["'][^>]*>(.*?)</a>""",
            Pattern.CASE_INSENSITIVE or Pattern.DOTALL,
        )
        val out = mutableListOf<SdrReceiver>()
        val matcher = linkPattern.matcher(html)
        while (matcher.find()) {
            val href = matcher.group(1) ?: continue
            if (!href.startsWith("/") && !href.startsWith("http")) continue
            if (href.contains(".css") || href.contains(".js") || href.contains("favicon")) continue
            val text = Regex("<[^>]+>").replace(matcher.group(2) ?: "", " ").trim()
            if (text.isEmpty() || text.length < 3) continue
            val url = when {
                href.startsWith("http") -> href
                href.startsWith("/") -> baseUrl.trimEnd('/') + href
                else -> null
            } ?: continue
            val parsed = parseUrl(url)
            out += SdrReceiver(
                id = "websdr-${url.hashCode()}",
                name = cleanReceiverName(text.take(80)),
                url = url,
                host = parsed.host,
                port = parsed.port,
                protocol = SdrProtocol.WEBSDR,
                band = Band.HF,
                source = "websdr",
            )
        }
        return out.distinctBy { it.urlHash }
    }

    private fun toReceiver(
        item: JSONObject,
        url: String,
        protocol: SdrProtocol,
        source: String,
    ): SdrReceiver {
        val parsed = parseUrl(url)
        val lat = if (item.has("lat") && !item.isNull("lat")) item.optDouble("lat") else null
        val lon = if (item.has("lon") && !item.isNull("lon")) item.optDouble("lon") else null
        val lat2 = if (lat == null && item.has("latitude") && !item.isNull("latitude")) item.optDouble("latitude") else null
        val lon2 = if (lon == null && item.has("longitude") && !item.isNull("longitude")) item.optDouble("longitude") else null
        val lat3 = if (lat == null && item.has("loc")) item.optString("loc").substringBefore(',').toDoubleOrNull() else null
        val lon3 = if (lon == null && item.has("loc")) item.optString("loc").substringAfter(',', "").toDoubleOrNull() else null
        val gps = item.optString("gps").ifEmpty { null }
        val gpsLat = gps?.substringBefore(',')?.trim('(', ')', ' ')?.toDoubleOrNull()
        val gpsLon = gps?.substringAfter(',', "")?.trim('(', ')', ' ')?.toDoubleOrNull()
        val sw = item.optString("sw_version").ifEmpty { item.optString("revision") }
        val band = when (item.optString("band").uppercase()) {
            "VHF" -> Band.VHF
            "UHF" -> Band.UHF
            "FM" -> Band.FM
            else -> bandFromUrl(url)
        }
        return SdrReceiver(
            id = "${protocol.name.lowercase()}-${ReceiverUrl.hash(url)}",
            name = cleanReceiverName(
                item.optString("name").ifEmpty {
                    item.optString("title").ifEmpty { item.optString("station").ifEmpty { url } }
                },
            ),
            url = url,
            host = parsed.host,
            port = parsed.port,
            protocol = protocol,
            lat = lat ?: lat2 ?: lat3 ?: gpsLat,
            lon = lon ?: lon2 ?: lon3 ?: gpsLon,
            country = item.optString("country").ifEmpty { null },
            city = item.optString("city").ifEmpty { null },
            band = band,
            swVersion = sw.ifEmpty { null },
            source = source,
            hardware = item.optString("sdr_hw").ifEmpty { item.optString("hardware") }.ifEmpty { null },
            frequencyRanges = item.optString("bands").ifEmpty { item.optString("frequency_ranges") }.ifEmpty { null },
            callsign = item.optString("callsign").ifEmpty { null },
            description = item.optString("description").ifEmpty { null },
        )
    }
}
