/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.globalsdr.data.frequency.FrequencyRepository
import com.globalsdr.data.markers.MarkerRecord
import com.globalsdr.data.receiver.cleanReceiverName
import com.globalsdr.data.markers.MarkerRefreshProgress
import com.globalsdr.data.markers.MarkerRepository
import com.globalsdr.data.receiver.ReceiverRepository
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.i18n.LocalStrings
import com.globalsdr.i18n.StringKey
import com.globalsdr.ui.theme.RadioAmber
import com.globalsdr.ui.theme.RadioBorder
import com.globalsdr.ui.theme.RadioGreen
import com.globalsdr.ui.theme.RadioPanelHigh
import com.globalsdr.ui.theme.RadioPanelLow
import com.globalsdr.ui.theme.RadioRed
import com.globalsdr.ui.theme.RadioText
import com.globalsdr.ui.theme.RadioTextDim
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MarkerTab { COMBINED, PER_SERVER, FAVORITES }

private val htmlTag = Regex("<[^>]*>")
private val controlChars = Regex("[\\p{Cntrl}&&[^\\t\\n]]")

/** Server text is untrusted: strip markup/control chars before it reaches the UI. */
internal fun cleanMarkerText(value: String?): String =
    // Reuse the receiver-name cleaner so HTML entities from the server
    // (&amp; &lt; numeric entities) are decoded once and rendered as text.
    cleanReceiverName(value).take(500)

private fun formatFrequencyHz(hz: Long): String =
    String.format(Locale.US, "%.6f MHz", hz / 1_000_000.0)

private fun formatFound(timestamp: Long): String =
    if (timestamp <= 0L) "-" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkersScreen(
    onClose: () -> Unit,
    onOpenWithTuning: (SdrReceiver, Long, DemodMode) -> Unit,
    onOpenReceiver: (SdrReceiver) -> Unit,
    onTuneFavorite: (Long, DemodMode) -> Unit,
    markerRepository: MarkerRepository,
    receiverRepository: ReceiverRepository,
    frequencyRepository: FrequencyRepository,
    currentReceiver: SdrReceiver?,
) {
    val strings = LocalStrings.current
    val markers by markerRepository.markers.collectAsStateWithLifecycle()
    val lastResult by markerRepository.lastResult.collectAsStateWithLifecycle()
    val receivers by receiverRepository.receivers.collectAsStateWithLifecycle()
    val favoriteIds by receiverRepository.favorites.collectAsStateWithLifecycle()
    val favoriteEntries by frequencyRepository.entries.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(MarkerTab.COMBINED) }
    var refreshing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<MarkerRefreshProgress?>(null) }
    var selected by remember { mutableStateOf<MarkerRecord?>(null) }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        progress = null
        scope.launch {
            try {
                markerRepository.refresh(receivers) { p -> progress = p }
            } catch (e: Exception) {
                // The store keeps the last good markers; surface a short message.
                progress = null
            } finally {
                refreshing = false
            }
        }
    }

    val grouped = remember(markers) { markerRepository.groupedByServer() }
    val groupedEntries = remember(grouped) { grouped.entries.toList() }
    val currentForKey = currentReceiver?.urlHash

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings[StringKey.Markers], color = RadioAmber, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    TextButton(onClick = onClose) { Text("←", color = RadioText) }
                },
                actions = {
                    TextButton(onClick = { refresh() }, enabled = !refreshing) {
                        Text(if (refreshing) strings[StringKey.MarkersUpdating] else strings[StringKey.MarkersRefresh])
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MarkerTab.entries.forEach { candidate ->
                    FilterChip(
                        selected = tab == candidate,
                        onClick = { tab = candidate },
                        label = {
                            Text(
                                when (candidate) {
                                    MarkerTab.COMBINED -> strings[StringKey.MarkersCombined]
                                    MarkerTab.PER_SERVER -> strings[StringKey.MarkersPerServer]
                                    MarkerTab.FAVORITES -> strings[StringKey.MarkersFavorites]
                                },
                                fontSize = 11.sp,
                            )
                        },
                    )
                }
            }
            if (refreshing) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                progress?.let {
                    Text(
                        strings[StringKey.MarkersPartial].format(it.done, it.total),
                        color = RadioTextDim,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                    )
                }
            }
            lastResult?.let { result ->
                Text(
                    buildString {
                        append(strings[StringKey.MarkersPartial].format(result.serversRead, result.serversRead + result.failedServers))
                        if (result.failedServers > 0) append("  ·  ").append(strings[StringKey.MarkersSkipped].format(result.failedServers))
                        if (result.skippedServers > 0) append("  ·  ").append(strings[StringKey.MarkersSkipped].format(result.skippedServers))
                        append("  ·  ").append(strings[StringKey.MarkersUpdated].format(formatFound(result.finishedAt)))
                    },
                    color = RadioTextDim,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
            }

            when (tab) {
                MarkerTab.COMBINED -> CombinedMarkers(
                    markers = markers,
                    onSelect = { selected = it },
                    emptyMessage = strings[StringKey.MarkersEmpty],
                )
                MarkerTab.PER_SERVER -> PerServerMarkers(
                    groupedEntries = groupedEntries,
                    onSelect = { selected = it },
                    emptyMessage = strings[StringKey.MarkersEmpty],
                )
                MarkerTab.FAVORITES -> FavoritesTab(
                    favoriteReceivers = receivers.filter { it.urlHash in favoriteIds },
                    favoriteEntries = favoriteEntries,
                    onOpenReceiver = onOpenReceiver,
                    onTuneFavorite = onTuneFavorite,
                )
            }

            Text(
                text = strings[StringKey.MarkersOwnNote],
                color = RadioTextDim,
                fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }

    val marker = selected
    if (marker != null) {
        val server = receivers.firstOrNull { it.urlHash == marker.serverKey }
        val isCurrent = marker.serverKey == currentForKey
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(cleanMarkerText(marker.name).ifEmpty { strings[StringKey.MarkersUnknown] }) },
            text = {
                Column(Modifier.height(380.dp).verticalScroll(rememberScrollState())) {
                    Text(formatFrequencyHz(marker.frequencyHz), color = RadioText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = strings[StringKey.MarkersMode] + ": " + modeLabel(marker),
                        color = RadioText,
                        fontSize = 13.sp,
                    )
                    Text(
                        text = strings[StringKey.MarkersServer] + ": " + cleanMarkerText(marker.serverName),
                        color = RadioText,
                        fontSize = 13.sp,
                    )
                    Text(
                        text = "${marker.host}:${marker.port}",
                        color = RadioTextDim,
                        fontSize = 12.sp,
                    )
                    Text(
                        text = strings[StringKey.MarkersFound].format(formatFound(marker.capturedAt)),
                        color = RadioTextDim,
                        fontSize = 12.sp,
                    )
                    if (marker.description.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(cleanMarkerText(marker.description), color = RadioText, fontSize = 13.sp)
                    }
                    if (marker.underlying.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings[StringKey.MarkersMode] + ": " + cleanMarkerText(marker.underlying),
                            color = RadioTextDim,
                            fontSize = 11.sp,
                        )
                    }
                    if (server != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (isCurrent) strings[StringKey.MarkersTune] else strings[StringKey.MarkersOpenServer],
                            color = RadioAmber,
                            fontSize = 12.sp,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        selected = null
                        if (isCurrent) {
                            onTuneFavorite(marker.frequencyHz, marker.modulation)
                        } else if (server != null) {
                            onOpenWithTuning(server, marker.frequencyHz, marker.modulation)
                        }
                    },
                    enabled = isCurrent || server != null,
                ) { Text(if (isCurrent) strings[StringKey.MarkersTune] else strings[StringKey.MarkersOpenServer]) }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text(strings[StringKey.Close]) } },
        )
    }
}

@Composable
private fun CombinedMarkers(
    markers: List<MarkerRecord>,
    onSelect: (MarkerRecord) -> Unit,
    emptyMessage: String,
) {
    if (markers.isEmpty()) {
        MarkerEmpty(emptyMessage)
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(markers, key = { it.key }) { marker ->
            MarkerRow(marker = marker, showServer = true, onSelect = onSelect)
        }
    }
}

@Composable
private fun PerServerMarkers(
    groupedEntries: List<Map.Entry<String, List<MarkerRecord>>>,
    onSelect: (MarkerRecord) -> Unit,
    emptyMessage: String,
) {
    val strings = LocalStrings.current
    if (groupedEntries.isEmpty()) {
        MarkerEmpty(emptyMessage)
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(groupedEntries, key = { it.key }) { entry ->
            val records = entry.value
            Column(Modifier.fillMaxWidth()) {
                val first = records.firstOrNull()
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(cleanMarkerText(first?.serverName.orEmpty()).ifEmpty { strings[StringKey.MarkersUnknown] }, color = RadioText, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${first?.host ?: "-"}:${first?.port ?: 0}  ·  " + strings[StringKey.MarkersCount].format(records.size),
                            color = RadioTextDim,
                            fontSize = 11.sp,
                        )
                        Text(
                            text = strings[StringKey.MarkersUpdated].format(formatFound(first?.capturedAt ?: 0L)),
                            color = RadioTextDim,
                            fontSize = 10.sp,
                        )
                    }
                }
                records.forEach { marker -> MarkerRow(marker = marker, showServer = false, onSelect = onSelect) }
            }
        }
    }
}

@Composable
private fun MarkerRow(
    marker: MarkerRecord,
    showServer: Boolean,
    onSelect: (MarkerRecord) -> Unit,
) {
    val name = cleanMarkerText(marker.name).ifEmpty { LocalStrings.current[StringKey.MarkersUnknown] }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect(marker) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatFrequencyHz(marker.frequencyHz), color = RadioAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(modeLabel(marker), color = RadioTextDim, fontSize = 11.sp)
        }
        Text(name, color = RadioText, fontSize = 14.sp, maxLines = 2)
        if (showServer) {
            Text(
                text = cleanMarkerText(marker.serverName) + " · ${marker.host}:${marker.port}",
                color = RadioTextDim,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MarkerEmpty(message: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(message, color = RadioTextDim, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun FavoritesTab(
    favoriteReceivers: List<SdrReceiver>,
    favoriteEntries: List<com.globalsdr.data.frequency.FrequencyEntry>,
    onOpenReceiver: (SdrReceiver) -> Unit,
    onTuneFavorite: (Long, DemodMode) -> Unit,
) {
    val strings = LocalStrings.current
    LazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle(strings[StringKey.MarkersMyServers]) }
        if (favoriteReceivers.isEmpty()) {
            item { Text(strings[StringKey.MarkersNoFavorites], color = RadioTextDim, modifier = Modifier.padding(12.dp)) }
        } else {
            items(favoriteReceivers, key = { "srv-" + it.urlHash }) { receiver ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenReceiver(receiver) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cleanMarkerText(receiver.name), color = RadioText, fontSize = 14.sp)
                        Text("${receiver.host}:${receiver.port}", color = RadioTextDim, fontSize = 11.sp)
                    }
                    Text(
                        text = if (receiver.online) strings[StringKey.OnlineStatus] else strings[StringKey.OfflineUnknown],
                        color = if (receiver.online) RadioGreen else RadioRed,
                        fontSize = 11.sp,
                    )
                }
            }
        }
        item { SectionTitle(strings[StringKey.MarkersMyFrequencies]) }
        if (favoriteEntries.isEmpty()) {
            item { Text(strings[StringKey.MarkersNoFavorites], color = RadioTextDim, modifier = Modifier.padding(12.dp)) }
        } else {
            items(favoriteEntries, key = { "freq-" + it.freq + "-" + it.mode.name }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onTuneFavorite(entry.freq, entry.mode) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cleanMarkerText(entry.label), color = RadioText, fontSize = 14.sp)
                        Text(
                            text = String.format(Locale.US, "%.6f MHz | %s", entry.freq / 1_000_000.0, entry.mode.name),
                            color = RadioTextDim,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        color = RadioAmber,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
    )
}

private fun modeLabel(marker: MarkerRecord): String {
    val raw = marker.modulationRaw.ifEmpty { marker.modulation.name.lowercase() }
    return raw.ifEmpty { "?" }
}
