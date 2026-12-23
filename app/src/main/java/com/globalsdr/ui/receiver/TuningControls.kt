/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.FilterBandwidth
import com.globalsdr.i18n.LocalStrings
import com.globalsdr.i18n.StringKey

@Composable
fun TuningControls(
    frequency: Long,
    mode: DemodMode,
    bandwidthHz: Int,
    onResetBandwidth: () -> Unit,
    onFrequencyChange: (Long) -> Unit,
    onModeChange: (DemodMode) -> Unit,
    onShowFrequencies: () -> Unit,
    onAddFrequency: () -> Unit,
    fineTuning: Boolean,
    onFineTuningChange: (Boolean) -> Unit,
    frequencyRange: FrequencyRange = FrequencyRange(1_000L, 3_000_000_000L),
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Column(modifier.padding(12.dp)) {
        FrequencyInputField(
            frequencyHz = frequency,
            range = frequencyRange,
            onFrequencyChange = onFrequencyChange,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                strings[StringKey.BandwidthAbbrev] + ": " + FilterBandwidth.format(bandwidthHz),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onResetBandwidth) { Text(strings[StringKey.Reset]) }
        }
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
                label = { Text(if (fineTuning) strings[StringKey.Fine] else strings[StringKey.FineTuning]) },
            )
            OutlinedButton(onClick = onShowFrequencies) { Text(strings[StringKey.Frequencies]) }
            OutlinedButton(onClick = onAddFrequency) { Text(strings[StringKey.Add]) }
        }
    }
}