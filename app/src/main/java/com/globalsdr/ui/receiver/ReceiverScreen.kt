/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import java.util.Locale
import kotlin.math.roundToInt

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.viewinterop.AndroidView
import android.content.Context
import android.view.KeyEvent
import android.view.View
import com.globalsdr.domain.model.Band
import com.globalsdr.domain.model.ConnectionState
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.FilterBandwidth
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.ui.theme.PhysicalButton
import com.globalsdr.ui.theme.RadioAmber
import com.globalsdr.ui.theme.RadioAmberHot
import com.globalsdr.ui.theme.RadioBlue
import com.globalsdr.ui.theme.RadioFaint
import com.globalsdr.ui.theme.RadioGreen
import com.globalsdr.ui.theme.RadioPanel
import com.globalsdr.ui.theme.RadioPanelHigh
import com.globalsdr.ui.theme.RadioPanelLow
import com.globalsdr.ui.theme.RadioText
import com.globalsdr.ui.theme.RadioTextDim
import com.globalsdr.ui.theme.RadioBorder
import com.globalsdr.ui.theme.RadioBorderBright
import com.globalsdr.ui.theme.RadioRed
import com.globalsdr.ui.theme.SectionHeader
import com.globalsdr.ui.theme.DigitalText

private enum class RadioTab(val label: String) {
    DIAL("DIAL"),
    BAND("BAND"),
    FUNCTIONS("FUNCTIONS"),
    LEVEL("LEVEL"),
    SCOPE("SCOPE"),
}

private fun formatFrequencyDigits(hz: Long): String {
    if (hz >= 1_000_000L) {
        val mhz = hz / 1_000_000.0
        val whole = mhz.toLong()
        val frac = ((mhz - whole) * 100_000.0).toInt().coerceIn(0, 99_999)
        val grouped = whole.toString().reversed().chunked(3).reversed().joinToString(".")
        val f = frac.toString().padStart(5, '0')
        return "$grouped.${f.substring(0, 3)}.${f.substring(3)}"
    }
    return String.format(Locale.US, "%.1f", hz / 1000.0)
}

private fun formatHz(hz: Long): String =
    if (hz >= 1_000L) String.format(Locale.US, "%.1f kHz", hz / 1000.0) else "$hz Hz"

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ReceiverScreen(
    receiver: SdrReceiver,
    onBack: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    viewModel: ReceiverViewModel,
) {
    LaunchedEffect(receiver) { viewModel.open(receiver) }

    var showFrequencies by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var showBand by remember { mutableStateOf(false) }
    var showSheet by remember { mutableStateOf<RadioTab?>(null) }
    var showWebDialog by remember { mutableStateOf(false) }
    var fineTuning by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(RadioTab.DIAL) }
    val sheetState = rememberModalBottomSheetState()
    val compact = LocalConfiguration.current.screenWidthDp < 840
    val isWeb = receiver.protocol == com.globalsdr.domain.model.SdrProtocol.WEBSDR

    Scaffold(
        topBar = {
            RadioTopBar(
                receiver = receiver,
                viewModel = viewModel,
                isWeb = isWeb,
                onBack = onBack,
                onOpenDiagnostics = onOpenDiagnostics,
                onWebClick = { showWebDialog = true },
            )
        },
        bottomBar = {
            if (compact && !isWeb) {
                RadioBottomNav(selected = selectedTab) { tab ->
                    selectedTab = tab
                    when (tab) {
                        RadioTab.BAND -> showBand = true
                        else -> showSheet = tab
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (isWeb) {
                Column(Modifier.fillMaxSize()) {
                    WebPane(receiver.url, Modifier.weight(1f))
                    Text(
                        "Web view mode: use the receiver's own controls. Native audio controls are not available for this protocol.",
                        modifier = Modifier.padding(12.dp),
                        color = RadioTextDim,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                RadioBody(
                    viewModel = viewModel,
                    receiver = receiver,
                    compact = compact,
                    fineTuning = fineTuning,
                    onFineTuningChange = { fineTuning = it },
                    onFrequencies = { showFrequencies = true },
                    onAddFrequency = { showAdd = true },
                    onBand = { showBand = true },
                    onDial = { showSheet = RadioTab.DIAL },
                    onFunctions = { showSheet = RadioTab.FUNCTIONS },
                    onLevel = { showSheet = RadioTab.LEVEL },
                    onScope = { showSheet = RadioTab.SCOPE },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            AndroidView(
                factory = { context -> KeyboardView(context) },
                update = { v ->
                    v.handler = { keyCode ->
                        val step = if (fineTuning) viewModel.stepHz / 10 else viewModel.stepHz
                        when (keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> { viewModel.nudge(step); true }
                            KeyEvent.KEYCODE_DPAD_DOWN -> { viewModel.nudge(-step); true }
                            KeyEvent.KEYCODE_PAGE_UP -> { viewModel.nudge(step * 10); true }
                            KeyEvent.KEYCODE_PAGE_DOWN -> { viewModel.nudge(-step * 10); true }
                            else -> false
                        }
                    }
                    v.post { v.requestFocus() }
                },
                modifier = Modifier.size(1.dp).alpha(0f),
            )

            if (!isWeb && showWebDialog) {
                Dialog(onDismissRequest = { showWebDialog = false }) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.9f),
                        shape = RoundedCornerShape(20.dp),
                        color = RadioPanelLow,
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            Row(
                                Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("WEB RECEIVER", color = RadioAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { showWebDialog = false }) { Text("CLOSE") }
                            }
                            WebPane(receiver.url, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showFrequencies) {
        ModalBottomSheet(onDismissRequest = { showFrequencies = false }, sheetState = sheetState) {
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

    if (showBand) {
        ModalBottomSheet(onDismissRequest = { showBand = false }, sheetState = sheetState) {
            BandSheet(
                receiver = receiver,
                onPick = { preset ->
                    viewModel.selectBand(preset)
                    showBand = false
                },
                onClose = { showBand = false },
            )
        }
    }

    when (showSheet) {
        RadioTab.DIAL -> ModalBottomSheet(onDismissRequest = { showSheet = null }, sheetState = sheetState) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DialPanel(
                    viewModel = viewModel,
                    receiver = receiver,
                    fineTuning = fineTuning,
                    onFineTuningChange = { fineTuning = it },
                    onFrequencies = { showFrequencies = true },
                    onAddFrequency = { showAdd = true },
                    onBand = { showBand = true },
                )
            }
        }

        RadioTab.FUNCTIONS -> ModalBottomSheet(onDismissRequest = { showSheet = null }, sheetState = sheetState) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SectionHeader(title = "FUNCTIONS", subtitle = "VFO, split and receiver bandwidth", accent = RadioBlue)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("VFO A", color = RadioTextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(formatMHz(viewModel.vfoAFreq), color = RadioText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("  ${viewModel.vfoAMode.name}", color = RadioBlue, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("VFO B", color = RadioTextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(formatMHz(viewModel.vfoBFreq), color = RadioText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("  ${viewModel.vfoBMode.name}", color = RadioBlue, fontSize = 12.sp)
                }
                Text(
                    if (viewModel.splitHz > 0) "SPLIT ${formatHz(viewModel.splitHz)}" else "SPLIT —",
                    color = if (viewModel.splitHz > 0) RadioAmber else RadioTextDim,
                    fontSize = 12.sp,
                )
                TextButton(onClick = viewModel::switchVfo) { Text("SWITCH VFO") }

                Text("Bandwidth", color = RadioTextDim, fontSize = 11.sp)
                SliderRow(
                    "Filter width",
                    FilterBandwidth.format(viewModel.filterBandwidthHz),
                    viewModel.filterBandwidthHz.toFloat(),
                    FilterBandwidth.MIN_HZ.toFloat()..FilterBandwidth.MAX_HZ.toFloat(),
                ) { viewModel.setFilterBandwidth(it.toInt()) }
                TextButton(onClick = viewModel::resetFilterBandwidth) { Text("RESET FILTER") }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showFrequencies = true }) { Text("FREQUENCY DATABASE") }
                    TextButton(onClick = { showAdd = true }) { Text("ADD FREQUENCY") }
                }
            }
        }

        RadioTab.BAND -> Unit
        RadioTab.LEVEL -> ModalBottomSheet(onDismissRequest = { showSheet = null }, sheetState = sheetState) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SectionHeader(title = "LEVELS", subtitle = "Audio, RF gain and display", accent = RadioGreen)
                LevelControls(viewModel, Modifier.fillMaxWidth())
                Text(
                    "RX ONLY · NO TRANSMIT",
                    color = RadioGreen,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                )
            }
        }

        RadioTab.SCOPE -> ModalBottomSheet(onDismissRequest = { showSheet = null }, sheetState = sheetState) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SectionHeader(title = "SCOPE", subtitle = "Waterfall speed, contrast and gain", accent = RadioAmber)
                WaterfallControls(viewModel, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.zoom(1.6f, viewModel.frequency) }) { Text("ZOOM IN") }
                    TextButton(onClick = { viewModel.zoom(0.62f, viewModel.frequency) }) { Text("ZOOM OUT") }
                }
                TextButton(onClick = {
                    viewModel.strongestFrequency()?.let { viewModel.tune(it, viewModel.mode) }
                }) { Text("CENTER STRONGEST") }
                Text(
                    "Drag the waterfall to pan, pinch to zoom, tap a frequency to tune, and drag the marker or bandwidth edges to adjust.",
                    color = RadioTextDim,
                    fontSize = 11.sp,
                )
            }
        }

        null -> Unit
    }
}

@Composable
private fun RadioTopBar(
    receiver: SdrReceiver,
    viewModel: ReceiverViewModel,
    isWeb: Boolean,
    onBack: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onWebClick: () -> Unit,
) {
    val streaming = viewModel.state == ConnectionState.STREAMING
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(RadioPanelLow)
            .border(1.dp, RadioBorder, RoundedCornerShape(0.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("←", color = RadioBlue, fontSize = 22.sp) }
            Column(Modifier.padding(start = 4.dp)) {
                Text(receiver.name, color = RadioTextDim, fontSize = 10.sp, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            StatusDot(streaming, RadioGreen, "RX")
            StatusDot(isWeb || streaming, RadioBlue, if (isWeb) "WEB" else "AUDIO")
            if (!isWeb) {
                TextButton(onClick = onWebClick) { Text("WEB", color = RadioBlue, fontSize = 10.sp) }
            }
            TextButton(onClick = onOpenDiagnostics) { Text("DIAG", color = RadioTextDim, fontSize = 10.sp) }
        }
        val brandSize = if (LocalConfiguration.current.screenWidthDp >= 840) 20.sp else 14.sp
        Text(
            text = "GLOBAL-SDR",
            color = RadioAmber,
            fontSize = brandSize,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun StatusDot(active: Boolean, color: Color, label: String) {
    Row(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (active) color else Color(0xFF1B2129)),
        )
        Text(label, color = if (active) color else RadioTextDim, fontSize = 9.sp, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun RadioBottomNav(
    selected: RadioTab,
    onSelect: (RadioTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .background(RadioPanelLow)
            .border(1.dp, RadioBorder, RoundedCornerShape(0.dp)),
    ) {
        RadioTab.values().forEach { tab ->
            val isSelected = tab == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(tab) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    tab.label,
                    color = if (isSelected) RadioAmberHot else RadioTextDim,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
                if (isSelected) {
                    Box(
                        Modifier
                            .padding(top = 3.dp)
                            .size(width = 18.dp, height = 3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(RadioAmber),
                    )
                }
            }
        }
    }
}

@Composable
private fun RadioBody(
    viewModel: ReceiverViewModel,
    receiver: SdrReceiver,
    compact: Boolean,
    fineTuning: Boolean,
    onFineTuningChange: (Boolean) -> Unit,
    onFrequencies: () -> Unit,
    onAddFrequency: () -> Unit,
    onBand: () -> Unit,
    onDial: () -> Unit,
    onFunctions: () -> Unit,
    onLevel: () -> Unit,
    onScope: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        FrequencyHeader(viewModel = viewModel, receiver = receiver, compact = compact)

        if (viewModel.isReconnecting) {
            ReconnectingBanner(attempts = viewModel.reconnectAttempt)
        }
        viewModel.frequencyMessage?.let { message ->
            Text(
                text = message,
                color = RadioRed,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        viewModel.errorMessage?.let { message ->
            ErrorCard(
                message = message,
                alternatives = viewModel.alternatives,
                onRetry = viewModel::retry,
                onSelect = { alt -> viewModel.open(alt) },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }

        if (compact) {
            Column(Modifier.weight(1f)) {
                ScopeColumn(
                    viewModel = viewModel,
                    compact = true,
                    fineTuning = fineTuning,
                )
            }
            CompactTuningRow(
                viewModel = viewModel,
                fineTuning = fineTuning,
                onFineTuningChange = onFineTuningChange,
                onDial = onDial,
            )
        } else {
            Row(Modifier.weight(1f)) {
                Column(
                    Modifier.width(320.dp)
                        .padding(12.dp)
                        .fillMaxHeight(),
                ) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        LevelPanel(viewModel = viewModel, modifier = Modifier.fillMaxWidth())
                    }
                }
                Column(
                    Modifier.weight(1f)
                        .padding(vertical = 12.dp)
                        .fillMaxHeight(),
                ) {
                    ScopeColumn(
                        viewModel = viewModel,
                        compact = false,
                        fineTuning = fineTuning,
                        modifier = Modifier.weight(1f),
                    )
                    WaterfallControls(viewModel, Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                }
                Column(
                    Modifier.width(340.dp)
                        .padding(12.dp)
                        .fillMaxHeight(),
                ) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        DialPanel(
                            viewModel = viewModel,
                            receiver = receiver,
                            fineTuning = fineTuning,
                            onFineTuningChange = onFineTuningChange,
                            onFrequencies = onFrequencies,
                            onAddFrequency = onAddFrequency,
                            onBand = onBand,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrequencyHeader(
    viewModel: ReceiverViewModel,
    receiver: SdrReceiver,
    compact: Boolean,
) {
    val activeA = viewModel.activeVfo == 'A'
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1A212A), Color(0xFF0B0E13)),
                ),
            )
            .border(1.dp, RadioBorder, RoundedCornerShape(0.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(if (compact) 54.dp else 66.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            colors = if (activeA) {
                                listOf(Color(0xFF3A4654), Color(0xFF151B22))
                            } else {
                                listOf(Color(0xFF20272F), Color(0xFF0B0E13))
                            },
                        ),
                    )
                    .border(
                        1.dp,
                        if (activeA) RadioAmber else RadioBorderBright,
                        RoundedCornerShape(16.dp),
                    )
                    .clickable { viewModel.switchVfo() },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (activeA) "A" else "B",
                        color = if (activeA) RadioAmberHot else RadioTextDim,
                        fontSize = if (compact) 22.sp else 30.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("VFO", color = RadioTextDim, fontSize = 7.sp, letterSpacing = 1.sp)
                }
            }

            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatFrequencyDigits(viewModel.frequency),
                        color = RadioAmberHot,
                        fontSize = if (compact) 30.sp else 42.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = DigitalText.fontFamily,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = if (viewModel.frequency >= 1_000_000L) "MHz" else "kHz",
                        color = RadioAmber,
                        fontSize = if (compact) 11.sp else 14.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(viewModel.mode.name, color = RadioBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("·", color = RadioFaint)
                    Text(receiver.band?.name ?: "—", color = RadioTextDim, fontSize = 10.sp)
                    Text("· BW ${FilterBandwidth.format(viewModel.filterBandwidthHz)}", color = RadioTextDim, fontSize = 10.sp)
                    if (viewModel.splitHz > 0) {
                        Text("· SPLIT ${formatHz(viewModel.splitHz)}", color = RadioAmber, fontSize = 10.sp)
                    }
                }
            }

            SMeter(
                level = viewModel.sMeter,
                peakDb = viewModel.peakDb,
                modifier = Modifier.width(if (compact) 76.dp else 130.dp),
                compact = compact,
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "A ${formatMHz(viewModel.vfoAFreq)} ${viewModel.vfoAMode.name}",
                color = if (activeA) RadioText else RadioTextDim,
                fontSize = 10.sp,
            )
            Text(
                "B ${formatMHz(viewModel.vfoBFreq)} ${viewModel.vfoBMode.name}",
                color = if (activeA) RadioTextDim else RadioText,
                fontSize = 10.sp,
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (viewModel.splitHz > 0) "SPLIT ${formatHz(viewModel.splitHz)}" else "SPLIT —",
                color = if (viewModel.splitHz > 0) RadioAmber else RadioFaint,
                fontSize = 10.sp,
            )
            Text("STEP ${viewModel.stepHz} Hz", color = RadioTextDim, fontSize = 10.sp)
        }
    }
}

@Composable
private fun SMeter(
    level: Float,
    peakDb: Float,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val s = if (level <= 0f) null else ((level * 9f).toInt().coerceAtLeast(1))
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "S-METER",
                color = RadioTextDim,
                fontSize = if (compact) 7.sp else 8.sp,
                letterSpacing = 1.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = s?.let { "S$it" } ?: "—",
                color = if (s != null) RadioGreen else RadioFaint,
                fontSize = if (compact) 12.sp else 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = DigitalText.fontFamily,
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 3.dp)
                .height(if (compact) 8.dp else 12.dp),
        ) {
            for (i in 0 until 9) {
                val active = i < level * 9f
                Box(
                    Modifier
                        .weight(1f)
                        .padding(end = 1.dp)
                        .fillMaxHeight()
                        .background(
                            when {
                                active && i >= 7 -> RadioRed
                                active && i >= 4 -> RadioAmber
                                active -> RadioGreen
                                else -> Color(0xFF1B2129)
                            },
                        ),
                )
            }
        }
        if (!compact) {
            Text(
                text = "PEAK %.0f dB".format(peakDb),
                color = RadioTextDim,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialPanel(
    viewModel: ReceiverViewModel,
    receiver: SdrReceiver,
    fineTuning: Boolean,
    onFineTuningChange: (Boolean) -> Unit,
    onFrequencies: () -> Unit,
    onAddFrequency: () -> Unit,
    onBand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val range = remember(receiver.band, viewModel.centerHz, viewModel.spanHz) {
        if (viewModel.centerHz > 0 && viewModel.spanHz > 0) {
            FrequencyRange(
                viewModel.centerHz - viewModel.spanHz / 2,
                viewModel.centerHz + viewModel.spanHz / 2,
            )
        } else {
            frequencyRangeFor(receiver.band)
        }
    }

    Column(modifier.fillMaxWidth()) {
        SectionHeader(title = "TUNE", subtitle = "Rotary, step or numeric entry", accent = RadioAmber)
        Spacer(Modifier.height(10.dp))
        TuningKnob(
            frequency = viewModel.frequency,
            stepHz = viewModel.stepHz,
            fineTuning = fineTuning,
            onTune = viewModel::tuneKnob,
            onFinish = viewModel::finishKnob,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PhysicalButton(
                text = "TUNE −",
                onClick = { viewModel.nudge(-(if (fineTuning) viewModel.stepHz / 10 else viewModel.stepHz)) },
                modifier = Modifier.weight(1f),
            )
            PhysicalButton(
                text = "TUNE +",
                onClick = { viewModel.nudge(if (fineTuning) viewModel.stepHz / 10 else viewModel.stepHz) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(10L, 50L, 100L, 500L, 1000L, 5000L).forEach { step ->
                PhysicalButton(
                    text = if (step >= 1000L) "${step / 1000}k" else step.toString(),
                    onClick = { viewModel.setStep(step) },
                    selected = viewModel.stepHz == step,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "STEP ${viewModel.stepHz} Hz",
                color = RadioTextDim,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onFineTuningChange(!fineTuning) }) {
                Text(if (fineTuning) "FINE ON" else "FINE OFF")
            }
        }

        Text(
            "FREQUENCY",
            color = RadioTextDim,
            fontSize = 9.sp,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
        FrequencyInputField(
            frequencyHz = viewModel.frequency,
            range = range,
            onFrequencyChange = { freq -> viewModel.tune(freq, viewModel.mode) },
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "BW ${FilterBandwidth.format(viewModel.filterBandwidthHz)}",
                color = RadioTextDim,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = viewModel::resetFilterBandwidth) { Text("Reset") }
        }

        Text(
            "MODE",
            color = RadioTextDim,
            fontSize = 9.sp,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DemodMode.entries
                .filter {
                    it == DemodMode.AM || it == DemodMode.USB || it == DemodMode.LSB ||
                        it == DemodMode.CW || it == DemodMode.FM || it == DemodMode.NFM ||
                        it == DemodMode.WFM
                }
                .forEach { m ->
                    FilterChip(
                        selected = viewModel.mode == m,
                        onClick = { viewModel.selectMode(m) },
                        label = { Text(m.name) },
                    )
                }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PhysicalButton("BAND", onClick = onBand, modifier = Modifier.weight(1f))
            PhysicalButton("FREQ DB", onClick = onFrequencies, modifier = Modifier.weight(1f))
            PhysicalButton("ADD", onClick = onAddFrequency, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun LevelPanel(
    viewModel: ReceiverViewModel,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        SectionHeader(title = "LEVELS", subtitle = "Audio, RF gain and display", accent = RadioGreen)
        Spacer(Modifier.height(10.dp))
        LevelControls(viewModel, Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("PEAK", color = RadioTextDim, fontSize = 9.sp, letterSpacing = 1.sp)
                Text("%.0f dB".format(viewModel.peakDb), color = RadioText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("STATUS", color = RadioTextDim, fontSize = 9.sp, letterSpacing = 1.sp)
                Text(
                    text = if (viewModel.state == ConnectionState.STREAMING) "ONLINE" else "OFFLINE",
                    color = if (viewModel.state == ConnectionState.STREAMING) RadioGreen else RadioRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Text(
            "RX ONLY · NO TRANSMIT",
            color = RadioGreen,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun LevelControls(
    viewModel: ReceiverViewModel,
    modifier: Modifier = Modifier,
) {
    val twoColumn = LocalConfiguration.current.screenWidthDp >= 840
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (twoColumn) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SliderRow(
                    label = "Volume",
                    display = "${(viewModel.volume * 100).roundToInt()}%",
                    value = viewModel.volume,
                    range = 0f..1f,
                    modifier = Modifier.weight(1f),
                ) { viewModel.changeVolume(it) }
                SliderRow(
                    label = "Squelch",
                    display = "${viewModel.squelch} dB",
                    value = viewModel.squelch.toFloat(),
                    range = -150f..0f,
                    modifier = Modifier.weight(1f),
                ) { viewModel.changeSquelch(it.toInt()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SliderRow(
                    label = "Noise red.",
                    display = "${viewModel.noiseReduction}%",
                    value = viewModel.noiseReduction / 100f,
                    range = 0f..1f,
                    modifier = Modifier.weight(1f),
                ) { viewModel.changeNoiseReduction((it * 100).roundToInt()) }
                SliderRow(
                    label = "Atten.",
                    display = "${viewModel.attenuation}%",
                    value = viewModel.attenuation / 100f,
                    range = 0f..1f,
                    modifier = Modifier.weight(1f),
                ) { viewModel.changeAttenuation((it * 100).roundToInt()) }
            }
        } else {
            SliderRow(
                label = "Volume",
                display = "${(viewModel.volume * 100).roundToInt()}%",
                value = viewModel.volume,
                range = 0f..1f,
            ) { viewModel.changeVolume(it) }
            SliderRow(
                label = "Squelch",
                display = "${viewModel.squelch} dB",
                value = viewModel.squelch.toFloat(),
                range = -150f..0f,
            ) { viewModel.changeSquelch(it.toInt()) }
            SliderRow(
                label = "Noise reduction",
                display = "${viewModel.noiseReduction}%",
                value = viewModel.noiseReduction / 100f,
                range = 0f..1f,
            ) { viewModel.changeNoiseReduction((it * 100).roundToInt()) }
            SliderRow(
                label = "Attenuation (audio filter)",
                display = "${viewModel.attenuation}%",
                value = viewModel.attenuation / 100f,
                range = 0f..1f,
            ) { viewModel.changeAttenuation((it * 100).roundToInt()) }
        }
        ToggleRow("Noise blanker", viewModel.noiseBlanker) { viewModel.changeNoiseBlanker(it) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (viewModel.gainMode == com.globalsdr.audio.GainMode.MANUAL) "Manual gain" else "AGC auto",
                color = RadioText,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            PhysicalButton(
                text = if (viewModel.gainMode == com.globalsdr.audio.GainMode.MANUAL) "AUTO" else "MANUAL",
                onClick = {
                    viewModel.changeGainMode(
                        if (viewModel.gainMode == com.globalsdr.audio.GainMode.MANUAL) {
                            com.globalsdr.audio.GainMode.AUTO
                        } else {
                            com.globalsdr.audio.GainMode.MANUAL
                        },
                    )
                },
            )
        }
        if (twoColumn) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SliderRow(
                    label = "RF gain",
                    display = "${(viewModel.gain * 100).roundToInt()}%",
                    value = viewModel.gain,
                    range = 0.5f..2f,
                    enabled = viewModel.gainMode == com.globalsdr.audio.GainMode.MANUAL,
                    modifier = Modifier.weight(1f),
                ) { viewModel.changeGain(it) }
                SliderRow(
                    label = "Waterfall gain",
                    display = "${viewModel.displayOffsetDb.roundToInt()} dB",
                    value = viewModel.displayOffsetDb,
                    range = -24f..24f,
                    modifier = Modifier.weight(1f),
                ) { viewModel.changeDisplayOffset(it) }
            }
        } else {
            SliderRow(
                label = "RF gain",
                display = "${(viewModel.gain * 100).roundToInt()}%",
                value = viewModel.gain,
                range = 0.5f..2f,
                enabled = viewModel.gainMode == com.globalsdr.audio.GainMode.MANUAL,
            ) { viewModel.changeGain(it) }
            SliderRow(
                label = "Waterfall gain",
                display = "${viewModel.displayOffsetDb.roundToInt()} dB",
                value = viewModel.displayOffsetDb,
                range = -24f..24f,
            ) { viewModel.changeDisplayOffset(it) }
        }
        ToggleRow("Notch 50 Hz", viewModel.notch) { viewModel.changeNotch(it) }
    }
}

@Composable
private fun SliderRow(
    label: String,
    display: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = RadioTextDim, fontSize = 9.sp, modifier = Modifier.weight(1f))
            Text(display, color = RadioText, fontSize = 9.sp, fontFamily = DigitalText.fontFamily)
        }
        CompactSlider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            enabled = enabled,
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = RadioTextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ScopeColumn(
    viewModel: ReceiverViewModel,
    compact: Boolean,
    fineTuning: Boolean,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    val density = LocalDensity.current
    var totalHeightPx by remember { mutableStateOf(0) }
    var headerHeightPx by remember { mutableStateOf(0) }
    var rulerTopPx by remember { mutableStateOf(0f) }
    var userAdjusted by remember { mutableStateOf(false) }
    val spectrumDp = if (compact) 140.dp else 210.dp
    val rulerDp = 30.dp
    val gapDp = 4.dp
    val minWaterfallDp = 80f
    val waterfallTopPx = headerHeightPx.toFloat() + with(density) { (spectrumDp + gapDp).toPx() }
    val minRulerTopPx = waterfallTopPx + with(density) { minWaterfallDp.dp.toPx() }
    val maxRulerTopPx = if (totalHeightPx > 0) {
        (totalHeightPx - with(density) { rulerDp.toPx() }).coerceAtLeast(minRulerTopPx)
    } else minRulerTopPx
    val defaultRulerTopPx = if (maxRulerTopPx > minRulerTopPx) {
        minRulerTopPx + (maxRulerTopPx - minRulerTopPx) * 0.5f
    } else minRulerTopPx
    val currentRulerTopPx = if (userAdjusted) rulerTopPx else defaultRulerTopPx
    val waterfallHeightPx = (currentRulerTopPx - waterfallTopPx)
        .coerceIn(0f, (maxRulerTopPx - waterfallTopPx).coerceAtLeast(0f))
    val waterfallHeightDp = (waterfallHeightPx / density.density).coerceIn(
        minWaterfallDp,
        ((maxRulerTopPx - waterfallTopPx) / density.density).coerceAtLeast(minWaterfallDp),
    )
    val currentRulerTopState by rememberUpdatedState(currentRulerTopPx)
    val currentMinRulerTopPx by rememberUpdatedState(minRulerTopPx)
    val currentMaxRulerTopPx by rememberUpdatedState(maxRulerTopPx)

    Column(modifier.onSizeChanged { totalHeightPx = it.height }) {
        Row(
            Modifier.fillMaxWidth().onSizeChanged { headerHeightPx = it.height }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("SCOPE", color = RadioAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Text("SPECTRUM / WATERFALL", color = RadioTextDim, fontSize = 9.sp)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                MiniButton("+") { viewModel.zoom(1.6f, viewModel.frequency) }
                MiniButton("−") { viewModel.zoom(0.62f, viewModel.frequency) }
                TextButton(onClick = { viewModel.strongestFrequency()?.let { viewModel.tune(it, viewModel.mode) } }) {
                    Text("STRONGEST", color = RadioBlue, fontSize = 10.sp)
                }
            }
        }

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
            modifier = Modifier.fillMaxWidth().height(spectrumDp),
        )

        Spacer(Modifier.height(gapDp))

        Box(
            Modifier.fillMaxWidth().height(waterfallHeightDp.dp),
        ) {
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
                modifier = Modifier.fillMaxSize(),
            )
        }

        Box(
            Modifier.fillMaxWidth().height(rulerDp)
                .pointerInput(Unit) {
                    detectDragGestures { change, delta ->
                        change.consume()
                        val newTop = (currentRulerTopState + delta.y)
                            .coerceIn(currentMinRulerTopPx, currentMaxRulerTopPx)
                        rulerTopPx = newTop
                        userAdjusted = true
                    }
                },
        ) {
            FrequencyRuler(
                centerHz = viewModel.centerHz,
                spanHz = viewModel.spanHz,
                frequencyHz = viewModel.frequency,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun MiniButton(
    text: String,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick) { Text(text, color = RadioBlue, fontSize = 12.sp) }
}

@Composable
private fun CompactTuningRow(
    viewModel: ReceiverViewModel,
    fineTuning: Boolean,
    onFineTuningChange: (Boolean) -> Unit,
    onDial: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "STEP ${viewModel.stepHz} Hz",
                        color = RadioTextDim,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onFineTuningChange(!fineTuning) }) {
                        Text(if (fineTuning) "FINE" else "COARSE")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PhysicalButton(
                        text = "−",
                        onClick = { viewModel.nudge(-(if (fineTuning) viewModel.stepHz / 10 else viewModel.stepHz)) },
                        modifier = Modifier.weight(1f),
                    )
                    PhysicalButton(
                        text = "+",
                        onClick = { viewModel.nudge(if (fineTuning) viewModel.stepHz / 10 else viewModel.stepHz) },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDial) { Text("DIAL", color = RadioBlue) }
                }
            }
            TuningKnob(
                frequency = viewModel.frequency,
                stepHz = viewModel.stepHz,
                fineTuning = fineTuning,
                onTune = viewModel::tuneKnob,
                onFinish = viewModel::finishKnob,
                modifier = Modifier.size(180.dp),
            )
        }
        Text(
            "Drag the knob or the waterfall; tap a frequency to tune. DIAL opens the full panel.",
            color = RadioTextDim,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun WaterfallControls(
    viewModel: ReceiverViewModel,
    modifier: Modifier = Modifier,
) {
    val twoColumn = LocalConfiguration.current.screenWidthDp >= 840
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(colors = listOf(Color(0xFF171E27), Color(0xFF0B0E13))),
            )
            .border(1.dp, RadioBorder, RoundedCornerShape(16.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SectionHeader(title = "WATERFALL", subtitle = "Speed, contrast and gain", accent = RadioBlue)
        if (twoColumn) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SliderRow(
                    label = "Speed",
                    display = "%.2f×".format(viewModel.waterfallSpeed),
                    value = viewModel.waterfallSpeed,
                    range = 0.25f..2f,
                    modifier = Modifier.weight(1f),
                ) { viewModel.updateWaterfallSpeed(it) }
                SliderRow(
                    label = "Contrast",
                    display = "%.2f×".format(viewModel.waterfallContrast),
                    value = viewModel.waterfallContrast,
                    range = 0.5f..2f,
                    modifier = Modifier.weight(1f),
                ) { viewModel.updateWaterfallContrast(it) }
            }
            SliderRow(
                label = "Gain",
                display = "${viewModel.displayOffsetDb.roundToInt()} dB",
                value = viewModel.displayOffsetDb,
                range = -24f..24f,
            ) { viewModel.changeDisplayOffset(it) }
        } else {
            SliderRow(
                label = "Speed",
                display = "%.2f×".format(viewModel.waterfallSpeed),
                value = viewModel.waterfallSpeed,
                range = 0.25f..2f,
            ) { viewModel.updateWaterfallSpeed(it) }
            SliderRow(
                label = "Contrast",
                display = "%.2f×".format(viewModel.waterfallContrast),
                value = viewModel.waterfallContrast,
                range = 0.5f..2f,
            ) { viewModel.updateWaterfallContrast(it) }
            SliderRow(
                label = "Gain",
                display = "${viewModel.displayOffsetDb.roundToInt()} dB",
                value = viewModel.displayOffsetDb,
                range = -24f..24f,
            ) { viewModel.changeDisplayOffset(it) }
        }
    }
}

@Composable
private fun BandSheet(
    receiver: SdrReceiver,
    onPick: (BandPreset) -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("BAND", color = RadioAmber, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("CLOSE") }
        }
        Text(
            "Select a band preset. The receiver must cover the centre; the waterfall range follows the preset.",
            color = RadioTextDim,
            fontSize = 12.sp,
        )
        Text("Receiver band: ${receiver.band?.name ?: "unknown"}", color = RadioTextDim, fontSize = 11.sp)
        BAND_PRESETS.forEach { preset ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(RadioPanelHigh)
                    .border(1.dp, RadioBorder, RoundedCornerShape(12.dp))
                    .clickable { onPick(preset) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(preset.label, color = RadioText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${formatMHz(preset.centerHz)} MHz · span ${formatMHz(preset.spanHz)} MHz",
                        color = RadioTextDim,
                        fontSize = 11.sp,
                    )
                }
                Text("USE", color = RadioBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FrequencySheet(
    entries: List<com.globalsdr.data.frequency.FrequencyEntry>,
    onPick: (com.globalsdr.data.frequency.FrequencyEntry) -> Unit,
    onAdd: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Frequency database", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onAdd) { Text("Add") }
        }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth()) {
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
                androidx.compose.material3.OutlinedTextField(
                    value = freqText,
                    onValueChange = { freqText = it },
                    label = { Text("Frequency Hz") },
                )
                androidx.compose.material3.OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DemodMode.entries.filter {
                        it == DemodMode.AM || it == DemodMode.USB || it == DemodMode.LSB ||
                            it == DemodMode.CW || it == DemodMode.FM || it == DemodMode.NFM ||
                            it == DemodMode.WFM
                    }.forEach { m ->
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

private fun frequencyText(frequency: Long, mode: String): String =
    String.format(Locale.ROOT, "%.6f MHz | %s", frequency / 1_000_000.0, mode)

@Composable
private fun ErrorCard(
    message: String,
    alternatives: List<SdrReceiver>,
    onRetry: () -> Unit,
    onSelect: (SdrReceiver) -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.material3.Card(modifier.fillMaxWidth()) {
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
private fun ReconnectingBanner(attempts: Int) {
    val attemptText = if (attempts > 0) " (attempt $attempts)" else ""
    androidx.compose.material3.Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Text(
            "Reconnecting…$attemptText",
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebPane(
    url: String,
    modifier: Modifier = Modifier,
) {
    var reloadKey by remember { mutableIntStateOf(0) }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("WEB RECEIVER", color = RadioAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { reloadKey++ }) { Text("RELOAD") }
        }
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = WebViewClient()
                    loadUrl(url)
                }
            },
            update = { view ->
                if (reloadKey > 0) view.loadUrl(url)
            },
            modifier = Modifier.weight(1f),
        )
    }
}

private class KeyboardView(context: Context) : View(context) {
    var handler: ((Int) -> Boolean)? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return handler?.invoke(keyCode) ?: super.onKeyDown(keyCode, event)
    }
}
