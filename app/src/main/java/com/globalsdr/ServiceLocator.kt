/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr

import android.app.Application
import com.globalsdr.audio.AudioBuffer
import com.globalsdr.audio.AudioPipeline
import com.globalsdr.audio.PlaybackEngine
import com.globalsdr.data.protocol.ConnectToReceiver
import com.globalsdr.data.receiver.ReceiverApi
import com.globalsdr.data.receiver.ReceiverRepository
import com.globalsdr.data.receiver.RemoteReceiverApi
import com.globalsdr.data.frequency.FrequencyRepository
import com.globalsdr.domain.usecase.DiscoverReceivers
import okhttp3.OkHttpClient

object ServiceLocator {
    private lateinit var app: Application

    fun initialize(context: Application) {
        if (this::app.isInitialized) return
        app = context
    }

    val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    val receiverApi: ReceiverApi by lazy { RemoteReceiverApi(okHttp, app) }
    val receiverRepository: ReceiverRepository by lazy { ReceiverRepository(app, receiverApi) }
    val frequencyRepository: FrequencyRepository by lazy { FrequencyRepository(app) }
    val webradioProfileStore: com.globalsdr.data.webradio.WebradioProfileStore by lazy {
        com.globalsdr.data.webradio.WebradioProfileStore(app)
    }
    val audioBuffer: AudioBuffer by lazy { AudioBuffer() }
    val audioPipeline: AudioPipeline by lazy { AudioPipeline(audioBuffer) }
    val connectToReceiver: ConnectToReceiver by lazy { ConnectToReceiver(okHttp, receiverRepository) }
    val discoverReceivers: DiscoverReceivers by lazy { DiscoverReceivers(receiverRepository) }
    val playbackEngine: PlaybackEngine by lazy { PlaybackEngine(app, connectToReceiver, audioPipeline) }
    val markerFetcher: com.globalsdr.data.markers.MarkerFetcher by lazy { com.globalsdr.data.markers.MarkerFetcher(okHttp) }
    val markerRepository: com.globalsdr.data.markers.MarkerRepository by lazy {
        com.globalsdr.data.markers.MarkerRepository(
            com.globalsdr.data.markers.SharedPreferencesMarkerStore(app),
            markerFetcher,
        )
    }
}
