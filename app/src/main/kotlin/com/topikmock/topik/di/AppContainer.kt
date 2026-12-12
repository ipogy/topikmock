package com.topikmock.topik.di

import android.content.Context
import com.topikmock.topik.audio.ListeningAudioController
import com.topikmock.topik.audio.Media3ListeningAudioController
import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.data.local.ExamRepository
import com.topikmock.topik.data.local.TopikMockDatabase
import com.topikmock.topik.data.remote.RoutingExamGateway
import com.topikmock.topik.data.remote.gemini.DirectGoogleAiGateway
import com.topikmock.topik.data.remote.gemini.GeminiRestClient
import com.topikmock.topik.data.remote.gemini.GoogleGeminiLlmClient
import com.topikmock.topik.data.remote.gemini.GoogleGeminiTtsClient
import com.topikmock.topik.data.remote.openrouter.OpenRouterExamGateway
import com.topikmock.topik.data.remote.openrouter.OpenRouterRestClient
import com.topikmock.topik.data.security.AndroidKeystoreApiKeyStore
import com.topikmock.topik.data.security.SettingsRepository
import com.topikmock.topik.domain.gateway.ApiKeyProvider
import com.topikmock.topik.domain.gateway.ExamGenerationGateway
import com.topikmock.topik.domain.gateway.ExamNotifier
import com.topikmock.topik.notifications.AndroidExamNotifier
import com.topikmock.topik.service.AndroidGenerationForegroundController
import com.topikmock.topik.service.ExamGenerationManager
import com.topikmock.topik.service.GenerationForegroundController
import kotlinx.coroutines.CoroutineScope

/** Manual dependency container decoupling UI/ViewModels from concrete AI and persistence implementations. */
class AppContainer(private val context: Context) {
    val apiKeyProvider: ApiKeyProvider by lazy {
        AndroidKeystoreApiKeyStore(context)
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(context)
    }

    val database: TopikMockDatabase by lazy {
        TopikMockDatabase.build(context)
    }

    val examRepository: ExamRepository by lazy {
        ExamRepository(database.examSessionDao())
    }

    val audioCacheManager: AudioCacheManager by lazy {
        AudioCacheManager(context)
    }

    val examNotifier: ExamNotifier by lazy {
        AndroidExamNotifier(context)
    }

    private val sharedHttpClient by lazy {
        GeminiRestClient.defaultOkHttpClient()
    }

    private val geminiRestClient: GeminiRestClient by lazy {
        GeminiRestClient(apiKeyProvider = apiKeyProvider, httpClient = sharedHttpClient)
    }

    private val openRouterRestClient: OpenRouterRestClient by lazy {
        OpenRouterRestClient(apiKeyProvider = apiKeyProvider, httpClient = sharedHttpClient)
    }

    private val geminiGateway: DirectGoogleAiGateway by lazy {
        DirectGoogleAiGateway(
            restClient = geminiRestClient,
            llmClient = GoogleGeminiLlmClient(geminiRestClient),
            ttsClient = GoogleGeminiTtsClient(geminiRestClient),
            cacheManager = audioCacheManager,
            settingsRepository = settingsRepository
        )
    }

    private val openRouterGateway: OpenRouterExamGateway by lazy {
        OpenRouterExamGateway(
            restClient = openRouterRestClient,
            cacheManager = audioCacheManager,
            settingsRepository = settingsRepository
        )
    }

    val examGateway: ExamGenerationGateway by lazy {
        RoutingExamGateway(
            settingsRepository = settingsRepository,
            geminiGateway = geminiGateway,
            openRouterGateway = openRouterGateway
        )
    }

    val generationForegroundController: GenerationForegroundController by lazy {
        AndroidGenerationForegroundController(context)
    }

    val examGenerationManager: ExamGenerationManager by lazy {
        ExamGenerationManager(
            examRepository = examRepository,
            gateway = examGateway,
            cacheManager = audioCacheManager,
            settingsRepository = settingsRepository,
            examNotifier = examNotifier,
            foregroundController = generationForegroundController
        )
    }

    fun createAudioController(scope: CoroutineScope): ListeningAudioController =
        Media3ListeningAudioController(context, scope)
}
