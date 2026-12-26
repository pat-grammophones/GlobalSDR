/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.data.receiver.ReceiverRepository
import com.globalsdr.domain.model.ServerBookmark
import java.util.Locale

private val MarkerYellow = Color(0xFFB9A24B)
private val MarkerYellowBright = Color(0xFFFFD84D)
private val MarkerStrip = Color(0xFF0E1521)
private val MarkerText = Color(0xFFFFFFFF)

/** A frequency to show in the compact bar and as a waterfall marker. */
data class FrequencyMarker(
    val frequencyHz: Long,
    val modulation: DemodMode,
    val label: String,
    val source: String,
    val isFavorite: Boolean,
) {
    val key: String get() = "$frequencyHz|${modulation.name}"
}

/**
 * Merge server bookmarks, user bookmarks and favorite receivers into one
 * display list. Favorites and user bookmarks win on a frequency/mode
 * collision. Nothing is written back: this is a pure read model for the UI.
 */
fun buildFrequencyMarkers(
    bookmarks: List<ServerBookmark>,
    favorites: List<SdrReceiver>,
    userBookmarks: List<ReceiverRepository.AppBookmark> = emptyList(),
): List<FrequencyMarker> {
    val byKey = LinkedHashMap<Pair<Long, DemodMode>, FrequencyMarker>()
    favorites.forEach { f ->
        val frequencyHz = f.defaultFrequencyHz ?: return@forEach
        if (frequencyHz <= 0L) return@forEach
        val mode = f.defaultMode ?: DemodMode.WFM
        byKey[frequencyHz to mode] =
            FrequencyMarker(frequencyHz, mode, f.name, "Favoriet", true)
    }
    userBookmarks.forEach { ub ->
        if (ub.frequencyHz <= 0L) return@forEach
        val key = ub.frequencyHz to ub.mode
        if (byKey.containsKey(key)) return@forEach
        byKey[key] = FrequencyMarker(ub.frequencyHz, ub.mode, ub.label, "Bookmark", false)
    }
    bookmarks.forEach { b ->
        val key = b.frequencyHz to b.modulation
        if (byKey.containsKey(key)) return@forEach
        val label = b.name.ifEmpty { b.description }.ifEmpty {
            String.format(Locale.US, "%.6f MHz", b.frequencyHz / 1_000_000.0)
        }
        byKey[key] = FrequencyMarker(b.frequencyHz, b.modulation, label, "Bookmark", false)
    }
    return byKey.values.toList()
}

private fun formatFrequency(frequencyHz: Long): String {
    val mhz = frequencyHz / 1_000_000.0
    return if (mhz >= 1.0) String.format(Locale.US, "%.3f MHz", mhz)
    else String.format(Locale.US, "%.0f kHz", frequencyHz / 1000.0)
}

/**
 * One-row, horizontally scrollable bar of yellow frequency labels. It shows
 * as many favorites/bookmarks as fit; "+ Meer" opens all of them. The bar is
 * read-only and never changes the stored favorites/bookmarks.
 */
@Composable
fun CompactBookmarkBar(
    markers: List<FrequencyMarker>,
    currentFrequencyHz: Long,
    currentMode: DemodMode?,
    onTune: (Long, DemodMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (markers.isEmpty()) return
    var showAll by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .background(MarkerStrip)
            .border(1.dp, Color(0x33FFD84D), RoundedCornerShape(0.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LazyRow(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(markers, key = { it.key }) { marker ->
                val active = currentFrequencyHz > 0L &&
                    marker.frequencyHz == currentFrequencyHz &&
                    (currentMode == null || marker.modulation == currentMode)
                Box(
                    modifier = Modifier
                        .height(22.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (active) Color.White else MarkerYellow)
                        .border(
                            width = if (active) 1.5.dp else 0.dp,
                            color = if (active) Color.White else Color.Transparent,
                            shape = RoundedCornerShape(3.dp),
                        )
                        .clickable { onTune(marker.frequencyHz, marker.modulation) }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (marker.isFavorite) "★ ${marker.label}" else marker.label,
                        color = if (active) Color.Black else MarkerText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        TextButton(
            onClick = { showAll = true },
            modifier = Modifier
                .height(24.dp)
                .padding(horizontal = 4.dp),
            contentPadding = PaddingValues(0.dp),
        ) {
            Text("+ Meer", color = MarkerYellowBright, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (showAll) {
        Dialog(onDismissRequest = { showAll = false }) {
            Surface(
                color = Color(0xFF141B26),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(0.92f),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        text = "Alle favorieten en bookmarks",
                        color = MarkerText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyColumn(Modifier.height(420.dp)) {
                        items(markers, key = { it.key }) { marker ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onTune(marker.frequencyHz, marker.modulation)
                                        showAll = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (marker.isFavorite) "★ ${marker.label}" else marker.label,
                                    color = MarkerText,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = marker.source,
                                    color = MarkerYellow.copy(alpha = 0.8f),
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                )
                                Text(
                                    text = formatFrequency(marker.frequencyHz),
                                    color = MarkerText.copy(alpha = 0.7f),
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { showAll = false }) {
                        Text("Close", color = MarkerYellowBright)
                    }
                }
            }
        }
    }
}