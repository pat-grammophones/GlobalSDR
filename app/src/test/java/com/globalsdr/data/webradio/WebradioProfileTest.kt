package com.globalsdr.data.webradio

import com.globalsdr.domain.model.Band
import com.globalsdr.domain.model.DemodMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebradioProfileTest {

    private val sampleJson = """
        [
          {"freq": 1610, "mode": "AM", "label": "Test broadcast 1"},
          {"freq": 21300, "mode": "USB", "label": "15m test"},
          {"freq": 430000, "mode": "FM", "label": "70cm test"}
        ]
    """.trimIndent()

    @Test
    fun seedConvertsKilohertzToHertz() {
        val profiles = WebradioProfileCodec.fromFrequencyJson(sampleJson)
        assertEquals(3, profiles.size)
        assertEquals(1_610_000L, profiles[0].frequencyHz)
        assertEquals(DemodMode.AM, profiles[0].mode)
        assertEquals("International Broadcasting", profiles[0].category)
        assertEquals(Band.HF, profiles[0].band)
        assertEquals(3_000, profiles[0].bandwidthHz)
    }

    @Test
    fun seedCategories() {
        val profiles = WebradioProfileCodec.fromFrequencyJson(sampleJson)
        assertEquals("HF Digital Modes", profiles[1].category)
        assertEquals("Amateur Radio", profiles[2].category)
        assertEquals(Band.FM, profiles[2].band)
        assertTrue(profiles.all { it.isSeed })
        assertTrue(profiles.all { it.name.isNotBlank() })
    }

    @Test
    fun codecRoundTripsProfile() {
        val profile = WebradioProfile(
            id = "x1",
            name = "Test",
            frequencyHz = 7_100_000L,
            band = Band.HF,
            mode = DemodMode.USB,
            bandwidthHz = null,
            category = "HF Digital Modes",
            description = "desc",
            favorite = true,
            source = "user",
        )
        val decoded = WebradioProfileCodec.decode(WebradioProfileCodec.encode(profile))
        assertEquals(profile, decoded)
        assertNull(WebradioProfileCodec.decode(null))
        assertNull(WebradioProfileCodec.decode("not json"))
    }

    @Test
    fun filterAndSort() {
        val profiles = WebradioProfileCodec.fromFrequencyJson(sampleJson)
        val byName = sortProfiles(profiles, ProfileSort.NAME)
        assertEquals("15m test", byName.first().name)
        val byFreq = sortProfiles(profiles, ProfileSort.FREQUENCY)
        assertEquals(1_610_000L, byFreq.first().frequencyHz)
        val filtered = filterProfiles(profiles, "15m", "Alle")
        assertEquals(1, filtered.size)
        val category = filterProfiles(profiles, "", "Amateur Radio")
        assertEquals(1, category.size)
        val none = filterProfiles(profiles, "does-not-exist", "Alle")
        assertTrue(none.isEmpty())
    }

    @Test
    fun invalidEntriesAreSkipped() {
        val json = "[{\"freq\":0,\"mode\":\"AM\",\"label\":\"zero\"},{\"freq\":1610,\"mode\":\"NOPE\",\"label\":\"badmode\"}]"
        assertTrue(WebradioProfileCodec.fromFrequencyJson(json).isEmpty())
        assertNull(WebradioProfileCodec.decode(
            """{"id":"a","name":"A","frequencyHz":1,"band":"HF","mode":"NOPE"}""",
        ))
    }
}