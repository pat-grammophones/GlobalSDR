/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.globalsdr.audio.AudioBuffer
import com.globalsdr.audio.AudioPipeline
import com.globalsdr.audio.PlaybackEngine
import com.globalsdr.data.frequency.FrequencyRepository
import com.globalsdr.data.protocol.ConnectToReceiver
import com.globalsdr.data.receiver.ReceiverApi
import com.globalsdr.data.receiver.ReceiverRepository
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WaterfallRateTest {
    @Test
    fun waterfallRate() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val api = object : ReceiverApi {
            override suspend fun kiwi() = emptyList<SdrReceiver>()
            override suspend fun receiverBook() = emptyList<SdrReceiver>()
            override suspend fun webSdr() = emptyList<SdrReceiver>()
        }
        val repo = ReceiverRepository(context, api)
        val connect = ConnectToReceiver(OkHttpClient(), repo)
        val vm = ReceiverViewModel(
            connect = connect,
            playback = PlaybackEngine(context, connect, AudioPipeline(AudioBuffer())),
            frequencies = FrequencyRepository(context),
            repository = repo,
        )
        val receiver = SdrReceiver(
            id = "debug95",
            name = "Debug95",
            url = "http://62.194.22.38:8073/",
            host = "62.194.22.38",
            port = 8073,
            protocol = SdrProtocol.OPENWEBRX,
            defaultFrequencyHz = 94_999_950L,
            defaultMode = DemodMode.WFM,
            squelch = -150,
        )
        vm.open(receiver)
        repeat(14) { i ->
            delay(1_000)
            println("RATE t=${i + 1}s rows=${vm.waterfallRows.size} version=${vm.waterfallVersion}")
        }
    }
}