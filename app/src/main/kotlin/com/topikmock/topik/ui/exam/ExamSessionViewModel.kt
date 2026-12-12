package com.topikmock.topik.ui.exam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.topikmock.topik.audio.AudioPlaybackUiState
import com.topikmock.topik.audio.ListeningAudioController
import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.data.local.ExamRepository
import com.topikmock.topik.data.security.SettingsRepository
import com.topikmock.topik.domain.engine.TopikScoreEngine
import com.topikmock.topik.domain.gateway.ExamGenerationGateway
import com.topikmock.topik.domain.gateway.ExamNotifier
import com.topikmock.topik.domain.gateway.GenerationProgress
import com.topikmock.topik.domain.gateway.NoOpExamNotifier
import com.topikmock.topik.domain.model.ExamMode
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.UserAnswerRecord
import com.topikmock.topik.domain.model.WritingGrade
import com.topikmock.topik.service.ExamGenerationManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Review filter options on [ReviewDetailScreen]. */
enum class ReviewFilter {
    ALL,
    WRONG_ONLY,
    FLAGGED_ONLY,
    LISTENING_ONLY,
    READING_ONLY,
    WRITING_ONLY
}

/** Combined UI state for exam progression, generation loading, result, and review. */
data class ExamUiState(
    val session: ExamSessionState? = null,
    val progress: GenerationProgress = GenerationProgress("準備中", "問題構成を読み込んでいます", 0),
    val pendingStartStage: ExamStage? = null,
    val errorMessage: String? = null,
    val showQuestionGrid: Boolean = false,
    val showExitDialog: Boolean = false,
    val isRegeneratingSet: Boolean = false,
    val reviewFilter: ReviewFilter = ReviewFilter.WRONG_ONLY,
    val reviewIndex: Int = 0,
    val audioState: AudioPlaybackUiState = AudioPlaybackUiState()
)

/**
 * Coordinates the entire TOPIK Listening + Writing + Reading and Part Practice lifecycle:
 * incremental unit generation, background prefetch, Media3 playback, countdown timers,
 * automatic Room persistence, stage transitions, and bilingual review.
 */
@Suppress("TooManyFunctions")
class ExamSessionViewModel(
    private val sessionId: String,
    private val examRepository: ExamRepository,
    private val gateway: ExamGenerationGateway,
    private val cacheManager: AudioCacheManager,
    private val settingsRepository: SettingsRepository,
    private val audioController: ListeningAudioController,
    private val examNotifier: ExamNotifier = NoOpExamNotifier,
    private val generationManager: ExamGenerationManager = ExamGenerationManager(
        examRepository = examRepository,
        gateway = gateway,
        cacheManager = cacheManager,
        settingsRepository = settingsRepository,
        examNotifier = examNotifier
    )
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExamUiState())
    val uiState: StateFlow<ExamUiState> = _uiState.asStateFlow()

    private val listeningCoordinator = ExamListeningCoordinator(
        gateway = gateway,
        cacheManager = cacheManager,
        audioController = audioController
    )

    private var timerJob: Job? = null

    init {
        viewModelScope.launch {
            audioController.state.collect { audio ->
                _uiState.value = _uiState.value.copy(audioState = audio)
                val session = _uiState.value.session
                val inListening = session?.stage == ExamStage.LISTENING_U1 || session?.stage == ExamStage.LISTENING_U2
                if (session != null && inListening && audio.isPlaying) {
                    val unitQ = session.currentUnitQuestions().getOrNull(session.currentListeningIndexInUnit)
                    val partLabel = unitQ?.part?.labelJa ?: "Listening"
                    examNotifier.showListeningPlayback(partLabel, audio.currentLabel, true)
                }
            }
        }
        viewModelScope.launch {
            generationManager.observeStatus(sessionId).collect { status ->
                _uiState.value = _uiState.value.copy(
                    progress = status.progress,
                    pendingStartStage = status.pendingStartStage,
                    errorMessage = if (status.isRunning || status.pendingStartStage != null) {
                        null
                    } else {
                        status.errorMessage
                    }
                )
            }
        }
        viewModelScope.launch {
            examRepository.observeSession(sessionId).collect { latest ->
                if (latest != null) {
                    _uiState.value = _uiState.value.copy(session = latest)
                }
            }
        }
        loadOrStartSession()
    }

    private fun loadOrStartSession() {
        viewModelScope.launch {
            val loaded = examRepository.getSession(sessionId)
            if (loaded == null) {
                _uiState.value = _uiState.value.copy(errorMessage = "セッションが見つかりませんでした。")
                return@launch
            }
            _uiState.value = _uiState.value.copy(session = loaded, errorMessage = null)
            resumeFromStage(loaded)
        }
    }

    private fun resumeFromStage(session: ExamSessionState) {
        when (val action = ExamStageTransitionHelper.resolveResumeAction(session)) {
            ExamStageTransitionHelper.ResumeAction.StartInitial -> generationManager.startInitialGeneration(session)
            is ExamStageTransitionHelper.ResumeAction.WaitForStart -> handleResumeWaiting(session, action)
            is ExamStageTransitionHelper.ResumeAction.PlayListening -> handleResumeListening(session, action.isUnit2)
            ExamStageTransitionHelper.ResumeAction.GenerateListeningUnit2 ->
                generationManager.startListeningUnit2Generation(session)
            ExamStageTransitionHelper.ResumeAction.StartReadingTimer -> startReadingTimer()
            ExamStageTransitionHelper.ResumeAction.TransitionToReadingUnit1 -> viewModelScope.launch {
                transitionToReadingUnit1(session)
            }
            ExamStageTransitionHelper.ResumeAction.GenerateReadingUnit2 ->
                generationManager.startReadingUnit2Generation(session)
            ExamStageTransitionHelper.ResumeAction.EnterWriting -> viewModelScope.launch {
                enterWritingStage(session)
            }
            ExamStageTransitionHelper.ResumeAction.StartWritingTimer -> startWritingTimer()
            ExamStageTransitionHelper.ResumeAction.GradeWriting -> submitWriting()
            ExamStageTransitionHelper.ResumeAction.None -> Unit
        }
    }

    private fun handleResumeWaiting(
        session: ExamSessionState,
        action: ExamStageTransitionHelper.ResumeAction.WaitForStart
    ) {
        generationManager.markReadyToStart(session.sessionId, action.targetStage, action.title)
        if (action.prefetchUnit2 == false && shouldPrefetchReadingUnit1(session)) {
            generationManager.startBackgroundReadingUnit1(session)
        }
        action.prefetchUnit2?.let { generationManager.startAudioPrefetch(session.sessionId, isUnit2 = it) }
    }

    private fun handleResumeListening(session: ExamSessionState, isUnit2: Boolean) {
        if (!isUnit2 && shouldPrefetchReadingUnit1(session)) {
            generationManager.startBackgroundReadingUnit1(session)
        }
        generationManager.startAudioPrefetch(session.sessionId, isUnit2 = isUnit2)
        playCurrentListeningGroup()
    }

    /** Whether the AI-generated reading unit can be prepared quietly while listening runs. */
    private fun shouldPrefetchReadingUnit1(session: ExamSessionState): Boolean =
        !session.useExistingPoolOnly && session.mode == ExamMode.MOCK_EXAM && session.readingUnit1.isEmpty()

    fun confirmStartUnit() {
        val session = _uiState.value.session ?: return
        val targetStage = _uiState.value.pendingStartStage ?: return
        viewModelScope.launch {
            val updated = ExamStageTransitionHelper.buildStartedUnitSession(
                session = session,
                targetStage = targetStage,
                nowMs = System.currentTimeMillis()
            )
            generationManager.clearPendingStart(session.sessionId)
            persistSession(updated)
            when (targetStage) {
                ExamStage.LISTENING_U1, ExamStage.LISTENING_U2 -> playCurrentListeningGroup()
                ExamStage.READING_U1, ExamStage.READING_U2 -> startReadingTimer()
                else -> Unit
            }
        }
    }

    fun playCurrentListeningGroup() {
        val session = _uiState.value.session ?: return
        val unitQuestions = session.currentUnitQuestions()
        val idx = session.currentListeningIndexInUnit
        viewModelScope.launch {
            listeningCoordinator.playGroupForCurrentIndex(
                session = session,
                onQuestionUpdated = ::updateQuestionInSession,
                onPlaybackFinished = { advanceListeningAfterPlayback(unitQuestions, idx) }
            )
        }
    }

    private fun advanceListeningAfterPlayback(unitQuestions: List<ExamQuestion>, currentIdx: Int) {
        val current = _uiState.value.session ?: return
        val nextIdx = listeningCoordinator.nextListeningIndexAfter(unitQuestions, currentIdx)
        if (nextIdx < unitQuestions.size) {
            viewModelScope.launch {
                persistSession(current.copy(currentListeningIndexInUnit = nextIdx))
                playCurrentListeningGroup()
            }
        } else {
            completeCurrentListeningUnit()
        }
    }

    fun skipToNextListeningItem() {
        val session = _uiState.value.session ?: return
        audioController.stop()
        val unitQuestions = session.currentUnitQuestions()
        advanceListeningAfterPlayback(unitQuestions, session.currentListeningIndexInUnit)
    }

    private fun completeCurrentListeningUnit() {
        audioController.stop()
        val session = _uiState.value.session ?: return
        viewModelScope.launch {
            if (session.mode == ExamMode.PART_PRACTICE) {
                finalizeExam(session)
                return@launch
            }
            when {
                session.stage == ExamStage.LISTENING_U1 -> advanceAfterListeningUnit1(session)
                session.examType.hasWriting && !session.useExistingPoolOnly -> enterWritingStage(session)
                session.useExistingPoolOnly && session.readingUnit1.isEmpty() -> finalizeExam(session)
                else -> transitionToReadingUnit1(session)
            }
        }
    }

    private suspend fun advanceAfterListeningUnit1(session: ExamSessionState) {
        val updated = session.copy(
            stage = ExamStage.LISTENING_BRIDGE,
            currentListeningIndexInUnit = 0,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        when {
            session.listeningUnit2.isNotEmpty() -> {
                persistSession(updated)
                generationManager.markReadyToStart(session.sessionId, ExamStage.LISTENING_U2, "後半の準備完了")
            }
            session.useExistingPoolOnly -> {
                if (session.readingUnit1.isNotEmpty()) {
                    transitionToReadingUnit1(session)
                } else {
                    finalizeExam(session)
                }
            }
            else -> {
                persistSession(updated)
                generationManager.startListeningUnit2Generation(updated)
            }
        }
    }

    private suspend fun transitionToReadingUnit1(session: ExamSessionState) {
        if (session.readingUnit1.isNotEmpty()) {
            generationManager.markReadyToStart(session.sessionId, ExamStage.READING_U1, "リーディングの準備完了")
            return
        }
        val loadingSession = session.copy(stage = ExamStage.GENERATING_R_U1)
        persistSession(loadingSession)
        generationManager.startReadingUnit1Fallback(loadingSession)
    }

    fun submitReadingUnit() {
        timerJob?.cancel()
        val session = _uiState.value.session ?: return
        viewModelScope.launch {
            if (session.mode == ExamMode.PART_PRACTICE) {
                finalizeExam(session)
            } else if (session.stage == ExamStage.READING_U2) {
                finalizeExam(session)
            } else if (session.useExistingPoolOnly && session.readingUnit2.isEmpty()) {
                finalizeExam(session)
            } else {
                val updated = session.copy(
                    stage = ExamStage.GENERATING_R_U2,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
                _uiState.value = _uiState.value.copy(showQuestionGrid = false)
                persistSession(updated)
                if (session.readingUnit2.isNotEmpty()) {
                    generationManager.markReadyToStart(session.sessionId, ExamStage.READING_U2, "後半の準備完了")
                } else {
                    generationManager.startReadingUnit2Generation(updated)
                }
            }
        }
    }

    private fun startReadingTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (tickReadingSecond()) {
                // Continue countdown until unit time expires or stage changes.
            }
        }
    }

    private suspend fun tickReadingSecond(): Boolean {
        delay(ONE_SECOND_MS)
        val session = _uiState.value.session
        val isReadingStage = session?.stage == ExamStage.READING_U1 || session?.stage == ExamStage.READING_U2
        var keepTicking = session != null && isReadingStage
        if (keepTicking && session != null) {
            val nextSeconds = (session.readingRemainingSeconds - 1).coerceAtLeast(0)
            val updated = session.copy(readingRemainingSeconds = nextSeconds)
            _uiState.value = _uiState.value.copy(session = updated)
            if (nextSeconds % SAVE_INTERVAL_SECONDS == 0) {
                examRepository.saveSession(updated)
            }
            if (nextSeconds == 0) {
                submitReadingUnit()
                keepTicking = false
            }
        }
        return keepTicking
    }

    private suspend fun finalizeExam(session: ExamSessionState) {
        timerJob?.cancel()
        audioController.stop()
        val summary = TopikScoreEngine.computeSummary(session)
        val completed = session.copy(
            stage = ExamStage.COMPLETED,
            summary = summary,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        _uiState.value = _uiState.value.copy(showQuestionGrid = false)
        persistSession(completed)
        examNotifier.showExamCompleted(summary.totalScore, summary.listeningScore, summary.readingScore)
        val limitMb = settingsRepository.currentSettings().audioCacheLimitMb
        cacheManager.enforceLimitMb(limitMb, session.sessionId)
    }

    // ---------------------------------------------------------------------
    // 書き取り（TOPIK II 51〜54番、AI 採点）
    // ---------------------------------------------------------------------

    private suspend fun enterWritingStage(session: ExamSessionState) {
        timerJob?.cancel()
        if (!session.examType.hasWriting || session.useExistingPoolOnly) {
            if (session.readingUnit1.isNotEmpty() || session.readingUnit2.isNotEmpty()) {
                transitionToReadingUnit1(session)
            } else {
                finalizeExam(session)
            }
            return
        }
        val now = System.currentTimeMillis()
        persistSession(session.copy(stage = ExamStage.GENERATING_WRITING, updatedAtEpochMs = now))
        val tasks = if (session.writingTasks.isNotEmpty()) {
            session.writingTasks
        } else {
            runCatching { gateway.generateWritingTasks(session.sessionId, session.examType) }
                .getOrElse { err ->
                    _uiState.value = _uiState.value.copy(errorMessage = err.message ?: "書き取り問題の生成に失敗しました。")
                    emptyList()
                }
        }
        if (tasks.isEmpty()) {
            continueToReadingAfterWriting(session)
            return
        }
        val ready = session.copy(
            stage = ExamStage.WRITING,
            writingTasks = tasks,
            writingRemainingSeconds = if (session.writingRemainingSeconds > 0) {
                session.writingRemainingSeconds
            } else {
                session.examType.writingSeconds
            },
            updatedAtEpochMs = System.currentTimeMillis()
        )
        persistSession(ready)
        startWritingTimer()
    }

    fun updateWritingAnswer(taskId: String, text: String) {
        val session = _uiState.value.session ?: return
        viewModelScope.launch {
            persistSession(
                session.copy(
                    writingAnswers = session.writingAnswers + (taskId to text),
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun submitWriting() {
        val session = _uiState.value.session ?: return
        viewModelScope.launch {
            timerJob?.cancel()
            val grading = session.copy(stage = ExamStage.GRADING_WRITING, updatedAtEpochMs = System.currentTimeMillis())
            persistSession(grading)
            val grades = mutableMapOf<String, WritingGrade>()
            for (task in session.writingTasks) {
                val answer = session.writingAnswers[task.taskId].orEmpty()
                val grade = runCatching { gateway.gradeWriting(session.sessionId, task, answer) }
                    .getOrElse { err ->
                        _uiState.value = _uiState.value.copy(
                            errorMessage = err.message ?: "書き取りの採点に失敗しました。"
                        )
                        WritingGrade(
                            taskId = task.taskId,
                            score = 0,
                            feedbackJa = "採点できませんでした。通信環境を確認して、復習画面から再採点してください。"
                        )
                    }
                grades[task.taskId] = grade
            }
            continueToReadingAfterWriting(session.copy(writingGrades = grades))
        }
    }

    /** 書き取り採点後に公式順序どおり 읽기 へ進む。 */
    private suspend fun continueToReadingAfterWriting(session: ExamSessionState) {
        val ready = session.copy(
            stage = ExamStage.GENERATING_R_U1,
            writingRemainingSeconds = 0,
            currentReadingIndexInUnit = 0,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        persistSession(ready)
        transitionToReadingUnit1(ready)
    }

    private fun startWritingTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (tickWritingSecond()) {
                // Continue countdown until writing time expires or the stage changes.
            }
        }
    }

    private suspend fun tickWritingSecond(): Boolean {
        delay(ONE_SECOND_MS)
        val session = _uiState.value.session
        var keepTicking = session != null && session.stage == ExamStage.WRITING
        if (keepTicking && session != null) {
            val nextSeconds = (session.writingRemainingSeconds - 1).coerceAtLeast(0)
            val updated = session.copy(writingRemainingSeconds = nextSeconds)
            _uiState.value = _uiState.value.copy(session = updated)
            if (nextSeconds % SAVE_INTERVAL_SECONDS == 0) {
                examRepository.saveSession(updated)
            }
            if (nextSeconds == 0) {
                submitWriting()
                keepTicking = false
            }
        }
        return keepTicking
    }

    fun selectAnswer(questionId: String, optionIndex: Int) {
        val session = _uiState.value.session ?: return
        val existing = session.answers[questionId] ?: UserAnswerRecord()
        val updatedAnswers = session.answers + (
            questionId to existing.copy(
                selectedIndex = optionIndex,
                eliminatedIndices = existing.eliminatedIndices - optionIndex
            )
            )
        viewModelScope.launch {
            persistSession(session.copy(answers = updatedAnswers, updatedAtEpochMs = System.currentTimeMillis()))
        }
    }

    fun toggleEliminate(questionId: String, optionIndex: Int) {
        val session = _uiState.value.session ?: return
        val existing = session.answers[questionId] ?: UserAnswerRecord()
        val nextSet = if (optionIndex in existing.eliminatedIndices) {
            existing.eliminatedIndices - optionIndex
        } else {
            existing.eliminatedIndices + optionIndex
        }
        val nextSelected = if (existing.selectedIndex == optionIndex) null else existing.selectedIndex
        val updatedAnswers = session.answers + (
            questionId to existing.copy(selectedIndex = nextSelected, eliminatedIndices = nextSet)
            )
        viewModelScope.launch {
            persistSession(session.copy(answers = updatedAnswers, updatedAtEpochMs = System.currentTimeMillis()))
        }
    }

    fun toggleFlag(questionId: String) {
        val session = _uiState.value.session ?: return
        val existing = session.answers[questionId] ?: UserAnswerRecord()
        val updatedAnswers = session.answers + (questionId to existing.copy(isFlagged = !existing.isFlagged))
        viewModelScope.launch {
            persistSession(session.copy(answers = updatedAnswers, updatedAtEpochMs = System.currentTimeMillis()))
        }
    }

    fun moveReadingIndex(index: Int) {
        val session = _uiState.value.session ?: return
        val list = session.currentUnitQuestions()
        if (index !in list.indices) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(showQuestionGrid = false)
            persistSession(session.copy(currentReadingIndexInUnit = index))
        }
    }

    fun setQuestionGridVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(showQuestionGrid = visible)
    }

    fun setExitDialogVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(showExitDialog = visible)
    }

    fun retryGeneration() {
        val session = _uiState.value.session ?: return
        if (session.stage == ExamStage.WRITING && session.writingTasks.isEmpty()) {
            viewModelScope.launch { enterWritingStage(session) }
        } else {
            resumeFromStage(session)
        }
    }

    fun setReviewFilter(filter: ReviewFilter) {
        _uiState.value = _uiState.value.copy(reviewFilter = filter, reviewIndex = 0)
        audioController.stop()
    }

    fun moveReviewIndex(index: Int) {
        _uiState.value = _uiState.value.copy(reviewIndex = index)
        audioController.stop()
    }

    fun playReviewAudio(question: ExamQuestion) {
        val state = _uiState.value.audioState
        if (state.isPlaying) {
            audioController.togglePlayPause()
            return
        }
        viewModelScope.launch {
            val items = ExamListeningCoordinator.buildReviewClips(question, cacheManager)
            if (items.isNotEmpty()) {
                audioController.playReviewItems(items, state.speed, state.loopEnabled)
            }
        }
    }

    fun cycleReviewSpeed() {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f)
        val curr = _uiState.value.audioState.speed
        val next = speeds[(speeds.indexOfFirst { it == curr } + 1) % speeds.size]
        audioController.setSpeed(next)
    }

    fun toggleReviewLoop() {
        audioController.setLoop(!_uiState.value.audioState.loopEnabled)
    }

    fun regenerateQuestionSet(question: ExamQuestion) {
        val session = _uiState.value.session ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRegeneratingSet = true, errorMessage = null)
            runCatching {
                val all = session.allQuestions()
                val group = all.filter { it.setGroupId == question.setGroupId }
                val avoid = examRepository.getRecentTopics()
                val rebuilt = gateway.regenerateQuestionSet(
                    sessionId = session.sessionId,
                    targetPart = question.part,
                    level = question.level,
                    examType = session.examType,
                    existingGroupQuestions = group,
                    avoidTopics = avoid
                )
                if (rebuilt.isNotEmpty()) {
                    var updated = ExamStageTransitionHelper.replaceGroupInSession(
                        session = session,
                        groupId = question.setGroupId,
                        rebuilt = rebuilt,
                        nowMs = System.currentTimeMillis()
                    )
                    updated = updated.copy(summary = TopikScoreEngine.computeSummary(updated))
                    persistSession(updated)
                }
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(errorMessage = err.message ?: "再生成に失敗しました。")
            }
            _uiState.value = _uiState.value.copy(isRegeneratingSet = false)
        }
    }

    fun regradeWritingTask(taskId: String) {
        val session = _uiState.value.session ?: return
        val task = session.writingTasks.firstOrNull { it.taskId == taskId } ?: return
        val answer = session.writingAnswer(taskId)
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRegeneratingSet = true, errorMessage = null)
            runCatching {
                val grade = gateway.gradeWriting(session.sessionId, task, answer)
                val updated = session.copy(
                    writingGrades = session.writingGrades + (taskId to grade),
                    updatedAtEpochMs = System.currentTimeMillis()
                )
                persistSession(updated.copy(summary = TopikScoreEngine.computeSummary(updated)))
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(errorMessage = err.message ?: "再採点に失敗しました。")
            }
            _uiState.value = _uiState.value.copy(isRegeneratingSet = false)
        }
    }

    private suspend fun updateQuestionInSession(targetQ: ExamQuestion) {
        val session = _uiState.value.session ?: return
        fun replace(list: List<ExamQuestion>) = list.map { if (it.questionId == targetQ.questionId) targetQ else it }
        persistSession(
            session.copy(
                listeningUnit1 = replace(session.listeningUnit1),
                listeningUnit2 = replace(session.listeningUnit2)
            )
        )
    }

    private suspend fun persistSession(session: ExamSessionState) {
        _uiState.value = _uiState.value.copy(session = session)
        examRepository.saveSession(session)
    }

    fun cancelGenerationAndExit(onExited: () -> Unit) {
        timerJob?.cancel()
        audioController.stop()
        generationManager.cancelGeneration(sessionId)
        examNotifier.clearOngoingExamNotifications()
        viewModelScope.launch {
            val session = _uiState.value.session
            if (session != null && session.allQuestions().isEmpty()) {
                examRepository.deleteSession(session.sessionId)
            }
            onExited()
        }
    }

    fun pauseAndExit(onExited: () -> Unit) {
        timerJob?.cancel()
        audioController.stop()
        val isGenerating = generationManager.isGenerating(sessionId)
        if (!isGenerating) {
            examNotifier.clearOngoingExamNotifications()
        }
        viewModelScope.launch {
            _uiState.value.session?.let { session ->
                examRepository.saveSession(session.copy(updatedAtEpochMs = System.currentTimeMillis()))
                if (session.stage != ExamStage.COMPLETED && !isGenerating) {
                    examNotifier.showPausedSession(session.title)
                }
            }
            onExited()
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        audioController.release()
        if (!generationManager.isGenerating(sessionId)) {
            examNotifier.clearOngoingExamNotifications()
        }
        super.onCleared()
    }

    companion object {
        private const val ONE_SECOND_MS = 1000L
        private const val SAVE_INTERVAL_SECONDS = 5

        fun factory(
            sessionId: String,
            examRepository: ExamRepository,
            gateway: ExamGenerationGateway,
            cacheManager: AudioCacheManager,
            settingsRepository: SettingsRepository,
            audioControllerFactory: (kotlinx.coroutines.CoroutineScope) -> ListeningAudioController,
            examNotifier: ExamNotifier = NoOpExamNotifier,
            generationManager: ExamGenerationManager? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val vmScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate)
                val manager = generationManager ?: ExamGenerationManager(
                    examRepository = examRepository,
                    gateway = gateway,
                    cacheManager = cacheManager,
                    settingsRepository = settingsRepository,
                    examNotifier = examNotifier
                )
                return ExamSessionViewModel(
                    sessionId = sessionId,
                    examRepository = examRepository,
                    gateway = gateway,
                    cacheManager = cacheManager,
                    settingsRepository = settingsRepository,
                    audioController = audioControllerFactory(vmScope),
                    examNotifier = examNotifier,
                    generationManager = manager
                ) as T
            }
        }
    }
}
