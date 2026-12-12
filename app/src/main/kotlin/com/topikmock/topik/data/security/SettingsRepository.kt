package com.topikmock.topik.data.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.topikmock.topik.BuildConfig
import com.topikmock.topik.domain.gateway.AiModelConfig
import com.topikmock.topik.domain.gateway.AiProvider
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "TopikMock_settings")

/** User-configurable AI provider, models, exam format, and learning settings. */
data class AppSettings(
    val modelConfig: AiModelConfig = AiModelConfig(),
    val targetScore: Int = DEFAULT_TARGET_SCORE,
    val audioCacheLimitMb: Int = DEFAULT_CACHE_LIMIT_MB,
    val lastConnectionTierLabel: String = ""
) {
    companion object {
        /** 目標スコア（TOPIK I は200点、TOPIK II は300点満点）。既定は 2급 / 4급 の合格ライン。 */
        val DEFAULT_TARGET_SCORE: Int = if (
            TopikExamType.fromBuildValue(BuildConfig.EXAM_TYPE) == TopikExamType.TOPIK_II
        ) {
            TopikLevel.LEVEL_4.minScore
        } else {
            TopikLevel.LEVEL_2.minScore
        }

        const val DEFAULT_CACHE_LIMIT_MB = 500
    }
}

/** Persistent DataStore repository for app preferences. */
class SettingsRepository(private val context: Context) {
    private val aiProviderKey = stringPreferencesKey("ai_provider")
    private val llmModelKey = stringPreferencesKey("llm_model")
    private val ttsConvModelKey = stringPreferencesKey("tts_conv_model")
    private val ttsSingleModelKey = stringPreferencesKey("tts_single_model")
    private val solverValidationKey = booleanPreferencesKey("solver_validation_enabled")
    private val targetScoreKey = intPreferencesKey("target_score")
    private val cacheLimitMbKey = intPreferencesKey("cache_limit_mb")
    private val lastTierLabelKey = stringPreferencesKey("last_tier_label")

    val settingsFlow: Flow<AppSettings> =
        context.appSettingsDataStore.data.map { prefs ->
            val providerName = prefs[aiProviderKey]
            val provider = AiProvider.entries.firstOrNull { it.name == providerName } ?: AiProvider.GEMINI_DIRECT
            val defaultLlm = if (provider == AiProvider.OPEN_ROUTER) {
                AiModelConfig.DEFAULT_OPENROUTER_LLM_MODEL
            } else {
                AiModelConfig.DEFAULT_LLM_MODEL
            }
            val defaultTts = if (provider == AiProvider.OPEN_ROUTER) {
                AiModelConfig.DEFAULT_OPENROUTER_TTS_CONVERSATION_MODEL
            } else {
                AiModelConfig.DEFAULT_TTS_CONVERSATION_MODEL
            }
            val defaultTtsSingle = if (provider == AiProvider.OPEN_ROUTER) {
                AiModelConfig.DEFAULT_OPENROUTER_TTS_SINGLE_MODEL
            } else {
                AiModelConfig.DEFAULT_TTS_SINGLE_MODEL
            }
            AppSettings(
                modelConfig = AiModelConfig(
                    provider = provider,
                    llmModel = prefs[llmModelKey] ?: defaultLlm,
                    ttsConversationModel = prefs[ttsConvModelKey] ?: defaultTts,
                    ttsSingleModel = prefs[ttsSingleModelKey] ?: defaultTtsSingle,
                    solverValidationEnabled = prefs[solverValidationKey] ?: false
                ),
                targetScore = prefs[targetScoreKey] ?: AppSettings.DEFAULT_TARGET_SCORE,
                audioCacheLimitMb = prefs[cacheLimitMbKey] ?: AppSettings.DEFAULT_CACHE_LIMIT_MB,
                lastConnectionTierLabel = prefs[lastTierLabelKey] ?: ""
            )
        }

    suspend fun currentSettings(): AppSettings = settingsFlow.first()

    suspend fun saveSettings(settings: AppSettings) {
        context.appSettingsDataStore.edit { prefs ->
            prefs[aiProviderKey] = settings.modelConfig.provider.name
            prefs[llmModelKey] = settings.modelConfig.llmModel
            prefs[ttsConvModelKey] = settings.modelConfig.ttsConversationModel
            prefs[ttsSingleModelKey] = settings.modelConfig.ttsSingleModel
            prefs[solverValidationKey] = settings.modelConfig.solverValidationEnabled
            prefs[targetScoreKey] = settings.targetScore
            prefs[cacheLimitMbKey] = settings.audioCacheLimitMb
            prefs[lastTierLabelKey] = settings.lastConnectionTierLabel
        }
    }

    suspend fun updateConnectionTierLabel(label: String) {
        context.appSettingsDataStore.edit { prefs ->
            prefs[lastTierLabelKey] = label
        }
    }
}
