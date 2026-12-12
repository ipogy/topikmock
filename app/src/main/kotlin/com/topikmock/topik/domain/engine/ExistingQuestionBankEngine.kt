package com.topikmock.topik.domain.engine

import com.topikmock.topik.domain.model.ExamMode
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import java.io.File
import java.util.UUID
import kotlin.random.Random

/** 過去に生成した問題から再利用できる問題の集計。 */
data class ExistingPoolSummary(val totalQuestions: Int = 0, val countByPart: Map<TopikPart, Int> = emptyMap()) {
    fun countForPart(part: TopikPart): Int = countByPart[part] ?: 0
}

/**
 * 既存の生成済み問題を [ExamQuestion.setGroupId] 単位で重複排除し、
 * 無料のランダム演習や模試を組み立てる。
 */
object ExistingQuestionBankEngine {
    /** 聴解音声キャッシュがディスク上に存在するか。 */
    fun hasAudioFilesOnDisk(question: ExamQuestion): Boolean {
        val spec = question.audioSpec
        val paths = if (spec == null) {
            emptyList()
        } else {
            (listOfNotNull(spec.mainAudioPath) + spec.optionAudioPaths + spec.segmentAudioPaths)
                .filter { it.isNotBlank() }
        }
        return question.section != ExamSection.LISTENING || (paths.isNotEmpty() && paths.all { File(it).exists() })
    }

    fun summarizePool(
        sessions: List<ExamSessionState>,
        questionValidator: (ExamQuestion) -> Boolean = { true }
    ): ExistingPoolSummary {
        val groupedByPart = collectUniqueGroupsByPart(sessions, questionValidator)
        val counts = TopikPart.entries.associateWith { part ->
            groupedByPart[part].orEmpty().sumOf { it.size }
        }
        return ExistingPoolSummary(
            totalQuestions = counts.values.sum(),
            countByPart = counts
        )
    }

    fun buildRandomPartPracticeSession(
        part: TopikPart,
        examType: TopikExamType,
        targetLevel: TopikLevel,
        sessions: List<ExamSessionState>,
        nowMs: Long,
        sessionId: String = UUID.randomUUID().toString(),
        questionValidator: (ExamQuestion) -> Boolean = { true },
        random: Random = Random.Default
    ): ExamSessionState? {
        val groups = collectUniqueGroupsByPart(sessions, questionValidator)[part].orEmpty()
        val blueprint = TopikBlueprint.partPractice(part, examType) ?: return null
        val selected = takeGroupsUpToLimit(prioritizeAndShuffle(groups, random), blueprint.totalQuestions)
            .flatten()
            .let { renumberUnitQuestions(it, ExamUnit.UNIT_1, startGlobalNumber = 1) }
        val isReading = part.section == ExamSection.READING
        return selected.takeIf { it.isNotEmpty() }?.let { picked ->
            ExamSessionState(
                sessionId = sessionId,
                title = "${part.labelJa}・既存問題ランダム",
                mode = ExamMode.PART_PRACTICE,
                examType = examType,
                createdAtEpochMs = nowMs,
                updatedAtEpochMs = nowMs,
                stage = ExamStage.GENERATING_L_U1,
                practicePart = part,
                targetLevel = targetLevel,
                listeningUnit1 = if (isReading) emptyList() else picked,
                readingUnit1 = if (isReading) picked else emptyList(),
                readingRemainingSeconds = if (isReading) blueprint.timeLimitSeconds else 0,
                useExistingPoolOnly = true
            )
        }
    }

    fun buildRandomMockSession(
        examType: TopikExamType,
        targetLevel: TopikLevel,
        sessions: List<ExamSessionState>,
        nowMs: Long,
        sessionId: String = UUID.randomUUID().toString(),
        questionValidator: (ExamQuestion) -> Boolean = { true },
        random: Random = Random.Default
    ): ExamSessionState? {
        val paper = TopikBlueprint.forType(examType)
        val pools = collectUniqueGroupsByPart(sessions, questionValidator)
            .mapValues { (_, groups) -> prioritizeAndShuffle(groups, random).toMutableList() }
        val l1Raw = drainForBlueprint(paper.listeningUnit1, pools)
        val l2Raw = drainForBlueprint(paper.listeningUnit2, pools)
        val r1Raw = drainForBlueprint(paper.readingUnit1, pools)
        val r2Raw = drainForBlueprint(paper.readingUnit2, pools)
        if (listOf(l1Raw, l2Raw, r1Raw, r2Raw).all { it.isEmpty() }) return null

        val l1 = renumberUnitQuestions(l1Raw, ExamUnit.UNIT_1, startGlobalNumber = 1)
        val l2 = renumberUnitQuestions(l2Raw, ExamUnit.UNIT_2, startGlobalNumber = l1.size + 1)
        val r1 = renumberUnitQuestions(r1Raw, ExamUnit.UNIT_1, startGlobalNumber = l1.size + l2.size + 1)
        val r2 = renumberUnitQuestions(r2Raw, ExamUnit.UNIT_2, startGlobalNumber = l1.size + l2.size + r1.size + 1)
        return ExamSessionState(
            sessionId = sessionId,
            title = "${examType.label} 模擬試験（既存問題ランダム）",
            mode = ExamMode.MOCK_EXAM,
            examType = examType,
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs,
            stage = ExamStage.GENERATING_L_U1,
            targetLevel = targetLevel,
            listeningUnit1 = l1,
            listeningUnit2 = l2,
            readingUnit1 = r1,
            readingUnit2 = r2,
            readingRemainingSeconds = if (r1.isNotEmpty()) paper.readingUnit1.timeLimitSeconds else 0,
            useExistingPoolOnly = true
        )
    }

    private fun collectUniqueGroupsByPart(
        sessions: List<ExamSessionState>,
        questionValidator: (ExamQuestion) -> Boolean
    ): Map<TopikPart, List<List<ExamQuestion>>> {
        val uniqueGroups = LinkedHashMap<String, List<ExamQuestion>>()
        sessions.forEach { session ->
            val groups = session.allQuestions().groupBy { "${it.part.name}_${it.setGroupId}" }.values
            groups.forEach { group ->
                if (group.isNotEmpty() && group.all(questionValidator)) {
                    val key = groupFingerprint(group)
                    val existing = uniqueGroups[key]
                    val existingHasAudio = existing?.all(::hasAudioFilesOnDisk) == true
                    if (existing == null || (!existingHasAudio && group.all(::hasAudioFilesOnDisk))) {
                        uniqueGroups[key] = group
                    }
                }
            }
        }
        return uniqueGroups.values.groupBy { it.first().part }
    }

    private fun prioritizeAndShuffle(groups: List<List<ExamQuestion>>, random: Random): List<List<ExamQuestion>> {
        val withAudio = groups.filter { it.all(::hasAudioFilesOnDisk) }.shuffled(random)
        val withoutAudio = groups.filterNot { it.all(::hasAudioFilesOnDisk) }.shuffled(random)
        return withAudio + withoutAudio
    }

    private fun drainForBlueprint(
        blueprint: UnitBlueprint,
        pools: Map<TopikPart, MutableList<List<ExamQuestion>>>
    ): List<ExamQuestion> {
        val result = mutableListOf<ExamQuestion>()
        blueprint.parts.forEach { spec ->
            val pool = pools[spec.part] ?: return@forEach
            val picked = takeGroupsUpToLimit(pool, spec.totalQuestions)
            pool.removeAll(picked.toSet())
            result += picked.flatten()
        }
        return result
    }

    private fun takeGroupsUpToLimit(groups: List<List<ExamQuestion>>, maxQuestions: Int): List<List<ExamQuestion>> {
        val picked = mutableListOf<List<ExamQuestion>>()
        var count = 0
        for (group in groups) {
            if (count == 0 || count + group.size <= maxQuestions) {
                picked += group
                count += group.size
            }
            if (count >= maxQuestions) break
        }
        return picked
    }

    private fun renumberUnitQuestions(
        questions: List<ExamQuestion>,
        unit: ExamUnit,
        startGlobalNumber: Int
    ): List<ExamQuestion> {
        val groupIdMap = mutableMapOf<String, String>()
        return questions.mapIndexed { idx, q ->
            val oldGroupKey = "${q.part.name}_${q.setGroupId}"
            val freshGroupId = groupIdMap.getOrPut(oldGroupKey) { "pool_${q.part.ordinal}_${UUID.randomUUID()}" }
            q.copy(
                questionId = "pool_q_${UUID.randomUUID()}",
                setGroupId = freshGroupId,
                unit = unit,
                indexInUnit = idx,
                globalNumber = startGlobalNumber + idx
            )
        }
    }

    private fun groupFingerprint(group: List<ExamQuestion>): String {
        val head = group.first()
        val turnsSig = head.listeningTurns.joinToString("|") { it.text.trim() }
        val qsSig = group.joinToString("||") { q ->
            val opts = q.options.joinToString("/") { it.text.trim() }
            "${q.prompt.trim()}::$opts"
        }
        return "${head.part.name}#$turnsSig#$qsSig"
    }
}
