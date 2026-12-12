package com.topikmock.topik.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.topikmock.topik.BuildConfig
import com.topikmock.topik.data.local.ExamRepository
import com.topikmock.topik.data.security.AppSettings
import com.topikmock.topik.data.security.SettingsRepository
import com.topikmock.topik.domain.engine.ExistingPoolSummary
import com.topikmock.topik.domain.engine.ExistingQuestionBankEngine
import com.topikmock.topik.domain.gateway.ApiKeyProvider
import com.topikmock.topik.domain.model.ExamMode
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Home の新規／既存モード選択が表す起動ターゲット。 */
sealed interface StartLaunchTarget {
    data object Mock : StartLaunchTarget
    data class PartPractice(val part: TopikPart) : StartLaunchTarget
}

/** Home 画面の UI 状態。 */
data class HomeUiState(
    val hasApiKey: Boolean = false,
    val activeModelName: String = "",
    val examType: TopikExamType = TopikExamType.fromBuildValue(BuildConfig.EXAM_TYPE),
    val targetLevel: TopikLevel =
        if (TopikExamType.fromBuildValue(BuildConfig.EXAM_TYPE) == TopikExamType.TOPIK_II) {
            TopikLevel.LEVEL_4
        } else {
            TopikLevel.LEVEL_2
        },
    val targetScore: Int = AppSettings.DEFAULT_TARGET_SCORE,
    val inProgressSession: ExamSessionState? = null,
    val latestCompletedSession: ExamSessionState? = null,
    val existingPool: ExistingPoolSummary = ExistingPoolSummary()
)

/** Home 画面のサマリー表示と模試セッション生成を担う ViewModel。 */
class HomeViewModel(
    private val apiKeyProvider: ApiKeyProvider,
    private val settingsRepository: SettingsRepository,
    private val examRepository: ExamRepository
) : ViewModel() {
    private val examType = TopikExamType.fromBuildValue(BuildConfig.EXAM_TYPE)
    private val defaultTargetLevel =
        if (examType == TopikExamType.TOPIK_II) TopikLevel.LEVEL_4 else TopikLevel.LEVEL_2
    private val hasApiKeyFlow = MutableStateFlow(false)

    val uiState: StateFlow<HomeUiState> =
        combine(
            hasApiKeyFlow,
            settingsRepository.settingsFlow,
            examRepository.observeLatestInProgress(),
            examRepository.observeCompletedSessions(),
            examRepository.observeAllSessions()
        ) { hasKey, settings, inProgress, completed, allSessions ->
            HomeUiState(
                hasApiKey = hasKey,
                activeModelName = "${settings.modelConfig.provider.displayName} · ${settings.modelConfig.llmModel}",
                examType = examType,
                targetLevel = defaultTargetLevel,
                targetScore = settings.targetScore,
                inProgressSession = inProgress,
                latestCompletedSession = completed.firstOrNull(),
                existingPool = ExistingQuestionBankEngine.summarizePool(allSessions)
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HomeUiState()
        )

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                hasApiKeyFlow.value =
                    !apiKeyProvider.getApiKeyForProvider(settings.modelConfig.provider).isNullOrBlank()
            }
        }
        refreshKeyStatus()
    }

    fun refreshKeyStatus() {
        viewModelScope.launch {
            val activeProvider = settingsRepository.currentSettings().modelConfig.provider
            hasApiKeyFlow.value = !apiKeyProvider.getApiKeyForProvider(activeProvider).isNullOrBlank()
        }
    }

    fun startNewMock(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val session = ExamSessionState(
                sessionId = UUID.randomUUID().toString(),
                title = "${examType.label} 模擬試験",
                mode = ExamMode.MOCK_EXAM,
                examType = examType,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                stage = ExamStage.GENERATING_L_U1,
                targetLevel = defaultTargetLevel
            )
            examRepository.saveSession(session)
            onReady(session.sessionId)
        }
    }

    fun startPartPractice(part: TopikPart, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val initialStage = if (part.section == ExamSection.WRITING) {
                ExamStage.GENERATING_WRITING
            } else {
                ExamStage.GENERATING_L_U1
            }
            val session = ExamSessionState(
                sessionId = UUID.randomUUID().toString(),
                title = "${part.labelJa} 集中演習",
                mode = ExamMode.PART_PRACTICE,
                examType = examType,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                stage = initialStage,
                targetLevel = defaultTargetLevel,
                practicePart = part
            )
            examRepository.saveSession(session)
            onReady(session.sessionId)
        }
    }

    fun startExistingRandomMock(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val sessions = examRepository.getAllSessions()
            val built = ExistingQuestionBankEngine.buildRandomMockSession(
                examType = examType,
                targetLevel = defaultTargetLevel,
                sessions = sessions,
                nowMs = System.currentTimeMillis()
            ) ?: return@launch
            examRepository.saveSession(built)
            onReady(built.sessionId)
        }
    }

    fun startExistingRandomPartPractice(part: TopikPart, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val sessions = examRepository.getAllSessions()
            val built = ExistingQuestionBankEngine.buildRandomPartPracticeSession(
                part = part,
                examType = examType,
                targetLevel = defaultTargetLevel,
                sessions = sessions,
                nowMs = System.currentTimeMillis()
            ) ?: return@launch
            examRepository.saveSession(built)
            onReady(built.sessionId)
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5000L

        fun factory(
            apiKeyProvider: ApiKeyProvider,
            settingsRepository: SettingsRepository,
            examRepository: ExamRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HomeViewModel(apiKeyProvider, settingsRepository, examRepository) as T
        }
    }
}
