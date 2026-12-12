package com.topikmock.topik.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.topikmock.topik.BuildConfig
import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.data.security.AppSettings
import com.topikmock.topik.data.security.SettingsRepository
import com.topikmock.topik.domain.gateway.AiModelConfig
import com.topikmock.topik.domain.gateway.AiProvider
import com.topikmock.topik.domain.gateway.ApiKeyProvider
import com.topikmock.topik.domain.gateway.ConnectionCheckResult
import com.topikmock.topik.domain.gateway.ExamGenerationGateway
import com.topikmock.topik.domain.gateway.ExamNotifier
import com.topikmock.topik.domain.gateway.NoOpExamNotifier
import com.topikmock.topik.domain.model.TopikExamType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** UI state for multi-provider API Keys, model selection, quality toggles, notifications, and cache management. */
data class SettingsUiState(
    val apiKeyInput: String = "",
    val geminiKeyInput: String = "",
    val openRouterKeyInput: String = "",
    val hasStoredKey: Boolean = false,
    val examType: TopikExamType = TopikExamType.fromBuildValue(BuildConfig.EXAM_TYPE),
    val settings: AppSettings = AppSettings(),
    val usedCacheMb: Int = 0,
    val isTestingConnection: Boolean = false,
    val connectionMessage: String? = null,
    val isConnectionSuccess: Boolean = false,
    val savedBannerVisible: Boolean = false,
    val notificationMessage: String? = null
)

/** ViewModel for Direct BYOK multi-provider API settings, model assignment, and notification verification. */
class SettingsViewModel(
    private val apiKeyProvider: ApiKeyProvider,
    private val settingsRepository: SettingsRepository,
    private val gateway: ExamGenerationGateway,
    private val cacheManager: AudioCacheManager,
    private val examNotifier: ExamNotifier = NoOpExamNotifier
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadInitial()
    }

    private fun loadInitial() {
        viewModelScope.launch {
            val geminiKey = apiKeyProvider.getApiKeyForProvider(AiProvider.GEMINI_DIRECT).orEmpty()
            val openRouterKey = apiKeyProvider.getApiKeyForProvider(AiProvider.OPEN_ROUTER).orEmpty()
            val settings = settingsRepository.currentSettings()
            val activeKey = if (settings.modelConfig.provider == AiProvider.OPEN_ROUTER) openRouterKey else geminiKey
            val usedMb = cacheManager.getUsedCacheMb()
            _uiState.value = SettingsUiState(
                apiKeyInput = activeKey,
                geminiKeyInput = geminiKey,
                openRouterKeyInput = openRouterKey,
                hasStoredKey = activeKey.isNotBlank(),
                settings = settings,
                usedCacheMb = usedMb,
                connectionMessage = settings.lastConnectionTierLabel.takeIf { it.isNotBlank() },
                isConnectionSuccess = settings.lastConnectionTierLabel.isNotBlank()
            )
        }
    }

    fun updateApiKeyInput(value: String) {
        val state = _uiState.value
        val provider = state.settings.modelConfig.provider
        _uiState.value = state.copy(
            apiKeyInput = value,
            geminiKeyInput = if (provider == AiProvider.GEMINI_DIRECT) value else state.geminiKeyInput,
            openRouterKeyInput = if (provider == AiProvider.OPEN_ROUTER) value else state.openRouterKeyInput,
            savedBannerVisible = false
        )
    }

    fun selectProvider(provider: AiProvider) {
        val state = _uiState.value
        if (state.settings.modelConfig.provider == provider) return
        val nextKey = if (provider == AiProvider.OPEN_ROUTER) state.openRouterKeyInput else state.geminiKeyInput
        val baseConfig = AiModelConfig.defaultForProvider(provider).copy(
            solverValidationEnabled = state.settings.modelConfig.solverValidationEnabled
        )
        _uiState.value = state.copy(
            apiKeyInput = nextKey,
            hasStoredKey = nextKey.isNotBlank(),
            settings = state.settings.copy(modelConfig = baseConfig),
            connectionMessage = null,
            isConnectionSuccess = false,
            savedBannerVisible = false
        )
    }

    fun updateModelConfig(transform: (AiModelConfig) -> AiModelConfig) {
        val current = _uiState.value.settings
        _uiState.value = _uiState.value.copy(
            settings = current.copy(modelConfig = transform(current.modelConfig)),
            savedBannerVisible = false
        )
    }

    fun updateTargetScore(score: Int) {
        val current = _uiState.value.settings
        _uiState.value = _uiState.value.copy(
            settings = current.copy(targetScore = score.coerceIn(MIN_TARGET_SCORE, MAX_TARGET_SCORE)),
            savedBannerVisible = false
        )
    }

    fun testConnection() {
        viewModelScope.launch {
            val state = _uiState.value
            val provider = state.settings.modelConfig.provider
            val trimmed = state.apiKeyInput.trim()
            if (trimmed.isNotEmpty()) {
                apiKeyProvider.saveApiKeyForProvider(provider, trimmed)
            }
            settingsRepository.saveSettings(state.settings)
            _uiState.value = _uiState.value.copy(isTestingConnection = true, connectionMessage = null)
            when (val res = gateway.testConnection()) {
                is ConnectionCheckResult.Success -> {
                    val label = "${provider.displayName} に接続できました"
                    settingsRepository.updateConnectionTierLabel(label)
                    _uiState.value = _uiState.value.copy(
                        hasStoredKey = trimmed.isNotEmpty(),
                        isTestingConnection = false,
                        isConnectionSuccess = true,
                        connectionMessage = label
                    )
                }
                is ConnectionCheckResult.Failure -> {
                    _uiState.value = _uiState.value.copy(
                        isTestingConnection = false,
                        isConnectionSuccess = false,
                        connectionMessage = res.message
                    )
                }
            }
        }
    }

    fun sendTestNotification() {
        val posted = examNotifier.showNotificationPreview()
        _uiState.value = _uiState.value.copy(
            notificationMessage = if (posted) {
                "テスト通知を送信しました"
            } else {
                "通知がオフになっています。端末の設定から通知を許可してください"
            }
        )
    }

    fun saveAll(onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            val state = _uiState.value
            apiKeyProvider.saveApiKeyForProvider(AiProvider.GEMINI_DIRECT, state.geminiKeyInput)
            apiKeyProvider.saveApiKeyForProvider(AiProvider.OPEN_ROUTER, state.openRouterKeyInput)
            settingsRepository.saveSettings(state.settings)
            _uiState.value = state.copy(
                hasStoredKey = state.apiKeyInput.isNotBlank(),
                savedBannerVisible = true
            )
            onSaved()
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            cacheManager.clearAllAudio()
            _uiState.value = _uiState.value.copy(usedCacheMb = cacheManager.getUsedCacheMb())
        }
    }

    companion object {
        private const val MIN_TARGET_SCORE = 0
        private const val MAX_TARGET_SCORE = 300

        fun factory(
            apiKeyProvider: ApiKeyProvider,
            settingsRepository: SettingsRepository,
            gateway: ExamGenerationGateway,
            cacheManager: AudioCacheManager,
            examNotifier: ExamNotifier = NoOpExamNotifier
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SettingsViewModel(apiKeyProvider, settingsRepository, gateway, cacheManager, examNotifier) as T
        }
    }
}
