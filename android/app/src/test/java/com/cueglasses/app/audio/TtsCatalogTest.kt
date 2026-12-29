package com.cueglasses.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TtsCatalogTest {
    @Test
    fun prefersHighestQualityOfflineEnglishVoice() {
        val voices = listOf(
            RankedVoice("low-en", "en", quality = 100, latency = 200, networkRequired = false),
            RankedVoice("high-en", "en", quality = 500, latency = 200, networkRequired = false),
            RankedVoice("cloud-en", "en", quality = 500, latency = 100, networkRequired = true),
            RankedVoice("high-fr", "fr", quality = 500, latency = 200, networkRequired = false),
            RankedVoice("missing-en", "en", quality = 500, latency = 100, networkRequired = false, notInstalled = true),
        )
        assertEquals("high-en", TtsCatalog.bestRankedVoice(voices, "en")?.name)
    }

    @Test
    fun returnsNullWhenNoOfflineEnglishVoiceExists() {
        val voices = listOf(
            RankedVoice("cloud-en", "en", quality = 500, latency = 100, networkRequired = true),
            RankedVoice("high-fr", "fr", quality = 500, latency = 200, networkRequired = false),
        )
        assertNull(TtsCatalog.bestRankedVoice(voices, "en"))
    }
}
