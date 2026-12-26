/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.globalsdr.ServiceLocator
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.ui.map.MapScreen
import com.globalsdr.ui.receiver.ReceiverScreen
import com.globalsdr.ui.receiver.ReceiverViewModel
import com.globalsdr.ui.receiver.DiagnosticsScreen
import kotlinx.coroutines.delay

@Composable
fun GlobalSdrNavHost() {
    val repo = ServiceLocator.receiverRepository
    var selected by remember { mutableStateOf<SdrReceiver?>(null) }
    var autoSelected by remember { mutableStateOf(false) }
    var pendingTuning by remember { mutableStateOf<Pair<Long, DemodMode>?>(null) }
    var tuningNonce by remember { mutableIntStateOf(0) }
    var lastAppliedSeq by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        repo.initialize()
        val pending = AppOpenRequests.targets.value
        if (pending != null && pending.seq > lastAppliedSeq) {
            // A link arrived before/while the navigator started: let the
            // collector apply it instead of opening the last receiver.
            val deadline = System.currentTimeMillis() + 2000
            while (pending.seq > lastAppliedSeq && System.currentTimeMillis() < deadline) {
                delay(100)
            }
            if (pending.seq <= lastAppliedSeq) return@LaunchedEffect
        }
        val last = repo.lastReceiverHash()
        if (last != null) {
            val deadline2 = System.currentTimeMillis() + 10000
            while (System.currentTimeMillis() < deadline2) {
                val match = repo.receivers.value.firstOrNull { it.urlHash == last }
                if (match != null) {
                    selected = match
                    autoSelected = true
                    break
                }
                delay(100)
            }
        }
    }
    LaunchedEffect(Unit) {
        // Links/deeplinks that arrive while the app is running (or before the
        // first composition): add/update the user receiver, select it and
        // apply its frequency. The sequence number makes the request survive
        // recomposition and distinguishes repeated links.
        AppOpenRequests.targets.collect { target ->
            val t = target ?: return@collect
            if (t.seq <= lastAppliedSeq) return@collect
            lastAppliedSeq = t.seq
            val receiver = repo.addUserReceiver(
                name = t.host,
                host = t.host,
                port = t.port,
                protocol = t.protocol,
                scheme = t.scheme,
                frequencyHz = t.frequencyHz,
                mode = t.mode,
                squelch = t.squelch,
            )
            repo.setLastReceiver(receiver.urlHash)
            selected = receiver
            pendingTuning = if (t.frequencyHz != null && t.mode != null) t.frequencyHz to t.mode else null
            tuningNonce++
        }
    }
    var showDiagnostics by remember { mutableStateOf(false) }
    val target = selected
    if (target == null) {
        MapScreen(onOpenReceiver = { selected = it })
    } else if (showDiagnostics) {
        DiagnosticsScreen(onBack = { showDiagnostics = false })
    } else {
        val receiverViewModel = remember(target) {
            ReceiverViewModel(
                connect = ServiceLocator.connectToReceiver,
                playback = ServiceLocator.playbackEngine,
                frequencies = ServiceLocator.frequencyRepository,
                repository = ServiceLocator.receiverRepository,
            )
        }
        ReceiverScreen(
            receiver = target,
            onBack = {
                selected = null
                pendingTuning = null
            },
            onOpenDiagnostics = { showDiagnostics = true },
            viewModel = receiverViewModel,
            initialTuning = pendingTuning,
            tuningNonce = tuningNonce,
            onOpenReceiver = {
                selected = it
                pendingTuning = null
            },
            onOpenMarkerTuning = { receiver, frequencyHz, mode ->
                val match = repo.receivers.value.firstOrNull { it.urlHash == receiver.urlHash } ?: receiver
                selected = match
                pendingTuning = frequencyHz to mode
                tuningNonce++
            },
        )
    }
}
