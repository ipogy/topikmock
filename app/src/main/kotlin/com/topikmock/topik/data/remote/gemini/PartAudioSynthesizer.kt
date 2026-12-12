package com.topikmock.topik.data.remote.gemini

import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.data.remote.QuestionAudioSynthesizer
import com.topikmock.topik.domain.gateway.AiModelConfig
import com.topikmock.topik.domain.gateway.ListeningTtsClient
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.KoreanVoice
import com.topikmock.topik.domain.model.QuestionAudioSpec
import com.topikmock.topik.domain.model.TopikPart

/** TOPIK 聴解パートごとに WAV を合成しキャッシュする。 */
class PartAudioSynthesizer(private val ttsClient: ListeningTtsClient, private val cacheManager: AudioCacheManager) :
    QuestionAudioSynthesizer {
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
        val promptVoice = question.listeningTurns.getOrNull(0)?.voice ?: KoreanVoice.FEMALE_WARM
        val mainPath = cacheManager.findExistingFile(sessionId, "${spec.audioGroupId}_q.wav") ?: run {
            val wav = ttsClient.synthesizeSingleSpeakerWav(
                modelId = config.ttsSingleModel,
                text = question.prompt,
                voice = promptVoice,
                styleHint = "natural standard Korean test narrator",
                voiceName = VOICE_FEMALE
            )
            cacheManager.saveAudioWav(sessionId, "${spec.audioGroupId}_q.wav", wav)
        }
        return question.copy(audioSpec = spec.copy(mainAudioPath = mainPath))
    }

    private suspend fun synthesizeConversationAudio(
        sessionId: String,
        question: ExamQuestion,
        spec: QuestionAudioSpec,
        config: AiModelConfig
    ): ExamQuestion {
        val mainFileName = "${spec.audioGroupId}_conv.wav"
        val mainPath = cacheManager.findExistingFile(sessionId, mainFileName) ?: run {
            val convWav = ttsClient.synthesizeConversationWav(
                modelId = config.ttsConversationModel,
                turns = question.listeningTurns,
                speakerVoices = mapOf(
                    "SPEAKER_A" to VOICE_FEMALE,
                    "SPEAKER_B" to VOICE_MALE
                )
            )
            cacheManager.saveAudioWav(sessionId, mainFileName, convWav)
        }
        val questionPath = synthesizeQuestionPrompt(sessionId, question, spec, config)
        return question.copy(audioSpec = spec.copy(mainAudioPath = mainPath, questionPromptAudioPath = questionPath))
    }

    private suspend fun synthesizeMonologueAudio(
        sessionId: String,
        question: ExamQuestion,
        spec: QuestionAudioSpec,
        config: AiModelConfig
    ): ExamQuestion {
        val mainFileName = "${spec.audioGroupId}_talk.wav"
        val mainPath = cacheManager.findExistingFile(sessionId, mainFileName) ?: run {
            val voice = question.listeningTurns.firstOrNull()?.voice ?: KoreanVoice.MALE_CALM
            val fullScript = question.listeningTurns.joinToString(" ") { it.text }
            val talkWav = ttsClient.synthesizeSingleSpeakerWav(
                modelId = config.ttsConversationModel,
                text = fullScript,
                voice = voice,
                styleHint = question.listeningTurns.firstOrNull()?.ttsStyleHint
                    ?: "clear standard Korean announcement",
                voiceName = VOICE_MALE
            )
            cacheManager.saveAudioWav(sessionId, mainFileName, talkWav)
        }
        val questionPath = synthesizeQuestionPrompt(sessionId, question, spec, config)
        return question.copy(audioSpec = spec.copy(mainAudioPath = mainPath, questionPromptAudioPath = questionPath))
    }

    private suspend fun synthesizeQuestionPrompt(
        sessionId: String,
        question: ExamQuestion,
        spec: QuestionAudioSpec,
        config: AiModelConfig
    ): String {
        val fileName = "${spec.audioGroupId}_q_${question.indexInUnit}.wav"
        return cacheManager.findExistingFile(sessionId, fileName) ?: run {
            val wav = ttsClient.synthesizeSingleSpeakerWav(
                modelId = config.ttsSingleModel,
                text = question.prompt,
                voice = KoreanVoice.FEMALE_CLEAR,
                styleHint = "clear standard Korean question narrator",
                voiceName = VOICE_FEMALE
            )
            cacheManager.saveAudioWav(sessionId, fileName, wav)
        }
    }

    private companion object {
        const val VOICE_FEMALE = "Kore"
        const val VOICE_MALE = "Puck"
    }
}
