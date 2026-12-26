/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import android.content.Context
import android.content.Intent
import com.globalsdr.MainActivity
import com.globalsdr.ServiceLocator
import com.globalsdr.data.protocol.SdrConnection
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.data.protocol.ConnectToReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlaybackEngine(
    private val context: Context,
    private val connect: ConnectToReceiver,
    private val pipeline: AudioPipeline,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _activeConnection = MutableStateFlow<SdrConnection?>(null)
    val activeConnection: StateFlow<SdrConnection?> = _activeConnection.asStateFlow()
    private var playJob: Job? = null

    companion object {
        @Volatile
        var serviceRunning = false
    }

    fun play(receiver: SdrReceiver) {
        playJob?.cancel()
        playJob = scope.launch {
            try {
                val connection = connect.connect(receiver)
                attach(connection)
            } catch (e: Exception) {
                _activeConnection.value = null
                pipeline.stop()
                throw e
            }
        }
    }

    fun attach(connection: SdrConnection) {
        _activeConnection.value = connection
        pipeline.start(connection)
        if (serviceRunning) {
            // Service already running: ask it to (re)start audio and re-declare
            // foreground, so a paused or focus-lost stream resumes instead of
            // staying silent while the UI shows streaming.
            context.startService(
                Intent(context, SdrAudioService::class.java).setAction(SdrAudioService.ACTION_PLAY)
            )
        } else {
            try {
                context.startForegroundService(
                    Intent(context, SdrAudioService::class.java).setAction(SdrAudioService.ACTION_PLAY)
                )
                serviceRunning = true
            } catch (e: Exception) {
                // Background start not allowed (Android 12+): keep the flag false so a
                // later attempt can retry; connection/pipeline stay alive.
                android.util.Log.w("PlaybackEngine", "Could not start audio service", e)
            }
            val receiver = connection.receiver
            scope.launch {
                ServiceLocator.receiverRepository.setLastReceiver(receiver.urlHash)
                withContext(Dispatchers.Main) {
                    context.startActivity(
                        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }
    }

    suspend fun stop() {
            playJob?.cancel()
            playJob = null
            _activeConnection.value?.let { runCatching { it.disconnect() } }
            _activeConnection.value = null
            pipeline.stop()
            context.startService(Intent(context, SdrAudioService::class.java).setAction(SdrAudioService.ACTION_STOP))
        }

        suspend fun stopInternal() {
            playJob?.cancel()
            playJob = null
            _activeConnection.value?.let { runCatching { it.disconnect() } }
            _activeConnection.value = null
            pipeline.stop()
        }

    suspend fun tune(frequencyHz: Long, mode: DemodMode) {
        _activeConnection.value?.tune(frequencyHz, mode)
    }

    suspend fun setBandwidth(hz: Int) {
        _activeConnection.value?.setBandwidth(hz)
    }
}
