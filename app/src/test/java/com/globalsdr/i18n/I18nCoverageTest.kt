/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class I18nCoverageTest {
    @Test
    fun everyLanguageDefinesEveryKey() {
        val missing = mutableListOf<String>()
        for (language in Language.entries) {
            val map = languageStrings(language)
            for (key in StringKey.entries) {
                if (!map.containsKey(key)) missing += "${language.code}: ${key.name}"
            }
        }
        assertEquals("Missing translations:\n${missing.joinToString("\n")}", emptyList<String>(), missing)
    }

    @Test
    fun languagesAreNotIdenticalToEnglish() {
        // A placeholder translation (copying English) would silently ship the
        // wrong language, so every non-English key must differ somewhere.
        for (language in listOf(Language.DUTCH, Language.GERMAN, Language.FRENCH, Language.SPANISH)) {
            val translated = languageStrings(language)
            val sameAsEnglish = StringKey.entries.count { translated.getValue(it) == englishStrings.getValue(it) }
            assertNotEquals("${language.code} looks like a copy of English", 0, sameAsEnglish)
        }
    }

    @Test
    fun englishAndDutchDiagnosticsDiffer() {
        assertNotEquals(
            englishStrings.getValue(StringKey.DiagnosticsTitle),
            dutchStrings.getValue(StringKey.DiagnosticsTitle),
        )
    }
}