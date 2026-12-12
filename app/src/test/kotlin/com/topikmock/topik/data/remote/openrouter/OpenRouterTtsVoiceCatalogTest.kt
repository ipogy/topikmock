package com.topikmock.topik.data.remote.openrouter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class OpenRouterTtsVoiceCatalogTest {
    private val qwen = "qwen/qwen-audio-3.1-tts-flash"

    @Test
    fun qwen_koreanFemaleUsesMultilingualKoreanVoice() {
        assertEquals("longanhuan_v3.1", OpenRouterTtsVoiceCatalog.pickVoice(qwen, isFemale = true, slot = 0))
        assertEquals("longanhuan_v3.1", OpenRouterTtsVoiceCatalog.pickVoice(qwen, isFemale = true, slot = 1))
    }

    @Test
    fun qwen_maleUsesDedicatedKoreanMaleVoice() {
        assertEquals(
            "qwen-audio-3.1-tts-flash-haneul_ko",
            OpenRouterTtsVoiceCatalog.pickVoice(qwen, isFemale = false, slot = 0)
        )
        assertEquals(
            "qwen-audio-3.1-tts-flash-haneul_ko",
            OpenRouterTtsVoiceCatalog.pickVoice(qwen, isFemale = false, slot = 1)
        )
    }

    @Test
    fun qwen_maleAndFemaleDiffer() {
        assertNotEquals(
            OpenRouterTtsVoiceCatalog.pickVoice(qwen, isFemale = false, slot = 0),
            OpenRouterTtsVoiceCatalog.pickVoice(qwen, isFemale = true, slot = 0)
        )
    }

    @Test
    fun geminiVoicesKeepGenderMapping() {
        assertEquals("Kore", OpenRouterTtsVoiceCatalog.pickVoice("google/gemini-3.8-flash-tts", true, 0))
        assertEquals("Puck", OpenRouterTtsVoiceCatalog.pickVoice("google/gemini-3.8-flash-tts", false, 0))
    }
}
