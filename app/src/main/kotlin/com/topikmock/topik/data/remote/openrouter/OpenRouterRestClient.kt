package com.topikmock.topik.data.remote.openrouter

import com.topikmock.topik.domain.gateway.AiProvider
import com.topikmock.topik.domain.gateway.ApiKeyProvider
import com.topikmock.topik.domain.gateway.RemoteModelDescriptor
import com.topikmock.topik.domain.gateway.StructuredLlmClient
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Summary of OpenRouter API key validity and credit/free-tier status from `/api/v1/key`. */
data class OpenRouterKeyStatus(val label: String, val isFreeTier: Boolean, val limitRemaining: Double?)

/**
 * Direct REST client for OpenRouter (`chat/completions`, `audio/speech`, `key`, `models`).
 * Uses `Authorization: Bearer <key>` without logging credentials and retries transient 429/503 responses.
 */
class OpenRouterRestClient(
    private val apiKeyProvider: ApiKeyProvider,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val json: Json = defaultJson,
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {
    suspend fun checkConnectionAndKey(): OpenRouterKeyStatus {
        val apiKey = requireApiKey()
        val request = authorizedRequestBuilder("$baseUrl/api/v1/key", apiKey).get().build()
        val raw = String(executeBytesWithRetry(request), Charsets.UTF_8)
        val data = runCatching {
            json.parseToJsonElement(raw).jsonObject["data"]?.jsonObject
        }.getOrNull()
        return OpenRouterKeyStatus(
            label = data?.get("label")?.jsonPrimitive?.contentOrNull.orEmpty(),
            isFreeTier = data?.get("is_free_tier")?.jsonPrimitive?.booleanOrNull ?: false,
            limitRemaining = data?.get("limit_remaining")?.jsonPrimitive?.doubleOrNull
        )
    }

    suspend fun listModels(): List<RemoteModelDescriptor> {
        val apiKey = requireApiKey()
        val request = authorizedRequestBuilder("$baseUrl/api/v1/models", apiKey).get().build()
        val raw = String(executeBytesWithRetry(request), Charsets.UTF_8)
        return OpenRouterWireCodec.parseModelsList(json, raw)
    }

    suspend fun createStructuredChatCompletion(
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        responseJsonSchema: String,
        thinkingLevel: String = StructuredLlmClient.THINKING_OFF,
        imageBytes: ByteArray? = null,
        imageMimeType: String = "image/jpeg"
    ): String {
        val apiKey = requireApiKey()
        val requestSpec = OpenRouterChatRequest(
            modelId = modelId,
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            responseJsonSchema = responseJsonSchema,
            thinkingLevel = thinkingLevel,
            imageBytes = imageBytes,
            imageMimeType = imageMimeType
        )
        return executeChatWithFallbacks(
            apiKey = apiKey,
            requestSpec = requestSpec,
            useStrictJsonSchema = true,
            includeReasoning = true
        )
    }

    private suspend fun executeChatWithFallbacks(
        apiKey: String,
        requestSpec: OpenRouterChatRequest,
        useStrictJsonSchema: Boolean,
        includeReasoning: Boolean
    ): String = try {
        postChatCompletion(
            apiKey = apiKey,
            payload = OpenRouterWireCodec.buildChatPayload(
                json = json,
                request = requestSpec,
                useStrictJsonSchema = useStrictJsonSchema,
                includeReasoning = includeReasoning
            )
        )
    } catch (ex: OpenRouterApiException) {
        val next = nextFallbackState(ex, requestSpec, useStrictJsonSchema, includeReasoning)
            ?: throw ex
        executeChatWithFallbacks(
            apiKey = apiKey,
            requestSpec = next.first,
            useStrictJsonSchema = next.second,
            includeReasoning = next.third
        )
    }

    private fun nextFallbackState(
        ex: OpenRouterApiException,
        requestSpec: OpenRouterChatRequest,
        useStrictJsonSchema: Boolean,
        includeReasoning: Boolean
    ): Triple<OpenRouterChatRequest, Boolean, Boolean>? {
        val canStepDownToLow = ex.isReasoningParamError &&
            includeReasoning &&
            requestSpec.thinkingLevel.lowercase() in ZERO_THINKING_LEVELS
        return when {
            canStepDownToLow ->
                Triple(requestSpec.copy(thinkingLevel = "low"), useStrictJsonSchema, true)
            ex.isReasoningParamError && includeReasoning ->
                Triple(requestSpec, useStrictJsonSchema, false)
            ex.isSchemaOrParamError && useStrictJsonSchema ->
                Triple(requestSpec, false, includeReasoning)
            else -> null
        }
    }

    suspend fun generateSpeech(
        modelId: String,
        text: String,
        voice: String,
        responseFormat: String,
        styleInstructions: String? = null
    ): ByteArray {
        val apiKey = requireApiKey()
        val payload = OpenRouterWireCodec.buildSpeechPayload(
            modelId = modelId,
            text = text,
            voice = voice,
            responseFormat = responseFormat,
            instructions = styleInstructions
        )
        val bodyStr = json.encodeToString(JsonObject.serializer(), payload)
        val request = authorizedRequestBuilder("$baseUrl/api/v1/audio/speech", apiKey)
            .post(bodyStr.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val bytes = executeBytesWithRetry(request)
        val looksLikeJsonError = bytes.isNotEmpty() && bytes.first() == JSON_OBJECT_PREFIX_BYTE
        if (looksLikeJsonError) {
            val textBody = String(bytes, Charsets.UTF_8)
            throw OpenRouterWireCodec.buildApiException(json, HTTP_BAD_REQUEST, textBody)
        }
        return bytes
    }

    suspend fun generateImage(modelId: String, prompt: String): Pair<ByteArray, String> {
        val apiKey = requireApiKey()
        val payload = OpenRouterWireCodec.buildImagePayload(modelId, prompt)
        val bodyStr = json.encodeToString(JsonObject.serializer(), payload)
        val request = authorizedRequestBuilder("$baseUrl/api/v1/images", apiKey)
            .post(bodyStr.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val raw = String(executeBytesWithRetry(request), Charsets.UTF_8)
        val (inlineBytes, imageUrl) = OpenRouterWireCodec.extractImageResult(json, raw)
        val bytes = inlineBytes ?: executeBytesWithRetry(Request.Builder().url(imageUrl!!).get().build())
        val isPng = bytes.size >= 2 && bytes[0] == PNG_MAGIC_0 && bytes[1] == PNG_MAGIC_1
        val mime = if (isPng) "image/png" else "image/jpeg"
        return bytes to mime
    }

    private suspend fun postChatCompletion(apiKey: String, payload: JsonObject): String {
        val bodyStr = json.encodeToString(JsonObject.serializer(), payload)
        val request = authorizedRequestBuilder("$baseUrl/api/v1/chat/completions", apiKey)
            .post(bodyStr.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val raw = String(executeBytesWithRetry(request), Charsets.UTF_8)
        return OpenRouterWireCodec.extractChatContent(json, raw)
    }

    private fun authorizedRequestBuilder(url: String, apiKey: String): Request.Builder = Request.Builder()
        .url(url)
        .header("Authorization", "Bearer $apiKey")
        .header("HTTP-Referer", APP_REFERER)
        .header("X-Title", APP_TITLE)

    private suspend fun executeBytesWithRetry(request: Request): ByteArray = withContext(Dispatchers.IO) {
        executeAttempt(request, attempt = 0)
    }

    private suspend fun executeAttempt(request: Request, attempt: Int): ByteArray {
        var retryAfterMs = BASE_RETRY_DELAY_MS * (attempt + 1)
        val outcome = httpClient.newCall(request).execute().use { response ->
            val rawBytes = response.body?.bytes() ?: ByteArray(0)
            if (response.isSuccessful) {
                Result.success(rawBytes)
            } else {
                val retryHeader = response.header("Retry-After")?.toLongOrNull()
                if (retryHeader != null && retryHeader > 0L) {
                    retryAfterMs = retryHeader * MILLIS_PER_SECOND
                }
                Result.failure(
                    OpenRouterWireCodec.buildApiException(json, response.code, String(rawBytes, Charsets.UTF_8))
                )
            }
        }
        val err = outcome.exceptionOrNull() as? OpenRouterApiException
        val retryable = err != null && attempt < MAX_RETRIES && err.statusCode in RETRYABLE_HTTP_CODES
        return if (retryable) {
            delay(retryAfterMs)
            executeAttempt(request, attempt + 1)
        } else {
            outcome.getOrThrow()
        }
    }

    private suspend fun requireApiKey(): String =
        apiKeyProvider.getApiKeyForProvider(AiProvider.OPEN_ROUTER)?.takeIf { it.isNotBlank() }
            ?: throw OpenRouterApiException(
                statusCode = HTTP_UNAUTHORIZED,
                message = "OpenRouter API キーが未設定です。設定画面から API キーを登録してください。",
                isAuthError = true
            )

    companion object {
        const val DEFAULT_BASE_URL = "https://openrouter.ai"
        private const val APP_REFERER = "https://github.com/topikmock-jp"
        private const val APP_TITLE = "TopikMock"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val JSON_OBJECT_PREFIX_BYTE = '{'.code.toByte()
        private const val CONNECT_TIMEOUT_SEC = 20L
        private const val READ_TIMEOUT_SEC = 120L
        private const val MAX_RETRIES = 3
        private const val BASE_RETRY_DELAY_MS = 1200L
        private const val MILLIS_PER_SECOND = 1000L
        private const val HTTP_BAD_REQUEST = 400
        private const val HTTP_UNAUTHORIZED = 401
        private const val PNG_MAGIC_0 = 0x89.toByte()
        private const val PNG_MAGIC_1 = 0x50.toByte()
        private val RETRYABLE_HTTP_CODES = setOf(429, 502, 503)
        private val ZERO_THINKING_LEVELS = setOf("off", "none", "minimal")

        val defaultJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .writeTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
    }
}
