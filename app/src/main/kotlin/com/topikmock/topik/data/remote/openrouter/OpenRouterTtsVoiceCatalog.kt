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
    private const val QWEN_KO_FEMALE = "longanhuan_v3.1"
    private const val QWEN_KO_MALE = "qwen-audio-3.1-tts-flash-haneul_ko"
    private val heygenVoices = listOf("nadine", "noelle", "bram", "gareth")
    private val geminiVoices = listOf("Kore", "Aoede", "Puck", "Fenrir")

    fun pickVoice(modelId: String, isFemale: Boolean, slot: Int): String {
        val lower = modelId.lowercase()
        val idx = (if (isFemale) 0 else 2) + if (slot == 0) 0 else 1
        return when {
            lower.startsWith("fish-audio/") -> ""
            lower.startsWith("heygen/") -> heygenVoices[idx]
            lower.startsWith("google/") -> geminiVoices[idx]
            // Qwen の韓国語対応音声は女性 longanhuan と男性 haneul_ko の2つのみ。
            // 他の qwen 音声は韓国語非対応のため、性別ごとに固定する。
            lower.startsWith("qwen/") -> if (isFemale) QWEN_KO_FEMALE else QWEN_KO_MALE
            lower.startsWith("elevenlabs/") -> if (isFemale) "sarah" else "george"
            lower.startsWith("x-ai/") -> if (isFemale) "eve" else "leo"
            else -> kokoroZhVoices[idx]
        }
    }
}
