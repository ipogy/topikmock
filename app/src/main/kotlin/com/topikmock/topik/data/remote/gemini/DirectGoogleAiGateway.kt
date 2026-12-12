package com.topikmock.topik.data.remote.gemini

import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.data.remote.ModularExamGateway
import com.topikmock.topik.data.security.SettingsRepository
import com.topikmock.topik.domain.gateway.ConnectionCheckResult
import com.topikmock.topik.domain.gateway.ExamGenerationGateway
import com.topikmock.topik.domain.gateway.ListeningTtsClient
import com.topikmock.topik.domain.gateway.StructuredLlmClient
import kotlinx.serialization.json.Json

/**
 * Direct BYOK Gateway orchestrating Google Gemini LLM and TTS for TOPIK Listening / Reading.
 * Delegates shared exam generation flow to [ModularExamGateway].
 */
class DirectGoogleAiGateway(
    restClient: GeminiRestClient,
    llmClient: StructuredLlmClient,
    ttsClient: ListeningTtsClient,
    cacheManager: AudioCacheManager,
    settingsRepository: SettingsRepository,
    json: Json = GeminiRestClient.defaultJson
) : ExamGenerationGateway by ModularExamGateway(
    connectionChecker = { checkGeminiConnection(restClient) },
    modelsLister = { restClient.listModels() },
    audioSynthesizer = PartAudioSynthesizer(ttsClient, cacheManager),
    llmClient = llmClient,
    settingsRepository = settingsRepository,
    json = json
)

private suspend fun checkGeminiConnection(restClient: GeminiRestClient): ConnectionCheckResult = try {
    val models = restClient.listModels()
    val ids = models.map { it.id }
    ConnectionCheckResult.Success(
        modelsCount = models.size,
        supportsLlm = ids.any { it.contains("gemini") },
        supportsTts = ids.any { it.contains("tts") },
        availableModelIds = ids
    )
} catch (ex: GeminiApiException) {
    ConnectionCheckResult.Failure(message = ex.message ?: "接続に失敗しました", isAuthError = ex.isAuthError)
}
