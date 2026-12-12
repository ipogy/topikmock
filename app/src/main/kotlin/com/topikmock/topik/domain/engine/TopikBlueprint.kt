package com.topikmock.topik.domain.engine

import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikPart

/** 読解の資料セット（資料数と設問数）。 */
data class PassageSetSpec(val passageCount: Int, val questionCount: Int) {
    val passageSetType: String
        get() = when (passageCount) {
            1 -> "SINGLE"
            2 -> "DOUBLE"
            else -> "TRIPLE"
        }
}

/** 1つの大問をどのくらいのまとまりで生成するか。 */
data class PartSpec(
    val part: TopikPart,
    val questionCount: Int = 0,
    val setCount: Int = 0,
    val questionsPerSet: Int = 0
) {
    val totalQuestions: Int
        get() = if (setCount > 0) setCount * questionsPerSet else questionCount

    val isSet: Boolean
        get() = setCount > 0
}

/** 生成チャンク1つ分の構成。 */
data class UnitBlueprint(
    val section: ExamSection,
    val unit: ExamUnit,
    val timeLimitSeconds: Int,
    val parts: List<PartSpec>
) {
    val totalQuestions: Int
        get() = parts.sumOf { it.totalQuestions }
}

/** 1回の模試全体の構成。 */
data class ExamBlueprint(
    val examType: TopikExamType,
    val listeningUnit1: UnitBlueprint,
    val listeningUnit2: UnitBlueprint,
    val readingUnit1: UnitBlueprint,
    val readingUnit2: UnitBlueprint
) {
    val listeningQuestions: Int
        get() = listeningUnit1.totalQuestions + listeningUnit2.totalQuestions

    val readingQuestions: Int
        get() = readingUnit1.totalQuestions + readingUnit2.totalQuestions

    val writingQuestions: Int
        get() = examType.writingCount

    val totalQuestions: Int
        get() = listeningQuestions + readingQuestions + writingQuestions

    val writingSeconds: Int
        get() = examType.writingSeconds
}

/** TOPIK PBT の公式構成に合わせた Blueprint。 */
object TopikBlueprint {
    const val PART_PRACTICE_SECONDS = 10 * 60
    private const val MAX_SHORT_PRACTICE = 10
    private const val MAX_READING_PRACTICE = 3
    private const val MAX_FILL_PRACTICE = 6

    fun forType(type: TopikExamType): ExamBlueprint = when (type) {
        TopikExamType.TOPIK_I -> topikI
        TopikExamType.TOPIK_II -> topikII
    }

    /** TOPIK I: 듣기30（40分）＋읽기40（60分）。 */
    val topikI: ExamBlueprint = ExamBlueprint(
        examType = TopikExamType.TOPIK_I,
        listeningUnit1 = UnitBlueprint(
            section = ExamSection.LISTENING,
            unit = ExamUnit.UNIT_1,
            timeLimitSeconds = 0,
            parts = listOf(
                PartSpec(TopikPart.LISTENING_SHORT, questionCount = 14),
                PartSpec(TopikPart.LISTENING_CONVERSATION, setCount = 2, questionsPerSet = 2)
            )
        ),
        listeningUnit2 = UnitBlueprint(
            section = ExamSection.LISTENING,
            unit = ExamUnit.UNIT_2,
            timeLimitSeconds = 0,
            parts = listOf(
                PartSpec(TopikPart.LISTENING_CONVERSATION, setCount = 3, questionsPerSet = 2),
                PartSpec(TopikPart.LISTENING_MONOLOGUE, setCount = 2, questionsPerSet = 3)
            )
        ),
        readingUnit1 = UnitBlueprint(
            section = ExamSection.READING,
            unit = ExamUnit.UNIT_1,
            timeLimitSeconds = 30 * 60,
            parts = listOf(
                PartSpec(TopikPart.READING_SHORT, questionCount = 3),
                PartSpec(TopikPart.READING_FILL, questionCount = 6),
                PartSpec(TopikPart.READING_NOTICE, setCount = 3, questionsPerSet = 2),
                PartSpec(TopikPart.READING_MAIN_IDEA, questionCount = 3)
            )
        ),
        readingUnit2 = UnitBlueprint(
            section = ExamSection.READING,
            unit = ExamUnit.UNIT_2,
            timeLimitSeconds = 30 * 60,
            parts = listOf(
                PartSpec(TopikPart.READING_PASSAGE, setCount = 4, questionsPerSet = 2),
                PartSpec(TopikPart.READING_ORDER, setCount = 2, questionsPerSet = 1),
                PartSpec(TopikPart.READING_LONG, setCount = 3, questionsPerSet = 4)
            )
        )
    )

    /** TOPIK II: 듣기50（60分）＋쓰기4（50分）＋읽기50（70分）。 */
    val topikII: ExamBlueprint = ExamBlueprint(
        examType = TopikExamType.TOPIK_II,
        listeningUnit1 = UnitBlueprint(
            section = ExamSection.LISTENING,
            unit = ExamUnit.UNIT_1,
            timeLimitSeconds = 0,
            parts = listOf(
                PartSpec(TopikPart.LISTENING_SHORT, questionCount = 20),
                PartSpec(TopikPart.LISTENING_CONVERSATION, setCount = 1, questionsPerSet = 5)
            )
        ),
        listeningUnit2 = UnitBlueprint(
            section = ExamSection.LISTENING,
            unit = ExamUnit.UNIT_2,
            timeLimitSeconds = 0,
            parts = listOf(
                PartSpec(TopikPart.LISTENING_CONVERSATION, setCount = 1, questionsPerSet = 5),
                PartSpec(TopikPart.LISTENING_MONOLOGUE, setCount = 2, questionsPerSet = 5),
                PartSpec(TopikPart.LISTENING_SET, setCount = 2, questionsPerSet = 5)
            )
        ),
        readingUnit1 = UnitBlueprint(
            section = ExamSection.READING,
            unit = ExamUnit.UNIT_1,
            timeLimitSeconds = 35 * 60,
            parts = listOf(
                PartSpec(TopikPart.READING_FILL, questionCount = 12),
                PartSpec(TopikPart.READING_ORDER, setCount = 6, questionsPerSet = 1),
                PartSpec(TopikPart.READING_PASSAGE, setCount = 6, questionsPerSet = 2)
            )
        ),
        readingUnit2 = UnitBlueprint(
            section = ExamSection.READING,
            unit = ExamUnit.UNIT_2,
            timeLimitSeconds = 35 * 60,
            parts = listOf(
                PartSpec(TopikPart.READING_LONG, setCount = 5, questionsPerSet = 4)
            )
        )
    )

    /** 大問別のミニ練習。書き取りは専用画面で扱うため null を返す。 */
    fun partPractice(part: TopikPart, type: TopikExamType): UnitBlueprint? {
        val spec = practiceSpec(part, part.rangeFor(type).count()) ?: return null
        return UnitBlueprint(
            section = part.section,
            unit = ExamUnit.UNIT_1,
            timeLimitSeconds = PART_PRACTICE_SECONDS,
            parts = listOf(spec)
        )
    }

    private fun practiceSpec(part: TopikPart, maxCount: Int): PartSpec? {
        if (part.section == ExamSection.WRITING || maxCount == 0) return null
        return when (part) {
            TopikPart.LISTENING_SHORT ->
                PartSpec(part, questionCount = minOf(maxCount, MAX_SHORT_PRACTICE))
            TopikPart.LISTENING_CONVERSATION -> PartSpec(part, setCount = 1, questionsPerSet = 3)
            TopikPart.LISTENING_MONOLOGUE -> PartSpec(part, setCount = 1, questionsPerSet = 3)
            TopikPart.LISTENING_SET -> PartSpec(part, setCount = 1, questionsPerSet = 5)
            TopikPart.READING_SHORT, TopikPart.READING_MAIN_IDEA ->
                PartSpec(part, questionCount = minOf(maxCount, MAX_READING_PRACTICE))
            TopikPart.READING_FILL ->
                PartSpec(part, questionCount = minOf(maxCount, MAX_FILL_PRACTICE))
            TopikPart.READING_NOTICE, TopikPart.READING_PASSAGE ->
                PartSpec(part, setCount = 1, questionsPerSet = 2)
            TopikPart.READING_ORDER -> PartSpec(part, setCount = 1, questionsPerSet = 1)
            TopikPart.READING_LONG -> PartSpec(part, setCount = 1, questionsPerSet = 4)
            else -> null
        }
    }
}
