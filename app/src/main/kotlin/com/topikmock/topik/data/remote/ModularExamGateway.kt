package com.topikmock.topik.data.remote

import com.topikmock.topik.data.remote.gemini.GeminiJsonSchemas
import com.topikmock.topik.data.remote.gemini.GeminiPartQuestionGenerator
import com.topikmock.topik.data.remote.gemini.GeminiPromptFactory
import com.topikmock.topik.data.remote.gemini.GeminiRestClient
import com.topikmock.topik.data.remote.gemini.GeminiStructuredRunner
import com.topikmock.topik.data.security.SettingsRepository
import com.topikmock.topik.domain.engine.PartSpec
import com.topikmock.topik.domain.engine.PassageSetSpec
import com.topikmock.topik.domain.engine.QuestionValidator
import com.topikmock.topik.domain.engine.TopicDiversityEngine
import com.topikmock.topik.domain.engine.UnitBlueprint
import com.topikmock.topik.domain.gateway.AiModelConfig
import com.topikmock.topik.domain.gateway.ConnectionCheckResult
import com.topikmock.topik.domain.gateway.ExamGenerationGateway
import com.topikmock.topik.domain.gateway.GenerationProgress
import com.topikmock.topik.domain.gateway.RemoteModelDescriptor
import com.topikmock.topik.domain.gateway.StructuredLlmClient
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.domain.model.WritingGrade
import com.topikmock.topik.domain.model.WritingGradeResponseDto
import com.topikmock.topik.domain.model.WritingTask
import com.topikmock.topik.domain.model.WritingTaskSetResponseDto
import com.topikmock.topik.domain.model.WritingTaskType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json

/** 聴解音声の合成・キャッシュ境界。 */
interface QuestionAudioSynthesizer {
    suspend fun synthesizeForQuestion(sessionId: String, question: ExamQuestion, config: AiModelConfig): ExamQuestion
}

/**
 * プロバイダ非依存の試験生成エンジン。
 * Blueprint の PartSpec を順に処理し、設問の生成・検証・音声プリフェッチを行う。
 */
class ModularExamGateway(
    private val connectionChecker: suspend () -> ConnectionCheckResult,
    private val modelsLister: suspend () -> List<RemoteModelDescriptor>,
    private val audioSynthesizer: QuestionAudioSynthesizer,
    llmClient: StructuredLlmClient,
    private val settingsRepository: SettingsRepository,
    json: Json = GeminiRestClient.defaultJson
) : ExamGenerationGateway {
    private val runner = GeminiStructuredRunner(llmClient, json)
    private val partGenerator = GeminiPartQuestionGenerator(runner)

    override suspend fun testConnection(): ConnectionCheckResult = connectionChecker()

    override suspend fun listAvailableModels(): List<RemoteModelDescriptor> = modelsLister()

    override fun generateUnitStream(
        sessionId: String,
        blueprint: UnitBlueprint,
        level: TopikLevel,
        examType: TopikExamType,
        startingQuestionNumber: Int,
        avoidTopics: List<String>,
        onUnitPartialReady: suspend (List<ExamQuestion>) -> Unit
    ): Flow<GenerationProgress> = flow {
        val config = settingsRepository.currentSettings().modelConfig
        val sectionLabel = when (blueprint.section) {
            ExamSection.LISTENING -> "듣기"
            ExamSection.READING -> "읽기"
            ExamSection.WRITING -> "쓰기"
        }
        val unitLabel = if (blueprint.unit == ExamUnit.UNIT_1) "前半" else "後半"
        emit(
            GenerationProgress(
                "$sectionLabel${unitLabel}の問題を準備中",
                "出題バランスと話題を選んでいます",
                PROGRESS_START
            )
        )

        val questions = generateQuestions(blueprint, examType, level, startingQuestionNumber, avoidTopics, config)

        emit(
            GenerationProgress(
                "問題の作成が完了しました",
                "${questions.size}問の品質チェックが完了しました",
                PROGRESS_JSON_DONE
            )
        )
        finalizeUnitStream(sessionId, blueprint, questions, config, onUnitPartialReady)
    }

    private suspend fun FlowCollector<GenerationProgress>.finalizeUnitStream(
        sessionId: String,
        blueprint: UnitBlueprint,
        questions: List<ExamQuestion>,
        config: AiModelConfig,
        onUnitPartialReady: suspend (List<ExamQuestion>) -> Unit
    ) {
        if (blueprint.section == ExamSection.LISTENING) {
            val headCount = HEAD_AUDIO_PREFETCH_COUNT.coerceAtMost(questions.size)
            val voicedList = questions.toMutableList()
            for (idx in 0 until headCount) {
                val pct = PROGRESS_JSON_DONE + ((idx + 1) * PROGRESS_HEAD_AUDIO_SPAN / headCount)
                emit(
                    GenerationProgress(
                        "듣기 음성을 준비 중 (${idx + 1}/$headCount)",
                        "音声データを作成しています",
                        pct
                    )
                )
                voicedList[idx] = audioSynthesizer.synthesizeForQuestion(sessionId, voicedList[idx], config)
            }
            onUnitPartialReady(voicedList)
            emit(
                GenerationProgress(
                    "準備が完了しました",
                    "スタートボタンを押してテストを開始してください",
                    PROGRESS_DONE,
                    readyForStart = true
                )
            )
        } else {
            onUnitPartialReady(questions)
            emit(
                GenerationProgress(
                    stepTitle = "읽기の準備完了",
                    detail = "全${questions.size}問・スタートボタンを押して開始してください",
                    percent = PROGRESS_DONE,
                    readyForStart = true
                )
            )
        }
    }

    override suspend fun synthesizeListeningAudioForQuestion(sessionId: String, question: ExamQuestion): ExamQuestion =
        audioSynthesizer.synthesizeForQuestion(sessionId, question, settingsRepository.currentSettings().modelConfig)

    override suspend fun regenerateQuestionSet(
        sessionId: String,
        targetPart: TopikPart,
        level: TopikLevel,
        examType: TopikExamType,
        existingGroupQuestions: List<ExamQuestion>,
        avoidTopics: List<String>
    ): List<ExamQuestion> {
        val config = settingsRepository.currentSettings().modelConfig
        val first = existingGroupQuestions.firstOrNull() ?: return emptyList()
        val domain = TopicDiversityEngine.pickDomains(1, avoidTopics).first()
        val rebuilt = partGenerator.rebuildPartGroup(
            part = targetPart,
            level = level,
            examType = examType,
            first = first,
            groupSize = existingGroupQuestions.size,
            domain = domain,
            avoidTopics = avoidTopics,
            config = config
        )
        return if (targetPart.section == ExamSection.LISTENING) {
            rebuilt.map { audioSynthesizer.synthesizeForQuestion(sessionId, it, config) }
        } else {
            rebuilt
        }
    }

    override suspend fun generateWritingTasks(sessionId: String, examType: TopikExamType): List<WritingTask> {
        if (!examType.hasWriting) return emptyList()
        val config = settingsRepository.currentSettings().modelConfig
        val dto = runner.generateWithRetry(
            modelId = config.llmModel,
            prompt = GeminiPromptFactory.writingTaskSetPrompt(TopikLevel.LEVEL_4, emptyList()),
            schema = GeminiJsonSchemas.writingTaskSetSchema,
            thinkingLevel = StructuredLlmClient.THINKING_OFF,
            serializer = WritingTaskSetResponseDto.serializer(),
            validator = QuestionValidator::validateWritingTaskSet
        )
        return dto.tasks.map { task ->
            val type = when (task.type) {
                "SHORT_51" -> WritingTaskType.SHORT_51
                "SHORT_52" -> WritingTaskType.SHORT_52
                "EXPLANATORY_53" -> WritingTaskType.EXPLANATORY_53
                else -> WritingTaskType.ARGUMENTATIVE_54
            }
            val part = when (type) {
                WritingTaskType.SHORT_51 -> TopikPart.WRITING_51
                WritingTaskType.SHORT_52 -> TopikPart.WRITING_52
                WritingTaskType.EXPLANATORY_53 -> TopikPart.WRITING_53
                WritingTaskType.ARGUMENTATIVE_54 -> TopikPart.WRITING_54
            }
            val number = when (type) {
                WritingTaskType.SHORT_51 -> 51
                WritingTaskType.SHORT_52 -> 52
                WritingTaskType.EXPLANATORY_53 -> 53
                WritingTaskType.ARGUMENTATIVE_54 -> 54
            }
            WritingTask(
                taskId = "${part.name.lowercase()}_$sessionId",
                number = number,
                type = type,
                part = part,
                promptKo = task.promptKo,
                promptJa = task.promptJa,
                requirements = task.requirements,
                minChars = task.minChars,
                maxChars = task.maxChars,
                maxScore = task.maxScore,
                referenceAnswer = task.referenceAnswer,
                keyPoints = task.keyPoints,
                sourceText = task.sourceText
            )
        }.sortedBy { it.number }
    }

    override suspend fun gradeWriting(sessionId: String, task: WritingTask, answer: String): WritingGrade {
        val config = settingsRepository.currentSettings().modelConfig
        val dto = runner.generateWithRetry(
            modelId = config.llmModel,
            prompt = GeminiPromptFactory.writingGradePrompt(task, answer.ifBlank { "（未作答）" }),
            schema = GeminiJsonSchemas.writingGradeSchema,
            thinkingLevel = StructuredLlmClient.THINKING_OFF,
            serializer = WritingGradeResponseDto.serializer(),
            validator = QuestionValidator::validateWritingGrade
        )
        return WritingGrade(
            taskId = task.taskId,
            score = dto.score.coerceIn(0, MAX_WRITING_SCORE),
            feedbackJa = dto.feedbackJa,
            strengthsJa = dto.strengthsJa,
            improvementsJa = dto.improvementsJa,
            correctedText = dto.correctedText,
            modelAnswer = dto.modelAnswer
        )
    }

    private suspend fun generateQuestions(
        blueprint: UnitBlueprint,
        examType: TopikExamType,
        level: TopikLevel,
        startNumber: Int,
        avoidTopics: List<String>,
        config: AiModelConfig
    ): List<ExamQuestion> = coroutineScope {
        val setCount = blueprint.parts.sumOf { it.setCount }
        val domains = TopicDiversityEngine.pickDomains(setCount + 2, avoidTopics)
        var offset = 0
        var domainIndex = 0
        val results = mutableListOf<List<ExamQuestion>>()
        for (spec in blueprint.parts) {
            val startIndex = offset
            val startGlobal = startNumber + offset
            val partQuestions = generatePart(
                spec = spec,
                unit = blueprint.unit,
                startIndex = startIndex,
                startGlobal = startGlobal,
                examType = examType,
                level = level,
                domains = domains,
                domainIndex = domainIndex,
                avoidTopics = avoidTopics,
                config = config
            )
            results += partQuestions
            offset += spec.totalQuestions
            domainIndex += spec.setCount
        }
        results.flatten()
    }

    private suspend fun generatePart(
        spec: PartSpec,
        unit: ExamUnit,
        startIndex: Int,
        startGlobal: Int,
        examType: TopikExamType,
        level: TopikLevel,
        domains: List<String>,
        domainIndex: Int,
        avoidTopics: List<String>,
        config: AiModelConfig
    ): List<ExamQuestion> = when (spec.part) {
        TopikPart.LISTENING_SHORT -> partGenerator.generateListeningShortBatch(
            unit,
            spec.totalQuestions,
            startIndex,
            startGlobal,
            examType,
            level,
            avoidTopics,
            config
        )
        TopikPart.LISTENING_CONVERSATION -> generateSets(spec) { idx, offset ->
            partGenerator.generateConversationSet(
                unit = unit,
                startIndex = startIndex + offset,
                startGlobal = startGlobal + offset,
                examType = examType,
                level = level,
                domain = domains[(domainIndex + idx) % domains.size],
                includeGraphic = false,
                avoidTopics = avoidTopics,
                config = config,
                questionCount = spec.questionsPerSet
            )
        }
        TopikPart.LISTENING_MONOLOGUE, TopikPart.LISTENING_SET -> generateSets(spec) { idx, offset ->
            partGenerator.generateMonologueSet(
                unit = unit,
                startIndex = startIndex + offset,
                startGlobal = startGlobal + offset,
                part = spec.part,
                examType = examType,
                level = level,
                domain = domains[(domainIndex + idx) % domains.size],
                includeGraphic = false,
                avoidTopics = avoidTopics,
                config = config,
                questionCount = spec.questionsPerSet
            )
        }
        TopikPart.READING_FILL -> partGenerator.generateReadingFillBatch(
            unit,
            spec.totalQuestions,
            startIndex,
            startGlobal,
            examType,
            level,
            avoidTopics,
            config
        )
        TopikPart.READING_ORDER -> generateSets(spec) { idx, offset ->
            partGenerator.generateReadingOrderSet(
                unit = unit,
                startIndex = startIndex + offset,
                startGlobal = startGlobal + offset,
                examType = examType,
                level = level,
                domain = domains[(domainIndex + idx) % domains.size],
                avoidTopics = avoidTopics,
                config = config
            )
        }
        TopikPart.READING_SHORT, TopikPart.READING_NOTICE, TopikPart.READING_MAIN_IDEA,
        TopikPart.READING_PASSAGE, TopikPart.READING_LONG -> generateSets(spec) { idx, offset ->
            partGenerator.generateReadingPassageSet(
                unit = unit,
                spec = PassageSetSpec(1, spec.questionsPerSet),
                part = spec.part,
                startIndex = startIndex + offset,
                startGlobal = startGlobal + offset,
                examType = examType,
                level = level,
                domain = domains[(domainIndex + idx) % domains.size],
                avoidTopics = avoidTopics,
                config = config
            )
        }
        TopikPart.WRITING_51, TopikPart.WRITING_52, TopikPart.WRITING_53, TopikPart.WRITING_54 ->
            emptyList()
    }

    private suspend fun generateSets(
        spec: PartSpec,
        block: suspend (index: Int, offset: Int) -> List<ExamQuestion>
    ): List<ExamQuestion> = coroutineScope {
        (0 until spec.setCount).map { idx ->
            async { block(idx, idx * spec.questionsPerSet) }
        }.awaitAll().flatten()
    }

    companion object {
        private const val MAX_WRITING_SCORE = 100
        private const val HEAD_AUDIO_PREFETCH_COUNT = 5
        private const val PROGRESS_START = 10
        private const val PROGRESS_JSON_DONE = 50
        private const val PROGRESS_HEAD_AUDIO_SPAN = 45
        private const val PROGRESS_DONE = 100
    }
}
