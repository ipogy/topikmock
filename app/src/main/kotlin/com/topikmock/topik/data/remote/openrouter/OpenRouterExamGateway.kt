package com.topikmock.topik.data.remote.openrouter

import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.data.remote.ModularExamGateway
import com.topikmock.topik.domain.gateway.ConnectionCheckResult
import com.topikmock.topik.domain.gateway.ExamGenerationGateway
import com.topikmock.topik.domain.gateway.StructuredLlmClient
import kotlinx.serialization.json.Json

/** OpenRouter implementation of [StructuredLlmClient]. */
class OpenRouterLlmClient(private val restClient: OpenRouterRestClient) : StructuredLlmClient {
    override suspend fun generateJson(
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        responseJsonSchema: String,
        thinkingLevel: String
    ): String = restClient.createStructuredChatCompletion(
        modelId = modelId,
        systemInstruction = systemInstruction,
        userPrompt = userPrompt,
        responseJsonSchema = responseJsonSchema,
        thinkingLevel = thinkingLevel
    )
}

/**
 * Direct BYOK Gateway routing LLM structured generation and Listening TTS synthesis through OpenRouter.
 */
class OpenRouterExamGateway(
    restClient: OpenRouterRestClient,
    cacheManager: AudioCacheManager,
    settingsRepository: com.topikmock.topik.data.security.SettingsRepository,
    json: Json = OpenRouterRestClient.defaultJson
) : ExamGenerationGateway by ModularExamGateway(
    connectionChecker = { checkOpenRouterConnection(restClient) },
    modelsLister = { restClient.listModels() },
    audioSynthesizer = OpenRouterAudioSynthesizer(restClient, cacheManager),
    llmClient = OpenRouterLlmClient(restClient),
    settingsRepository = settingsRepository,
    json = json
) {
    companion object {
        const val MAX_REPORTED_MODELS = 200
    }
}

private suspend fun checkOpenRouterConnection(restClient: OpenRouterRestClient): ConnectionCheckResult = try {
    val keyStatus = restClient.checkConnectionAndKey()
    val models = restClient.listModels()
    val ids = models.map { it.id }
    val tierSuffix = if (keyStatus.isFreeTier) " · Free Tier" else ""
    ConnectionCheckResult.Success(
        modelsCount = models.size,
        supportsLlm = ids.isNotEmpty(),
        supportsTts = true,
        availableModelIds = ids.take(OpenRouterExamGateway.MAX_REPORTED_MODELS) + listOf("openrouter-tts$tierSuffix")
    )
} catch (ex: OpenRouterApiException) {
    ConnectionCheckResult.Failure(message = ex.message ?: "OpenRouter 接続に失敗しました", isAuthError = ex.isAuthError)
}
