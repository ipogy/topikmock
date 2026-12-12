package com.topikmock.topik.domain.engine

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
import com.topikmock.topik.domain.model.UserAnswerRecord
import com.topikmock.topik.domain.model.WritingGrade
import com.topikmock.topik.domain.model.WritingTask
import com.topikmock.topik.domain.model.WritingTaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TopikExamAndScoreTest {
    @Test
    fun topikI_blueprint_matchesPbtItemCounts() {
        val paper = TopikBlueprint.topikI
        assertEquals(30, paper.listeningQuestions)
        assertEquals(40, paper.readingQuestions)
        assertEquals(0, paper.writingQuestions)
        assertEquals(70, paper.totalQuestions)
        assertEquals(200, TopikExamType.TOPIK_I.maxTotalScore)
    }

    @Test
    fun topikII_blueprint_matchesPbtItemCounts() {
        val paper = TopikBlueprint.topikII
        assertEquals(50, paper.listeningQuestions)
        assertEquals(50, paper.readingQuestions)
        assertEquals(4, paper.writingQuestions)
        assertEquals(104, paper.totalQuestions)
        assertEquals(300, TopikExamType.TOPIK_II.maxTotalScore)
        assertEquals(50 * 60, TopikExamType.TOPIK_II.writingSeconds)
    }

    @Test
    fun partRanges_followOfficialNumbering() {
        assertEquals(1..20, TopikPart.LISTENING_SHORT.rangeFor(TopikExamType.TOPIK_II))
        assertEquals(41..50, TopikPart.LISTENING_SET.rangeFor(TopikExamType.TOPIK_II))
        assertEquals(31..50, TopikPart.READING_LONG.rangeFor(TopikExamType.TOPIK_II))
        assertEquals(51..51, TopikPart.WRITING_51.rangeFor(TopikExamType.TOPIK_II))
        assertTrue(TopikPart.WRITING_51.rangeFor(TopikExamType.TOPIK_I).isEmpty())
    }

    @Test
    fun scoreEngine_topikI_convertsAccuracyToHundredPoints() {
        val listening = (1..30).map { makeQuestion("l$it", TopikPart.LISTENING_SHORT, ExamSection.LISTENING) }
        val reading = (1..40).map { makeQuestion("r$it", TopikPart.READING_FILL, ExamSection.READING) }
        val answers = buildMap {
            listening.take(24).forEach { put(it.questionId, UserAnswerRecord(selectedIndex = 0)) }
            reading.take(28).forEach { put(it.questionId, UserAnswerRecord(selectedIndex = 0)) }
        }
        val session = baseSession(TopikExamType.TOPIK_I).copy(
            listeningUnit1 = listening,
            readingUnit1 = reading,
            answers = answers
        )

        val summary = TopikScoreEngine.computeSummary(session)

        assertEquals(80, summary.listeningScore)
        assertEquals(70, summary.readingScore)
        assertEquals(0, summary.writingScore)
        assertEquals(150, summary.totalScore)
        assertEquals(2, summary.level)
        assertFalse(summary.examType.hasWriting)
    }

    @Test
    fun scoreEngine_topikII_scoresTwoPointsPerObjectiveQuestion() {
        val listening = (1..50).map { makeQuestion("l$it", TopikPart.LISTENING_SHORT, ExamSection.LISTENING) }
        val reading = (1..50).map { makeQuestion("r$it", TopikPart.READING_FILL, ExamSection.READING) }
        val answers = buildMap {
            listening.take(25).forEach { put(it.questionId, UserAnswerRecord(selectedIndex = 0)) }
            reading.take(40).forEach { put(it.questionId, UserAnswerRecord(selectedIndex = 0)) }
        }
        val tasks = listOf(
            writingTask(51, WritingTaskType.SHORT_51, TopikPart.WRITING_51, 10),
            writingTask(52, WritingTaskType.SHORT_52, TopikPart.WRITING_52, 10),
            writingTask(53, WritingTaskType.EXPLANATORY_53, TopikPart.WRITING_53, 30),
            writingTask(54, WritingTaskType.ARGUMENTATIVE_54, TopikPart.WRITING_54, 50)
        )
        val grades = tasks.associate { it.taskId to WritingGrade(it.taskId, score = 100, feedbackJa = "良好") }
        val session = baseSession(TopikExamType.TOPIK_II).copy(
            listeningUnit1 = listening,
            readingUnit1 = reading,
            answers = answers,
            writingTasks = tasks,
            writingGrades = grades
        )

        val summary = TopikScoreEngine.computeSummary(session)

        assertEquals(50, summary.listeningScore)
        assertEquals(80, summary.readingScore)
        assertEquals(100, summary.writingScore)
        assertEquals(listOf(10, 10, 30, 50), summary.writingTaskScores)
        assertEquals(230, summary.totalScore)
        assertEquals(6, summary.level)
        assertTrue(summary.writingGraded)
    }

    @Test
    fun levelBoundaries_matchOfficialCutoffs() {
        assertEquals(1, TopikLevel.fromScore(TopikExamType.TOPIK_I, 80)?.level)
        assertEquals(1, TopikLevel.fromScore(TopikExamType.TOPIK_I, 139)?.level)
        assertEquals(2, TopikLevel.fromScore(TopikExamType.TOPIK_I, 140)?.level)
        assertEquals(null, TopikLevel.fromScore(TopikExamType.TOPIK_I, 79))
        assertEquals(3, TopikLevel.fromScore(TopikExamType.TOPIK_II, 120)?.level)
        assertEquals(4, TopikLevel.fromScore(TopikExamType.TOPIK_II, 150)?.level)
        assertEquals(5, TopikLevel.fromScore(TopikExamType.TOPIK_II, 190)?.level)
        assertEquals(6, TopikLevel.fromScore(TopikExamType.TOPIK_II, 230)?.level)
    }

    private fun writingTask(number: Int, type: WritingTaskType, part: TopikPart, maxScore: Int): WritingTask =
        WritingTask(
            taskId = "w$number",
            number = number,
            type = type,
            part = part,
            promptKo = "문제 $number",
            promptJa = "問題 $number",
            minChars = 10,
            maxChars = 700,
            maxScore = maxScore
        )

    private fun baseSession(type: TopikExamType): ExamSessionState = ExamSessionState(
        sessionId = "session",
        title = "TOPIK",
        mode = ExamMode.MOCK_EXAM,
        examType = type,
        createdAtEpochMs = 0L,
        updatedAtEpochMs = 0L,
        stage = ExamStage.COMPLETED,
        targetLevel = if (type == TopikExamType.TOPIK_I) TopikLevel.LEVEL_2 else TopikLevel.LEVEL_4
    )

    private fun makeQuestion(id: String, part: TopikPart, section: ExamSection): ExamQuestion = ExamQuestion(
        questionId = id,
        setGroupId = id,
        section = section,
        unit = ExamUnit.UNIT_1,
        part = part,
        indexInUnit = 0,
        globalNumber = 1,
        level = TopikLevel.LEVEL_3,
        topic = "일상",
        prompt = "질문",
        options = listOf("A", "B", "C", "D").map { QuestionOption(it, "選択肢 $it") },
        correctIndex = 0,
        explanationJa = "解説"
    )
}
