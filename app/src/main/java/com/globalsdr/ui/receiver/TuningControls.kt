/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.globalsdr.domain.model.DemodMode

@Composable
fun TuningControls(
    frequency: Long,
    mode: DemodMode,
    onFrequencyChange: (Long) -> Unit,
    onModeChange: (DemodMode) -> Unit,
    onShowFrequencies: () -> Unit,
    onAddFrequency: () -> Unit,
    fineTuning: Boolean,
    onFineTuningChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingDigit by remember { mutableStateOf<Int?>(null) }
    Column(modifier.padding(12.dp)) {
        Text("Frequency", style = MaterialTheme.typography.labelLarge)
        FrequencyDisplay(
            frequency = frequency,
            onDigitClick = { editingDigit = it },
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DemodMode.entries.filter { it == DemodMode.AM || it == DemodMode.USB || it == DemodMode.LSB || it == DemodMode.CW || it == DemodMode.FM || it == DemodMode.NFM || it == DemodMode.WFM }.forEach { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = { onModeChange(m) },
                    label = { Text(m.name) },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = fineTuning,
                onClick = { onFineTuningChange(!fineTuning) },
                label = { Text(if (fineTuning) "Fine" else "Fine tuning") },
            )
            OutlinedButton(onClick = onShowFrequencies) { Text("Frequencies") }
            OutlinedButton(onClick = onAddFrequency) { Text("Add") }
        }
        editingDigit?.let { digit ->
            FrequencyTuneDialog(
                frequency = frequency,
                digit = digit,
                onDismiss = { editingDigit = null },
                onConfirm = { newFrequency ->
                    onFrequencyChange(newFrequency)
                    editingDigit = null
                },
            )
        }
    }
}

@Composable
private fun FrequencyDisplay(frequency: Long, onDigitClick: (Int) -> Unit) {
    val text = frequency.toString().padStart(11, '0')
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        text.take(11).forEachIndexed { index, char ->
            Box(
                Modifier
                    .size(width = 34.dp, height = 44.dp)
                    .padding(2.dp),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(onClick = { onDigitClick(index) }) {
                    Text(
                        char.toString(),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun FrequencyTuneDialog(
    frequency: Long,
    digit: Int,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val place = run {
        var p = 1L
        repeat(10 - digit.coerceIn(0, 10)) { p *= 10 }
        p
    }
    val base = (frequency / place) * place
    val current = frequency % place
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tune digit ${digit + 1}") },
        text = {
            Column {
                Text("Current: $frequency Hz")
                Text("Unit: $place Hz")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onConfirm(base + current - place) }) { Text("−") }
                    TextButton(onClick = { onConfirm(base + current + place) }) { Text("+") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onConfirm(base + current - place / 10.coerceAtLeast(1)) }) { Text("−10") }
                    TextButton(onClick = { onConfirm(base + current + place / 10.coerceAtLeast(1)) }) { Text("+10") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        dismissButton = null,
    )
}

private fun Int.pow(value: Int): Long {
    var result = 1L
    repeat(this) { result *= value }
    return result
}
