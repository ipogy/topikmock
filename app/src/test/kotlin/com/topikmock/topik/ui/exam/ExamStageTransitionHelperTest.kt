package com.topikmock.topik.ui.exam

import com.topikmock.topik.domain.model.ExamMode
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.QuestionOption
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import org.junit.Assert.assertEquals
import org.junit.Test

class ExamStageTransitionHelperTest {
    @Test
    fun resolveResumeAction_existingListeningPoolWaitsInsteadOfRegenerating() {
        val session = baseSession(
            mode = ExamMode.MOCK_EXAM,
            stage = ExamStage.GENERATING_L_U1,
            listeningUnit1 = listOf(question(TopikPart.LISTENING_CONVERSATION))
        ).copy(useExistingPoolOnly = true)

        val action = ExamStageTransitionHelper.resolveResumeAction(session)

        assertEquals(
            ExamStageTransitionHelper.ResumeAction.WaitForStart(
                targetStage = ExamStage.LISTENING_U1,
                title = "テストの準備完了",
                prefetchUnit2 = false
            ),
            action
        )
    }

    @Test
    fun resolveResumeAction_existingReadingOnlyPoolWaitsForReadingStart() {
        val session = baseSession(
            mode = ExamMode.MOCK_EXAM,
            stage = ExamStage.GENERATING_L_U1,
            readingUnit1 = listOf(question(TopikPart.READING_FILL))
        ).copy(useExistingPoolOnly = true)

        val action = ExamStageTransitionHelper.resolveResumeAction(session)

        assertEquals(
            ExamStageTransitionHelper.ResumeAction.WaitForStart(
                targetStage = ExamStage.READING_U1,
                title = "テストの準備完了",
                prefetchUnit2 = null
            ),
            action
        )
    }

    @Test
    fun resolveResumeAction_existingListeningUnit2WaitsForUnit2Start() {
        val session = baseSession(
            mode = ExamMode.MOCK_EXAM,
            stage = ExamStage.GENERATING_L_U2,
            listeningUnit2 = listOf(question(TopikPart.LISTENING_MONOLOGUE))
        ).copy(useExistingPoolOnly = true)

        val action = ExamStageTransitionHelper.resolveResumeAction(session)

        assertEquals(
            ExamStageTransitionHelper.ResumeAction.WaitForStart(
                targetStage = ExamStage.LISTENING_U2,
                title = "後半の準備完了",
                prefetchUnit2 = true
            ),
            action
        )
    }

    @Test
    fun buildStartedUnitSession_keepsPracticeReadingLimit() {
        val session = baseSession(
            mode = ExamMode.PART_PRACTICE,
            stage = ExamStage.GENERATING_L_U1,
            readingUnit1 = listOf(question(TopikPart.READING_FILL))
        ).copy(practicePart = TopikPart.READING_FILL, readingRemainingSeconds = 300)

        val started = ExamStageTransitionHelper.buildStartedUnitSession(
            session = session,
            targetStage = ExamStage.READING_U1,
            nowMs = 42L
        )

        assertEquals(ExamStage.READING_U1, started.stage)
        assertEquals(300, started.readingRemainingSeconds)
        assertEquals(42L, started.updatedAtEpochMs)
    }

    private fun baseSession(
        mode: ExamMode,
        stage: ExamStage,
        listeningUnit1: List<ExamQuestion> = emptyList(),
        listeningUnit2: List<ExamQuestion> = emptyList(),
        readingUnit1: List<ExamQuestion> = emptyList()
    ): ExamSessionState = ExamSessionState(
        sessionId = "session",
        title = "test",
        mode = mode,
        examType = TopikExamType.TOPIK_II,
        createdAtEpochMs = 0L,
        updatedAtEpochMs = 0L,
        stage = stage,
        listeningUnit1 = listeningUnit1,
        listeningUnit2 = listeningUnit2,
        readingUnit1 = readingUnit1
    )

    private fun question(part: TopikPart): ExamQuestion = ExamQuestion(
        questionId = "q_${part.name}",
        setGroupId = "group_${part.name}",
        section = part.section,
        unit = ExamUnit.UNIT_1,
        part = part,
        indexInUnit = 0,
        globalNumber = 1,
        level = TopikLevel.LEVEL_3,
        topic = "Office",
        prompt = "Sample prompt",
        options = listOf("A", "B", "C", "D").map { QuestionOption(it, "Choice $it") },
        correctIndex = 0,
        explanationJa = "解説"
    )
}
