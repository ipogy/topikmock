package com.topikmock.topik.domain.engine

import com.topikmock.topik.domain.model.ExamMode
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.QuestionOption
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExistingQuestionBankEngineTest {
    @Test
    fun summarizePool_deduplicatesIdenticalGroupsAcrossSessions() {
        val q1 = makeQuestion("p5_1", TopikPart.READING_FILL, "Prompt 1")
        val q2 = makeQuestion("p5_2", TopikPart.READING_FILL, "Prompt 2")
        val s1 = makeSession("s1", readingU1 = listOf(q1, q2))
        val s2 = makeSession("s2", readingU1 = listOf(q1.copy(questionId = "dup_1"), q2.copy(questionId = "dup_2")))

        val summary = ExistingQuestionBankEngine.summarizePool(listOf(s1, s2), questionValidator = { true })

        assertEquals(2, summary.totalQuestions)
        assertEquals(2, summary.countForPart(TopikPart.READING_FILL))
    }

    @Test
    fun buildRandomPartPractice_preservesSetGroupAndMarksOfflinePool() {
        val setA = (1..5).map { idx ->
            makeQuestion("setA", TopikPart.LISTENING_SET, "Set A Q$idx")
        }
        val setB = (1..5).map { idx ->
            makeQuestion("setB", TopikPart.LISTENING_SET, "Set B Q$idx")
        }
        val session = makeSession("s1", listeningU1 = setA + setB)

        val built = ExistingQuestionBankEngine.buildRandomPartPracticeSession(
            part = TopikPart.LISTENING_SET,
            examType = TopikExamType.TOPIK_II,
            targetLevel = TopikLevel.LEVEL_4,
            sessions = listOf(session),
            nowMs = 1000L,
            questionValidator = { true },
            random = Random(42)
        )

        assertNotNull(built)
        val nonNull = built!!
        assertTrue(nonNull.useExistingPoolOnly)
        assertEquals(ExamStage.GENERATING_L_U1, nonNull.stage)
        assertEquals(5, nonNull.listeningUnit1.size)
        assertEquals(1, nonNull.listeningUnit1.groupBy { it.setGroupId }.size)
    }

    @Test
    fun buildRandomPartPractice_returnsNullWhenPoolEmpty() {
        val built = ExistingQuestionBankEngine.buildRandomPartPracticeSession(
            part = TopikPart.LISTENING_CONVERSATION,
            examType = TopikExamType.TOPIK_II,
            targetLevel = TopikLevel.LEVEL_4,
            sessions = emptyList(),
            nowMs = 1000L,
            questionValidator = { true }
        )
        assertNull(built)
    }

    @Test
    fun buildRandomMock_allocatesUniqueGroupsWithoutOverlapBetweenUnits() {
        val fillQuestions = (1..10).map { idx ->
            makeQuestion("fill_${(idx - 1) / 2}", TopikPart.READING_FILL, "Fill Q$idx")
        }
        val longQuestions = (1..12).map { idx ->
            makeQuestion("long_${(idx - 1) / 4}", TopikPart.READING_LONG, "Long Q$idx")
        }
        val session = makeSession("s_all", readingU1 = fillQuestions + longQuestions)

        val built = ExistingQuestionBankEngine.buildRandomMockSession(
            examType = TopikExamType.TOPIK_I,
            targetLevel = TopikLevel.LEVEL_2,
            sessions = listOf(session),
            nowMs = 2000L,
            questionValidator = { true },
            random = Random(7)
        )

        assertNotNull(built)
        val nonNull = built!!
        assertTrue(nonNull.useExistingPoolOnly)
        assertTrue(nonNull.readingUnit1.isNotEmpty())
        assertTrue(nonNull.readingUnit2.isNotEmpty())
        assertTrue(nonNull.readingUnit1.all { it.part == TopikPart.READING_FILL })
        assertTrue(nonNull.readingUnit2.all { it.part == TopikPart.READING_LONG })
        val u1Prompts = nonNull.readingUnit1.map { it.prompt }.toSet()
        val u2Prompts = nonNull.readingUnit2.map { it.prompt }.toSet()
        assertTrue(u1Prompts.intersect(u2Prompts).isEmpty())
    }

    @Test
    fun hasAudioFilesOnDisk_rejectsListeningQuestionsWithoutCachedAudio() {
        val noAudioQ = makeQuestion("l1_a", TopikPart.LISTENING_SHORT, "Audio A")

        assertEquals(false, ExistingQuestionBankEngine.hasAudioFilesOnDisk(noAudioQ))
        assertTrue(ExistingQuestionBankEngine.hasAudioFilesOnDisk(makeReading("r1_a")))
    }

    private fun makeReading(groupId: String): ExamQuestion = ExamQuestion(
        questionId = "q_$groupId",
        setGroupId = groupId,
        section = TopikPart.READING_FILL.section,
        unit = ExamUnit.UNIT_1,
        part = TopikPart.READING_FILL,
        indexInUnit = 0,
        globalNumber = 1,
        level = TopikLevel.LEVEL_3,
        topic = "Office",
        prompt = "Reading $groupId",
        options = listOf("A", "B", "C", "D").map { QuestionOption(it, "Choice $it") },
        correctIndex = 0,
        explanationJa = "解説"
    )

    private fun makeQuestion(groupId: String, part: TopikPart, prompt: String): ExamQuestion = ExamQuestion(
        questionId = "q_${groupId}_$prompt",
        setGroupId = groupId,
        section = part.section,
        unit = ExamUnit.UNIT_1,
        part = part,
        indexInUnit = 0,
        globalNumber = 1,
        level = TopikLevel.LEVEL_3,
        topic = "Office",
        prompt = prompt,
        options = listOf("A", "B", "C", "D").map { QuestionOption(it, "Choice $it for $prompt") },
        correctIndex = 0,
        explanationJa = "解説"
    )

    private fun makeSession(
        id: String,
        listeningU1: List<ExamQuestion> = emptyList(),
        readingU1: List<ExamQuestion> = emptyList()
    ): ExamSessionState = ExamSessionState(
        sessionId = id,
        title = "Mock $id",
        mode = ExamMode.MOCK_EXAM,
        examType = TopikExamType.TOPIK_II,
        createdAtEpochMs = 0L,
        updatedAtEpochMs = 0L,
        stage = ExamStage.COMPLETED,
        listeningUnit1 = listeningU1,
        readingUnit1 = readingU1
    )
}
