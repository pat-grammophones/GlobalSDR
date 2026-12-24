/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.globalsdr.domain.model.Band
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.i18n.LocalStrings
import com.globalsdr.i18n.StringKey
import com.globalsdr.i18n.Strings
import com.globalsdr.ui.theme.RadioAmber
import com.globalsdr.ui.theme.RadioGreen
import com.globalsdr.ui.theme.RadioRed
import com.globalsdr.ui.theme.RadioText
import com.globalsdr.ui.theme.RadioTextDim

private fun infoProtocolLabel(protocol: SdrProtocol, strings: Strings): String = when (protocol) {
    SdrProtocol.KIWI -> strings[StringKey.ProtocolKiwi]
    SdrProtocol.OPENWEBRX -> strings[StringKey.ProtocolOpenwebrx]
    SdrProtocol.WEBSDR -> strings[StringKey.ProtocolWebsdr]
    SdrProtocol.WEB888 -> strings[StringKey.ProtocolWeb888]
    SdrProtocol.FMDX -> strings[StringKey.ProtocolFmdx]
}

private fun infoBandLabel(band: Band?, strings: Strings): String =
    band?.let {
        when (it) {
            Band.HF -> strings[StringKey.BandHf]
            Band.VHF -> strings[StringKey.BandVhf]
            Band.UHF -> strings[StringKey.BandUhf]
            Band.FM -> strings[StringKey.BandFm]
        }
    } ?: strings[StringKey.UnknownBand]

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerInfoSheet(
    receiver: SdrReceiver,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onConnect: () -> Unit,
    onClose: () -> Unit,
) {
    val strings = LocalStrings.current
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = strings[StringKey.ServerInfo],
                    color = RadioAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onToggleFavorite) { Text(if (isFavorite) "★" else "☆") }
                TextButton(onClick = onClose) { Text(strings[StringKey.Close]) }
            }
            Text(
                text = receiver.name,
                color = RadioText,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = receiver.displayLocation,
                color = RadioTextDim,
                fontSize = 14.sp,
            )
            Text(
                text = "${infoProtocolLabel(receiver.protocol, strings)} · ${infoBandLabel(receiver.band, strings)}",
                color = RadioTextDim,
                fontSize = 13.sp,
            )
            receiver.callsign?.let { InfoLine(strings[StringKey.Callsign], it) }
            receiver.hardware?.let { InfoLine(strings[StringKey.Hardware], it) }
            receiver.frequencyRanges?.let { InfoLine(strings[StringKey.FrequencyRanges], it) }
            receiver.description?.let { Text(it, color = RadioText, fontSize = 13.sp) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (receiver.online) RadioGreen else RadioRed),
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = if (receiver.online) strings[StringKey.OnlineStatus] else strings[StringKey.OfflineUnknown],
                    color = if (receiver.online) RadioGreen else RadioRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            val software = receiver.swVersion
            if (software != null) {
                InfoLine(strings[StringKey.Software], software)
            }
            Text(
                text = "${strings[StringKey.Host]}: ${receiver.host}:${receiver.port}",
                color = RadioTextDim,
                fontSize = 12.sp,
            )
            receiver.defaultFrequencyHz?.let { hz ->
                InfoLine(
                    label = strings[StringKey.FrequencyValue],
                    value = "%.1f MHz".format(hz / 1_000_000.0),
                )
            }
            receiver.defaultMode?.let { mode ->
                InfoLine(strings[StringKey.ModeValue], mode.name)
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onConnect,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) { Text(strings[StringKey.Connect], fontSize = 16.sp) }
            TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                Text(strings[StringKey.Close])
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            color = RadioTextDim,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            color = RadioText,
            fontSize = 12.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}