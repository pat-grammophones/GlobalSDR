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
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry

@RunWith(AndroidJUnit4::class)
class DebugViewModelSpectrumTest {
    @Test
    fun dumpVmSpectrum() = runBlocking {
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
        delay(4_000)
        val f = vm.spectrumFrame!!
        val b = f.binsCentidB.toList()
        val mean = b.average()
        val std = b.map { (it - mean) * (it - mean) }.average().let { kotlin.math.sqrt(it) }
        println("VM_SPECTRUM n=${b.size} min=${b.min()} max=${b.max()} mean=${"%.1f".format(mean)} std=${"%.1f".format(std)} first=${b.take(16)}")
        println("VM_CENTER=${vm.centerHz} SPAN=${vm.spanHz} FREQ=${vm.frequency} HAS_FRAME=${vm.spectrumFrame != null}")
        var prev = ""
        var changes = 0
        repeat(12) { i ->
            delay(1_000)
            val rows = vm.waterfallRows.toList()
            val first = rows.firstOrNull()?.toList() ?: emptyList()
            val sig = "${rows.size}:${first.size}:${first.take(8).toList()}:${rows.firstOrNull()?.count { (it.toInt() and 0xff) != 0 }}"
            if (sig != prev) { changes++; prev = sig }
            println("VM_WF t=${i + 1}s rows=${rows.size} firstSize=${first.size} firstNonZero=${rows.firstOrNull()?.count { (it.toInt() and 0xff) != 0 }} sig=$sig")
        }
        println("VM_WF_CHANGES=$changes")
    }
}