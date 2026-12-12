package com.topikmock.topik.domain.gateway

import com.topikmock.topik.domain.engine.UnitBlueprint
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.KoreanVoice
import com.topikmock.topik.domain.model.ListeningTurn
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.domain.model.WritingGrade
import com.topikmock.topik.domain.model.WritingTask
import kotlinx.coroutines.flow.Flow

/** 直接 BYOK で利用できる AI プロバイダ。 */
enum class AiProvider(val displayName: String) {
    GEMINI_DIRECT("Google AI Studio"),
    OPEN_ROUTER("OpenRouter")
}

/** AI モデル設定。 */
data class AiModelConfig(
    val provider: AiProvider = AiProvider.GEMINI_DIRECT,
    val llmModel: String = DEFAULT_LLM_MODEL,
    val ttsConversationModel: String = DEFAULT_TTS_CONVERSATION_MODEL,
    val ttsSingleModel: String = DEFAULT_TTS_SINGLE_MODEL,
    val solverValidationEnabled: Boolean = false
) {
    companion object {
        const val DEFAULT_LLM_MODEL = "gemini-4-hydrogen"
        const val DEFAULT_TTS_CONVERSATION_MODEL = "gemini-3.8-flash-tts"
        const val DEFAULT_TTS_SINGLE_MODEL = "gemini-3.8-flash-lite-tts"

        const val DEFAULT_OPENROUTER_LLM_MODEL = "deepseek/deepseek-v4-flash-0731"
        const val DEFAULT_OPENROUTER_TTS_CONVERSATION_MODEL = "qwen/qwen-audio-3.1-tts-flash"
        const val DEFAULT_OPENROUTER_TTS_SINGLE_MODEL = "qwen/qwen-audio-3.1-tts-flash"
        const val DEFAULT_OPENROUTER_TTS_MODEL = DEFAULT_OPENROUTER_TTS_CONVERSATION_MODEL

        val llmCandidates = listOf(
            "gemini-4-hydrogen",
            "gemini-3.8-flash",
            "gemini-3.6-flash",
            "gemini-3.5-flash-lite"
        )
        val ttsCandidates = listOf("gemini-3.8-flash-tts", "gemini-3.8-flash-lite-tts")

        val openRouterLlmCandidates = listOf(
            "deepseek/deepseek-v4-flash-0731",
            "deepseek/deepseek-v4.1-flash",
            "google/gemini-3.8-flash",
            "google/gemini-4-hydrogen",
            "google/gemini-3.5-flash-lite"
        )

        /** 韓国語に対応する OpenRouter TTS モデル。 */
        val openRouterTtsCandidates = listOf(
            "hexgrad/kokoro-82m",
            "qwen/qwen-audio-3.1-tts-flash",
            "fish-audio/s3-pro:free",
            "google/gemini-3.8-flash-lite-tts",
            "google/gemini-3.8-flash-tts",
            "heygen/heygen-voice-1-turbo"
        )

        fun defaultForProvider(provider: AiProvider): AiModelConfig = when (provider) {
            AiProvider.GEMINI_DIRECT -> AiModelConfig(provider = AiProvider.GEMINI_DIRECT)
            AiProvider.OPEN_ROUTER -> AiModelConfig(
                provider = AiProvider.OPEN_ROUTER,
                llmModel = DEFAULT_OPENROUTER_LLM_MODEL,
                ttsConversationModel = DEFAULT_OPENROUTER_TTS_CONVERSATION_MODEL,
                ttsSingleModel = DEFAULT_OPENROUTER_TTS_SINGLE_MODEL
            )
        }
    }
}

/** models.list の結果。 */
data class RemoteModelDescriptor(val id: String, val displayName: String)

/** API キーとモデルの接続確認結果。 */
sealed interface ConnectionCheckResult {
    data class Success(
        val modelsCount: Int,
        val supportsLlm: Boolean,
        val supportsTts: Boolean,
        val availableModelIds: List<String>
    ) : ConnectionCheckResult

    data class Failure(val message: String, val isAuthError: Boolean = false) : ConnectionCheckResult
}

/** 生成中の進捗。 */
data class GenerationProgress(
    val stepTitle: String,
    val detail: String,
    val percent: Int,
    val readyForStart: Boolean = false
)

/** ユーザー入力の API キー（BYOK）を提供する。 */
interface ApiKeyProvider {
    suspend fun getApiKey(): String?
    suspend fun saveApiKey(rawKey: String)
    suspend fun clearApiKey()
    suspend fun getApiKeyForProvider(provider: AiProvider): String? = getApiKey()
    suspend fun saveApiKeyForProvider(provider: AiProvider, rawKey: String) = saveApiKey(rawKey)
}

/** 将来のプロキシ認証用のプレースホルダ。 */
interface BackendAuthProvider {
    suspend fun getBearerToken(): String?
    suspend fun getAppCheckToken(): String?
}

/** 構造化 JSON を生成する抽象クライアント。 */
interface StructuredLlmClient {
    suspend fun generateJson(
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        responseJsonSchema: String,
        thinkingLevel: String = THINKING_OFF
    ): String

    companion object {
        const val THINKING_OFF = "off"
    }
}

/** 音声合成の抽象クライアント。 */
interface ListeningTtsClient {
    suspend fun synthesizeSingleSpeakerWav(
        modelId: String,
        text: String,
        voice: KoreanVoice,
        styleHint: String,
        voiceName: String = "Kore"
    ): ByteArray

    suspend fun synthesizeConversationWav(
        modelId: String,
        turns: List<ListeningTurn>,
        speakerVoices: Map<String, String>
    ): ByteArray
}

/** Domain/UI と AI 通信を分離する境界。 */
interface ExamGenerationGateway {
    suspend fun testConnection(): ConnectionCheckResult

    suspend fun listAvailableModels(): List<RemoteModelDescriptor>

    fun generateUnitStream(
        sessionId: String,
        blueprint: UnitBlueprint,
        level: TopikLevel,
        examType: TopikExamType,
        startingQuestionNumber: Int,
        avoidTopics: List<String>,
        onUnitPartialReady: suspend (List<ExamQuestion>) -> Unit
    ): Flow<GenerationProgress>

    suspend fun synthesizeListeningAudioForQuestion(sessionId: String, question: ExamQuestion): ExamQuestion

    suspend fun regenerateQuestionSet(
        sessionId: String,
        targetPart: TopikPart,
        level: TopikLevel,
        examType: TopikExamType,
        existingGroupQuestions: List<ExamQuestion>,
        avoidTopics: List<String>
    ): List<ExamQuestion>

    suspend fun generateWritingTasks(sessionId: String, examType: TopikExamType): List<WritingTask>

    suspend fun gradeWriting(sessionId: String, task: WritingTask, answer: String): WritingGrade
}
