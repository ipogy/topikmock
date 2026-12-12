package com.topikmock.topik.service

import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.data.local.ExamRepository
import com.topikmock.topik.data.security.SettingsRepository
import com.topikmock.topik.domain.engine.ExistingQuestionBankEngine
import com.topikmock.topik.domain.engine.TopikBlueprint
import com.topikmock.topik.domain.engine.UnitBlueprint
import com.topikmock.topik.domain.gateway.ExamGenerationGateway
import com.topikmock.topik.domain.gateway.ExamNotifier
import com.topikmock.topik.domain.gateway.GenerationProgress
import com.topikmock.topik.domain.gateway.NoOpExamNotifier
import com.topikmock.topik.domain.model.ExamMode
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Live background generation state tracked per session across UI lifecycles. */
data class SessionGenerationStatus(
    val isRunning: Boolean = false,
    val progress: GenerationProgress = GenerationProgress("準備中", "問題構成を読み込んでいます", 0),
    val pendingStartStage: ExamStage? = null,
    val errorMessage: String? = null
)

/**
 * Application-scoped generation coordinator backed by [GenerationForegroundController] so AI
 * question and audio generation continues uninterrupted when the app moves to the background.
 */
@Suppress("TooManyFunctions")
class ExamGenerationManager(
    private val examRepository: ExamRepository,
    private val gateway: ExamGenerationGateway,
    private val cacheManager: AudioCacheManager,
    private val settingsRepository: SettingsRepository,
    private val examNotifier: ExamNotifier = NoOpExamNotifier,
    private val foregroundController: GenerationForegroundController = NoOpGenerationForegroundController,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val _statuses = MutableStateFlow<Map<String, SessionGenerationStatus>>(emptyMap())
    val statuses: StateFlow<Map<String, SessionGenerationStatus>> = _statuses.asStateFlow()

    private val foregroundJobs = ConcurrentHashMap<String, Job>()
    private val backgroundR1Jobs = ConcurrentHashMap<String, Job>()
    private val audioPrefetchJobs = ConcurrentHashMap<String, Job>()

    fun observeStatus(sessionId: String): Flow<SessionGenerationStatus> =
        _statuses.map { it[sessionId] ?: SessionGenerationStatus() }.distinctUntilChanged()

    fun isGenerating(sessionId: String): Boolean = foregroundJobs[sessionId]?.isActive == true

    fun startInitialGeneration(session: ExamSessionState) {
        if (foregroundJobs[session.sessionId]?.isActive == true) return
        val practicePart = session.practicePart
        val paper = TopikBlueprint.forType(session.examType)
        val blueprint = if (session.mode == ExamMode.PART_PRACTICE && practicePart != null) {
            TopikBlueprint.partPractice(practicePart, session.examType) ?: paper.listeningUnit1
        } else {
            paper.listeningUnit1
        }
        val targetStage = if (blueprint.section == ExamSection.READING) {
            ExamStage.READING_U1
        } else {
            ExamStage.LISTENING_U1
        }
        launchForegroundUnitGeneration(
            sessionId = session.sessionId,
            blueprint = blueprint,
            level = session.targetLevel,
            examType = session.examType,
            startingQuestionNumber = 1,
            targetStage = targetStage,
            pruneCacheFirst = true,
            fallbackError = "問題の生成中にエラーが発生しました。",
            onPersistUnit = { latest, questions ->
                applyInitialUnit(latest, blueprint, questions)
            },
            onPostPersist = { saved ->
                if (targetStage == ExamStage.LISTENING_U1) {
                    if (saved.mode == ExamMode.MOCK_EXAM && saved.readingUnit1.isEmpty()) {
                        startBackgroundReadingUnit1(saved)
                    }
                    startAudioPrefetch(saved.sessionId, isUnit2 = false)
                }
            }
        )
    }

    fun startListeningUnit2Generation(session: ExamSessionState) {
        if (foregroundJobs[session.sessionId]?.isActive == true) return
        val paper = TopikBlueprint.forType(session.examType)
        val startNo = paper.listeningUnit1.totalQuestions + 1
        launchForegroundUnitGeneration(
            sessionId = session.sessionId,
            blueprint = paper.listeningUnit2,
            level = session.targetLevel,
            examType = session.examType,
            startingQuestionNumber = startNo,
            targetStage = ExamStage.LISTENING_U2,
            pruneCacheFirst = true,
            fallbackError = "後半問題の生成に失敗しました。",
            onPersistUnit = { latest, u2Questions ->
                latest.copy(
                    stage = ExamStage.GENERATING_L_U2,
                    listeningUnit2 = u2Questions,
                    currentListeningIndexInUnit = 0,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            },
            onPostPersist = { saved ->
                startAudioPrefetch(saved.sessionId, isUnit2 = true)
            }
        )
    }

    fun startReadingUnit1Fallback(session: ExamSessionState) {
        if (foregroundJobs[session.sessionId]?.isActive == true) return
        val paper = TopikBlueprint.forType(session.examType)
        val startNo =
            paper.listeningUnit1.totalQuestions + paper.listeningUnit2.totalQuestions + 1
        launchForegroundUnitGeneration(
            sessionId = session.sessionId,
            blueprint = paper.readingUnit1,
            level = session.targetLevel,
            examType = session.examType,
            startingQuestionNumber = startNo,
            targetStage = ExamStage.READING_U1,
            pruneCacheFirst = false,
            fallbackError = "リーディング問題の生成に失敗しました。",
            onPersistUnit = { latest, r1Questions ->
                latest.copy(
                    readingUnit1 = r1Questions,
                    currentReadingIndexInUnit = 0,
                    readingRemainingSeconds = paper.readingUnit1.timeLimitSeconds,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            }
        )
    }

    fun startReadingUnit2Generation(session: ExamSessionState) {
        if (foregroundJobs[session.sessionId]?.isActive == true) return
        val paper = TopikBlueprint.forType(session.examType)
        val startNo = paper.listeningUnit1.totalQuestions +
            paper.listeningUnit2.totalQuestions +
            paper.readingUnit1.totalQuestions + 1
        launchForegroundUnitGeneration(
            sessionId = session.sessionId,
            blueprint = paper.readingUnit2,
            level = session.targetLevel,
            examType = session.examType,
            startingQuestionNumber = startNo,
            targetStage = ExamStage.READING_U2,
            pruneCacheFirst = false,
            fallbackError = "リーディング後半の生成に失敗しました。",
            onPersistUnit = { latest, r2Questions ->
                latest.copy(
                    readingUnit2 = r2Questions,
                    currentReadingIndexInUnit = 0,
                    readingRemainingSeconds = paper.readingUnit2.timeLimitSeconds,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            }
        )
    }

    fun startBackgroundReadingUnit1(session: ExamSessionState) {
        if (session.useExistingPoolOnly || backgroundR1Jobs[session.sessionId]?.isActive == true) return
        foregroundController.startOrUpdate(
            "リーディング問題を準備中",
            "バックグラウンドでも作成を継続します",
            START_PERCENT
        )
        val job = scope.launch {
            try {
                runCatching {
                    val avoidTopics = examRepository.getRecentTopics()
                    val paper = TopikBlueprint.forType(session.examType)
                    val startNo =
                        paper.listeningUnit1.totalQuestions +
                            paper.listeningUnit2.totalQuestions + 1
                    gateway.generateUnitStream(
                        sessionId = session.sessionId,
                        blueprint = paper.readingUnit1,
                        level = session.targetLevel,
                        examType = session.examType,
                        startingQuestionNumber = startNo,
                        avoidTopics = avoidTopics,
                        onUnitPartialReady = { r1Questions ->
                            val current = examRepository.getSession(session.sessionId) ?: return@generateUnitStream
                            examRepository.saveSession(
                                current.copy(
                                    readingUnit1 = r1Questions,
                                    readingRemainingSeconds = paper.readingUnit1.timeLimitSeconds,
                                    updatedAtEpochMs = System.currentTimeMillis()
                                )
                            )
                        }
                    ).collect { }
                }
            } finally {
                backgroundR1Jobs.remove(session.sessionId)
                stopForegroundIfIdle()
            }
        }
        backgroundR1Jobs[session.sessionId] = job
    }

    fun startAudioPrefetch(sessionId: String, isUnit2: Boolean) {
        val key = "${sessionId}_$isUnit2"
        if (audioPrefetchJobs[key]?.isActive == true) return
        val job = scope.launch {
            try {
                prefetchSessionAudio(sessionId, isUnit2)
            } finally {
                audioPrefetchJobs.remove(key)
                stopForegroundIfIdle()
            }
        }
        audioPrefetchJobs[key] = job
    }

    private suspend fun prefetchSessionAudio(sessionId: String, isUnit2: Boolean) {
        val initial = examRepository.getSession(sessionId) ?: return
        for (idx in unitQuestionsFor(initial, isUnit2).indices) {
            val latest = examRepository.getSession(sessionId) ?: return
            val question = unitQuestionsFor(latest, isUnit2).getOrNull(idx) ?: continue
            if (!ExistingQuestionBankEngine.hasAudioFilesOnDisk(question)) {
                synthesizeAndStoreAudio(sessionId, isUnit2, idx, question)
            }
        }
    }

    private suspend fun synthesizeAndStoreAudio(sessionId: String, isUnit2: Boolean, idx: Int, question: ExamQuestion) {
        val voiced = runCatching {
            gateway.synthesizeListeningAudioForQuestion(sessionId, question)
        }.getOrNull()
        val refreshed = examRepository.getSession(sessionId)
        if (voiced != null && refreshed != null) {
            val mutable = unitQuestionsFor(refreshed, isUnit2).toMutableList()
            if (idx < mutable.size) {
                mutable[idx] = voiced
                examRepository.saveSession(
                    if (isUnit2) {
                        refreshed.copy(listeningUnit2 = mutable)
                    } else {
                        refreshed.copy(listeningUnit1 = mutable)
                    }
                )
            }
        }
    }

    private fun unitQuestionsFor(session: ExamSessionState, isUnit2: Boolean): List<ExamQuestion> =
        if (isUnit2) session.listeningUnit2 else session.listeningUnit1

    fun markReadyToStart(sessionId: String, targetStage: ExamStage, title: String) {
        updateStatus(sessionId) {
            it.copy(
                isRunning = false,
                progress = GenerationProgress(
                    stepTitle = title,
                    detail = "スタートボタンを押して開始してください",
                    percent = READY_PERCENT,
                    readyForStart = true
                ),
                pendingStartStage = targetStage,
                errorMessage = null
            )
        }
    }

    fun clearPendingStart(sessionId: String) {
        updateStatus(sessionId) { it.copy(pendingStartStage = null) }
    }

    fun cancelGeneration(sessionId: String) {
        foregroundJobs.remove(sessionId)?.cancel()
        backgroundR1Jobs.remove(sessionId)?.cancel()
        audioPrefetchJobs.remove("${sessionId}_false")?.cancel()
        audioPrefetchJobs.remove("${sessionId}_true")?.cancel()
        _statuses.update { it - sessionId }
        stopForegroundIfIdle()
    }

    @Suppress("LongParameterList")
    private fun launchForegroundUnitGeneration(
        sessionId: String,
        blueprint: UnitBlueprint,
        level: TopikLevel,
        examType: TopikExamType,
        startingQuestionNumber: Int,
        targetStage: ExamStage,
        pruneCacheFirst: Boolean,
        fallbackError: String,
        onPersistUnit: (ExamSessionState, List<ExamQuestion>) -> ExamSessionState,
        onPostPersist: (ExamSessionState) -> Unit = {}
    ) {
        updateStatus(sessionId) {
            it.copy(
                isRunning = true,
                progress = GenerationProgress("準備中", "バックグラウンドでも作成を継続します", START_PERCENT),
                pendingStartStage = null,
                errorMessage = null
            )
        }
        foregroundController.startOrUpdate("模擬テストを準備中", "バックグラウンドでも作成を継続します", START_PERCENT)
        val job = scope.launch {
            try {
                runCatching {
                    if (pruneCacheFirst) {
                        cacheManager.enforceLimitMb(settingsRepository.currentSettings().audioCacheLimitMb, sessionId)
                    }
                    val avoidTopics = examRepository.getRecentTopics()
                    gateway.generateUnitStream(
                        sessionId = sessionId,
                        blueprint = blueprint,
                        level = level,
                        examType = examType,
                        startingQuestionNumber = startingQuestionNumber,
                        avoidTopics = avoidTopics,
                        onUnitPartialReady = { questions ->
                            val latest = examRepository.getSession(sessionId) ?: return@generateUnitStream
                            val updated = onPersistUnit(latest, questions)
                            examRepository.saveSession(updated)
                            updateStatus(sessionId) { status ->
                                status.copy(isRunning = false, pendingStartStage = targetStage, errorMessage = null)
                            }
                            onPostPersist(updated)
                        }
                    ).collect { progress ->
                        updateStatus(sessionId) { status -> status.copy(progress = progress) }
                        if (progress.readyForStart) {
                            examNotifier.showGenerationReady("テストの準備ができました", "タップしてスタートボタンから始められます")
                        } else {
                            foregroundController.startOrUpdate(progress.stepTitle, progress.detail, progress.percent)
                        }
                    }
                }.onFailure { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    updateStatus(sessionId) {
                        it.copy(isRunning = false, errorMessage = err.message ?: fallbackError)
                    }
                    examNotifier.clearOngoingExamNotifications()
                }
            } finally {
                foregroundJobs.remove(sessionId)
                stopForegroundIfIdle()
            }
        }
        foregroundJobs[sessionId] = job
    }

    private fun applyInitialUnit(
        latest: ExamSessionState,
        blueprint: UnitBlueprint,
        questions: List<ExamQuestion>
    ): ExamSessionState = if (blueprint.section == ExamSection.READING) {
        latest.copy(
            readingUnit1 = questions,
            readingRemainingSeconds = blueprint.timeLimitSeconds,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    } else {
        latest.copy(
            listeningUnit1 = questions,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun stopForegroundIfIdle() {
        val hasActiveWork = foregroundJobs.values.any { it.isActive } ||
            backgroundR1Jobs.values.any { it.isActive } ||
            audioPrefetchJobs.values.any { it.isActive }
        if (!hasActiveWork) {
            foregroundController.stop()
        }
    }

    private fun updateStatus(sessionId: String, transform: (SessionGenerationStatus) -> SessionGenerationStatus) {
        _statuses.update { current ->
            val prev = current[sessionId] ?: SessionGenerationStatus()
            current + (sessionId to transform(prev))
        }
    }

    companion object {
        private const val START_PERCENT = 5
        private const val READY_PERCENT = 100
    }
}
