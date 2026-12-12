package com.topikmock.topik.data.remote

import com.topikmock.topik.data.security.SettingsRepository
import com.topikmock.topik.domain.engine.UnitBlueprint
import com.topikmock.topik.domain.gateway.AiProvider
import com.topikmock.topik.domain.gateway.ConnectionCheckResult
import com.topikmock.topik.domain.gateway.ExamGenerationGateway
import com.topikmock.topik.domain.gateway.GenerationProgress
import com.topikmock.topik.domain.gateway.RemoteModelDescriptor
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.domain.model.WritingGrade
import com.topikmock.topik.domain.model.WritingTask
import kotlinx.coroutines.flow.Flow

/** 設定で選択中のプロバイダへ処理を委譲するルーター。 */
class RoutingExamGateway(
    private val settingsRepository: SettingsRepository,
    private val geminiGateway: ExamGenerationGateway,
    private val openRouterGateway: ExamGenerationGateway
) : ExamGenerationGateway {
    private suspend fun activeGateway(): ExamGenerationGateway =
        when (settingsRepository.currentSettings().modelConfig.provider) {
            AiProvider.GEMINI_DIRECT -> geminiGateway
            AiProvider.OPEN_ROUTER -> openRouterGateway
        }

    override suspend fun testConnection(): ConnectionCheckResult = activeGateway().testConnection()

    override suspend fun listAvailableModels(): List<RemoteModelDescriptor> = activeGateway().listAvailableModels()

    override fun generateUnitStream(
        sessionId: String,
        blueprint: UnitBlueprint,
        level: TopikLevel,
        examType: TopikExamType,
        startingQuestionNumber: Int,
        avoidTopics: List<String>,
        onUnitPartialReady: suspend (List<ExamQuestion>) -> Unit
    ): Flow<GenerationProgress> = kotlinx.coroutines.flow.flow {
        activeGateway()
            .generateUnitStream(
                sessionId = sessionId,
                blueprint = blueprint,
                level = level,
                examType = examType,
                startingQuestionNumber = startingQuestionNumber,
                avoidTopics = avoidTopics,
                onUnitPartialReady = onUnitPartialReady
            )
            .collect { emit(it) }
    }

    override suspend fun synthesizeListeningAudioForQuestion(sessionId: String, question: ExamQuestion): ExamQuestion =
        activeGateway().synthesizeListeningAudioForQuestion(sessionId, question)

    override suspend fun regenerateQuestionSet(
        sessionId: String,
        targetPart: TopikPart,
        level: TopikLevel,
        examType: TopikExamType,
        existingGroupQuestions: List<ExamQuestion>,
        avoidTopics: List<String>
    ): List<ExamQuestion> = activeGateway().regenerateQuestionSet(
        sessionId = sessionId,
        targetPart = targetPart,
        level = level,
        examType = examType,
        existingGroupQuestions = existingGroupQuestions,
        avoidTopics = avoidTopics
    )

    override suspend fun generateWritingTasks(sessionId: String, examType: TopikExamType): List<WritingTask> =
        activeGateway().generateWritingTasks(sessionId, examType)

    override suspend fun gradeWriting(sessionId: String, task: WritingTask, answer: String): WritingGrade =
        activeGateway().gradeWriting(sessionId, task, answer)
}
