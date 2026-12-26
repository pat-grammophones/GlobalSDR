/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.model

/**
 * What a server can actually demodulate.
 *
 * The app must not offer modes the server cannot demodulate: the server would
 * ignore the mode change and the audio would keep the old mode. Therefore the
 * mode row is built from [ModeSupport], using the modulations the server
 * advertises when it advertises them, and a conservative protocol default
 * otherwise. Unknown modes are hidden from the row and named in the explanation
 * under it instead of being presented as working buttons.
 */
object ModeSupport {
    /** Order used by the mode row. */
    val ANALOG_ORDER: List<DemodMode> =
        listOf(DemodMode.FM, DemodMode.NFM, DemodMode.WFM, DemodMode.AM, DemodMode.LSB, DemodMode.USB, DemodMode.CW)

    /** Extra modes requested by the user, in display order. */
    val EXTRA_ORDER: List<DemodMode> = listOf(
        DemodMode.SAM,
        DemodMode.BCFM,
        DemodMode.IQ,
        DemodMode.DMR,
        DemodMode.DSTAR,
        DemodMode.NXDN,
        DemodMode.YSF,
        DemodMode.P25,
        DemodMode.DAB,
        DemodMode.HDR,
    )

    /** Digital modes that are selectable when the server reports them. */
    val DIGITAL_ORDER: List<DemodMode> = listOf(
        DemodMode.FT8, DemodMode.FT4, DemodMode.JS8, DemodMode.WSPR,
        DemodMode.JT9, DemodMode.APRS, DemodMode.RTTY, DemodMode.PSK,
        DemodMode.FUSION, DemodMode.WINS,
    )

    /** Decoders (not demodulators) a server may advertise. */
    val DECODER_ORDER: List<String> = listOf("ADS-B", "DRM", "HFDL", "UAS", "SAT")

    private val KIKI_ANALOG = setOf("am", "fm", "nfm", "usb", "lsb", "cw")
    private val WEB_ANALOG = setOf("am", "fm", "nfm", "usb", "lsb", "cw", "wfm")
    private val OWRX_ANALOG = setOf("am", "fm", "nfm", "usb", "lsb", "cw", "wfm")

    /** Normalises a server modulation string ("D-STAR", "dstar", " D-STAR " -> "dstar"). */
    fun normalize(raw: String): String = raw.trim().lowercase().replace("_", "-").replace(" ", "-")

    /** Comparison form: D-STAR, dstar and D STAR all become "dstar". */
    fun normalizeKey(raw: String): String = normalize(raw).replace("-", "")

    /**
     * True when [mode] can be demodulated by this server.
     *
     * @param reportedModulations lower-case modulation names the server sent in
     *   its "modes" message; empty when the protocol does not report them.
     */
    fun supports(
        mode: DemodMode,
        reportedModulations: Set<String>,
        protocol: SdrProtocol,
    ): Boolean {
        val key = normalizeKey(mode.name)
        val reported = reportedModulations.map(::normalizeKey).toSet()
        return when (protocol) {
            SdrProtocol.KIWI -> key in KIKI_ANALOG
            SdrProtocol.OPENWEBRX, SdrProtocol.FMDX ->
                // OpenWebRX always demodulates the analogue modes. Extra modes
                // are offered only when the server lists them; without a report
                // we cannot claim support we did not observe.
                key in OWRX_ANALOG || (reported.isNotEmpty() && key in reported)
            SdrProtocol.WEBSDR, SdrProtocol.WEB888 -> key in WEB_ANALOG || (reported.isNotEmpty() && key in reported)
        }
    }

    /** Analog modes this server can demodulate, in display order. */
    fun analogModes(reportedModulations: Set<String>, protocol: SdrProtocol): List<DemodMode> =
        ANALOG_ORDER.filter { supports(it, reportedModulations, protocol) }

    /** Extra (SAM, BCFM, IQ, DMR, D-Star, NXDN, YSF, P25, DAB, HDR) that are supported. */
    fun extraModes(reportedModulations: Set<String>, protocol: SdrProtocol): List<DemodMode> =
        EXTRA_ORDER.filter { supports(it, reportedModulations, protocol) }

    /** Digital modes (FT8, APRS, ...) that are supported. */
    fun digitalModes(reportedModulations: Set<String>, protocol: SdrProtocol): List<DemodMode> =
        DIGITAL_ORDER.filter { supports(it, reportedModulations, protocol) }

    /** Extra modes the server does not support, for the explanation line. */
    fun unsupportedExtras(reportedModulations: Set<String>, protocol: SdrProtocol): List<DemodMode> =
        EXTRA_ORDER.filterNot { supports(it, reportedModulations, protocol) }

    /** True when the server advertises a decoder with this display name (e.g. "ADS-B"). */
    fun decoderSupported(decoder: String, reportedModulations: Set<String>): Boolean {
        val key = normalizeKey(decoder)
        return reportedModulations.any { normalizeKey(it) == key }
    }

    /**
     * Decoders the server advertises but GlobalSDR cannot decode yet. These are
     * shown disabled, never as working mode buttons.
     */
    fun unsupportedDecoders(reportedModulations: Set<String>): List<String> =
        DECODER_ORDER.filter { decoderSupported(it, reportedModulations) }

    fun reason(mode: DemodMode, reportedModulations: Set<String>, protocol: SdrProtocol): String = when {
        supports(mode, reportedModulations, protocol) -> ""
        protocol == SdrProtocol.KIWI -> "This Kiwi server does not list ${mode.name.lowercase()}"
        reportedModulations.isEmpty() -> "The server did not report ${mode.name.lowercase()} support"
        else -> "This server does not support ${mode.name.lowercase()}"
    }

    fun decoderReason(decoder: String): String =
        "GlobalSDR has no ${decoder} decoder yet; the server only supplies the signal"
}