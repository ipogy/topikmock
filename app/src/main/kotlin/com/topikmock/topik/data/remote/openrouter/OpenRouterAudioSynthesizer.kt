package com.topikmock.topik.data.remote.openrouter

import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.data.remote.QuestionAudioSynthesizer
import com.topikmock.topik.domain.gateway.AiModelConfig
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.KoreanVoice
import com.topikmock.topik.domain.model.ListeningTurn
import com.topikmock.topik.domain.model.QuestionAudioSpec
import com.topikmock.topik.domain.model.TopikPart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * OpenRouter [QuestionAudioSynthesizer] supporting Kokoro 82M (MP3), HeyGen Voice Turbo (44.1kHz PCM -> WAV),
 * Fish Audio / Drama 3 (MP3), and Gemini TTS on OpenRouter (WAV), with group-level deduplication.
 */
class OpenRouterAudioSynthesizer(
    private val restClient: OpenRouterRestClient,
    private val cacheManager: AudioCacheManager
) : QuestionAudioSynthesizer {
    private val freeTierMutex = Mutex()

    override suspend fun synthesizeForQuestion(
        sessionId: String,
        question: ExamQuestion,
        config: AiModelConfig
    ): ExamQuestion {
        val spec = question.audioSpec
        return if (spec == null || !spec.mainAudioPath.isNullOrBlank()) {
            question
        } else {
            when (question.part) {
                TopikPart.LISTENING_SHORT -> synthesizeStatementAudio(sessionId, question, spec, config)
                TopikPart.LISTENING_MONOLOGUE, TopikPart.LISTENING_SET ->
                    synthesizeMonologueAudio(sessionId, question, spec, config)
                TopikPart.LISTENING_CONVERSATION -> synthesizeConversationAudio(sessionId, question, spec, config)
                else -> question
            }
        }
    }

    private suspend fun synthesizeStatementAudio(
        sessionId: String,
        question: ExamQuestion,
        spec: QuestionAudioSpec,
        config: AiModelConfig
    ): ExamQuestion {
        val modelId = config.ttsSingleModel
        val profile = OpenRouterTtsVoiceCatalog.profileForModel(modelId)
        val promptVoice = question.listeningTurns.getOrNull(0)?.voice ?: KoreanVoice.FEMALE_WARM
        val mainPath = synthesizeAndSaveIfMissing(
            sessionId = sessionId,
            fileName = "${spec.audioGroupId}_q.${profile.fileExt}",
            modelId = modelId,
            text = question.prompt,
            voice = OpenRouterTtsVoiceCatalog.pickVoice(
                modelId = modelId,
                isFemale = isFemale(promptVoice),
                slot = 0
            ),
            styleHint = "natural standard Korean test narrator",
            profile = profile
        )
        return question.copy(audioSpec = spec.copy(mainAudioPath = mainPath))
    }

    private suspend fun synthesizeConversationAudio(
        sessionId: String,
        question: ExamQuestion,
        spec: QuestionAudioSpec,
        config: AiModelConfig
    ): ExamQuestion {
        val convModelId = config.ttsConversationModel
        val convProfile = OpenRouterTtsVoiceCatalog.profileForModel(convModelId)
        val (mainPath, segPaths) = if (convProfile.mergeDialogue) {
            val merged =
                synthesizeMergedConversation(sessionId, spec, convModelId, convProfile, question.listeningTurns)
            merged to emptyList()
        } else {
            val segs = synthesizeSplitConversation(sessionId, spec, convModelId, convProfile, question.listeningTurns)
            segs.firstOrNull() to segs
        }
        val promptPath = synthesizeQuestionPrompt(sessionId, question, spec, config)
        return question.copy(
            audioSpec = spec.copy(
                mainAudioPath = mainPath,
                questionPromptAudioPath = promptPath,
                segmentAudioPaths = segPaths
            )
        )
    }

    private suspend fun synthesizeMonologueAudio(
        sessionId: String,
        question: ExamQuestion,
        spec: QuestionAudioSpec,
        config: AiModelConfig
    ): ExamQuestion {
        val convModelId = config.ttsConversationModel
        val convProfile = OpenRouterTtsVoiceCatalog.profileForModel(convModelId)
        val voice = question.listeningTurns.firstOrNull()?.voice ?: KoreanVoice.MALE_CALM
        val fullScript = question.listeningTurns.joinToString(" ") { it.text }
        val mainPath = synthesizeAndSaveIfMissing(
            sessionId = sessionId,
            fileName = "${spec.audioGroupId}_talk.${convProfile.fileExt}",
            modelId = convModelId,
            text = fullScript,
            voice = OpenRouterTtsVoiceCatalog.pickVoice(
                modelId = convModelId,
                isFemale = isFemale(voice),
                slot = 1
            ),
            styleHint = question.listeningTurns.firstOrNull()?.ttsStyleHint
                ?: "clear standard Korean announcement",
            profile = convProfile
        )
        val promptPath = synthesizeQuestionPrompt(sessionId, question, spec, config)
        return question.copy(audioSpec = spec.copy(mainAudioPath = mainPath, questionPromptAudioPath = promptPath))
    }

    private suspend fun synthesizeMergedConversation(
        sessionId: String,
        spec: QuestionAudioSpec,
        modelId: String,
        profile: OpenRouterTtsProfile,
        turns: List<ListeningTurn>
    ): String {
        val voice = turns.firstOrNull()?.voice ?: KoreanVoice.FEMALE_WARM
        val script = turns.joinToString("\n") { it.text }
        return synthesizeAndSaveIfMissing(
            sessionId = sessionId,
            fileName = "${spec.audioGroupId}_conv.${profile.fileExt}",
            modelId = modelId,
            text = script,
            voice = OpenRouterTtsVoiceCatalog.pickVoice(
                modelId = modelId,
                isFemale = isFemale(voice),
                slot = 0
            ),
            styleHint = "natural standard Korean dialogue, distinct pauses between speakers",
            profile = profile
        )
    }

    private suspend fun synthesizeSplitConversation(
        sessionId: String,
        spec: QuestionAudioSpec,
        modelId: String,
        profile: OpenRouterTtsProfile,
        turns: List<ListeningTurn>
    ): List<String> {
        val prefix = "${spec.audioGroupId}_conv_seg_"
        val cached = cacheManager.findExistingAudioWithPrefix(sessionId, prefix)
        return if (cached.isNotEmpty()) {
            cached
        } else {
            mapWithConcurrency(turns.indices.toList(), profile.serializeRequests) { idx ->
                val turn = turns[idx]
                val female = isFemale(turn.voice)
                val voice = OpenRouterTtsVoiceCatalog.pickVoice(
                    modelId = modelId,
                    isFemale = female,
                    slot = 0
                )
                val paddedIdx = idx.toString().padStart(2, '0')
                synthesizeAndSaveIfMissing(
                    sessionId = sessionId,
                    fileName = "$prefix$paddedIdx.${profile.fileExt}",
                    modelId = modelId,
                    text = turn.text,
                    voice = voice,
                    styleHint = turn.ttsStyleHint,
                    profile = profile
                )
            }
        }
    }

    private suspend fun synthesizeQuestionPrompt(
        sessionId: String,
        question: ExamQuestion,
        spec: QuestionAudioSpec,
        config: AiModelConfig
    ): String {
        val modelId = config.ttsSingleModel
        val profile = OpenRouterTtsVoiceCatalog.profileForModel(modelId)
        return synthesizeAndSaveIfMissing(
            sessionId = sessionId,
            fileName = "${spec.audioGroupId}_q_${question.indexInUnit}.${profile.fileExt}",
            modelId = modelId,
            text = question.prompt,
            voice = OpenRouterTtsVoiceCatalog.pickVoice(
                modelId = modelId,
                isFemale = true,
                slot = 1
            ),
            styleHint = "clear standard Korean question narrator",
            profile = profile
        )
    }

    private suspend fun synthesizeAndSaveIfMissing(
        sessionId: String,
        fileName: String,
        modelId: String,
        text: String,
        voice: String,
        styleHint: String,
        profile: OpenRouterTtsProfile
    ): String {
        cacheManager.findExistingFile(sessionId, fileName)?.let { return it }
        val instructions = styleHint.takeIf { profile.supportsInstructions && it.isNotBlank() }
        val rawBytes = if (profile.serializeRequests) {
            freeTierMutex.withLock {
                restClient.generateSpeech(modelId, text, voice, profile.format, instructions)
            }
        } else {
            restClient.generateSpeech(modelId, text, voice, profile.format, instructions)
        }
        return cacheManager.saveAudioFile(
            sessionId = sessionId,
            fileName = fileName,
            audioBytes = rawBytes,
            rawPcmSampleRateHz = profile.rawPcmSampleRateHz
        )
    }

    private fun isFemale(voice: KoreanVoice): Boolean =
        voice == KoreanVoice.FEMALE_WARM || voice == KoreanVoice.FEMALE_CLEAR

    private suspend fun <T, R> mapWithConcurrency(
        items: List<T>,
        sequential: Boolean,
        block: suspend (T) -> R
    ): List<R> = if (sequential) {
        items.map { block(it) }
    } else {
        coroutineScope {
            items.map { item -> async { block(item) } }.awaitAll()
        }
    }
}
