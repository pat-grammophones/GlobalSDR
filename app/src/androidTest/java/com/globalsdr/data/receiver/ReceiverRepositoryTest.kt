/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.receiver

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.ReceiverUrl
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiverRepositoryTest {
    private fun repository(): ReceiverRepository {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val api = object : ReceiverApi {
            override suspend fun kiwi(): List<SdrReceiver> = emptyList()
            override suspend fun receiverBook(): List<SdrReceiver> = emptyList()
            override suspend fun webSdr(): List<SdrReceiver> = emptyList()
        }
        return ReceiverRepository(context, api)
    }

    @Test
    fun userReceiverSurvivesRefreshAndKeepsTuning() = runBlocking {
        val repo = repository()
        repo.initialize()
        val added = repo.addUserReceiver(
            name = "Persistence Test",
            host = "example.test",
            port = 18080,
            protocol = SdrProtocol.OPENWEBRX,
            frequencyHz = 89_000_000L,
            mode = DemodMode.WFM,
        )
        assertNotNull(added)
        assertTrue(repo.receivers.value.any { it.urlHash == added.urlHash && it.source == "user" })
        assertEquals(89_000_000L to DemodMode.WFM, repo.loadTuning(added.urlHash))

        repo.refresh(force = true)
        assertTrue(
            "user receiver dropped by refresh",
            repo.receivers.value.any { it.urlHash == added.urlHash && it.source == "user" },
        )
        assertEquals(89_000_000L to DemodMode.WFM, repo.loadTuning(added.urlHash))

        // Re-adding the same host/port updates instead of duplicating.
        val updated = repo.addUserReceiver("Persistence Test 2", "example.test", 18080, SdrProtocol.OPENWEBRX)
        assertEquals(1, repo.receivers.value.count { it.urlHash == added.urlHash })
        assertEquals("Persistence Test 2", updated.name)

        repo.removeUserReceiver(added.urlHash)
        assertTrue(repo.receivers.value.none { it.urlHash == added.urlHash })
    }

    @Test
    fun lastReceiverIsRemembered() = runBlocking {
        val repo = repository()
        repo.initialize()
        val hash = ReceiverUrl.hash("http://62.194.22.38:8073/")
        repo.setLastReceiver(hash)
        assertEquals(hash, repo.lastReceiverHash())
    }
}
