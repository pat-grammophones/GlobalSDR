/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.receiver

private val TAG_PATTERN = Regex("<[^>]*>")
private val NUMERIC_ENTITY = Regex("&#(?:#x)?([0-9a-fA-F]+);")
private val WHITESPACE = Regex("\\s+")

private fun decodeNumericEntity(digits: String): String {
    val code = try {
        if (digits.length > 1 && (digits[0] == 'x' || digits[0] == 'X')) {
            digits.substring(1).toInt(16)
        } else {
            digits.toInt(10)
        }
    } catch (e: NumberFormatException) {
        return ""
    }
    return code.toChar().toString()
}

/**
 * Receiver names from public listings are often HTML fragments (e.g.
 * `<span style="color: #FFFF00;">De Tester</span>`). They are stored as plain
 * text, so strip tags and decode the common entities before display; otherwise
 * the raw markup shows up in the UI (top bar, map popup).
 */
internal fun cleanReceiverName(raw: String?): String {
    if (raw == null) return ""
    var s = TAG_PATTERN.replace(raw, " ")
    s = s.replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
    s = NUMERIC_ENTITY.replace(s) { m -> decodeNumericEntity(m.groupValues[1]) }
    // &amp; last so &amp;lt; stays as the literal text &lt;
    s = s.replace("&amp;", "&")
    s = WHITESPACE.replace(s, " ").trim()
    return s.take(120)
}