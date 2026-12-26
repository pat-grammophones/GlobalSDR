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
        @Volatile
        var appForeground = false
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

    fun onAppForeground() {
        appForeground = true
        val connection = _activeConnection.value ?: return
        if (serviceRunning) {
            // Service is alive; leave its pause/play state alone and retry only
            // when it is not running (e.g. it was stopped or killed).
            return
        }
        startServiceFor(connection)
    }

    fun onAppBackground() {
        appForeground = false
    }

    private fun startServiceFor(connection: SdrConnection): Boolean {
        return try {
            context.startForegroundService(
                Intent(context, SdrAudioService::class.java).setAction(SdrAudioService.ACTION_PLAY)
            )
            serviceRunning = true
            true
        } catch (e: Exception) {
            // Android 12+ denies starting a foreground service from the background.
            // Keep the connection/pipeline and retry when the app is visible again.
            android.util.Log.w("PlaybackEngine", "Audio service start deferred; retry when visible", e)
            false
        }
    }

    fun attach(connection: SdrConnection) {
        _activeConnection.value = connection
        pipeline.start(connection)
        when (AudioServiceStartPolicy.decide(serviceRunning, appForeground, _activeConnection.value != null)) {
            AudioStartAction.RESUME -> context.startService(
                Intent(context, SdrAudioService::class.java).setAction(SdrAudioService.ACTION_PLAY)
            )
            AudioStartAction.START -> {
                if (startServiceFor(connection)) {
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
            AudioStartAction.WAIT -> {
                // Background (or no connection): defer; onAppForeground retries.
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
