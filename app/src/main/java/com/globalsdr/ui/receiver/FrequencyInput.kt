/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import com.globalsdr.domain.model.Band
import com.globalsdr.i18n.LocalStrings
import com.globalsdr.i18n.StringKey
import java.util.Locale

data class FrequencyRange(val minHz: Long, val maxHz: Long)

/**
 * The receiver model does not carry an explicit tuning range yet, so use the
 * receiver's band as a practical filter. Wire per-receiver min/max from the
 * directory or status API here when that metadata becomes available.
 */
internal fun frequencyRangeFor(band: Band?): FrequencyRange = when (band) {
    Band.FM -> FrequencyRange(87_500_000L, 108_000_000L)
    Band.HF -> FrequencyRange(100_000L, 30_000_000L)
    Band.VHF -> FrequencyRange(30_000_000L, 300_000_000L)
    Band.UHF -> FrequencyRange(300_000_000L, 1_000_000_000L)
    null -> FrequencyRange(1_000L, 3_000_000_000L)
}

internal fun formatMHz(hz: Long): String {
    if (hz <= 0L) return "0"
    val text = String.format(Locale.ROOT, "%.6f", hz / 1_000_000.0)
    return text.trimEnd('0').trimEnd('.')
}

internal enum class FrequencyError { EMPTY, INVALID, NON_POSITIVE, OUT_OF_RANGE }

internal sealed interface FrequencyParseResult {
    data class Ok(val hz: Long) : FrequencyParseResult
    data class Invalid(
        val reason: FrequencyError,
        val minHz: Long,
        val maxHz: Long,
    ) : FrequencyParseResult
}

internal fun parseMHz(text: String, range: FrequencyRange): FrequencyParseResult {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return FrequencyParseResult.Invalid(FrequencyError.EMPTY, range.minHz, range.maxHz)
    val mhz = trimmed.toDoubleOrNull()
    if (mhz == null || !mhz.isFinite()) {
        return FrequencyParseResult.Invalid(FrequencyError.INVALID, range.minHz, range.maxHz)
    }
    val hz = Math.round(mhz * 1_000_000.0)
    if (hz <= 0L) return FrequencyParseResult.Invalid(FrequencyError.NON_POSITIVE, range.minHz, range.maxHz)
    if (hz < range.minHz || hz > range.maxHz) {
        return FrequencyParseResult.Invalid(
            FrequencyError.OUT_OF_RANGE,
            range.minHz,
            range.maxHz,
        )
    }
    return FrequencyParseResult.Ok(hz)
}

/**
 * Single keyboard-editable frequency field in MHz. Tuning happens only on
 * ENTER/Done; ESC restores the current frequency and Ctrl+A selects all.
 */
@Composable
fun FrequencyInputField(
    frequencyHz: Long,
    range: FrequencyRange,
    onFrequencyChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    var textFieldValue by remember { mutableStateOf(TextFieldValue(formatMHz(frequencyHz))) }
    var error by remember { mutableStateOf<String?>(null) }
    var focused by remember { mutableStateOf(false) }
    var lastApplyAt by remember { mutableStateOf(0L) }

    LaunchedEffect(frequencyHz) {
        if (!focused) {
            textFieldValue = TextFieldValue(formatMHz(frequencyHz))
            error = null
        }
    }

    fun apply() {
        val now = System.currentTimeMillis()
        if (now - lastApplyAt < 300L) return
        lastApplyAt = now
        when (val parsed = parseMHz(textFieldValue.text, range)) {
            is FrequencyParseResult.Invalid -> error = when (parsed.reason) {
                FrequencyError.EMPTY -> strings[StringKey.EnterFrequency]
                FrequencyError.INVALID -> strings[StringKey.InvalidFrequency]
                FrequencyError.NON_POSITIVE -> strings[StringKey.FrequencyMustBePositive]
                FrequencyError.OUT_OF_RANGE -> strings[StringKey.OutOfRangeFrequency].format(
                    formatMHz(parsed.minHz),
                    formatMHz(parsed.maxHz),
                )
            }
            is FrequencyParseResult.Ok -> {
                error = null
                if (parsed.hz == frequencyHz) {
                    textFieldValue = TextFieldValue(formatMHz(parsed.hz))
                } else {
                    onFrequencyChange(parsed.hz)
                    textFieldValue = TextFieldValue(formatMHz(parsed.hz))
                }
            }
        }
    }

    Column(modifier = modifier) {
        OutlinedTextField(
            value = textFieldValue,
            onValueChange = { newValue ->
                textFieldValue = newValue
                if (error != null) error = null
            },
            label = { Text(strings[StringKey.FrequencyLabel]) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { apply() }),
            modifier = Modifier
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (state.isFocused && textFieldValue.text.isNotEmpty()) {
                        textFieldValue = textFieldValue.copy(
                            selection = TextRange(0, textFieldValue.text.length),
                        )
                    }
                }
                .onKeyEvent { event: KeyEvent ->
                    when {
                        event.type == KeyEventType.KeyDown && event.key == Key.Escape -> {
                            textFieldValue = TextFieldValue(formatMHz(frequencyHz))
                            error = null
                            true
                        }
                        event.type == KeyEventType.KeyDown && event.isCtrlPressed && event.key == Key.A -> {
                            textFieldValue = textFieldValue.copy(
                                selection = TextRange(0, textFieldValue.text.length),
                            )
                            true
                        }
                        else -> false
                    }
                },
        )
        error?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
/**
 * Parses a user-typed frequency: a plain number is MHz, while a kHz or Hz
 * suffix is honoured ("89100 kHz", "89100000 Hz"). Reuses [parseMHz] for the
 * range check and returns the same result type as the plain-MHz field.
 */
internal fun parseFrequencyInput(text: String, range: FrequencyRange): FrequencyParseResult {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return FrequencyParseResult.Invalid(FrequencyError.EMPTY, range.minHz, range.maxHz)
    val lower = trimmed.lowercase()
    val (numberPart, multiplier) = when {
        lower.endsWith("khz") -> trimmed.dropLast(3).trim() to 1_000.0
        lower.endsWith("mhz") -> trimmed.dropLast(3).trim() to 1_000_000.0
        lower.endsWith("hz") -> trimmed.dropLast(2).trim() to 1.0
        else -> trimmed to 1_000_000.0
    }
    val value = numberPart.toDoubleOrNull()
    if (value == null || !value.isFinite()) {
        return FrequencyParseResult.Invalid(FrequencyError.INVALID, range.minHz, range.maxHz)
    }
    val hz = Math.round(value * multiplier)
    if (hz <= 0L) return FrequencyParseResult.Invalid(FrequencyError.NON_POSITIVE, range.minHz, range.maxHz)
    if (hz < range.minHz || hz > range.maxHz) {
        return FrequencyParseResult.Invalid(FrequencyError.OUT_OF_RANGE, range.minHz, range.maxHz)
    }
    return FrequencyParseResult.Ok(hz)
}
