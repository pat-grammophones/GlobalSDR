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

    /**
     * Points audio at [connection], stopping the pipeline still fed by the
     * previous connection first so stale frames from that stream cannot enter
     * the shared buffer. Returns the displaced connection so the caller can
     * disconnect it after the new stream is producing.
     */
    fun attach(connection: SdrConnection): SdrConnection? {
        val previous = _activeConnection.value
        _activeConnection.value = connection
        if (previous != null && previous !== connection) {
            pipeline.stop()
        }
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
        return previous
    }

    /**
     * Stops audio without touching the connection: used for receivers without
     * audio (WebSDR), where the caller still owns and disconnects the previous
     * connection. Returns the dropped connection so the caller can disconnect
     * it once the new stream is up.
     */
    fun detach(): SdrConnection? {
        val previous = _activeConnection.value
        _activeConnection.value = null
        pipeline.stop()
        if (serviceRunning) {
            // Only touch the service when it is alive: starting it from the
            // background would be denied anyway and gains nothing here.
            runCatching {
                context.startService(Intent(context, SdrAudioService::class.java).setAction(SdrAudioService.ACTION_STOP))
            }
        }
        return previous
    }

    suspend fun stop() {
        playJob?.cancel()
        playJob = null
        _activeConnection.value?.let { runCatching { it.disconnect() } }
        _activeConnection.value = null
        pipeline.stop()
        // The engine owns the connection/pipeline teardown. The service must not
        // disconnect again in ACTION_STOP: that would race a re-attach that already
        // replaced the connection while this ACTION_STOP was still queued.
        context.startService(Intent(context, SdrAudioService::class.java).setAction(SdrAudioService.ACTION_STOP))
    }

    suspend fun tune(frequencyHz: Long, mode: DemodMode) {
        _activeConnection.value?.tune(frequencyHz, mode)
    }

    suspend fun setBandwidth(hz: Int) {
        _activeConnection.value?.setBandwidth(hz)
    }
}
