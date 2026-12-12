package com.topikmock.topik.domain.engine

import com.topikmock.topik.domain.model.ConversationSetResponseDto
import com.topikmock.topik.domain.model.DialogueBatchResponseDto
import com.topikmock.topik.domain.model.MonologueSetResponseDto
import com.topikmock.topik.domain.model.ReadingFillBatchResponseDto
import com.topikmock.topik.domain.model.ReadingPassageSetResponseDto
import com.topikmock.topik.domain.model.WritingGradeResponseDto
import com.topikmock.topik.domain.model.WritingTaskSetResponseDto

/** LLM が返した JSON が TOPIK の構造条件を満たすか決定的に検証する。 */
object QuestionValidator {
    private const val STANDARD_CHOICES = 4
    private const val WRITING_TASK_COUNT = 4
    private const val BLANK_TOKEN = "____"
    private const val MIN_DIALOGUE_TURNS = 2
    private const val SPEAKER_MALE = "남자"
    private const val SPEAKER_FEMALE = "여자"
    private val DIALOGUE_SPEAKERS = setOf(SPEAKER_MALE, SPEAKER_FEMALE)
    private val SPEAKER_LABEL_PATTERN = Regex("""(?m)^\s*(남자|여자|남|여|화자|SPEAKER)\s*[:：]""")
    private const val MAX_WRITING_SCORE = 100

    fun validateDialogueBatch(dto: DialogueBatchResponseDto, expectedCount: Int, optionCount: Int): List<String> {
        val errors = mutableListOf<String>()
        if (dto.questions.size != expectedCount) {
            errors += "Listening dialogue: expected $expectedCount questions, got ${dto.questions.size}."
        }
        dto.questions.forEachIndexed { idx, q ->
            if (q.turns.size < MIN_DIALOGUE_TURNS) {
                errors += "Dialogue[$idx] needs at least $MIN_DIALOGUE_TURNS turns, got ${q.turns.size}."
            }
            if (q.turns.any { it.text.isBlank() }) errors += "Dialogue[$idx] has blank turn text."
            if (q.turns.none { it.speaker == SPEAKER_FEMALE } || q.turns.none { it.speaker == SPEAKER_MALE }) {
                errors += "Dialogue[$idx] must include both $SPEAKER_MALE and $SPEAKER_FEMALE."
            }
            if (q.turns.any { it.speaker !in DIALOGUE_SPEAKERS }) {
                errors += "Dialogue[$idx] has an unsupported speaker label."
            }
            if (q.turns.any { SPEAKER_LABEL_PATTERN.containsMatchIn(it.text) }) {
                errors += "Dialogue[$idx] turn text contains a speaker label; labels are spoken by TTS."
            }
            if (q.turns.any { !KoreanScriptGuard.isSpeakableKorean(it.text) }) {
                errors += "Dialogue[$idx] turn text contains romanization or IPA notation."
            }
            if (q.options.size != optionCount) errors += "Dialogue[$idx] must have $optionCount options."
            if (q.correctIndex !in 0 until optionCount) errors += "Dialogue[$idx] correctIndex out of range."
            if (q.options.any { it.text.isBlank() }) errors += "Dialogue[$idx] has blank option."
            if (q.options.map { it.text.trim() }.distinct().size != optionCount) {
                errors += "Dialogue[$idx] contains duplicate option text."
            }
        }
        return errors
    }

    fun validateConversationSet(
        dto: ConversationSetResponseDto,
        expectGraphic: Boolean,
        questionCount: Int
    ): List<String> {
        val errors = mutableListOf<String>()
        val speakerIds = dto.speakers.map { it.speakerId }.toSet()
        if (dto.speakers.size != 2) errors += "Conversation requires 2 speakers."
        if (dto.turns.isEmpty()) errors += "Conversation turns cannot be empty."
        if (dto.turns.any { it.speakerId !in speakerIds || it.text.isBlank() }) {
            errors += "Conversation contains undefined speakerId or empty turn text."
        }
        if (dto.turns.any { !KoreanScriptGuard.isSpeakableKorean(it.text) }) {
            errors += "Conversation turn text contains romanization or IPA notation."
        }
        if (dto.questions.any { !KoreanScriptGuard.isSpeakableKorean(it.question) }) {
            errors += "Conversation question contains romanization or IPA notation."
        }
        if (expectGraphic && dto.graphic == null) {
            errors += "Conversation graphic expected but graphic object is null."
        }
        dto.graphic?.let { g ->
            if (g.headers.isEmpty() || g.rows.any { it.size != g.headers.size }) {
                errors += "Conversation graphic row width does not match headers."
            }
        }
        if (dto.questions.size != questionCount) {
            errors += "Conversation must have $questionCount questions, got ${dto.questions.size}."
        }
        errors += validateAudioSetQuestions("Conversation", dto.questions)
        return errors
    }

    fun validateMonologueSet(dto: MonologueSetResponseDto, expectGraphic: Boolean, questionCount: Int): List<String> {
        val errors = mutableListOf<String>()
        if (dto.segments.isEmpty() || dto.segments.any { it.text.isBlank() }) {
            errors += "Monologue segments cannot be empty."
        }
        if (dto.segments.any { !KoreanScriptGuard.isSpeakableKorean(it.text) }) {
            errors += "Monologue segment text contains romanization or IPA notation."
        }
        if (expectGraphic && dto.graphic == null) {
            errors += "Monologue graphic expected but graphic object is null."
        }
        dto.graphic?.let { g ->
            if (g.headers.isEmpty() || g.rows.any { it.size != g.headers.size }) {
                errors += "Monologue graphic row width does not match headers."
            }
        }
        if (dto.questions.size != questionCount) {
            errors += "Monologue must have $questionCount questions, got ${dto.questions.size}."
        }
        errors += validateAudioSetQuestions("Monologue", dto.questions)
        return errors
    }

    private fun validateAudioSetQuestions(
        label: String,
        questions: List<com.topikmock.topik.domain.model.AudioSetQuestionDto>
    ): List<String> {
        val errors = mutableListOf<String>()
        questions.forEachIndexed { idx, q ->
            if (q.options.size != STANDARD_CHOICES) errors += "$label Q[$idx] needs $STANDARD_CHOICES options."
            if (q.correctIndex !in 0 until STANDARD_CHOICES) errors += "$label Q[$idx] correctIndex invalid."
            if (q.question.isBlank()) errors += "$label Q[$idx] question is blank."
            if (q.options.map { it.text.trim() }.distinct().size != STANDARD_CHOICES) {
                errors += "$label Q[$idx] has duplicate option text."
            }
        }
        return errors
    }

    fun validateReadingFillBatch(dto: ReadingFillBatchResponseDto, expectedCount: Int): List<String> {
        val errors = mutableListOf<String>()
        if (dto.questions.size != expectedCount) {
            errors += "Reading fill: expected $expectedCount questions, got ${dto.questions.size}."
        }
        dto.questions.forEachIndexed { idx, q ->
            val blankMatches = Regex(Regex.escape(BLANK_TOKEN)).findAll(q.sentenceWithBlank).count()
            if (blankMatches != 1) {
                errors += "Reading fill[$idx] must contain '$BLANK_TOKEN' exactly once (found $blankMatches)."
            }
            if (q.options.size != STANDARD_CHOICES) errors += "Reading fill[$idx] needs $STANDARD_CHOICES options."
            if (q.correctIndex !in 0 until STANDARD_CHOICES) errors += "Reading fill[$idx] correctIndex invalid."
            if (q.options.map { it.text.trim() }.distinct().size != STANDARD_CHOICES) {
                errors += "Reading fill[$idx] has duplicate choice text."
            }
        }
        return errors
    }

    fun validateReadingPassageSet(dto: ReadingPassageSetResponseDto, spec: PassageSetSpec): List<String> {
        val errors = mutableListOf<String>()
        if (dto.documents.size != spec.passageCount) {
            errors += "Reading passage expected ${spec.passageCount} documents, got ${dto.documents.size}."
        }
        if (dto.questions.size != spec.questionCount) {
            errors += "Reading passage expected ${spec.questionCount} questions, got ${dto.questions.size}."
        }
        if (dto.documents.any { it.bodyText.isBlank() }) {
            errors += "Reading passage document body cannot be blank."
        }
        dto.questions.forEachIndexed { idx, q ->
            if (q.options.size != STANDARD_CHOICES) errors += "Reading passage[$idx] needs $STANDARD_CHOICES options."
            if (q.correctIndex !in 0 until STANDARD_CHOICES) errors += "Reading passage[$idx] correctIndex invalid."
            if (q.evidenceDocIndex !in dto.documents.indices) {
                errors += "Reading passage[$idx] evidenceDocIndex ${q.evidenceDocIndex} out of bounds."
            }
        }
        return errors
    }

    fun validateWritingTaskSet(dto: WritingTaskSetResponseDto): List<String> {
        val errors = mutableListOf<String>()
        if (dto.tasks.size != WRITING_TASK_COUNT) {
            errors += "Writing set needs $WRITING_TASK_COUNT tasks, got ${dto.tasks.size}."
        }
        val expected = mapOf(
            "SHORT_51" to 10,
            "SHORT_52" to 10,
            "EXPLANATORY_53" to 30,
            "ARGUMENTATIVE_54" to 50
        )
        expected.forEach { (type, score) ->
            val task = dto.tasks.firstOrNull { it.type == type }
            if (task == null) {
                errors += "Writing set is missing $type."
            } else if (task.maxScore != score) {
                errors += "$type maxScore must be $score."
            }
        }
        dto.tasks.forEach { t ->
            if (t.promptKo.isBlank()) errors += "Writing task promptKo is blank."
            if (t.promptJa.isBlank()) errors += "Writing task promptJa is blank."
            if (t.requirements.isEmpty()) errors += "Writing task needs requirements."
            if (t.minChars <= 0) errors += "Writing task minChars must be positive."
            if (t.maxChars < t.minChars) errors += "Writing task maxChars must be >= minChars."
            if (t.referenceAnswer.isBlank()) errors += "Writing task reference answer is blank."
        }
        return errors
    }

    fun validateWritingGrade(dto: WritingGradeResponseDto): List<String> {
        val errors = mutableListOf<String>()
        if (dto.score !in 0..MAX_WRITING_SCORE) {
            errors += "Writing grade score must be 0..$MAX_WRITING_SCORE."
        }
        if (dto.feedbackJa.isBlank()) errors += "Writing grade feedback is blank."
        if (dto.modelAnswer.isBlank()) errors += "Writing grade model answer is blank."
        return errors
    }
}
