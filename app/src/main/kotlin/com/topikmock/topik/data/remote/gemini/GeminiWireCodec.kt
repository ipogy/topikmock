package com.topikmock.topik.data.remote.gemini

import android.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Request payload builders and response extractors for [GeminiRestClient]. */
internal object GeminiWireCodec {
    private const val HTTP_BAD_REQUEST = 400
    private const val HTTP_FORBIDDEN = 403
    private const val HTTP_UNAUTHORIZED = 401
    private const val DEFAULT_TEMPERATURE = 0.95
    private const val MIN_PRO_25_THINKING_BUDGET = 128
    private const val LOW_25_THINKING_BUDGET = 1024
    private const val MEDIUM_25_THINKING_BUDGET = 8192
    private const val HIGH_25_THINKING_BUDGET = 24576
    private val minimalCapablePrefixes = listOf(
        "gemini-3.6-flash",
        "gemini-3.5-flash",
        "gemini-3.1-flash-lite",
        "gemini-3-flash",
        "gemini-robotics-er-2"
    )

    fun buildStructuredPayload(
        json: Json,
        systemInstruction: String,
        userPrompt: String,
        responseJsonSchema: String,
        thinkingLevel: String,
        imageBytes: ByteArray?,
        imageMimeType: String,
        modelId: String = ""
    ): JsonObject {
        val schemaElement = json.parseToJsonElement(responseJsonSchema)
        val userParts = buildJsonArray {
            if (imageBytes != null) {
                add(
                    buildJsonObject {
                        put(
                            "inlineData",
                            buildJsonObject {
                                put("mimeType", imageMimeType)
                                put("data", Base64.encodeToString(imageBytes, Base64.NO_WRAP))
                            }
                        )
                    }
                )
            }
            add(buildJsonObject { put("text", userPrompt) })
        }
        return buildJsonObject {
            put(
                "systemInstruction",
                buildJsonObject {
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", systemInstruction) }) })
                }
            )
            put(
                "contents",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("parts", userParts)
                        }
                    )
                }
            )
            put(
                "generationConfig",
                buildJsonObject {
                    put("temperature", DEFAULT_TEMPERATURE)
                    put("responseMimeType", "application/json")
                    put("responseJsonSchema", schemaElement)
                    buildThinkingConfig(modelId, thinkingLevel)?.let { put("thinkingConfig", it) }
                }
            )
        }
    }

    fun buildAudioPayload(speechParts: JsonArray, speechConfig: JsonObject): JsonObject = buildJsonObject {
        put(
            "contents",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("role", "user")
                        put("parts", speechParts)
                    }
                )
            }
        )
        put(
            "generationConfig",
            buildJsonObject {
                put("responseModalities", buildJsonArray { add(JsonPrimitive("AUDIO")) })
                put("speechConfig", speechConfig)
            }
        )
    }

    fun buildImagePayload(prompt: String): JsonObject = buildJsonObject {
        put(
            "contents",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("role", "user")
                        put("parts", buildJsonArray { add(buildJsonObject { put("text", prompt) }) })
                    }
                )
            }
        )
        put(
            "generationConfig",
            buildJsonObject {
                put(
                    "responseModalities",
                    buildJsonArray {
                        add(JsonPrimitive("TEXT"))
                        add(JsonPrimitive("IMAGE"))
                    }
                )
                put(
                    "imageConfig",
                    buildJsonObject {
                        put("aspectRatio", "4:3")
                        put("imageSize", "1K")
                    }
                )
            }
        )
    }

    fun extractFirstTextPart(json: Json, responseJson: String): String {
        val parts = extractCandidateParts(json, responseJson, "Gemini response contained no candidate parts.")
        val text = parts.firstNotNullOfOrNull { element ->
            val obj = element.jsonObject
            val isThought = obj["thought"]?.jsonPrimitive?.booleanOrNull == true
            if (isThought) null else obj["text"]?.jsonPrimitive?.contentOrNull
        }
        return text ?: throw GeminiApiException(0, "Gemini response contained no JSON text.")
    }

    fun extractFirstInlineData(json: Json, responseJson: String): Pair<ByteArray, String> {
        val parts = extractCandidateParts(json, responseJson, "Gemini response contained no media parts.")
        return parts.firstNotNullOfOrNull { element ->
            val inline = element.jsonObject["inlineData"]?.jsonObject
            val b64 = inline?.get("data")?.jsonPrimitive?.contentOrNull
            if (b64 != null) {
                val mime = inline["mimeType"]?.jsonPrimitive?.contentOrNull ?: "application/octet-stream"
                Base64.decode(b64, Base64.DEFAULT) to mime
            } else {
                null
            }
        } ?: throw GeminiApiException(0, "Gemini response did not include inline binary data.")
    }

    fun buildApiException(json: Json, code: Int, rawBody: String): GeminiApiException {
        val parsedMsg = try {
            json.parseToJsonElement(rawBody).jsonObject["error"]?.jsonObject
                ?.get("message")?.jsonPrimitive?.contentOrNull
        } catch (_: IllegalArgumentException) {
            null
        } ?: "HTTP $code"
        val isAuth = code == HTTP_UNAUTHORIZED ||
            (code == HTTP_BAD_REQUEST && parsedMsg.contains("API key", ignoreCase = true))
        val isBilling = code == HTTP_FORBIDDEN ||
            parsedMsg.contains("billing", ignoreCase = true) ||
            parsedMsg.contains("free tier", ignoreCase = true) ||
            parsedMsg.contains("quota", ignoreCase = true)
        return GeminiApiException(
            statusCode = code,
            message = "Gemini API error ($code): $parsedMsg",
            isAuthError = isAuth,
            isBillingOrQuotaError = isBilling
        )
    }

    private fun extractCandidateParts(json: Json, responseJson: String, emptyMessage: String): JsonArray {
        val root = json.parseToJsonElement(responseJson).jsonObject
        return root["candidates"]?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray
            ?: throw GeminiApiException(0, emptyMessage)
    }

    private fun buildThinkingConfig(modelId: String, thinkingLevel: String): JsonObject? {
        val normalizedModel = modelId.removePrefix("models/").trim().lowercase()
        val requested = thinkingLevel.trim().lowercase()
        return when {
            normalizedModel.contains("gemini-2.0") || normalizedModel.startsWith("gemma") -> null
            normalizedModel.contains("gemini-2.5") -> buildLegacyBudgetConfig(normalizedModel, requested)
            else -> {
                val supportsMinimal = minimalCapablePrefixes.any { normalizedModel.contains(it) }
                val supportsXHigh = normalizedModel.contains("gemini-4-hydrogen") ||
                    normalizedModel.contains("gemini-4-neon")
                val resolvedLevel = when (requested) {
                    "off", "none", "minimal" -> if (supportsMinimal) "minimal" else "low"
                    "low", "medium", "high" -> requested
                    "xhigh" -> if (supportsXHigh) "xhigh" else "high"
                    else -> if (supportsMinimal) "minimal" else "low"
                }
                buildJsonObject { put("thinkingLevel", resolvedLevel) }
            }
        }
    }

    private fun buildLegacyBudgetConfig(normalizedModel: String, requested: String): JsonObject? {
        val budget = when (requested) {
            "off", "none", "minimal" -> if (normalizedModel.contains("pro")) MIN_PRO_25_THINKING_BUDGET else 0
            "low" -> LOW_25_THINKING_BUDGET
            "medium" -> MEDIUM_25_THINKING_BUDGET
            "high", "xhigh" -> HIGH_25_THINKING_BUDGET
            else -> return null
        }
        return buildJsonObject { put("thinkingBudget", budget) }
    }
}
