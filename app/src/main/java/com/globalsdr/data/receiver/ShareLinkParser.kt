/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.receiver

import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import java.net.URI

/**
 * Parses an OpenWebRX/Kiwi share link such as
 * http://host:8073/#freq=89000000,mod=wfm,sql=-150
 * into a receiver target plus the frequency/mode/squelch from the fragment.
 */
data class ShareLinkTarget(
    val host: String,
    val port: Int,
    val scheme: String,
    val protocol: SdrProtocol,
    val frequencyHz: Long? = null,
    val mode: DemodMode? = null,
    val squelch: Int? = null,
)

object ShareLinkParser {
    private val modes = mapOf(
        "am" to DemodMode.AM,
        "lsb" to DemodMode.LSB,
        "usb" to DemodMode.USB,
        "cw" to DemodMode.CW,
        "fm" to DemodMode.FM,
        "nfm" to DemodMode.NFM,
        "wfm" to DemodMode.WFM,
    )

    fun parse(raw: String): ShareLinkTarget? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if ("://" in trimmed) trimmed else "http://$trimmed"
        val fragmentIndex = withScheme.indexOf('#')
        val fragment = if (fragmentIndex >= 0) withScheme.substring(fragmentIndex + 1) else ""
        val urlPart = if (fragmentIndex >= 0) withScheme.substring(0, fragmentIndex) else withScheme
        val uri = runCatching { URI(urlPart) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        val scheme = uri.scheme?.lowercase() ?: "http"
        val port = when {
            uri.port > 0 -> uri.port
            scheme == "https" -> 443
            else -> 80
        }
        val protocol = when {
            host.contains("kiwi", ignoreCase = true) || urlPart.contains("/kiwi", ignoreCase = true) -> SdrProtocol.KIWI
            else -> SdrProtocol.OPENWEBRX
        }
        val params = fragment.split(Regex("[,&]")).mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null else part.substring(0, idx) to part.substring(idx + 1)
        }.toMap()
        return ShareLinkTarget(
            host = host,
            port = port,
            scheme = scheme,
            protocol = protocol,
            frequencyHz = params["freq"]?.toLongOrNull(),
            mode = params["mod"]?.lowercase()?.let { modes[it] },
            squelch = params["sql"]?.toIntOrNull(),
        )
    }
}
