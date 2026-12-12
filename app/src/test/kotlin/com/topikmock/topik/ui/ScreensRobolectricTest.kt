package com.topikmock.topik.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.topikmock.topik.audio.AudioPlaybackUiState
import com.topikmock.topik.data.security.AppSettings
import com.topikmock.topik.domain.engine.ExistingPoolSummary
import com.topikmock.topik.domain.gateway.AiModelConfig
import com.topikmock.topik.domain.gateway.AiProvider
import com.topikmock.topik.domain.gateway.GenerationProgress
import com.topikmock.topik.domain.model.EstimatedScoreSummary
import com.topikmock.topik.domain.model.ExamMode
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.GraphicTableData
import com.topikmock.topik.domain.model.PartAccuracyStat
import com.topikmock.topik.domain.model.QuestionOption
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.ui.components.StartModePickerContent
import com.topikmock.topik.ui.exam.ExamResultScreen
import com.topikmock.topik.ui.exam.GenerationLoadingScreen
import com.topikmock.topik.ui.exam.ListeningExamScreen
import com.topikmock.topik.ui.exam.ReadingExamScreen
import com.topikmock.topik.ui.home.HomeScreenContent
import com.topikmock.topik.ui.home.HomeUiState
import com.topikmock.topik.ui.settings.SettingsScreenContent
import com.topikmock.topik.ui.settings.SettingsUiState
import com.topikmock.topik.ui.theme.TopikMockTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ScreensRobolectricTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun homeScreen_displaysMockAndOpensNewOrExistingPicker() {
        var startedNew = false
        var startedExisting = false
        composeTestRule.setContent {
            TopikMockTheme {
                HomeScreenContent(
                    uiState = HomeUiState(
                        hasApiKey = true,
                        activeModelName = "Google AI Studio · gemini-4-hydrogen",
                        examType = TopikExamType.TOPIK_II,
                        targetLevel = TopikLevel.LEVEL_4,
                        targetScore = 230,
                        existingPool = ExistingPoolSummary(
                            totalQuestions = 12,
                            countByPart = mapOf(TopikPart.READING_FILL to 7)
                        )
                    ),
                    onOpenSettings = {},
                    onOpenHistory = {},
                    onStartMock = { startedNew = true },
                    onStartExistingMock = { startedExisting = true },
                    onResumeSession = {},
                    onStartPartPractice = {}
                )
            }
        }
        composeTestRule.onAllNodesWithText("TOPIK II 模擬試験").assertCountEquals(2)
        composeTestRule.onNodeWithText("TOPIK II（104問）").assertIsDisplayed()
        composeTestRule.onNodeWithText("模擬テストを始める").performClick()
        assertEquals(false, startedNew)
        assertEquals(false, startedExisting)
        composeTestRule.onAllNodesWithText("新規で問題を作成").assertCountEquals(1)
        composeTestRule.onAllNodesWithText("既存問題からランダム出題").assertCountEquals(1)

        composeTestRule.onNodeWithText("短時間で弱点克服").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("읽기 · 空欄補充").performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodesWithText("12問（読解4択）")[0].performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("AI設定済み (Google AI Studio · gemini-4-hydrogen)")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun startModePickerContent_invokesSelectedStartMode() {
        var selectedNew = false
        var selectedExisting = false
        composeTestRule.setContent {
            TopikMockTheme {
                StartModePickerContent(
                    title = "읽기 · 空欄補充",
                    hasApiKey = true,
                    existingCount = 12,
                    onSelectNew = { selectedNew = true },
                    onSelectExistingRandom = { selectedExisting = true },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.onNodeWithText("新規で問題を作成").performClick()
        assertEquals(true, selectedNew)
        composeTestRule.onNodeWithText("既存問題からランダム出題").performClick()
        assertEquals(true, selectedExisting)
    }

    @Test
    fun startModePickerContent_disablesExistingWhenPoolIsEmpty() {
        composeTestRule.setContent {
            TopikMockTheme {
                StartModePickerContent(
                    title = "TOPIK II 模擬試験",
                    hasApiKey = false,
                    existingCount = 0,
                    onSelectNew = {},
                    onSelectExistingRandom = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.onNodeWithText("まだ保存済みの問題がありません（先に新規作成してください）").assertIsDisplayed()
        composeTestRule.onNodeWithText("0問").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_displaysLatestGoogleAiModels() {
        var previewClicked = false
        composeTestRule.setContent {
            TopikMockTheme {
                SettingsScreenContent(
                    uiState = SettingsUiState(),
                    onBack = {},
                    onApiKeyChange = {},
                    onTestConnection = {},
                    onSelectLlm = {},
                    onSelectTtsConversation = {},
                    onSelectTtsSingle = {},
                    onToggleSolver = {},
                    onSelectTargetScore = {},
                    onClearCache = {},
                    onSave = {},
                    onSendTestNotification = { previewClicked = true }
                )
            }
        }
        composeTestRule.onNodeWithText("gemini-4-hydrogen").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("gemini-3.5-flash-lite").performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodesWithText("gemini-3.8-flash-tts")[0].performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("テスト通知を送る").performScrollTo().performClick()
        assertEquals(true, previewClicked)
    }

    @Test
    fun settingsScreen_displaysOpenRouterModelsWhenSelected() {
        var selectedProvider: AiProvider? = null
        composeTestRule.setContent {
            TopikMockTheme {
                SettingsScreenContent(
                    uiState = SettingsUiState(
                        settings = AppSettings(modelConfig = AiModelConfig.defaultForProvider(AiProvider.OPEN_ROUTER))
                    ),
                    onBack = {},
                    onApiKeyChange = {},
                    onTestConnection = {},
                    onSelectLlm = {},
                    onSelectTtsConversation = {},
                    onSelectTtsSingle = {},
                    onToggleSolver = {},
                    onSelectTargetScore = {},
                    onClearCache = {},
                    onSave = {},
                    onSelectProvider = { selectedProvider = it }
                )
            }
        }
        composeTestRule.onNodeWithText("deepseek/deepseek-v4-flash-0731").performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodesWithText("qwen/qwen-audio-3.1-tts-flash")[0].performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodesWithText("hexgrad/kokoro-82m")[0].performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Google AI Studio").performScrollTo().performClick()
        assertEquals(AiProvider.GEMINI_DIRECT, selectedProvider)
    }

    @Test
    fun listeningScreen_displaysGraphicTableAndPrompt() {
        val conversationQuestion = ExamQuestion(
            questionId = "q11",
            setGroupId = "p3_1",
            section = ExamSection.LISTENING,
            unit = ExamUnit.UNIT_1,
            part = TopikPart.LISTENING_CONVERSATION,
            indexInUnit = 0,
            globalNumber = 11,
            level = TopikLevel.LEVEL_3,
            topic = "회의실",
            prompt = "두 사람은 어느 회의실을 예약하려고 합니까?",
            options = listOf("1회의실", "2회의실", "3회의실", "로비").mapIndexed { i, t ->
                QuestionOption(('A' + i).toString(), t)
            },
            correctIndex = 2,
            explanationJa = "解説",
            graphicTable = GraphicTableData(
                title = "회의실 현황",
                subtitle = "4층",
                headers = listOf("회의실", "좌석 수"),
                rows = listOf(listOf("3회의실", "12"))
            )
        )
        val session = ExamSessionState(
            sessionId = "s1",
            title = "TOPIK II",
            mode = ExamMode.MOCK_EXAM,
            examType = TopikExamType.TOPIK_II,
            createdAtEpochMs = 0L,
            updatedAtEpochMs = 0L,
            stage = ExamStage.LISTENING_U1,
            listeningUnit1 = listOf(conversationQuestion)
        )
        composeTestRule.setContent {
            TopikMockTheme {
                ListeningExamScreen(
                    session = session,
                    audioState = AudioPlaybackUiState(isPlaying = true, currentLabel = "듣기 · 会話文"),
                    onSelectAnswer = { _, _ -> },
                    onNextStep = {},
                    onPauseClick = {}
                )
            }
        }
        composeTestRule.onNodeWithText("회의실 현황").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("1. 두 사람은 어느 회의실을 예약하려고 합니까?")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun generationLoadingScreen_waitsForStartButtonWhenReady() {
        var started = false
        composeTestRule.setContent {
            TopikMockTheme {
                GenerationLoadingScreen(
                    progress = GenerationProgress("準備完了", "スタートボタンを押して開始してください", 100, readyForStart = true),
                    isReadyToStart = true,
                    errorMessage = null,
                    onStart = { started = true },
                    onRetry = {},
                    onCancel = {}
                )
            }
        }
        composeTestRule.onNodeWithText("テストの準備完了").assertIsDisplayed()
        composeTestRule.onNodeWithText("スタート").performClick()
        assertEquals(true, started)
    }

    @Test
    fun listeningScreen_shortPart_displaysFourPrintedOptionsAndRecordsSelection() {
        var selectedOption = -1
        val shortQuestion = ExamQuestion(
            questionId = "p1_1",
            setGroupId = "p1_1",
            section = ExamSection.LISTENING,
            unit = ExamUnit.UNIT_1,
            part = TopikPart.LISTENING_SHORT,
            indexInUnit = 0,
            globalNumber = 1,
            level = TopikLevel.LEVEL_1,
            topic = "사회",
            prompt = "이 글은 새로운 친환경 소재를 소개하고 있습니다.",
            options = listOf("A", "B", "C", "D").map { QuestionOption(it, "選択肢 $it の内容") },
            correctIndex = 2,
            explanationJa = "解説"
        )
        val session = ExamSessionState(
            sessionId = "s_p1",
            title = "듣기 단답",
            mode = ExamMode.PART_PRACTICE,
            examType = TopikExamType.TOPIK_I,
            createdAtEpochMs = 0L,
            updatedAtEpochMs = 0L,
            stage = ExamStage.LISTENING_U1,
            listeningUnit1 = listOf(shortQuestion)
        )
        composeTestRule.setContent {
            TopikMockTheme {
                ListeningExamScreen(
                    session = session,
                    audioState = AudioPlaybackUiState(isPlaying = true, currentLabel = "問題音声"),
                    onSelectAnswer = { _, idx -> selectedOption = idx },
                    onNextStep = {},
                    onPauseClick = {}
                )
            }
        }
        composeTestRule.onNodeWithText("1. 放送内容と一致する文を選びなさい").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("選択肢 C の内容").performScrollTo().performClick()
        assertEquals(2, selectedOption)
        assertEquals(0, composeTestRule.onAllNodesWithText("친환경 소재", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun readingAndResultScreens_displayTimerAndEstimatedScore() {
        val readingQuestion = ExamQuestion(
            questionId = "r1",
            setGroupId = "p5_1",
            section = ExamSection.READING,
            unit = ExamUnit.UNIT_1,
            part = TopikPart.READING_FILL,
            indexInUnit = 0,
            globalNumber = 46,
            level = TopikLevel.LEVEL_3,
            topic = "문법",
            prompt = "우리는 내일 ____ 회의를 합니다.",
            options = listOf("같이", "계속", "반드시", "똑같이").mapIndexed { i, t ->
                QuestionOption(('A' + i).toString(), t)
            },
            correctIndex = 0,
            explanationJa = "「같이」が自然。"
        )
        val readingSession = ExamSessionState(
            sessionId = "s2",
            title = "TOPIK II",
            mode = ExamMode.MOCK_EXAM,
            examType = TopikExamType.TOPIK_II,
            createdAtEpochMs = 0L,
            updatedAtEpochMs = 0L,
            stage = ExamStage.READING_U1,
            readingUnit1 = listOf(readingQuestion),
            readingRemainingSeconds = 1302
        )
        composeTestRule.setContent {
            TopikMockTheme {
                ReadingExamScreen(
                    session = readingSession,
                    showQuestionGrid = false,
                    onSelectAnswer = { _, _ -> },
                    onToggleEliminate = { _, _ -> },
                    onToggleFlag = {},
                    onMoveIndex = {},
                    onOpenGrid = {},
                    onCloseGrid = {},
                    onSubmitUnit = {},
                    onPauseClick = {}
                )
            }
        }
        composeTestRule.onNodeWithText("21:42").assertIsDisplayed()
        composeTestRule.onNodeWithText("우리는 내일 ____ 회의를 합니다.").assertIsDisplayed()
    }

    @Test
    fun resultScreen_displaysTotalScoreAndPartBreakdown() {
        val completed = ExamSessionState(
            sessionId = "s3",
            title = "TOPIK II",
            mode = ExamMode.MOCK_EXAM,
            examType = TopikExamType.TOPIK_II,
            createdAtEpochMs = 0L,
            updatedAtEpochMs = 0L,
            stage = ExamStage.COMPLETED,
            summary = EstimatedScoreSummary(
                totalScore = 205,
                listeningScore = 65,
                readingScore = 60,
                writingScore = 80,
                writingTaskScores = listOf(8, 8, 24, 40),
                writingTaskLabels = listOf("51番", "52番", "53番", "54番"),
                writingGraded = true,
                lUnit1Correct = 12,
                lUnit1Total = 16,
                lUnit2Correct = 14,
                lUnit2Total = 24,
                rUnit1Correct = 12,
                rUnit1Total = 20,
                rUnit2Correct = 12,
                rUnit2Total = 20,
                level = 5,
                partStats = listOf(PartAccuracyStat(TopikPart.LISTENING_SHORT, 6, 8)),
                examType = TopikExamType.TOPIK_II
            )
        )
        composeTestRule.setContent {
            TopikMockTheme {
                ExamResultScreen(session = completed, onOpenReview = {}, onGoHome = {})
            }
        }
        composeTestRule.onNodeWithText("推定総合スコア / 300").assertIsDisplayed()
        composeTestRule.onNodeWithText("205").assertIsDisplayed()
        composeTestRule.onNodeWithText("5급").assertIsDisplayed()
        composeTestRule.onNodeWithText("65 / 100").assertIsDisplayed()
        composeTestRule.onNodeWithText("60 / 100").assertIsDisplayed()
        composeTestRule.onNodeWithText("80 / 100").assertIsDisplayed()
    }
}
