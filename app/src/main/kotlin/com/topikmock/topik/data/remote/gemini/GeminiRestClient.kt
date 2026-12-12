package com.topikmock.topik.data.remote.gemini

import com.topikmock.topik.domain.gateway.ApiKeyProvider
import com.topikmock.topik.domain.gateway.RemoteModelDescriptor
import com.topikmock.topik.domain.gateway.StructuredLlmClient
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Typed exception thrown by Gemini REST calls without exposing raw API keys. */
class GeminiApiException(
    val statusCode: Int,
    message: String,
    val isAuthError: Boolean = false,
    val isBillingOrQuotaError: Boolean = false
) : IOException(message)

/**
 * Direct REST client for Google Gemini Developer API (`v1beta`).
 * Sends API key strictly via `x-goog-api-key` header and retries transient 429/503 responses.
 */
class GeminiRestClient(
    private val apiKeyProvider: ApiKeyProvider,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val json: Json = defaultJson,
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {
    suspend fun listModels(): List<RemoteModelDescriptor> {
        val apiKey = requireApiKey()
        val request = Request.Builder()
            .url("$baseUrl/v1beta/models?pageSize=100")
            .header(API_KEY_HEADER, apiKey)
            .get()
            .build()
        val body = executeWithRetry(request)
        val root = json.parseToJsonElement(body).jsonObject
        val models = root["models"]?.jsonArray ?: JsonArray(emptyList())
        return models.mapNotNull { element ->
            val obj = element.jsonObject
            val rawName = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val shortId = rawName.removePrefix("models/")
            val displayName = obj["displayName"]?.jsonPrimitive?.contentOrNull ?: shortId
            RemoteModelDescriptor(id = shortId, displayName = displayName)
        }
    }

    suspend fun generateStructuredJson(
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        responseJsonSchema: String,
        thinkingLevel: String = StructuredLlmClient.THINKING_OFF,
        imageBytes: ByteArray? = null,
        imageMimeType: String = "image/jpeg"
    ): String {
        val apiKey = requireApiKey()
        val payload = GeminiWireCodec.buildStructuredPayload(
            json = json,
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            responseJsonSchema = responseJsonSchema,
            thinkingLevel = thinkingLevel,
            imageBytes = imageBytes,
            imageMimeType = imageMimeType,
            modelId = modelId
        )
        return GeminiWireCodec.extractFirstTextPart(json, postGenerateContent(modelId, apiKey, payload))
    }

    suspend fun generateAudio(modelId: String, speechParts: JsonArray, speechConfig: JsonObject): ByteArray {
        val apiKey = requireApiKey()
        val payload = GeminiWireCodec.buildAudioPayload(speechParts, speechConfig)
        return GeminiWireCodec.extractFirstInlineData(json, postGenerateContent(modelId, apiKey, payload)).first
    }

    suspend fun generateImage(modelId: String, prompt: String): Pair<ByteArray, String> {
        val apiKey = requireApiKey()
        val payload = GeminiWireCodec.buildImagePayload(prompt)
        return GeminiWireCodec.extractFirstInlineData(json, postGenerateContent(modelId, apiKey, payload))
    }

    private suspend fun postGenerateContent(modelId: String, apiKey: String, payload: JsonObject): String {
        val cleanModel = modelId.removePrefix("models/").trim()
        val bodyString = json.encodeToString(JsonObject.serializer(), payload)
        val request = Request.Builder()
            .url("$baseUrl/v1beta/models/$cleanModel:generateContent")
            .header(API_KEY_HEADER, apiKey)
            .post(bodyString.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeWithRetry(request)
    }

    private suspend fun executeWithRetry(request: Request): String = withContext(Dispatchers.IO) {
        executeAttempt(request, attempt = 0)
    }

    private suspend fun executeAttempt(request: Request, attempt: Int): String {
        val outcome = httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (response.isSuccessful) {
                Result.success(rawBody)
            } else {
                Result.failure(GeminiWireCodec.buildApiException(json, response.code, rawBody))
            }
        }
        val err = outcome.exceptionOrNull() as? GeminiApiException
        val retryable = err != null &&
            attempt < MAX_RETRIES &&
            (err.statusCode == HTTP_TOO_MANY_REQUESTS || err.statusCode == HTTP_SERVICE_UNAVAILABLE)
        return if (retryable) {
            delay(BASE_RETRY_DELAY_MS * (attempt + 1))
            executeAttempt(request, attempt + 1)
        } else {
            outcome.getOrThrow()
        }
    }

    private suspend fun requireApiKey(): String = apiKeyProvider.getApiKey()?.takeIf { it.isNotBlank() }
        ?: throw GeminiApiException(
            statusCode = HTTP_UNAUTHORIZED,
            message = "Gemini API キーが未設定です。設定画面から API キーを登録してください。",
            isAuthError = true
        )

    companion object {
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com"
        private const val API_KEY_HEADER = "x-goog-api-key"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val CONNECT_TIMEOUT_SEC = 20L
        private const val READ_TIMEOUT_SEC = 90L
        private const val MAX_RETRIES = 2
        private const val BASE_RETRY_DELAY_MS = 1200L
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val HTTP_SERVICE_UNAVAILABLE = 503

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
