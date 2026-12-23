/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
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
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry

@RunWith(AndroidJUnit4::class)
class CenteringOnRetuneTest {
    @Test
    fun centreStaysOnReceiverCentreWhenTuning() = runBlocking {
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
            id = "debug-owrx",
            name = "Debug",
            url = "http://62.194.22.38:8073/",
            host = "62.194.22.38",
            port = 8073,
            protocol = SdrProtocol.OPENWEBRX,
        )
        vm.open(receiver)
        withTimeout(20_000) { while (vm.spectrumFrame == null) delay(200) }
        val center0 = vm.centerHz
        val span0 = vm.spanHz
        println("CENTER0=$center0 SPAN0=$span0 FREQ0=${vm.frequency}")

        // Tuning away from the receiver centre must not move the display
        // centre: OpenWebRX's FFT is fixed on the receiver centre and tuning
        // only moves the demodulator by an offset.
        listOf(433_628_000L, 434_000_000L).forEach { target ->
            vm.tune(target, DemodMode.NFM)
            withTimeout(10_000) { while (vm.frequency != target) delay(100) }
            delay(2_500) // let a few frames arrive
            println("AFTER_TUNE target=$target center=${vm.centerHz} freq=${vm.frequency} span=${vm.spanHz}")
            assertEquals("display centre must not move when tuning", center0, vm.centerHz)
        }

        // Marker drag: offset tuning must keep the display centre fixed too.
        vm.dragTo(433_700_000L)
        withTimeout(10_000) { while (vm.frequency != 433_700_000L) delay(100) }
        delay(2_000)
        println("AFTER_DRAG center=${vm.centerHz} freq=${vm.frequency}")
        assertEquals("display centre must not move when dragging", center0, vm.centerHz)
        assertEquals(433_700_000L, vm.frequency)
        vm.finishDragTune()

        // Background pan should also tune without moving the receiver centre.
        vm.panAndTune(434_500_000L)
        withTimeout(10_000) { while (vm.frequency != 434_500_000L) delay(100) }
        delay(2_000)
        println("AFTER_PAN center=${vm.centerHz} freq=${vm.frequency}")
        assertEquals("display centre must not move when panning", center0, vm.centerHz)
        assertEquals(434_500_000L, vm.frequency)
        vm.stop()
    }
}
