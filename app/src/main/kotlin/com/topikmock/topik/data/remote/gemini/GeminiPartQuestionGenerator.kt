package com.topikmock.topik.data.remote.gemini

import com.topikmock.topik.domain.engine.PassageSetSpec
import com.topikmock.topik.domain.engine.QuestionValidator
import com.topikmock.topik.domain.engine.TopicDiversityEngine
import com.topikmock.topik.domain.gateway.AiModelConfig
import com.topikmock.topik.domain.gateway.StructuredLlmClient
import com.topikmock.topik.domain.model.ConversationSetResponseDto
import com.topikmock.topik.domain.model.DialogueBatchResponseDto
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.MonologueSetResponseDto
import com.topikmock.topik.domain.model.ReadingFillBatchResponseDto
import com.topikmock.topik.domain.model.ReadingPassageSetResponseDto
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart

/** TOPIK の大問単位で構造化出力を生成し、検証済みの [ExamQuestion] を返す。 */
class GeminiPartQuestionGenerator(private val runner: GeminiStructuredRunner) {
    suspend fun rebuildPartGroup(
        part: TopikPart,
        level: TopikLevel,
        examType: TopikExamType,
        first: ExamQuestion,
        groupSize: Int,
        domain: String,
        avoidTopics: List<String>,
        config: AiModelConfig
    ): List<ExamQuestion> {
        val unit = first.unit
        val idx = first.indexInUnit
        val num = first.globalNumber
        val hasGraphic = first.graphicTable != null
        return when (part) {
            TopikPart.LISTENING_SHORT -> generateListeningShortBatch(
                unit,
                groupSize,
                idx,
                num,
                examType,
                level,
                avoidTopics,
                config
            )
            TopikPart.LISTENING_CONVERSATION -> generateConversationSet(
                unit, idx, num, examType, level, domain, hasGraphic, avoidTopics, config, groupSize
            )
            TopikPart.LISTENING_MONOLOGUE, TopikPart.LISTENING_SET -> generateMonologueSet(
                unit, idx, num, part, examType, level, domain, hasGraphic, avoidTopics, config, groupSize
            )
            TopikPart.READING_SHORT, TopikPart.READING_NOTICE, TopikPart.READING_MAIN_IDEA,
            TopikPart.READING_PASSAGE, TopikPart.READING_LONG -> {
                val spec = PassageSetSpec(
                    passageCount = first.passages.size.coerceIn(1, MAX_PASSAGES),
                    questionCount = groupSize.coerceIn(1, MAX_PASSAGE_QUESTIONS)
                )
                generateReadingPassageSet(unit, spec, part, idx, num, examType, level, domain, avoidTopics, config)
            }
            TopikPart.READING_FILL -> generateReadingFillBatch(
                unit,
                groupSize,
                idx,
                num,
                examType,
                level,
                avoidTopics,
                config
            )
            TopikPart.READING_ORDER -> generateReadingOrderSet(
                unit,
                idx,
                num,
                examType,
                level,
                domain,
                avoidTopics,
                config
            )
            TopikPart.WRITING_51, TopikPart.WRITING_52, TopikPart.WRITING_53, TopikPart.WRITING_54 -> emptyList()
        }
    }

    suspend fun generateListeningShortBatch(
        unit: ExamUnit,
        count: Int,
        startIndex: Int,
        startGlobal: Int,
        examType: TopikExamType,
        level: TopikLevel,
        avoidTopics: List<String>,
        config: AiModelConfig
    ): List<ExamQuestion> {
        val voices = TopicDiversityEngine.balancedVoices(2)
        val dto = runner.generateWithRetry(
            modelId = config.llmModel,
            prompt = GeminiPromptFactory.listeningShortPrompt(
                count = count,
                type = examType,
                level = level,
                startNumber = startGlobal,
                voices = voices,
                avoidTopics = avoidTopics
            ),
            schema = GeminiJsonSchemas.dialogueBatchSchema(count, OPTION_COUNT),
            thinkingLevel = StructuredLlmClient.THINKING_OFF,
            serializer = DialogueBatchResponseDto.serializer(),
            validator = { QuestionValidator.validateDialogueBatch(it, count, OPTION_COUNT) }
        )
        return GeminiQuestionMapper.mapDialogueBatch(
            dto = dto,
            part = TopikPart.LISTENING_SHORT,
            unit = unit,
            startIndex = startIndex,
            startGlobal = startGlobal,
            level = level,
            voices = voices
        )
    }

    suspend fun generateConversationSet(
        unit: ExamUnit,
        startIndex: Int,
        startGlobal: Int,
        examType: TopikExamType,
        level: TopikLevel,
        domain: String,
        includeGraphic: Boolean = false,
        avoidTopics: List<String>,
        config: AiModelConfig,
        questionCount: Int
    ): List<ExamQuestion> {
        val voices = TopicDiversityEngine.balancedVoices(2)
        val dto = runner.generateWithRetry(
            modelId = config.llmModel,
            prompt = GeminiPromptFactory.conversationSetPrompt(
                type = examType,
                level = level,
                domain = domain,
                voices = voices,
                includeGraphic = includeGraphic,
                avoidTopics = avoidTopics,
                questionCount = questionCount
            ),
            schema = GeminiJsonSchemas.conversationSetSchema(questionCount),
            thinkingLevel = StructuredLlmClient.THINKING_OFF,
            serializer = ConversationSetResponseDto.serializer(),
            validator = { QuestionValidator.validateConversationSet(it, includeGraphic, questionCount) }
        )
        return runner.verifyWithSolverIfEnabled(
            GeminiQuestionMapper.mapConversationSet(
                dto,
                TopikPart.LISTENING_CONVERSATION,
                unit,
                startIndex,
                startGlobal,
                level
            ),
            config
        )
    }

    suspend fun generateMonologueSet(
        unit: ExamUnit,
        startIndex: Int,
        startGlobal: Int,
        part: TopikPart,
        examType: TopikExamType,
        level: TopikLevel,
        domain: String,
        includeGraphic: Boolean,
        avoidTopics: List<String>,
        config: AiModelConfig,
        questionCount: Int
    ): List<ExamQuestion> {
        val voice = TopicDiversityEngine.balancedVoices(1).first()
        val dto = runner.generateWithRetry(
            modelId = config.llmModel,
            prompt = GeminiPromptFactory.monologueSetPrompt(
                type = examType,
                level = level,
                domain = domain,
                voice = voice,
                includeGraphic = includeGraphic,
                avoidTopics = avoidTopics,
                questionCount = questionCount
            ),
            schema = GeminiJsonSchemas.monologueSetSchema(questionCount),
            thinkingLevel = StructuredLlmClient.THINKING_OFF,
            serializer = MonologueSetResponseDto.serializer(),
            validator = { QuestionValidator.validateMonologueSet(it, includeGraphic, questionCount) }
        )
        return runner.verifyWithSolverIfEnabled(
            GeminiQuestionMapper.mapMonologueSet(dto, part, unit, startIndex, startGlobal, level),
            config
        )
    }

    suspend fun generateReadingFillBatch(
        unit: ExamUnit,
        count: Int,
        startIndex: Int,
        startGlobal: Int,
        examType: TopikExamType,
        level: TopikLevel,
        avoidTopics: List<String>,
        config: AiModelConfig
    ): List<ExamQuestion> {
        val categories = TopicDiversityEngine.pickReadingFillCategories(count)
        val domains = TopicDiversityEngine.pickDomains(count, avoidTopics)
        val dto = runner.generateWithRetry(
            modelId = config.llmModel,
            prompt = GeminiPromptFactory.readingFillPrompt(
                count,
                examType,
                level,
                categories,
                domains,
                avoidTopics
            ),
            schema = GeminiJsonSchemas.readingFillBatchSchema(count),
            thinkingLevel = StructuredLlmClient.THINKING_OFF,
            serializer = ReadingFillBatchResponseDto.serializer(),
            validator = { QuestionValidator.validateReadingFillBatch(it, count) }
        )
        return runner.verifyWithSolverIfEnabled(
            GeminiQuestionMapper.mapReadingFillBatch(
                dto,
                TopikPart.READING_FILL,
                unit,
                startIndex,
                startGlobal,
                level
            ),
            config
        )
    }

    suspend fun generateReadingPassageSet(
        unit: ExamUnit,
        spec: PassageSetSpec,
        part: TopikPart,
        startIndex: Int,
        startGlobal: Int,
        examType: TopikExamType,
        level: TopikLevel,
        domain: String,
        avoidTopics: List<String>,
        config: AiModelConfig
    ): List<ExamQuestion> {
        val preferredDocFormat = TopicDiversityEngine.pickPassageFormat(startGlobal)
        val dto = runner.generateWithRetry(
            modelId = config.llmModel,
            prompt = GeminiPromptFactory.readingPassagePrompt(
                spec,
                examType,
                level,
                domain,
                part,
                avoidTopics,
                preferredDocFormat
            ),
            schema = GeminiJsonSchemas.readingPassageSchema(spec.passageCount, spec.questionCount),
            thinkingLevel = StructuredLlmClient.THINKING_OFF,
            serializer = ReadingPassageSetResponseDto.serializer(),
            validator = { QuestionValidator.validateReadingPassageSet(it, spec) }
        )
        return runner.verifyWithSolverIfEnabled(
            GeminiQuestionMapper.mapReadingPassageSet(
                dto,
                part,
                unit,
                startIndex,
                startGlobal,
                level,
                domain
            ),
            config
        )
    }

    suspend fun generateReadingOrderSet(
        unit: ExamUnit,
        startIndex: Int,
        startGlobal: Int,
        examType: TopikExamType,
        level: TopikLevel,
        domain: String,
        avoidTopics: List<String>,
        config: AiModelConfig
    ): List<ExamQuestion> {
        val dto = runner.generateWithRetry(
            modelId = config.llmModel,
            prompt = GeminiPromptFactory.readingOrderPrompt(examType, level, domain, avoidTopics),
            schema = GeminiJsonSchemas.readingPassageSchema(1, 1),
            thinkingLevel = StructuredLlmClient.THINKING_OFF,
            serializer = ReadingPassageSetResponseDto.serializer(),
            validator = { QuestionValidator.validateReadingPassageSet(it, PassageSetSpec(1, 1)) }
        )
        return runner.verifyWithSolverIfEnabled(
            GeminiQuestionMapper.mapReadingPassageSet(
                dto,
                TopikPart.READING_ORDER,
                unit,
                startIndex,
                startGlobal,
                level,
                domain
            ),
            config
        )
    }

    companion object {
        private const val OPTION_COUNT = 4
        private const val MAX_PASSAGES = 3
        private const val MAX_PASSAGE_QUESTIONS = 6
    }
}
