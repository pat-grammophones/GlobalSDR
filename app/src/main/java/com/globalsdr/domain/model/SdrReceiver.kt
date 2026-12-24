/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.model

data class SdrReceiver(
    val id: String,
    val name: String,
    val url: String,
    val host: String,
    val port: Int,
    val protocol: SdrProtocol,
    val lat: Double? = null,
    val lon: Double? = null,
    val country: String? = null,
    val city: String? = null,
    val band: Band? = null,
    val swVersion: String? = null,
    val online: Boolean = false,
    val lastChecked: Long? = null,
    val source: String = "seed",
    val defaultFrequencyHz: Long? = null,
    val defaultMode: DemodMode? = null,
    val squelch: Int? = null,
    val hardware: String? = null,
    val frequencyRanges: String? = null,
    val callsign: String? = null,
    val description: String? = null,
) {
    val urlHash: String by lazy { ReceiverUrl.hash(url) }

    val isWeb888: Boolean get() = protocol == SdrProtocol.WEB888 || swVersion?.contains("Web888", true) == true

    val displayLocation: String
        get() = listOfNotNull(city, country).joinToString(", ").ifEmpty { "Unknown location" }
}

object ReceiverUrl {
    fun normalize(url: String): String {
        val trimmed = url.trim().trimEnd('/')
        val schemeIndex = trimmed.indexOf("://")
        val scheme = if (schemeIndex > 0) trimmed.substring(0, schemeIndex).lowercase() else "http"
        val rest = if (schemeIndex > 0) trimmed.substring(schemeIndex + 3) else trimmed
        val slash = rest.indexOf('/')
        val authority = if (slash >= 0) rest.substring(0, slash) else rest
        val path = if (slash >= 0) rest.substring(slash) else ""
        val at = authority.lastIndexOf('@')
        val withoutCredentials = if (at >= 0) authority.substring(at + 1) else authority
        val colon = withoutCredentials.lastIndexOf(':')
        val host = if (colon >= 0) withoutCredentials.substring(0, colon) else withoutCredentials
        val port = if (colon >= 0) withoutCredentials.substring(colon + 1) else null
        val defaultPort = when (scheme) {
            "https" -> if (port == "443") "" else port.orEmpty()
            "http" -> if (port == "80") "" else port.orEmpty()
            else -> port.orEmpty()
        }
        val hostPort = "$host${if (defaultPort.isEmpty()) "" else ":$defaultPort"}"
        return "$scheme://$hostPort$path"
    }

    fun hash(url: String): String {
        val normalized = normalize(url)
        val bytes = normalized.toByteArray(Charsets.UTF_8)
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
