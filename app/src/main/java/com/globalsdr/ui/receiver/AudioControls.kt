/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.globalsdr.audio.GainMode
import kotlin.math.roundToInt

@Composable
fun AudioControls(
    volume: Float,
    squelch: Int,
    noiseReduction: Int,
    noiseBlanker: Boolean,
    attenuation: Int,
    gainMode: GainMode,
    gain: Float,
    displayOffsetDb: Float,
    onVolumeChange: (Float) -> Unit,
    onSquelchChange: (Int) -> Unit,
    onNoiseReductionChange: (Int) -> Unit,
    onNoiseBlankerChange: (Boolean) -> Unit,
    onAttenuationChange: (Int) -> Unit,
    onGainModeChange: (GainMode) -> Unit,
    onGainChange: (Float) -> Unit,
    onDisplayOffsetChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("Audio", style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Volume", modifier = Modifier.weight(1f), color = com.globalsdr.ui.theme.RadioTextDim, fontSize = 9.sp)
            Text("${(volume * 100).roundToInt()}%", color = com.globalsdr.ui.theme.RadioText, fontSize = 9.sp)
        }
        CompactSlider(
            value = volume,
            onValueChange = onVolumeChange,
            valueRange = 0f..1f,
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Squelch", modifier = Modifier.weight(1f), color = com.globalsdr.ui.theme.RadioTextDim, fontSize = 9.sp)
            Text("$squelch dB", color = com.globalsdr.ui.theme.RadioText, fontSize = 9.sp)
        }
        CompactSlider(
            value = squelch.toFloat(),
            onValueChange = { onSquelchChange(it.toInt()) },
            valueRange = -150f..0f,
        )

        Text("Processing", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Noise reduction", modifier = Modifier.weight(1f), color = com.globalsdr.ui.theme.RadioTextDim, fontSize = 9.sp)
            Text("$noiseReduction%", color = com.globalsdr.ui.theme.RadioText, fontSize = 9.sp)
        }
        CompactSlider(
            value = noiseReduction / 100f,
            onValueChange = { onNoiseReductionChange((it * 100).roundToInt()) },
            valueRange = 0f..1f,
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Noise blanker", modifier = Modifier.weight(1f), color = com.globalsdr.ui.theme.RadioTextDim, fontSize = 9.sp)
            Switch(checked = noiseBlanker, onCheckedChange = onNoiseBlankerChange)
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Attenuation", modifier = Modifier.weight(1f), color = com.globalsdr.ui.theme.RadioTextDim, fontSize = 9.sp)
            Text("$attenuation%", color = com.globalsdr.ui.theme.RadioText, fontSize = 9.sp)
        }
        CompactSlider(
            value = attenuation / 100f,
            onValueChange = { onAttenuationChange((it * 100).roundToInt()) },
            valueRange = 0f..1f,
        )

        Text("Gain", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (gainMode == GainMode.MANUAL) "Manual" else "Auto",
                modifier = Modifier.weight(1f),
                color = com.globalsdr.ui.theme.RadioTextDim,
                fontSize = 9.sp,
            )
            Button(onClick = {
                onGainModeChange(if (gainMode == GainMode.MANUAL) GainMode.AUTO else GainMode.MANUAL)
            }) {
                Text(if (gainMode == GainMode.MANUAL) "Auto" else "Manual")
            }
        }
        CompactSlider(
            value = gain,
            onValueChange = onGainChange,
            valueRange = 0.5f..2f,
            enabled = gainMode == GainMode.MANUAL,
        )
        Text(
            if (gainMode == GainMode.MANUAL) "${(gain * 100).roundToInt()}%" else "Auto (AGC)",
            color = com.globalsdr.ui.theme.RadioText,
            fontSize = 9.sp,
            textAlign = TextAlign.Center,
        )

        Text("Display", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Waterfall/spectrum level",
                modifier = Modifier.weight(1f),
                color = com.globalsdr.ui.theme.RadioTextDim,
                fontSize = 9.sp,
            )
            Text("${displayOffsetDb.roundToInt()} dB", color = com.globalsdr.ui.theme.RadioText, fontSize = 9.sp)
        }
        CompactSlider(
            value = displayOffsetDb,
            onValueChange = onDisplayOffsetChange,
            valueRange = -24f..24f,
        )
    }
}