package com.topikmock.topik.data.remote.openrouter

import com.topikmock.topik.data.local.AudioCacheManager

internal data class OpenRouterTtsProfile(
    val format: String,
    val fileExt: String,
    val rawPcmSampleRateHz: Int,
    val wrapPcmAsWav: Boolean,
    val supportsInstructions: Boolean,
    val mergeDialogue: Boolean,
    val serializeRequests: Boolean
)

/** Maps OpenRouter TTS model slugs to supported formats, accents, and preset voice IDs. */
internal object OpenRouterTtsVoiceCatalog {
    fun profileForModel(modelId: String): OpenRouterTtsProfile {
        val lower = modelId.lowercase()
        val isFree = lower.endsWith(":free")
        return when {
            lower.startsWith("heygen/") -> OpenRouterTtsProfile(
                format = "pcm",
                fileExt = "wav",
                rawPcmSampleRateHz = AudioCacheManager.SAMPLE_RATE_44K,
                wrapPcmAsWav = true,
                supportsInstructions = false,
                mergeDialogue = true,
                serializeRequests = isFree
            )
            lower.startsWith("google/") -> OpenRouterTtsProfile(
                format = "wav",
                fileExt = "wav",
                rawPcmSampleRateHz = AudioCacheManager.SAMPLE_RATE_24K,
                wrapPcmAsWav = false,
                supportsInstructions = true,
                mergeDialogue = false,
                serializeRequests = false
            )
            lower.startsWith("fish-audio/") -> OpenRouterTtsProfile(
                format = "mp3",
                fileExt = "mp3",
                rawPcmSampleRateHz = AudioCacheManager.SAMPLE_RATE_24K,
                wrapPcmAsWav = false,
                supportsInstructions = true,
                mergeDialogue = true,
                serializeRequests = isFree
            )
            lower.startsWith("qwen/") -> OpenRouterTtsProfile(
                format = "mp3",
                fileExt = "mp3",
                rawPcmSampleRateHz = AudioCacheManager.SAMPLE_RATE_24K,
                wrapPcmAsWav = false,
                supportsInstructions = true,
                mergeDialogue = false,
                serializeRequests = false
            )
            else -> OpenRouterTtsProfile(
                format = "mp3",
                fileExt = "mp3",
                rawPcmSampleRateHz = AudioCacheManager.SAMPLE_RATE_24K,
                wrapPcmAsWav = false,
                supportsInstructions = false,
                mergeDialogue = false,
                serializeRequests = isFree
            )
        }
    }

    private val kokoroZhVoices = listOf("zf_xiaobei", "zf_xiaoni", "zm_yunjian", "zm_yunxi")
    private val qwenZhVoices = listOf("longanhuan_v3.1", "longanlingxin_v3.1", "longanfengyue_v3.1", "xunanchuan_v3.1")
    private val heygenVoices = listOf("nadine", "noelle", "bram", "gareth")
    private val geminiVoices = listOf("Kore", "Aoede", "Puck", "Fenrir")

    fun pickVoice(modelId: String, isFemale: Boolean, slot: Int): String {
        val lower = modelId.lowercase()
        val idx = (if (isFemale) 0 else 2) + if (slot == 0) 0 else 1
        return when {
            lower.startsWith("fish-audio/") -> ""
            lower.startsWith("heygen/") -> heygenVoices[idx]
            lower.startsWith("google/") -> geminiVoices[idx]
            lower.startsWith("qwen/") -> qwenZhVoices[idx]
            lower.startsWith("elevenlabs/") -> if (isFemale) "sarah" else "george"
            lower.startsWith("x-ai/") -> if (isFemale) "eve" else "leo"
            else -> kokoroZhVoices[idx]
        }
    }
}
