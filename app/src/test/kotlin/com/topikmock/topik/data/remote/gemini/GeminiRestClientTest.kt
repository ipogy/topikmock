package com.topikmock.topik.data.remote.gemini

import android.util.Base64
import com.topikmock.topik.domain.gateway.ApiKeyProvider
import com.topikmock.topik.domain.gateway.StructuredLlmClient
import com.topikmock.topik.domain.model.KoreanVoice
import com.topikmock.topik.domain.model.ListeningTurn
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiRestClientTest {
    private lateinit var server: MockWebServer
    private val fakeKeyProvider = object : ApiKeyProvider {
        var key: String? = "test-secret-key-12345"
        override suspend fun getApiKey(): String? = key
        override suspend fun saveApiKey(rawKey: String) {
            key = rawKey
        }
        override suspend fun clearApiKey() {
            key = null
        }
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun listModels_sendsHeaderKeyAndStripsPrefix() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "models": [
                    {"name": "models/gemini-4-hydrogen", "displayName": "Gemini 4 Hydrogen"},
                    {"name": "models/gemini-3.8-flash-tts", "displayName": "Gemini 3.8 Flash TTS"}
                  ]
                }
                """.trimIndent()
            )
        )
        val client = GeminiRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))
        val models = client.listModels()
        assertEquals(2, models.size)
        assertEquals("gemini-4-hydrogen", models[0].id)

        val recorded = server.takeRequest()
        assertEquals("test-secret-key-12345", recorded.getHeader("x-goog-api-key"))
        assertFalse(recorded.path.orEmpty().contains("test-secret-key-12345"))
    }

    @Test
    fun generateStructuredJson_retriesOn429AndExtractsJson() = runTest {
        server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":{"message":"Rate limit"}}"""))
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          {"text": "{\"questions\":[]}"}
                        ]
                      }
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        val client = GeminiRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))
        val out = client.generateStructuredJson(
            modelId = "gemini-4-hydrogen",
            systemInstruction = "System",
            userPrompt = "Prompt",
            responseJsonSchema = GeminiJsonSchemas.readingFillBatchSchema(5),
            thinkingLevel = "low"
        )
        assertEquals("""{"questions":[]}""", out)
        assertEquals(2, server.requestCount)
        val req = server.takeRequest()
        val body = req.body.readUtf8()
        assertTrue(body.contains("application/json"))
        assertTrue(body.contains("responseJsonSchema"))
        assertTrue(body.contains("thinkingLevel"))
    }

    @Test
    fun ttsClient_sendsMultiSpeakerConfigAndDecodesWav() = runTest {
        val sampleWav = byteArrayOf(82, 73, 70, 70, 1, 2, 3, 4)
        val b64 = Base64.encodeToString(sampleWav, Base64.NO_WRAP)
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          {"inlineData": {"mimeType": "audio/wav", "data": "$b64"}}
                        ]
                      }
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        val restClient = GeminiRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))
        val tts = GoogleGeminiTtsClient(restClient)
        val decoded = tts.synthesizeConversationWav(
            modelId = "gemini-3.8-flash-tts",
            turns = listOf(
                ListeningTurn("SPEAKER_A", "매니저", KoreanVoice.FEMALE_WARM, "안녕하세요.", "こんにちは"),
                ListeningTurn("SPEAKER_B", "점원", KoreanVoice.MALE_CALM, "어서 오세요.", "いらっしゃいませ")
            ),
            speakerVoices = mapOf("SPEAKER_A" to "Puck", "SPEAKER_B" to "Kore")
        )
        assertArrayEquals(sampleWav, decoded)
        val reqBody = server.takeRequest().body.readUtf8()
        assertTrue(reqBody.contains("multiSpeakerVoiceConfig"))
        assertTrue(reqBody.contains("AUDIO"))
    }

    @Test
    fun generateStructuredJson_thinkingOff_selectsMinimalOrLowestSupportedAndSkipsThoughtParts() = runTest {
        val responseBody = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {"thought": true, "text": "internal thought"},
                      {"text": "{\"questions\":[]}"}
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        repeat(4) { server.enqueue(MockResponse().setBody(responseBody)) }

        val client = GeminiRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))
        val schema = """{"type":"object"}"""

        val out1 = client.generateStructuredJson(
            modelId = "gemini-4-hydrogen",
            systemInstruction = "System",
            userPrompt = "Prompt",
            responseJsonSchema = schema,
            thinkingLevel = StructuredLlmClient.THINKING_OFF
        )
        assertEquals("""{"questions":[]}""", out1)
        val hydrogenBody = server.takeRequest().body.readUtf8()
        assertTrue(hydrogenBody.contains(""""thinkingLevel":"low""""))

        client.generateStructuredJson(
            modelId = "gemini-3.8-flash",
            systemInstruction = "System",
            userPrompt = "Prompt",
            responseJsonSchema = schema,
            thinkingLevel = StructuredLlmClient.THINKING_OFF
        )
        val flash38Body = server.takeRequest().body.readUtf8()
        assertTrue(flash38Body.contains(""""thinkingLevel":"low""""))

        client.generateStructuredJson(
            modelId = "gemini-3.5-flash-lite",
            systemInstruction = "System",
            userPrompt = "Prompt",
            responseJsonSchema = schema,
            thinkingLevel = StructuredLlmClient.THINKING_OFF
        )
        val flashLiteBody = server.takeRequest().body.readUtf8()
        assertTrue(flashLiteBody.contains(""""thinkingLevel":"minimal""""))

        client.generateStructuredJson(
            modelId = "gemini-2.5-flash-lite",
            systemInstruction = "System",
            userPrompt = "Prompt",
            responseJsonSchema = schema,
            thinkingLevel = StructuredLlmClient.THINKING_OFF
        )
        val flash25Body = server.takeRequest().body.readUtf8()
        assertTrue(flash25Body.contains(""""thinkingBudget":0"""))
        assertFalse(flash25Body.contains("thinkingLevel"))
    }
}
