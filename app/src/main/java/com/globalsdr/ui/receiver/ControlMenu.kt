/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.globalsdr.audio.GainMode
import com.globalsdr.data.receiver.ReceiverRepository
import com.globalsdr.domain.model.ConnectionState
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.ModeSupport
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.i18n.LocalStrings
import com.globalsdr.i18n.StringKey
import com.globalsdr.ui.theme.DigitalText
import com.globalsdr.ui.theme.MenuActiveBlue
import com.globalsdr.ui.theme.MenuActiveYellow
import com.globalsdr.ui.theme.MenuButton
import com.globalsdr.ui.theme.MenuSectionCard
import com.globalsdr.ui.theme.RadioNavy
import com.globalsdr.ui.theme.RadioText
import com.globalsdr.ui.theme.RadioKey
import com.globalsdr.ui.theme.RadioTextDim
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * The control menu that sits directly under the waterfall and replaces the old
 * TuningControls/AudioControls panels. Phone: stacked, scrollable sections.
 * Tablet/landscape: Frequency | Modes | Controls | Display side by side.
 * Every section can be collapsed; the waterfall stays visible above it.
 */
@Composable
fun ControlMenu(
    viewModel: ReceiverViewModel,
    receiver: SdrReceiver,
    compact: Boolean,
    probeHz: Long,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val freqExpanded = remember { mutableStateOf(true) }
    val modesExpanded = remember { mutableStateOf(true) }
    val audioExpanded = remember { mutableStateOf(true) }
    val displayExpanded = remember { mutableStateOf(true) }
    val settingsExpanded = remember { mutableStateOf(false) }

    val reported = remember(viewModel.reportedModes) {
        viewModel.reportedModes.map { ModeSupport.normalize(it) }.toSet()
    }
    val analogModes = remember(reported, receiver.protocol) {
        ModeSupport.analogModes(reported, receiver.protocol)
    }
    val extraModes = remember(reported, receiver.protocol) {
        ModeSupport.extraModes(reported, receiver.protocol)
    }
    val digitalModes = remember(reported, receiver.protocol) {
        ModeSupport.digitalModes(reported, receiver.protocol)
    }
    val unsupportedExtras = remember(reported, receiver.protocol) {
        ModeSupport.unsupportedExtras(reported, receiver.protocol)
    }
    val decoders = remember(reported) { ModeSupport.unsupportedDecoders(reported) }

    Column(modifier) {
        if (compact) {
            Column(Modifier.fillMaxSize()) {
            ControlStatusBar(
                viewModel = viewModel,
                onReconnect = { viewModel.reconnect() },
                modifier = Modifier.fillMaxWidth(),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MenuSectionCard(
                    title = strings[StringKey.FrequencySection],
                    expanded = freqExpanded.value,
                    onToggle = { freqExpanded.value = !freqExpanded.value },
                ) {
                    FrequencyContent(
                        viewModel = viewModel,
                        receiver = receiver,
                        probeHz = probeHz,
                        showTapHint = true,
                    )
                }
                MenuSectionCard(
                    title = strings[StringKey.ModesSection],
                    expanded = modesExpanded.value,
                    onToggle = { modesExpanded.value = !modesExpanded.value },
                ) {
                    ModesContent(
                        viewModel = viewModel,
                        analogModes = analogModes,
                        extraModes = extraModes,
                        digitalModes = digitalModes,
                        unsupportedExtras = unsupportedExtras,
                        decoders = decoders,
                    )
                }
                MenuSectionCard(
                    title = strings[StringKey.Audio],
                    expanded = audioExpanded.value,
                    onToggle = { audioExpanded.value = !audioExpanded.value },
                ) {
                    AudioContent(viewModel = viewModel)
                }
                MenuSectionCard(
                    title = strings[StringKey.Display],
                    expanded = displayExpanded.value,
                    onToggle = { displayExpanded.value = !displayExpanded.value },
                ) {
                    DisplayContent(viewModel = viewModel)
                }
                MenuSectionCard(
                    title = strings[StringKey.Settings],
                    expanded = settingsExpanded.value,
                    onToggle = { settingsExpanded.value = !settingsExpanded.value },
                    accent = com.globalsdr.ui.theme.RadioBlue,
                ) {
                    SettingsContent(viewModel = viewModel)
                }
            }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                ControlStatusBar(
                    viewModel = viewModel,
                    onReconnect = { viewModel.reconnect() },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MenuSectionCard(
                        title = strings[StringKey.FrequencySection],
                        expanded = freqExpanded.value,
                        onToggle = { freqExpanded.value = !freqExpanded.value },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentModifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    ) {
                        FrequencyContent(
                            viewModel = viewModel,
                            receiver = receiver,
                            probeHz = probeHz,
                            showTapHint = false,
                        )
                    }
                    MenuSectionCard(
                        title = strings[StringKey.ModesSection],
                        expanded = modesExpanded.value,
                        onToggle = { modesExpanded.value = !modesExpanded.value },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentModifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    ) {
                        ModesContent(
                            viewModel = viewModel,
                            analogModes = analogModes,
                            extraModes = extraModes,
                            digitalModes = digitalModes,
                            unsupportedExtras = unsupportedExtras,
                            decoders = decoders,
                        )
                    }
                    MenuSectionCard(
                        title = strings[StringKey.Audio],
                        expanded = audioExpanded.value,
                        onToggle = { audioExpanded.value = !audioExpanded.value },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentModifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    ) {
                        AudioContent(viewModel = viewModel)
                    }
                    MenuSectionCard(
                        title = strings[StringKey.Display],
                        expanded = displayExpanded.value,
                        onToggle = { displayExpanded.value = !displayExpanded.value },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentModifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    ) {
                        DisplayContent(viewModel = viewModel)
                    }
                    MenuSectionCard(
                        title = strings[StringKey.Settings],
                        expanded = settingsExpanded.value,
                        onToggle = { settingsExpanded.value = !settingsExpanded.value },
                        accent = com.globalsdr.ui.theme.RadioBlue,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentModifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    ) {
                        SettingsContent(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlStatusBar(
    viewModel: ReceiverViewModel,
    onReconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val streaming = viewModel.state == ConnectionState.STREAMING
    val s = if (viewModel.sMeter <= 0f) null else ((viewModel.sMeter * 9f).toInt().coerceAtLeast(1))
    Row(
        modifier = modifier
            .background(RadioNavy)
            .border(1.dp, Color(0xFF3A3A8C), RoundedCornerShape(0.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("SIG", color = RadioTextDim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Text(s?.let { "S$it" } ?: "—", color = RadioText, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = DigitalText.fontFamily)
        Text(
            text = String.format(java.util.Locale.US, "%.1f dB", viewModel.peakDb),
            color = RadioText,
            fontSize = 11.sp,
            fontFamily = DigitalText.fontFamily,
        )
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            repeat(9) { i ->
                Box(
                    Modifier
                        .weight(1f)
                        .padding(end = 1.dp)
                        .fillMaxWidth(1f)
                        .height(10.dp)
                        .background(
                            when {
                                i < viewModel.sMeter * 9f && i >= 7 -> com.globalsdr.ui.theme.RadioRed
                                i < viewModel.sMeter * 9f && i >= 4 -> com.globalsdr.ui.theme.RadioAmber
                                i < viewModel.sMeter * 9f -> com.globalsdr.ui.theme.RadioGreen
                                else -> Color(0xFF1B2129)
                            },
                        ),
                )
            }
        }
        UtcClock()
        Text(
            text = if (streaming) strings[StringKey.Connected] else strings[StringKey.Disconnected],
            color = if (streaming) com.globalsdr.ui.theme.RadioGreen else com.globalsdr.ui.theme.RadioRed,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
        )
        MenuButton(
            text = "⟳ " + strings[StringKey.Reconnect],
            onClick = onReconnect,
            enabled = !streaming || viewModel.state == ConnectionState.ERROR,
            fontSize = 9.sp,
        )
    }
}

@Composable
private fun UtcClock() {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000)
        }
    }
    Text(
        text = now.format(DateTimeFormatter.ofPattern("HH:mm:ss")) + " UTC",
        color = RadioText,
        fontSize = 10.sp,
        fontFamily = DigitalText.fontFamily,
    )
}

@Composable
private fun FrequencyContent(
    viewModel: ReceiverViewModel,
    receiver: SdrReceiver,
    probeHz: Long,
    showTapHint: Boolean = false,
) {
    val strings = LocalStrings.current
    var showInput by remember { mutableStateOf(false) }
    var showLabel by remember { mutableStateOf(false) }
    var renamingFor by remember { mutableStateOf<ReceiverRepository.AppBookmark?>(null) }
    val range = remember(receiver.band) { frequencyRangeFor(receiver.band) }

    if (showInput) {
        FrequencyInputDialog(
            currentHz = viewModel.frequency,
            range = range,
            onDismiss = { showInput = false },
            onConfirm = { hz ->
                viewModel.tune(hz, viewModel.mode)
                showInput = false
            },
        )
    }
    if (showLabel) {
        LabelDialog(
            title = strings[StringKey.SaveBookmark],
            initial = "Bookmark ${viewModel.localBookmarks.value.size + 1}",
            onDismiss = { showLabel = false },
            onConfirm = { label ->
                viewModel.saveCurrentBookmark(label)
                showLabel = false
            },
        )
    }
    renamingFor?.let { bookmark ->
        LabelDialog(
            title = strings[StringKey.RenameBookmark],
            initial = bookmark.label,
            onDismiss = { renamingFor = null },
            onConfirm = { label ->
                viewModel.renameLocalBookmark(bookmark.id, label)
                renamingFor = null
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showTapHint) {
            // The hint itself is the tap target: users tapped this line and
            // nothing happened, while the big box below worked.
            Text(
                text = strings[StringKey.TapFrequency],
                color = Color(0xFFB9B9E0),
                fontSize = 11.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showInput = true }
                    .padding(vertical = 2.dp),
            )
        }
        // Large frequency: tap to type MHz/kHz/Hz. Drag strip below gives
        // fine tuning without conflicting with the tap.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0B0B2E))
                .border(1.dp, Color(0xFF3A3A8C), RoundedCornerShape(14.dp))
                .clickable { showInput = true }
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = formatMHz(viewModel.frequency),
                    color = MenuActiveYellow,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = DigitalText.fontFamily,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = strings[StringKey.UnderFinger] + ": " + formatMHz(if (probeHz > 0L) probeHz else viewModel.frequency),
                    color = Color(0xFFB9B9E0),
                    fontSize = 11.sp,
                    fontFamily = DigitalText.fontFamily,
                )
            }
        }
        // Fine drag: vertical drag nudges by the active step (or step/10 in
        // fine mode). Kept separate from the tap target above.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF141440))
                .pointerInput(viewModel.stepHz) {
                    detectDragGestures { _, delta ->
                        val step = if (viewModel.stepHz >= 10) viewModel.stepHz / 10 else viewModel.stepHz
                        val units = (delta.y / 12f).toLong()
                        if (units != 0L) viewModel.nudge(units * step)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = strings[StringKey.FineDrag] + " " + viewModel.stepHz + " Hz",
                color = RadioTextDim,
                fontSize = 10.sp,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(strings[StringKey.Step] + ": " + viewModel.stepHz, color = RadioTextDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            MenuButton(
                text = "−",
                onClick = { viewModel.nudge(-viewModel.stepHz) },
                modifier = Modifier.weight(1f),
            )
            MenuButton(
                text = "+",
                onClick = { viewModel.nudge(viewModel.stepHz) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(1L, 10L, 100L, 1_000L, 10_000L, 100_000L).forEach { step ->
                MenuButton(
                    text = if (step >= 1_000L) "${step / 1_000L}k" else step.toString(),
                    onClick = { viewModel.setStep(step) },
                    selected = viewModel.stepHz == step,
                    modifier = Modifier.weight(1f),
                    fontSize = 9.sp,
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = formatMHz(viewModel.frequency) + " " + viewModel.mode.name,
                color = RadioText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            MenuButton(text = strings[StringKey.SaveBookmark], onClick = { showLabel = true }, fontSize = 10.sp)
        }

        val bookmarks = viewModel.localBookmarks.value
        if (bookmarks.isEmpty()) {
            Text(strings[StringKey.NoBookmarks], color = RadioTextDim, fontSize = 11.sp)
        } else {
            bookmarks.forEach { bookmark ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF141440))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(bookmark.label, color = RadioText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = formatMHz(bookmark.frequencyHz) + " " + bookmark.mode.name,
                            color = RadioTextDim,
                            fontSize = 10.sp,
                            fontFamily = DigitalText.fontFamily,
                        )
                    }
                    TextButton(onClick = { viewModel.tuneBookmark(bookmark) }) { Text(strings[StringKey.TuneAction], fontSize = 10.sp) }
                    TextButton(onClick = { renamingFor = bookmark }) { Text(strings[StringKey.Rename], fontSize = 10.sp) }
                    TextButton(onClick = { viewModel.deleteLocalBookmark(bookmark.id) }) { Text(strings[StringKey.Delete], fontSize = 10.sp) }
                }
            }
        }
    }
}

@Composable
private fun ModesContent(
    viewModel: ReceiverViewModel,
    analogModes: List<DemodMode>,
    extraModes: List<DemodMode>,
    digitalModes: List<DemodMode>,
    unsupportedExtras: List<DemodMode>,
    decoders: List<String>,
) {
    val strings = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(strings[StringKey.ModeSupportNote], color = RadioTextDim, fontSize = 10.sp)

        @OptIn(ExperimentalLayoutApi::class)
        @Composable
        fun modeRow(modes: List<DemodMode>) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                modes.forEach { mode ->
                    RadioKey(
                        text = mode.name,
                        onClick = { viewModel.selectMode(mode) },
                        selected = viewModel.mode == mode,
                        fontSize = 9.sp,
                    )
                }
            }
        }
        modeRow(analogModes)
        if (extraModes.isNotEmpty()) modeRow(extraModes)
        if (digitalModes.isNotEmpty()) {
            Text(strings[StringKey.DigitalModes], color = RadioTextDim, fontSize = 10.sp)
            modeRow(digitalModes)
        }
        if (extraModes.isEmpty() && unsupportedExtras.isNotEmpty()) {
            Text(
                text = strings[StringKey.ServerDidNotReport] + " " + unsupportedExtras.joinToString(", ") { it.name },
                color = com.globalsdr.ui.theme.RadioAmber,
                fontSize = 10.sp,
            )
        }
        if (decoders.isNotEmpty()) {
            Text(strings[StringKey.Decoders], color = RadioTextDim, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp))
            decoders.forEach { decoder ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MenuButton(text = decoder, onClick = {}, enabled = false, fontSize = 10.sp)
                    Text(
                        text = ModeSupport.decoderReason(decoder),
                        color = RadioTextDim,
                        fontSize = 9.sp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Text(strings[StringKey.FilterWidth], color = RadioTextDim, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
        MenuSliderRow(
            label = strings[StringKey.FilterWidth],
            display = com.globalsdr.domain.model.FilterBandwidth.format(viewModel.filterBandwidthHz),
            value = viewModel.filterBandwidthHz.toFloat(),
            range = com.globalsdr.domain.model.FilterBandwidth.MIN_HZ.toFloat()..com.globalsdr.domain.model.FilterBandwidth.MAX_HZ.toFloat(),
            onChange = { viewModel.setFilterBandwidth(it.toInt()) },
        )
        TextButton(onClick = viewModel::resetFilterBandwidth) { Text(strings[StringKey.ResetFilter]) }
    }
}

@Composable
private fun AudioContent(viewModel: ReceiverViewModel) {
    val strings = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MenuSliderRow(
            label = strings[StringKey.Volume],
            display = "${(viewModel.volume * 100).roundToInt()}%",
            value = viewModel.volume,
            range = 0f..1f,
            onChange = { viewModel.changeVolume(it) },
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(strings[StringKey.Mute], color = RadioTextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
            MenuButton(
                text = if (viewModel.muted) strings[StringKey.Unmute] else strings[StringKey.Mute],
                onClick = { viewModel.setMutedEnabled(!viewModel.muted) },
                selected = viewModel.muted,
            )
        }
        MenuSliderRow(
            label = strings[StringKey.Squelch],
            display = "${viewModel.squelch} dB",
            value = viewModel.squelch.toFloat(),
            range = -150f..0f,
            onChange = { viewModel.changeSquelch(it.toInt()) },
        )
        MenuSliderRow(
            label = strings[StringKey.NoiseReduction],
            display = "${viewModel.noiseReduction}%",
            value = viewModel.noiseReduction / 100f,
            range = 0f..1f,
            onChange = { viewModel.changeNoiseReduction((it * 100).roundToInt()) },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(strings[StringKey.NoiseBlanker], color = RadioTextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Switch(checked = viewModel.noiseBlanker, onCheckedChange = { viewModel.changeNoiseBlanker(it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(strings[StringKey.Agc], color = RadioTextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
            MenuButton(
                text = if (viewModel.gainMode == GainMode.AUTO) strings[StringKey.AgcAuto] else strings[StringKey.Manual],
                onClick = {
                    viewModel.changeGainMode(
                        if (viewModel.gainMode == GainMode.AUTO) GainMode.MANUAL else GainMode.AUTO,
                    )
                },
                selected = viewModel.gainMode == GainMode.AUTO,
            )
        }
        MenuSliderRow(
            label = strings[StringKey.Attenuation],
            display = "${viewModel.attenuation}%",
            value = viewModel.attenuation / 100f,
            range = 0f..1f,
            onChange = { viewModel.changeAttenuation((it * 100).roundToInt()) },
        )
    }
}

@Composable
private fun DisplayContent(viewModel: ReceiverViewModel) {
    val strings = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MenuButton("+", onClick = { viewModel.zoom(1.6f, viewModel.frequency) }, modifier = Modifier.weight(1f))
            MenuButton("−", onClick = { viewModel.zoom(0.62f, viewModel.frequency) }, modifier = Modifier.weight(1f))
            MenuButton(
                text = strings[StringKey.FullBand],
                onClick = { viewModel.zoomFullOut() },
                modifier = Modifier.weight(1f),
                fontSize = 9.sp,
            )
            MenuButton(
                text = strings[StringKey.ZoomIn50],
                onClick = { viewModel.zoomFullIn() },
                modifier = Modifier.weight(1f),
                fontSize = 9.sp,
            )
        }
        Text(
            text = strings[StringKey.Step] + ": " + com.globalsdr.domain.model.FilterBandwidth.format(0) + " " +
                formatMHz(viewModel.spanHz) + " MHz",
            color = RadioTextDim,
            fontSize = 10.sp,
        )
        MenuSliderRow(
            label = strings[StringKey.MinLevel],
            display = "${viewModel.waterfallMinDb.roundToInt()} dB",
            value = viewModel.waterfallMinDb,
            range = -120f..0f,
            onChange = { min -> viewModel.changeWaterfallLevels(min, viewModel.waterfallMaxDb) },
        )
        MenuSliderRow(
            label = strings[StringKey.MaxLevel],
            display = "${viewModel.waterfallMaxDb.roundToInt()} dB",
            value = viewModel.waterfallMaxDb,
            range = -120f..0f,
            onChange = { max -> viewModel.changeWaterfallLevels(viewModel.waterfallMinDb, max) },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(strings[StringKey.Display], color = RadioTextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Switch(checked = viewModel.spectrumEnabled, onCheckedChange = { viewModel.setSpectrumStripEnabled(it) })
        }
        Text(
            text = if (viewModel.spectrumEnabled) strings[StringKey.SpectrumOn] else strings[StringKey.SpectrumOff],
            color = RadioTextDim,
            fontSize = 10.sp,
        )
    }
}

@Composable
private fun SettingsContent(viewModel: ReceiverViewModel) {
    val strings = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(strings[StringKey.RememberSettings], color = RadioText, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Switch(checked = viewModel.settingsRemember, onCheckedChange = { viewModel.setRememberSettings(it) })
        }
        Text(
            text = "Frequency, mode, volume, squelch, zoom and waterfall levels are remembered per server.",
            color = RadioTextDim,
            fontSize = 10.sp,
        )
        MenuButton(text = strings[StringKey.ResetSettings], onClick = { viewModel.resetSavedSettings() })
    }
}

@Composable
private fun MenuSliderRow(
    label: String,
    display: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = RadioTextDim, fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text(display, color = RadioText, fontSize = 10.sp, fontFamily = DigitalText.fontFamily)
        }
        CompactSlider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
        )
    }
}

@Composable
private fun LabelDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val strings = LocalStrings.current
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(strings[StringKey.BookmarkLabel]) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.trim()) }) { Text(strings[StringKey.Save]) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings[StringKey.Cancel]) } },
    )
}

@Composable
private fun FrequencyInputDialog(
    currentHz: Long,
    range: com.globalsdr.ui.receiver.FrequencyRange,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val strings = LocalStrings.current
    var text by remember(currentHz) { mutableStateOf(formatMHz(currentHz)) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings[StringKey.TapFrequency]) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    singleLine = true,
                    label = { Text(strings[StringKey.FrequencyLabel]) },
                    supportingText = { Text(strings[StringKey.FrequencyInputHint]) },
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (val parsed = parseFrequencyInput(text, range)) {
                    is FrequencyParseResult.Ok -> onConfirm(parsed.hz)
                    is FrequencyParseResult.Invalid -> error = when (parsed.reason) {
                        FrequencyError.EMPTY -> strings[StringKey.EnterFrequency]
                        FrequencyError.INVALID -> strings[StringKey.InvalidFrequency]
                        FrequencyError.NON_POSITIVE -> strings[StringKey.FrequencyMustBePositive]
                        FrequencyError.OUT_OF_RANGE -> strings[StringKey.OutOfRangeFrequency].format(
                            formatMHz(parsed.minHz),
                            formatMHz(parsed.maxHz),
                        )
                    }
                }
            }) { Text(strings[StringKey.Save]) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings[StringKey.Cancel]) } },
    )
}