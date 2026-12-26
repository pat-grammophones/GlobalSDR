package com.globalsdr.ui.receiver

import com.globalsdr.data.receiver.ReceiverRepository
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.ServerBookmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrequencyMarkerBarTest {
    private fun serverBookmark(freq: Long, mode: DemodMode, name: String) = ServerBookmark(
        frequencyHz = freq,
        modulation = mode,
        name = name,
        description = "",
        underlying = "test",
    )

    @Test
    fun includesUserBookmarksInTheBar() {
        val markers = buildFrequencyMarkers(
            bookmarks = emptyList(),
            favorites = emptyList(),
            userBookmarks = listOf(
                ReceiverRepository.AppBookmark("1", 89_100_000L, DemodMode.USB, "B"),
            ),
        )
        assertEquals(1, markers.size)
        assertEquals("B", markers.single().label)
        assertEquals(89_100_000L, markers.single().frequencyHz)
        assertEquals(DemodMode.USB, markers.single().modulation)
    }

    @Test
    fun userBookmarkWinsOverServerBookmarkOnSameFrequencyMode() {
        val markers = buildFrequencyMarkers(
            bookmarks = listOf(serverBookmark(89_100_000L, DemodMode.USB, "server B")),
            favorites = emptyList(),
            userBookmarks = listOf(
                ReceiverRepository.AppBookmark("1", 89_100_000L, DemodMode.USB, "my B"),
            ),
        )
        assertEquals(1, markers.size)
        assertEquals("my B", markers.single().label)
    }

    @Test
    fun serverBookmarkStillShownWithoutUserBookmarks() {
        val markers = buildFrequencyMarkers(
            bookmarks = listOf(serverBookmark(94_200_000L, DemodMode.USB, "94.2 B")),
            favorites = emptyList(),
        )
        assertEquals(1, markers.size)
        assertEquals("94.2 B", markers.single().label)
    }

    @Test
    fun skipsInvalidUserBookmarkFrequencies() {
        val markers = buildFrequencyMarkers(
            bookmarks = emptyList(),
            favorites = emptyList(),
            userBookmarks = listOf(
                ReceiverRepository.AppBookmark("1", 0L, DemodMode.USB, "zero"),
                ReceiverRepository.AppBookmark("2", -5L, DemodMode.USB, "negative"),
            ),
        )
        assertTrue(markers.isEmpty())
    }
}