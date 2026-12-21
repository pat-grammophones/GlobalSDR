/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.ui.test.assertIsDisplayed
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.globalsdr.audio.AudioBuffer
import com.globalsdr.audio.AudioPipeline
import com.globalsdr.audio.PlaybackEngine
import com.globalsdr.data.frequency.FrequencyRepository
import com.globalsdr.data.protocol.ConnectToReceiver
import com.globalsdr.data.protocol.SdrConnectionException
import com.globalsdr.data.protocol.SdrConnection
import com.globalsdr.data.receiver.ReceiverApi
import com.globalsdr.data.receiver.ReceiverRepository
import com.globalsdr.domain.model.Band
import com.globalsdr.domain.model.ConnectionFailure
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.FailureType
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose UI tests for the receiver screen.
 *
 * The connection is stubbed to fail with a user-facing failure so these tests
 * verify the error surface (message + recovery action) without a live server.
 */
@RunWith(AndroidJUnit4::class)
class ReceiverScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context by lazy { ApplicationProvider.getApplicationContext<android.content.Context>() }

    private val sampleReceiver = SdrReceiver(
        id = "test-receiver",
        name = "Test Receiver",
        url = "http://example.test:8073/",
        host = "example.test",
        port = 8073,
        protocol = SdrProtocol.KIWI,
        lat = 51.0,
        lon = 4.0,
        band = Band.HF,
    )

    private fun offlineConnect(): ConnectToReceiver = object : ConnectToReceiver(OkHttpClient(), emptyRepository()) {
        override suspend fun connect(receiver: SdrReceiver): SdrConnection {
            throw SdrConnectionException(
                "offline",
                ConnectionFailure(
                    type = FailureType.OFFLINE,
                    message = "Receiver is offline",
                    alternatives = listOf(
                        receiver.copy(id = "alt-1", name = "Alternative One"),
                        receiver.copy(id = "alt-2", name = "Alternative Two"),
                    ),
                ),
            )
        }
    }

    private fun emptyRepository(): ReceiverRepository = ReceiverRepository(context, object : ReceiverApi {
        override suspend fun kiwi() = emptyList<SdrReceiver>()
        override suspend fun receiverBook() = emptyList<SdrReceiver>()
        override suspend fun webSdr() = emptyList<SdrReceiver>()
    })

    private fun viewModel(connect: ConnectToReceiver) = ReceiverViewModel(
        connect = connect,
        playback = PlaybackEngine(context, connect, AudioPipeline(AudioBuffer())),
        frequencies = FrequencyRepository(context),
        repository = emptyRepository(),
    )

    @Test
    fun errorStateShowsOfflineMessageAndRetry() {
        val vm = viewModel(offlineConnect())
        composeRule.setContent {
            ReceiverScreen(receiver = sampleReceiver, onBack = {}, viewModel = vm)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Receiver is offline").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Receiver is offline").assertIsDisplayed()
        val hasRetry = composeRule.onAllNodesWithText("Retry").fetchSemanticsNodes().isNotEmpty()
        assertTrue("expected a Retry recovery action", hasRetry)
    }

    @Test
    fun tuningUpdatesDisplayedFrequency() {
        // A connect that never streams, but we set the frequency directly to
        // verify the display reflects the tuning value.
        val vm = viewModel(object : ConnectToReceiver(OkHttpClient(), emptyRepository()) {
            override suspend fun connect(receiver: SdrReceiver): SdrConnection =
                throw SdrConnectionException("skip")
        })
        composeRule.setContent {
            ReceiverScreen(receiver = sampleReceiver, onBack = {}, viewModel = vm)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("USB").fetchSemanticsNodes().isNotEmpty()
        }
        vm.tune(7_074_000L, DemodMode.USB)
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("7.074000 MHz | USB").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("7.074000 MHz | USB").assertIsDisplayed()
        assertTrue(vm.frequency == 7_074_000L)
    }
}
