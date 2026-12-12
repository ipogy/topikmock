package com.topikmock.topik.data.remote.gemini

import com.topikmock.topik.domain.gateway.ListeningTtsClient
import com.topikmock.topik.domain.gateway.StructuredLlmClient
import com.topikmock.topik.domain.model.KoreanVoice
import com.topikmock.topik.domain.model.ListeningTurn
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Google Gemini implementation of [StructuredLlmClient]. */
class GoogleGeminiLlmClient(private val restClient: GeminiRestClient) : StructuredLlmClient {
    override suspend fun generateJson(
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        responseJsonSchema: String,
        thinkingLevel: String
    ): String = restClient.generateStructuredJson(
        modelId = modelId,
        systemInstruction = systemInstruction,
        userPrompt = userPrompt,
        responseJsonSchema = responseJsonSchema,
        thinkingLevel = thinkingLevel
    )
}

/** Google Gemini Speech Generation implementation of [ListeningTtsClient]. */
class GoogleGeminiTtsClient(private val restClient: GeminiRestClient) : ListeningTtsClient {
    override suspend fun synthesizeSingleSpeakerWav(
        modelId: String,
        text: String,
        voice: KoreanVoice,
        styleHint: String,
        voiceName: String
    ): ByteArray {
        val stylePrompt = listOf(voice.styleDirective, styleHint)
            .filter { it.isNotBlank() }
            .joinToString(", ")
        val parts = buildJsonArray {
            add(
                buildJsonObject {
                    put("text", text)
                    put("speech_metadata", buildJsonObject { put("style", stylePrompt) })
                }
            )
        }
        val speechConfig = buildJsonObject {
            put(
                "voiceConfig",
                buildJsonObject {
                    put("prebuiltVoiceConfig", buildJsonObject { put("voiceName", voiceName) })
                }
            )
        }
        return restClient.generateAudio(modelId = modelId, speechParts = parts, speechConfig = speechConfig)
    }

    override suspend fun synthesizeConversationWav(
        modelId: String,
        turns: List<ListeningTurn>,
        speakerVoices: Map<String, String>
    ): ByteArray {
        val parts = buildJsonArray {
            turns.forEach { turn ->
                val style = listOf(turn.voice.styleDirective, turn.ttsStyleHint)
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
                add(
                    buildJsonObject {
                        put("text", turn.text)
                        put(
                            "speech_metadata",
                            buildJsonObject {
                                put("speaker", turn.speakerId)
                                put("style", style)
                            }
                        )
                    }
                )
            }
        }
        val speakerConfigs = buildJsonArray {
            speakerVoices.forEach { (speakerId, voiceName) ->
                add(
                    buildJsonObject {
                        put("speaker", speakerId)
                        put(
                            "voiceConfig",
                            buildJsonObject {
                                put("prebuiltVoiceConfig", buildJsonObject { put("voiceName", voiceName) })
                            }
                        )
                    }
                )
            }
        }
        val speechConfig = buildJsonObject {
            put(
                "multiSpeakerVoiceConfig",
                buildJsonObject { put("speakerVoiceConfigs", speakerConfigs) }
            )
        }
        return restClient.generateAudio(modelId = modelId, speechParts = parts, speechConfig = speechConfig)
    }
}
