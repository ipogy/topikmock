package com.topikmock.topik.domain.engine

import com.topikmock.topik.domain.model.EstimatedScoreSummary
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.PartAccuracyStat
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.domain.model.UserAnswerRecord
import com.topikmock.topik.domain.model.WritingGrade

/**
 * TOPIK PBT の推定採点。
 *
 * 聴解・読解は各100点満点。TOPIK II は各問2点、TOPIK I は正答率を100点に換算する。
 * 書き取りは各設問の配点（10/10/30/50）に AI 採点の割合を掛けて合算する。
 */
object TopikScoreEngine {
    private const val MAX_SECTION_SCORE = 100
    private const val SCORE_SCALE = 100.0
    private const val TOPIK_II_POINTS_PER_QUESTION = 2

    fun countCorrect(questions: List<ExamQuestion>, answers: Map<String, UserAnswerRecord>): Int =
        questions.count { q -> answers[q.questionId]?.selectedIndex == q.correctIndex }

    fun computeSummary(session: ExamSessionState): EstimatedScoreSummary {
        val type = session.examType
        val l1Correct = countCorrect(session.listeningUnit1, session.answers)
        val l2Correct = countCorrect(session.listeningUnit2, session.answers)
        val r1Correct = countCorrect(session.readingUnit1, session.answers)
        val r2Correct = countCorrect(session.readingUnit2, session.answers)

        val listeningScore = objectiveSectionScore(
            correct = l1Correct + l2Correct,
            total = session.listeningUnit1.size + session.listeningUnit2.size,
            type = type
        )
        val readingScore = objectiveSectionScore(
            correct = r1Correct + r2Correct,
            total = session.readingUnit1.size + session.readingUnit2.size,
            type = type
        )
        val writingScore = writingSectionScore(session)
        val total = (listeningScore + readingScore + writingScore)
            .coerceIn(0, type.maxTotalScore)

        val allQuestions = session.allQuestions()
        val partStats = TopikPart.entries.mapNotNull { part ->
            val partQuestions = allQuestions.filter { it.part == part }
            if (partQuestions.isEmpty()) {
                null
            } else {
                PartAccuracyStat(
                    part = part,
                    correctCount = countCorrect(partQuestions, session.answers),
                    totalCount = partQuestions.size
                )
            }
        }

        return EstimatedScoreSummary(
            totalScore = total,
            listeningScore = listeningScore,
            readingScore = readingScore,
            writingScore = writingScore,
            writingTaskScores = session.writingTasks.map { task ->
                val grade = session.writingGrades[task.taskId] ?: return@map 0
                val ratio = grade.score.coerceIn(0, MAX_SECTION_SCORE) / SCORE_SCALE
                (ratio * task.maxScore).toInt().coerceIn(0, task.maxScore)
            },
            writingTaskLabels = session.writingTasks.map { "${it.number}番" },
            writingTaskMaxScores = session.writingTasks.map { it.maxScore },
            writingGraded = session.writingTasks.isNotEmpty() &&
                session.writingGrades.size >= session.writingTasks.size,
            writingFeedbackJa = session.writingTasks.mapNotNull { session.writingGrades[it.taskId]?.feedbackJa },
            lUnit1Correct = l1Correct,
            lUnit1Total = session.listeningUnit1.size,
            lUnit2Correct = l2Correct,
            lUnit2Total = session.listeningUnit2.size,
            rUnit1Correct = r1Correct,
            rUnit1Total = session.readingUnit1.size,
            rUnit2Correct = r2Correct,
            rUnit2Total = session.readingUnit2.size,
            level = TopikLevel.fromScore(type, total)?.level ?: 0,
            partStats = partStats,
            examType = type
        )
    }

    /** 聴解・読解を各100点満点に換算する。 */
    fun objectiveSectionScore(correct: Int, total: Int, type: TopikExamType): Int {
        val rawScore = when {
            total <= 0 -> 0
            type == TopikExamType.TOPIK_II -> correct * TOPIK_II_POINTS_PER_QUESTION
            else -> (((correct.toDouble() / total.toDouble()).coerceIn(0.0, 1.0)) * SCORE_SCALE).toInt()
        }
        return rawScore.coerceIn(0, MAX_SECTION_SCORE)
    }

    /** 書き取りの AI 採点を配点に換算して合算する。 */
    fun writingSectionScore(session: ExamSessionState): Int {
        if (!session.examType.hasWriting) return 0
        return session.writingTasks.sumOf { task ->
            val grade: WritingGrade = session.writingGrades[task.taskId] ?: return@sumOf 0
            val ratio = grade.score.coerceIn(0, MAX_SECTION_SCORE) / SCORE_SCALE
            (ratio * task.maxScore).toInt().coerceIn(0, task.maxScore)
        }.coerceIn(0, MAX_SECTION_SCORE)
    }
}
