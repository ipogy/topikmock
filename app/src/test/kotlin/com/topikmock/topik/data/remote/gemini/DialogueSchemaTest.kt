package com.topikmock.topik.data.remote.gemini

import com.topikmock.topik.domain.engine.QuestionValidator
import com.topikmock.topik.domain.model.DialogueBatchResponseDto
import com.topikmock.topik.domain.model.DialogueOptionDto
import com.topikmock.topik.domain.model.DialogueQuestionDto
import com.topikmock.topik.domain.model.DialogueTurnDto
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.KoreanVoice
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DialogueSchemaTest {
    @Test
    fun validator_rejectsSpeakerLabelsInsideTurnText() {
        val dto = batch(
            turns = listOf(
                DialogueTurnDto("남자", "남자: 회의가 곧 시작됩니다."),
                DialogueTurnDto("여자", "네, 곧 시작해요.")
            )
        )

        val errors = QuestionValidator.validateDialogueBatch(dto, expectedCount = 1, optionCount = 4)

        assertTrue(errors.any { it.contains("speaker label") })
    }

    @Test
    fun validator_requiresBothSpeakers() {
        val dto = batch(
            turns = listOf(
                DialogueTurnDto("남자", "회의가 곧 시작됩니다."),
                DialogueTurnDto("남자", "네, 알겠습니다.")
            )
        )

        val errors = QuestionValidator.validateDialogueBatch(dto, expectedCount = 1, optionCount = 4)

        assertTrue(errors.any { it.contains("must include both") })
    }

    @Test
    fun mapper_separatesSpeakersFromSpokenText() {
        val dto = batch(
            turns = listOf(
                DialogueTurnDto("남자", "회의가 곧 시작됩니다.", translationJa = "会議がまもなく始まります。"),
                DialogueTurnDto("여자", "네, 화요일 아침에 시작합니다.", translationJa = "はい、火曜日の朝に始まります。")
            )
        )

        val question = GeminiQuestionMapper.mapDialogueBatch(
            dto = dto,
            part = TopikPart.LISTENING_SHORT,
            unit = ExamUnit.UNIT_1,
            startIndex = 0,
            startGlobal = 1,
            level = TopikLevel.LEVEL_2
        ).single()

        assertEquals(ExamSection.LISTENING, question.section)
        assertEquals("SPEAKER_B", question.listeningTurns[0].speakerId)
        assertEquals(KoreanVoice.MALE_CALM, question.listeningTurns[0].voice)
        assertEquals("SPEAKER_A", question.listeningTurns[1].speakerId)
        assertEquals(KoreanVoice.FEMALE_WARM, question.listeningTurns[1].voice)
        assertEquals(
            listOf("회의가 곧 시작됩니다.", "네, 화요일 아침에 시작합니다."),
            question.listeningTurns.map { it.text }
        )
        assertEquals("남자: 회의가 곧 시작됩니다.\n여자: 네, 화요일 아침에 시작합니다.", question.prompt)
        assertEquals("남자: 会議がまもなく始まります。\n여자: はい、火曜日の朝に始まります。", question.promptJa)
        assertTrue(question.listeningTurns.none { it.text.contains("남자:") || it.text.contains("여자:") })
    }

    @Test
    fun validator_rejectsIpaOrRomanizationInTurnText() {
        val dto = batch(
            turns = listOf(
                DialogueTurnDto("남자", "회의가 곧 시작됩니다 [ˈhoi]."),
                DialogueTurnDto("여자", "annyeonghaseyo")
            )
        )

        val errors = QuestionValidator.validateDialogueBatch(dto, expectedCount = 1, optionCount = 4)

        assertTrue(errors.any { it.contains("IPA notation") })
    }

    @Test
    fun schema_isValidJsonAndDescribesTurns() {
        val schema = kotlinx.serialization.json.Json.parseToJsonElement(
            GeminiJsonSchemas.dialogueBatchSchema(expectedCount = 2, optionCount = 4)
        ).toString()

        assertTrue(schema.contains("\"turns\""))
        assertTrue(schema.contains("\"speaker\""))
        assertTrue(schema.contains("남자"))
        assertTrue(!schema.contains("\"promptRomanization\""))
    }

    private fun batch(turns: List<DialogueTurnDto>): DialogueBatchResponseDto = DialogueBatchResponseDto(
        questions = listOf(
            DialogueQuestionDto(
                scenario = "회의",
                turns = turns,
                options = listOf("A", "B", "C", "D").map {
                    DialogueOptionDto(label = it, text = "선택지 $it", translationJa = "選択肢 $it")
                },
                correctIndex = 1,
                explanationJa = "解説"
            )
        )
    )
}
