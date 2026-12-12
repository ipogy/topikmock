package com.topikmock.topik.data.remote.gemini

import com.topikmock.topik.domain.gateway.AiModelConfig
import com.topikmock.topik.domain.gateway.StructuredLlmClient
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.SolverCheckResponseDto
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Executes structured Gemini JSON generation with validation retries and optional Solver cross-checking. */
class GeminiStructuredRunner(private val llmClient: StructuredLlmClient, private val json: Json) {
    suspend fun <T> generateWithRetry(
        modelId: String,
        prompt: String,
        schema: String,
        thinkingLevel: String,
        serializer: KSerializer<T>,
        validator: (T) -> List<String>
    ): T = attemptGenerate(
        modelId = modelId,
        prompt = prompt,
        schema = schema,
        thinkingLevel = thinkingLevel,
        serializer = serializer,
        validator = validator,
        remainingRetries = MAX_VALIDATION_RETRIES
    )

    suspend fun verifyWithSolverIfEnabled(questions: List<ExamQuestion>, config: AiModelConfig): List<ExamQuestion> {
        val target = questions.firstOrNull()
        return if (!config.solverValidationEnabled || target == null) {
            questions
        } else {
            val checkJson = llmClient.generateJson(
                modelId = config.llmModel,
                systemInstruction = "You are a strict TOPIK quality auditor verifying unambiguous answer keys.",
                userPrompt = GeminiPromptFactory.solverValidationPrompt(target),
                responseJsonSchema = GeminiJsonSchemas.solverCheckSchema,
                thinkingLevel = StructuredLlmClient.THINKING_OFF
            )
            val check = json.decodeFromString(SolverCheckResponseDto.serializer(), checkJson)
            if (!check.isUnambiguous || check.selectedIndex != target.correctIndex) {
                val note = "[品質検証警告: Solver判定 ${check.selectedIndex} (${check.reason})]"
                questions.mapIndexed { idx, q ->
                    if (idx == 0) q.copy(explanationJa = "$note\n${q.explanationJa}") else q
                }
            } else {
                questions
            }
        }
    }

    private suspend fun <T> attemptGenerate(
        modelId: String,
        prompt: String,
        schema: String,
        thinkingLevel: String,
        serializer: KSerializer<T>,
        validator: (T) -> List<String>,
        remainingRetries: Int
    ): T {
        val outcome = try {
            val rawJson = llmClient.generateJson(
                modelId = modelId,
                systemInstruction = GeminiPromptFactory.systemInstruction,
                userPrompt = prompt,
                responseJsonSchema = schema,
                thinkingLevel = thinkingLevel
            )
            val decoded = json.decodeFromString(serializer, rawJson)
            val errors = validator(decoded)
            if (errors.isEmpty()) {
                Result.success(decoded)
            } else {
                Result.failure(IllegalStateException(errors.joinToString("; ")))
            }
        } catch (ex: SerializationException) {
            Result.failure(ex)
        }
        return if (outcome.isSuccess || remainingRetries <= 0) {
            outcome.getOrThrow()
        } else {
            val reason = outcome.exceptionOrNull()?.message.orEmpty()
            attemptGenerate(
                modelId = modelId,
                prompt = "$prompt\nFix these validation errors: $reason",
                schema = schema,
                thinkingLevel = thinkingLevel,
                serializer = serializer,
                validator = validator,
                remainingRetries = remainingRetries - 1
            )
        }
    }

    companion object {
        private const val MAX_VALIDATION_RETRIES = 2
    }
}
