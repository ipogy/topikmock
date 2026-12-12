package com.topikmock.topik.service

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.data.local.ExamRepository
import com.topikmock.topik.data.local.TopikMockDatabase
import com.topikmock.topik.data.security.SettingsRepository
import com.topikmock.topik.domain.engine.UnitBlueprint
import com.topikmock.topik.domain.gateway.ConnectionCheckResult
import com.topikmock.topik.domain.gateway.ExamGenerationGateway
import com.topikmock.topik.domain.gateway.ExamNotifier
import com.topikmock.topik.domain.gateway.GenerationProgress
import com.topikmock.topik.domain.gateway.RemoteModelDescriptor
import com.topikmock.topik.domain.model.ExamMode
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.QuestionOption
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.domain.model.WritingGrade
import com.topikmock.topik.domain.model.WritingTask
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExamGenerationManagerTest {
    private lateinit var database: TopikMockDatabase
    private lateinit var repository: ExamRepository
    private lateinit var managerScope: CoroutineScope

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, TopikMockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ExamRepository(database.examSessionDao())
        managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        managerScope.cancel()
        database.close()
    }

    @Test
    fun startInitialGeneration_runsForegroundServicePersistsAndWaitsForStart() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val gate = CompletableDeferred<Unit>()
        var gatewayCalls = 0
        val fakeGateway = object : ExamGenerationGateway {
            override suspend fun testConnection(): ConnectionCheckResult =
                ConnectionCheckResult.Success(1, true, true, listOf("test"))

            override suspend fun listAvailableModels(): List<RemoteModelDescriptor> = emptyList()

            override fun generateUnitStream(
                sessionId: String,
                blueprint: UnitBlueprint,
                level: TopikLevel,
                examType: TopikExamType,
                startingQuestionNumber: Int,
                avoidTopics: List<String>,
                onUnitPartialReady: suspend (List<ExamQuestion>) -> Unit
            ): Flow<GenerationProgress> = flow {
                gatewayCalls++
                emit(GenerationProgress("作成中", "問題を生成しています", 30))
                gate.await()
                val generated = listOf(sampleReadingQuestion())
                onUnitPartialReady(generated)
                emit(GenerationProgress("準備完了", "スタートボタンを押してください", 100, readyForStart = true))
            }

            override suspend fun synthesizeListeningAudioForQuestion(
                sessionId: String,
                question: ExamQuestion
            ): ExamQuestion = question

            override suspend fun regenerateQuestionSet(
                sessionId: String,
                targetPart: TopikPart,
                level: TopikLevel,
                examType: TopikExamType,
                existingGroupQuestions: List<ExamQuestion>,
                avoidTopics: List<String>
            ): List<ExamQuestion> = existingGroupQuestions

            override suspend fun generateWritingTasks(sessionId: String, examType: TopikExamType): List<WritingTask> =
                emptyList()

            override suspend fun gradeWriting(sessionId: String, task: WritingTask, answer: String): WritingGrade =
                WritingGrade(task.taskId, 80, "ok")
        }

        val fgStarts = mutableListOf<Int>()
        var fgStops = 0
        val fakeFg = object : GenerationForegroundController {
            override fun startOrUpdate(stepTitle: String, detail: String, percent: Int) {
                fgStarts += percent
            }

            override fun stop() {
                fgStops++
            }
        }
        var readyAlerts = 0
        val fakeNotifier = object : ExamNotifier {
            override fun createChannels() = Unit
            override fun showGenerationProgress(stepTitle: String, detail: String, percent: Int) = Unit
            override fun showGenerationReady(title: String, detail: String) {
                readyAlerts++
            }
            override fun showListeningPlayback(partLabel: String, detailLabel: String, isPlaying: Boolean) = Unit
            override fun showPausedSession(sessionTitle: String) = Unit
            override fun showExamCompleted(totalScore: Int, listeningScore: Int, readingScore: Int) = Unit
            override fun showNotificationPreview(): Boolean = true
            override fun clearOngoingExamNotifications() = Unit
        }

        val manager = ExamGenerationManager(
            examRepository = repository,
            gateway = fakeGateway,
            cacheManager = AudioCacheManager(context),
            settingsRepository = SettingsRepository(context),
            examNotifier = fakeNotifier,
            foregroundController = fakeFg,
            scope = managerScope
        )
        val initial = ExamSessionState(
            sessionId = "bg_session_1",
            title = "읽기 연습",
            mode = ExamMode.PART_PRACTICE,
            examType = TopikExamType.TOPIK_I,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
            stage = ExamStage.GENERATING_L_U1,
            practicePart = TopikPart.READING_FILL
        )
        repository.saveSession(initial)

        manager.startInitialGeneration(initial)
        manager.startInitialGeneration(initial) // Idempotent while running
        awaitUntil { gatewayCalls == 1 }
        assertEquals(1, gatewayCalls)
        assertTrue(fgStarts.isNotEmpty())

        gate.complete(Unit)

        val status = manager.observeStatus("bg_session_1").first { it.pendingStartStage != null }
        assertEquals(ExamStage.READING_U1, status.pendingStartStage)
        assertEquals(1, readyAlerts)
        assertTrue(fgStops >= 1)

        val persisted = repository.getSession("bg_session_1")
        assertEquals(ExamStage.GENERATING_L_U1, persisted?.stage)
        assertEquals(1, persisted?.readingUnit1?.size)
    }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(10)
            }
        }
    }

    private fun sampleReadingQuestion(): ExamQuestion = ExamQuestion(
        questionId = "r1",
        setGroupId = "p5_1",
        section = ExamSection.READING,
        unit = ExamUnit.UNIT_1,
        part = TopikPart.READING_FILL,
        indexInUnit = 0,
        globalNumber = 1,
        level = TopikLevel.LEVEL_2,
        topic = "업무",
        prompt = "회의는 오후 세 시에 시작합니다.",
        options = listOf("시작합니다", "시작했습니까", "시작할까요", "시작해서").mapIndexed { i, t ->
            QuestionOption(('A' + i).toString(), t)
        },
        correctIndex = 0,
        explanationJa = "「시작합니다」は「始まります」の丁寧形。"
    )
}
