/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.i18n

import java.util.Locale

/**
 * Immutable lookup over one language's strings, with English as the fallback
 * for any key a language file does not define. Compose reads this through
 * [LocalStrings], so changing [AppLanguage.state] recomposes the whole UI.
 */
class Strings private constructor(private val values: Map<StringKey, String>) {
    operator fun get(key: StringKey): String = values[key] ?: englishStrings.getValue(key)

    fun format(key: StringKey, vararg args: Any): String =
        String.format(Locale.getDefault(), get(key), *args)

    fun count(one: StringKey, other: StringKey, n: Int): String =
        if (n == 1) get(one) else get(other).format(n)

    // Dotted access for short call sites, e.g. strings.DiagnosticsTitle.
    val Strings.DiagnosticsTitle: String get() = get(StringKey.DiagnosticsTitle)
    val Strings.Back: String get() = get(StringKey.Back)
    val Strings.Detection: String get() = get(StringKey.Detection)
    val Strings.Frames: String get() = get(StringKey.Frames)
    val Strings.InvalidPackets: String get() = get(StringKey.InvalidPackets)
    val Strings.Episodes: String get() = get(StringKey.Episodes)
    val Strings.LogFile: String get() = get(StringKey.LogFile)
    val Strings.CaptureHint: String get() = get(StringKey.CaptureHint)
    val Strings.ShareLog: String get() = get(StringKey.ShareLog)
    val Strings.CopiedToClipboard: String get() = get(StringKey.CopiedToClipboard)
    val Strings.SendToPc: String get() = get(StringKey.SendToPc)
    val Strings.Clear: String get() = get(StringKey.Clear)
    val Strings.PcCommand: String get() = get(StringKey.PcCommand)
    val Strings.ReadOnlyNote: String get() = get(StringKey.ReadOnlyNote)

    fun failureMessage(type: com.globalsdr.domain.model.FailureType): String = when (type) {
        com.globalsdr.domain.model.FailureType.OFFLINE -> get(StringKey.ReceiverOffline)
        com.globalsdr.domain.model.FailureType.FULL -> get(StringKey.ReceiverFull)
        com.globalsdr.domain.model.FailureType.TIMEOUT -> get(StringKey.DidNotRespond)
        com.globalsdr.domain.model.FailureType.PROTOCOL_MISMATCH,
        com.globalsdr.domain.model.FailureType.UNSUPPORTED,
        -> get(StringKey.UnsupportedConfiguration)
    }

    companion object {
        val ENGLISH: Strings = Strings(englishStrings)

        fun forLanguage(language: Language): Strings {
            val merged = HashMap<StringKey, String>(ENGLISH.values)
            merged.putAll(languageStrings(language))
            return Strings(merged)
        }

        internal fun of(values: Map<StringKey, String>): Strings = Strings(values)
    }
}

internal fun languageStrings(language: Language): Map<StringKey, String> = when (language) {
    Language.ENGLISH -> englishStrings
    Language.DUTCH -> dutchStrings
    Language.GERMAN -> germanStrings
    Language.FRENCH -> frenchStrings
    Language.SPANISH -> spanishStrings
}