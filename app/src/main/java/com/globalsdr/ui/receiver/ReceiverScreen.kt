/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import java.util.Locale

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.globalsdr.data.frequency.FrequencyEntry
import com.globalsdr.domain.model.ConnectionState
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver

@Composable
private fun WaterfallPanel(
    viewModel: ReceiverViewModel,
    fineTuning: Boolean,
    modifier: Modifier = Modifier,
) {
    android.util.Log.d("WaterfallPanel", "composed spectrum=${viewModel.spectrumFrame != null} rows=${viewModel.waterfallRows.size}")
    val configuration = LocalConfiguration.current
    val spectrumHeight = if (configuration.screenHeightDp < 900) 48.dp else 96.dp
    val waterfallHeightDp = (50f / 25.4f * 160f).dp
    Column(modifier.fillMaxWidth()) {
        SpectrumCanvas(
            viewModel = viewModel,
            centerHz = viewModel.centerHz,
            spanHz = viewModel.spanHz,
            fullBandStartHz = viewModel.waterfallFullStartHz,
            fullBandSpanHz = viewModel.waterfallFullSpanHz,
            frequencyHz = viewModel.frequency,
            filterBandwidthHz = viewModel.filterBandwidthHz,
            onBandwidthChange = { viewModel.setFilterBandwidth(it) },
            onBandwidthEnd = { viewModel.endFilterBandwidthDrag() },
            onMarkerTune = { viewModel.dragTo(it) },
            onMarkerTuneEnd = { viewModel.finishDragTune() },
            modifier = Modifier.fillMaxWidth().height(spectrumHeight),
        )
        WaterfallCanvas(
            viewModel = viewModel,
            centerHz = viewModel.centerHz,
            spanHz = viewModel.spanHz,
            fullBandStartHz = viewModel.waterfallFullStartHz,
            fullBandSpanHz = viewModel.waterfallFullSpanHz,
            onTune = { viewModel.tune(it, viewModel.mode) },
            onPan = { viewModel.panAndTune(it) },
            onPanEnd = { viewModel.finishPan() },
            onMarkerTune = { viewModel.dragTo(it) },
            onMarkerTuneEnd = { viewModel.finishDragTune() },
            fineTuning = fineTuning,
            onZoom = { factor, anchor -> viewModel.zoom(factor, anchor) },
            onCenterStrongest = {
                viewModel.strongestFrequency()?.let { viewModel.tune(it, viewModel.mode) }
            },
            frequencyHz = viewModel.frequency,
            filterBandwidthHz = viewModel.filterBandwidthHz,
            onBandwidthChange = { viewModel.setFilterBandwidth(it) },
            onBandwidthEnd = { viewModel.endFilterBandwidthDrag() },
            modifier = Modifier.fillMaxWidth().height(waterfallHeightDp),
        )
        FrequencyRuler(
            centerHz = viewModel.centerHz,
            spanHz = viewModel.spanHz,
            frequencyHz = viewModel.frequency,
            modifier = Modifier.fillMaxWidth().height(32.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiverScreen(
    receiver: SdrReceiver,
    onBack: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    viewModel: ReceiverViewModel,
) {
    LaunchedEffect(receiver) { viewModel.open(receiver) }
    val sheetState = rememberModalBottomSheetState()
    var showFrequencies by remember { mutableStateOf(false) }
    var fineTuning by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    val frequencyRange = remember(receiver.band, viewModel.centerHz, viewModel.spanHz) {
                                if (viewModel.centerHz > 0 && viewModel.spanHz > 0)
                                    FrequencyRange(
                                        viewModel.centerHz - viewModel.spanHz / 2,
                                        viewModel.centerHz + viewModel.spanHz / 2,
                                    )
                                else frequencyRangeFor(receiver.band)
                            }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(receiver.name, maxLines = 1) },
                navigationIcon = {
                    TextButton(onClick = {
                        viewModel.stop()
                        onBack()
                    }) { Text("Back") }
                },
                actions = {
                    TextButton(onClick = { viewModel.retry() }) { Text("Retry") }
                    TextButton(onClick = onOpenDiagnostics) { Text("Diag") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()),
        ) {
            if (viewModel.isReconnecting) {
                ReconnectingBanner(attempts = viewModel.reconnectAttempt)
            }
            StatusCard(
                state = viewModel.state,
                message = if (viewModel.errorMessage == null) viewModel.errorMessage else null,
                frequency = viewModel.frequency,
                mode = viewModel.mode,
            )
            if (receiver.protocol == SdrProtocol.WEBSDR) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    WebSdrView(receiver.url)
                }
                Text(
                    "WebView mode: native audio controls are not available for WebSDR.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                WaterfallPanel(viewModel, fineTuning, modifier = Modifier.fillMaxWidth())
                WaterfallLegend(
                    viewModel = viewModel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(top = 4.dp)
                        .height(4.dp),
                )
            }
            TuningControls(
                frequency = viewModel.frequency,
                mode = viewModel.mode,
                fineTuning = fineTuning,
                onFineTuningChange = { fineTuning = it },
                bandwidthHz = viewModel.filterBandwidthHz,
                onResetBandwidth = viewModel::resetFilterBandwidth,
                onFrequencyChange = { viewModel.tune(it, viewModel.mode) },
                onModeChange = { viewModel.selectMode(it) },
                onShowFrequencies = { showFrequencies = true },
                onAddFrequency = { showAdd = true },
                frequencyRange = frequencyRange,
                modifier = Modifier.fillMaxWidth(),
            )
            AudioControls(
                volume = viewModel.volume,
                squelch = viewModel.squelch,
                noiseReduction = viewModel.noiseReduction,
                noiseBlanker = viewModel.noiseBlanker,
                attenuation = viewModel.attenuation,
                gainMode = viewModel.gainMode,
                gain = viewModel.gain,
                displayOffsetDb = viewModel.displayOffsetDb,
                onVolumeChange = viewModel::changeVolume,
                onSquelchChange = viewModel::changeSquelch,
                onNoiseReductionChange = viewModel::changeNoiseReduction,
                onNoiseBlankerChange = viewModel::changeNoiseBlanker,
                onAttenuationChange = viewModel::changeAttenuation,
                onGainModeChange = viewModel::changeGainMode,
                onGainChange = viewModel::changeGain,
                onDisplayOffsetChange = viewModel::changeDisplayOffset,
                modifier = Modifier.fillMaxWidth(),
            )
            viewModel.frequencyMessage?.let { msg ->
                Text(
                    msg,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (viewModel.errorMessage != null) {
                ErrorCard(
                    message = viewModel.errorMessage ?: "",
                    alternatives = viewModel.alternatives,
                    onRetry = viewModel::retry,
                    onSelect = { alt -> viewModel.open(alt) },
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }

    if (showFrequencies) {
        ModalBottomSheet(
            onDismissRequest = { showFrequencies = false },
            sheetState = sheetState,
        ) {
            FrequencySheet(
                entries = viewModel.entries,
                onPick = { entry ->
                    viewModel.tune(entry.freq, entry.mode)
                    showFrequencies = false
                },
                onAdd = { showAdd = true; showFrequencies = false },
            )
        }
    }

    if (showAdd) {
        AddFrequencyDialog(
            onDismiss = { showAdd = false },
            onAdd = { freq, label, mode ->
                viewModel.addFrequency(freq, mode, label)
                showAdd = false
            },
        )
    }
}

@Composable
private fun ReconnectingBanner(attempts: Int) {
    val attemptText = if (attempts > 0) " (attempt $attempts)" else ""
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Text(
            "Reconnecting…$attemptText",
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private fun frequencyText(frequency: Long, mode: String): String =
    String.format(Locale.ROOT, "%.6f MHz | %s", frequency / 1_000_000.0, mode)

@Composable
private fun StatusCard(
    state: ConnectionState,
    message: String?,
    frequency: Long,
    mode: DemodMode,
) {
    Card(Modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(
                when (state) {
                    ConnectionState.CONNECTING -> "Connecting…"
                    ConnectionState.HANDSHAKING -> "Handshaking…"
                    ConnectionState.STREAMING -> "Streaming"
                    ConnectionState.ERROR -> "Error"
                    else -> "Disconnected"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                frequencyText(frequency, mode.name),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (message != null) {
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    alternatives: List<SdrReceiver>,
    onRetry: () -> Unit,
    onSelect: (SdrReceiver) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("Could not connect", style = MaterialTheme.typography.titleSmall)
            Text(message, style = MaterialTheme.typography.bodySmall)
            if (alternatives.isNotEmpty()) {
                Text("Alternatives", style = MaterialTheme.typography.labelMedium)
                alternatives.take(3).forEach { alt ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(alt.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onSelect(alt) }) { Text("Use") }
                    }
                }
            }
            Row(Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = onRetry) { Text("Retry") }
            }
        }
    }
}

@Composable
private fun FrequencySheet(
    entries: List<FrequencyEntry>,
    onPick: (FrequencyEntry) -> Unit,
    onAdd: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Frequency database", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onAdd) { Text("Add") }
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(entries, key = { it.freq to it.mode.name }) { entry ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            frequencyText(entry.freq, entry.mode.name),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    TextButton(onClick = { onPick(entry) }) { Text("Tune") }
                }
            }
        }
    }
}

@Composable
private fun AddFrequencyDialog(
    onDismiss: () -> Unit,
    onAdd: (Long, String, DemodMode) -> Unit,
) {
    var freqText by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(DemodMode.USB) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add frequency") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = freqText, onValueChange = { freqText = it }, label = { Text("Frequency Hz") })
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DemodMode.entries.filter { it == DemodMode.AM || it == DemodMode.USB || it == DemodMode.LSB || it == DemodMode.CW || it == DemodMode.FM || it == DemodMode.NFM || it == DemodMode.WFM }.forEach { m ->
                        TextButton(onClick = { mode = m }) { Text(m.name) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val freq = freqText.toLongOrNull()
                if (freq != null && freq > 0) onAdd(freq, label.ifEmpty { "Custom" }, mode)
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun WebSdrView(url: String) {
    val context = LocalContext.current
    AndroidView(
        factory = {
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = WebViewClient()
                loadUrl(url)
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}


