package com.topikmock.topik.data.remote.openrouter

import androidx.test.core.app.ApplicationProvider
import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.domain.gateway.AiModelConfig
import com.topikmock.topik.domain.gateway.AiProvider
import com.topikmock.topik.domain.gateway.ApiKeyProvider
import com.topikmock.topik.domain.gateway.StructuredLlmClient
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.KoreanVoice
import com.topikmock.topik.domain.model.ListeningTurn
import com.topikmock.topik.domain.model.QuestionAudioSpec
import com.topikmock.topik.domain.model.QuestionOption
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import java.io.File
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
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
class OpenRouterRestClientTest {
    private lateinit var server: MockWebServer
    private val fakeKeyProvider = object : ApiKeyProvider {
        var openRouterKey: String? = "sk-or-test-key"
        override suspend fun getApiKey(): String? = openRouterKey
        override suspend fun saveApiKey(rawKey: String) {
            openRouterKey = rawKey
        }
        override suspend fun clearApiKey() {
            openRouterKey = null
        }
        override suspend fun getApiKeyForProvider(provider: AiProvider): String? = openRouterKey
        override suspend fun saveApiKeyForProvider(provider: AiProvider, rawKey: String) {
            openRouterKey = rawKey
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
    fun chatCompletion_deepSeekTextOnly_omitsImageUrlAndStripsCodeFence() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "choices": [
                    {
                      "message": {
                        "content": "```json\n{\"questions\":[]}\n```"
                      }
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        val client = OpenRouterRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))
        val result = client.createStructuredChatCompletion(
            modelId = "deepseek/deepseek-v4-flash-0731",
            systemInstruction = "System",
            userPrompt = "Describe photo",
            responseJsonSchema = """{"type":"object","properties":{"questions":{"type":"array"}}}""",
            thinkingLevel = "medium",
            imageBytes = byteArrayOf(1, 2, 3),
            imageMimeType = "image/jpeg"
        )
        assertEquals("""{"questions":[]}""", result)

        val req = server.takeRequest()
        assertEquals("Bearer sk-or-test-key", req.getHeader("Authorization"))
        val sentBody = req.body.readUtf8()
        assertTrue(sentBody.contains("\"json_schema\""))
        assertTrue(sentBody.contains("\"temperature\":0.9"))
        assertFalse(sentBody.contains("image_url"))
    }

    @Test
    fun chatCompletion_visionModel_attachesBase64ImageUrl() = runTest {
        server.enqueue(
            MockResponse().setBody("""{"choices":[{"message":{"content":"{\"ok\":true}"}}]}""")
        )
        val client = OpenRouterRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))
        val out = client.createStructuredChatCompletion(
            modelId = "deepseek/deepseek-v4.1-flash",
            systemInstruction = "System",
            userPrompt = "Describe photo",
            responseJsonSchema = """{"type":"object"}""",
            thinkingLevel = "low",
            imageBytes = byteArrayOf(10, 20, 30),
            imageMimeType = "image/jpeg"
        )
        assertEquals("""{"ok":true}""", out)
        val sentBody = server.takeRequest().body.readUtf8()
        assertTrue(sentBody.contains("image_url"))
        assertTrue(sentBody.contains("data:image/jpeg;base64,"))
    }

    @Test
    fun chatCompletion_fallsBackToJsonObjectOnSchema400Error() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400).setBody("""{"error":{"message":"json_schema not supported"}}""")
        )
        server.enqueue(
            MockResponse().setBody("""{"choices":[{"message":{"content":"{\"ok\":true}"}}]}""")
        )
        val client = OpenRouterRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))
        val out = client.createStructuredChatCompletion(
            modelId = "deepseek/deepseek-v4-flash-0731",
            systemInstruction = "System",
            userPrompt = "Prompt",
            responseJsonSchema = """{"type":"object"}""",
            thinkingLevel = "medium"
        )
        assertEquals("""{"ok":true}""", out)
        val firstReq = server.takeRequest().body.readUtf8()
        val secondReq = server.takeRequest().body.readUtf8()
        assertTrue(firstReq.contains("json_schema"))
        assertTrue(secondReq.contains("json_object"))
        assertTrue(secondReq.contains(""""effort":"low""""))
    }

    @Test
    fun chatCompletion_thinkingOff_mapsReasoningPerModelAndFallsBackOnMandatoryError() = runTest {
        repeat(3) {
            server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"{\"ok\":true}"}}]}"""))
        }
        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"error":{"message":"Reasoning is mandatory for this endpoint and effort none is not supported"}}"""
            )
        )
        server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"{\"ok\":true}"}}]}"""))

        val client = OpenRouterRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))

        client.createStructuredChatCompletion(
            modelId = "deepseek/deepseek-v4-flash-0731",
            systemInstruction = "System",
            userPrompt = "Prompt",
            responseJsonSchema = """{"type":"object"}""",
            thinkingLevel = StructuredLlmClient.THINKING_OFF
        )
        assertTrue(server.takeRequest().body.readUtf8().contains(""""reasoning":{"effort":"none"}"""))

        client.createStructuredChatCompletion(
            modelId = "google/gemini-4-hydrogen",
            systemInstruction = "System",
            userPrompt = "Prompt",
            responseJsonSchema = """{"type":"object"}""",
            thinkingLevel = StructuredLlmClient.THINKING_OFF
        )
        assertTrue(server.takeRequest().body.readUtf8().contains(""""reasoning":{"effort":"low"}"""))

        client.createStructuredChatCompletion(
            modelId = "google/gemini-3.5-flash-lite",
            systemInstruction = "System",
            userPrompt = "Prompt",
            responseJsonSchema = """{"type":"object"}""",
            thinkingLevel = StructuredLlmClient.THINKING_OFF
        )
        assertTrue(server.takeRequest().body.readUtf8().contains(""""reasoning":{"effort":"minimal"}"""))

        val out = client.createStructuredChatCompletion(
            modelId = "custom/mandatory-reasoning-model",
            systemInstruction = "System",
            userPrompt = "Prompt",
            responseJsonSchema = """{"type":"object"}""",
            thinkingLevel = StructuredLlmClient.THINKING_OFF
        )
        assertEquals("""{"ok":true}""", out)
        val initialAttempt = server.takeRequest().body.readUtf8()
        val retryAttempt = server.takeRequest().body.readUtf8()
        assertTrue(initialAttempt.contains(""""effort":"none""""))
        assertTrue(retryAttempt.contains(""""effort":"low""""))
        assertTrue(retryAttempt.contains("json_schema"))
    }

    @Test
    fun checkConnectionAndKey_parsesFreeTierAndModels() = runTest {
        server.enqueue(
            MockResponse().setBody("""{"data":{"label":"my-key","is_free_tier":true,"limit_remaining":null}}""")
        )
        server.enqueue(
            MockResponse().setBody(
                """{"data":[{"id":"deepseek/deepseek-v4-flash-0731","name":"DeepSeek V4 Flash"}]}"""
            )
        )
        val client = OpenRouterRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))
        val keyStatus = client.checkConnectionAndKey()
        val models = client.listModels()
        assertTrue(keyStatus.isFreeTier)
        assertEquals(1, models.size)
        assertEquals("deepseek/deepseek-v4-flash-0731", models.first().id)
    }

    @Test
    fun audioSynthesizer_heygenWraps44kPcmAndMonologueReusesGroupAudio() = runTest {
        val cache = AudioCacheManager(ApplicationProvider.getApplicationContext())
        cache.clearAllAudio()
        val client = OpenRouterRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))
        val synthesizer = OpenRouterAudioSynthesizer(client, cache)

        val fakePcm = ByteArray(100) { 1 }
        server.enqueue(MockResponse().setBody(Buffer().write(fakePcm)))
        server.enqueue(MockResponse().setBody(Buffer().write(fakePcm)))
        val heygenConfig = AiModelConfig.defaultForProvider(AiProvider.OPEN_ROUTER).copy(
            ttsConversationModel = "heygen/heygen-voice-1-turbo:free",
            ttsSingleModel = "heygen/heygen-voice-1-turbo:free"
        )
        val p2Q = sampleListeningQuestion(TopikPart.LISTENING_CONVERSATION, group = "p2_s0", indexInUnit = 0)
        val heygenVoiced = synthesizer.synthesizeForQuestion("or_test_heygen", p2Q, heygenConfig)
        val wavFile = File(heygenVoiced.audioSpec!!.mainAudioPath!!)
        val wavBytes = wavFile.readBytes()
        assertEquals("RIFF", String(wavBytes.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals(AudioCacheManager.SAMPLE_RATE_44K, readLittleEndianInt(wavBytes, 24))

        val fakeMp3 = byteArrayOf(0x49, 0x44, 0x33, 0x04)
        repeat(4) { server.enqueue(MockResponse().setBody(Buffer().write(fakeMp3))) }
        val kokoroConfig = AiModelConfig.defaultForProvider(AiProvider.OPEN_ROUTER)
        val q0 = sampleListeningQuestion(TopikPart.LISTENING_MONOLOGUE, group = "p3_s0", indexInUnit = 0)
        val q1 = sampleListeningQuestion(TopikPart.LISTENING_MONOLOGUE, group = "p3_s0", indexInUnit = 1)
        val q2 = sampleListeningQuestion(TopikPart.LISTENING_MONOLOGUE, group = "p3_s0", indexInUnit = 2)

        val v0 = synthesizer.synthesizeForQuestion("or_test_kokoro", q0, kokoroConfig)
        val v1 = synthesizer.synthesizeForQuestion("or_test_kokoro", q1, kokoroConfig)
        val v2 = synthesizer.synthesizeForQuestion("or_test_kokoro", q2, kokoroConfig)
        assertEquals(v0.audioSpec!!.mainAudioPath, v1.audioSpec!!.mainAudioPath)
        assertEquals(v0.audioSpec.mainAudioPath, v2.audioSpec!!.mainAudioPath)
        assertEquals(6, server.requestCount)
    }

    @Test
    fun audioSynthesizer_shortDialogue_speaksOnlyTurnText() = runTest {
        val cache = AudioCacheManager(ApplicationProvider.getApplicationContext())
        cache.clearAllAudio()
        val client = OpenRouterRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))
        val synthesizer = OpenRouterAudioSynthesizer(client, cache)

        val fakeMp3 = byteArrayOf(0x49, 0x44, 0x33, 0x04)
        repeat(2) { server.enqueue(MockResponse().setBody(Buffer().write(fakeMp3))) }
        val config = AiModelConfig.defaultForProvider(AiProvider.OPEN_ROUTER)
        val question = sampleListeningQuestion(TopikPart.LISTENING_SHORT, "p1_s0", 0).copy(
            prompt = "남자: 회의가 곧 시작됩니다.\n여자: 네, 화요일 아침에 시작합니다."
        )

        val synthesized = synthesizer.synthesizeForQuestion("or_short_dialogue", question, config)

        assertEquals(2, synthesized.audioSpec!!.segmentAudioPaths.size)
        val bodies = (1..2).map { server.takeRequest().body.readUtf8() }
        bodies.forEach { body ->
            assertFalse(body.contains("남자"))
            assertFalse(body.contains("여자"))
        }
    }

    @Test
    fun generateImage_museImage_sendsImagesEndpointAndDecodesBase64() = runTest {
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val b64 = java.util.Base64.getEncoder().encodeToString(fakeJpeg)
        server.enqueue(MockResponse().setBody("""{"data":[{"b64_json":"$b64"}]}"""))
        val client = OpenRouterRestClient(fakeKeyProvider, baseUrl = server.url("").toString().trimEnd('/'))
        val (bytes, mime) = client.generateImage("meta/muse-image", "A technician in a lab.")
        assertEquals("image/jpeg", mime)
        assertEquals(4, bytes.size)

        val recorded = server.takeRequest()
        assertEquals("/api/v1/images", recorded.path)
        val sent = recorded.body.readUtf8()
        assertTrue(sent.contains("\"meta/muse-image\""))
        assertTrue(sent.contains("\"aspect_ratio\":\"4:3\""))
        assertTrue(sent.contains("\"output_format\":\"jpeg\""))
    }

    private fun readLittleEndianInt(bytes: ByteArray, offset: Int): Int = (bytes[offset].toInt() and 0xFF) or
        ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
        ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
        ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun sampleListeningQuestion(part: TopikPart, group: String, indexInUnit: Int): ExamQuestion = ExamQuestion(
        questionId = "${group}_$indexInUnit",
        setGroupId = group,
        section = ExamSection.LISTENING,
        unit = ExamUnit.UNIT_1,
        part = part,
        indexInUnit = indexInUnit,
        globalNumber = indexInUnit + 1,
        level = TopikLevel.LEVEL_3,
        topic = "회의",
        prompt = "회의는 언제 시작합니까?",
        options = listOf("월요일", "화요일", "수요일", "금요일").mapIndexed { i, t ->
            QuestionOption(('A' + i).toString(), t)
        },
        correctIndex = 1,
        explanationJa = "解説",
        listeningTurns = listOf(
            ListeningTurn(
                speakerId = "SPEAKER_A",
                voice = KoreanVoice.FEMALE_WARM,
                text = "회의가 곧 시작됩니다.",
                ttsStyleHint = "neutral"
            ),
            ListeningTurn(
                speakerId = "SPEAKER_B",
                voice = KoreanVoice.MALE_CALM,
                text = "네, 화요일 아침에 시작합니다.",
                ttsStyleHint = "neutral"
            )
        ),
        audioSpec = QuestionAudioSpec(
            audioGroupId = group,
            preReadSeconds = 5,
            postAnswerPauseSeconds = 5
        )
    )
}
