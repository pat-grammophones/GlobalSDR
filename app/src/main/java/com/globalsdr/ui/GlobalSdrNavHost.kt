/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
    LaunchedEffect(Unit) {
        repo.initialize()
        val last = repo.lastReceiverHash()
        if (last != null) {
            val deadline = System.currentTimeMillis() + 10000
            while (System.currentTimeMillis() < deadline) {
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
            onOpenReceiver = {
                selected = it
                pendingTuning = null
            },
            onOpenMarkerTuning = { receiver, frequencyHz, mode ->
                selected = receiver
                pendingTuning = frequencyHz to mode
            },
        )
    }
}
