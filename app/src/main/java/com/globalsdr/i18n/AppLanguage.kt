/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.i18n

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf

/** Current interface language; persisted, defaults to English for new users. */
object AppLanguage {
    private val _state = mutableStateOf(Language.ENGLISH)
    val state: State<Language> get() = _state

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        _state.value = LanguagePreferences.load(context)
    }

    fun set(context: Context, language: Language) {
        _state.value = language
        LanguagePreferences.save(context, language)
    }

    fun strings(): Strings = Strings.forLanguage(_state.value)

    fun strings(context: Context): Strings {
        init(context)
        return Strings.forLanguage(_state.value)
    }
}

val LocalStrings = staticCompositionLocalOf<Strings> { Strings.ENGLISH }

private object LanguagePreferences {
    private const val PREFS = "global_sdr"
    private const val KEY = "language_code"

    fun load(context: Context): Language {
        val code = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return Language.ENGLISH
        return Language.entries.firstOrNull { it.code == code } ?: Language.ENGLISH
    }

    fun save(context: Context, language: Language) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, language.code)
            .apply()
    }
}