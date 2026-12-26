/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import com.globalsdr.i18n.AppLanguage

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioManager
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.session.MediaSession
import android.app.PendingIntent
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.media3.session.MediaSessionService
import com.globalsdr.ServiceLocator
import com.globalsdr.i18n.StringKey

class SdrAudioService : MediaSessionService() {
    private val playback get() = ServiceLocator.playbackEngine
    private val buffer get() = ServiceLocator.audioBuffer
    private var audioTrack: AudioTrack? = null
    private var playing = false
    private var readerJob: Job? = null
    private var audioManager: AudioManager? = null
    private var focusRequested = false
    private var resumeOnFocusGain = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pauseForFocus()
                abandonFocus() // so that pressing Play requests it again
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val wasPlaying = playing
                pauseForFocus()
                resumeOnFocusGain = wasPlaying
            }
            AudioManager.AUDIOFOCUS_GAIN -> if (resumeOnFocusGain) {
                resumeOnFocusGain = false
                buffer.clear()
                ensureAudio()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> Unit
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) = pauseForFocus()
    }

    override fun onCreate() {
        PlaybackEngine.serviceRunning = true
        super.onCreate()
        createChannel()
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(becomingNoisyReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(becomingNoisyReceiver, filter)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        PlaybackEngine.serviceRunning = true
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            null -> {
                // Restart after process death: resume if we still have a connection,
                // otherwise stop cleanly instead of idling with START_STICKY.
                if (playback.activeConnection.value != null) startOrResumePlayback() else stopSelf()
            }

            ACTION_PLAY -> {
                if (playback.activeConnection.value == null) {
                    // Nothing to play (stale/duplicate start): stop instead of idling.
                    stopSelf()
                } else {
                    startOrResumePlayback()
                }
            }

            ACTION_STOP -> {
                audioTrack?.pause()
                audioTrack?.stop()
                audioTrack?.release()
                audioTrack = null
                playing = false
                readerJob?.cancel()
                readerJob = null
                // No engine teardown here: PlaybackEngine.stop() has already
                // disconnected/stopped the pipeline before sending ACTION_STOP.
                // Tearing down again would race a re-attach that replaced the
                // connection while this ACTION_STOP was still queued.
                abandonFocus()
                stopSelf()
            }
            // The notification button toggles between pause and play.
            ACTION_PAUSE -> {
                resumeOnFocusGain = false
                if (playing) {
                    audioTrack?.pause()
                    playing = false
                } else {
                    buffer.clear()
                    ensureAudio()
                }
                playback.activeConnection.value?.let {
                    getSystemService(NotificationManager::class.java)
                        ?.notify(NOTIFICATION_ID, buildNotification(it))
                }
            }
        }
        return START_STICKY
    }

    private fun startOrResumePlayback() {
        val connection = playback.activeConnection.value ?: return
        ensureAudio()
        val notification = buildNotification(connection)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        getSystemService(NotificationManager::class.java)
            ?.notify(NOTIFICATION_ID, notification)
    }

    private fun ensureAudio() {
        val track = audioTrack ?: run {
            val created = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(AudioRates.OUTPUT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(64 * 1024)
                    .build()
            } catch (e: Exception) {
                Log.e("Audio", "AudioTrack create failed", e)
                null
            }
            audioTrack = created
            created
        } ?: return

        if (!playing) {
            track.play()
            playing = true
            requestFocus()
        }
        if (readerJob?.isActive != true) {
            readerJob = scope.launch {
                while (isActive) {
                    val current = audioTrack ?: break
                    if (!playing) {
                        delay(50)
                        continue
                    }
                    val chunk = buffer.read(1000) ?: continue
                    var offset = 0
                    while (offset < chunk.size) {
                        val written = current.write(chunk, offset, chunk.size - offset)
                        if (written > 0) offset += written
                        else if (written == AudioTrack.ERROR_INVALID_OPERATION) break
                        else delay(10)
                    }
                }
            }
        }
    }

    private fun requestFocus() {
        if (focusRequested) return
        audioManager = getSystemService(AudioManager::class.java)
        val result = audioManager?.requestAudioFocus(
            focusListener,
            AudioManager.STREAM_MUSIC,
            AudioManager.AUDIOFOCUS_GAIN,
        )
        focusRequested = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!focusRequested) Log.w("Audio", "audio focus request not granted")
    }

    private fun abandonFocus() {
        if (focusRequested) {
            audioManager?.abandonAudioFocus(focusListener)
            focusRequested = false
        }
    }

    private fun pauseForFocus() {
        resumeOnFocusGain = false
        if (playing) {
            audioTrack?.pause()
            playing = false
            Log.d("Audio", "paused for audio focus")
        }
    }

    private fun buildNotification(connection: com.globalsdr.data.protocol.SdrConnection): Notification {
        val strings = AppLanguage.strings(this)
        val freq = connection.currentFrequency.value
        val mode = connection.demodMode.value.name
        val text = strings[StringKey.NotificationText].format(
            connection.receiver.displayLocation,
            freq / 1_000_000.0,
            mode,
        )
        val pauseIntent = Intent(this, SdrAudioService::class.java).setAction(ACTION_PAUSE)
        val stopIntent = Intent(this, SdrAudioService::class.java).setAction(ACTION_STOP)
        val openIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?.let { Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(connection.receiver.name)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent?.let {
                android.app.PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
            })
            .addAction(
                0,
                if (playing) strings[StringKey.ActionPause] else strings[StringKey.ActionPlay],
                android.app.PendingIntent.getService(
                    this, 1, pauseIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .addAction(
                0,
                strings[StringKey.ActionStop],
                android.app.PendingIntent.getService(
                    this, 2, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
    }

    private fun createChannel() {
        // minSdk is 26 (Android 8), so notification channels always exist.
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, AppLanguage.strings(this)[StringKey.NotificationChannel], NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onDestroy() {
        PlaybackEngine.serviceRunning = false
        runCatching { unregisterReceiver(becomingNoisyReceiver) }
        abandonFocus()
        readerJob?.cancel()
        audioTrack?.release()
        audioTrack = null
        playing = false
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!playing) stopSelf()
    }

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    companion object {
        const val ACTION_PLAY = "com.globalsdr.PLAY"
        const val ACTION_PAUSE = "com.globalsdr.PAUSE"
        const val ACTION_STOP = "com.globalsdr.STOP"
        private const val CHANNEL_ID = "sdr_audio"
        private const val NOTIFICATION_ID = 1001
    }
}
