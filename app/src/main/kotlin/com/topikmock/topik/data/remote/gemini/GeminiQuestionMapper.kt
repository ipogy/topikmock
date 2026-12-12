package com.topikmock.topik.data.remote.gemini

import com.topikmock.topik.domain.model.ConversationSetResponseDto
import com.topikmock.topik.domain.model.DialogueBatchResponseDto
import com.topikmock.topik.domain.model.DocumentPassage
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.GraphicDto
import com.topikmock.topik.domain.model.GraphicTableData
import com.topikmock.topik.domain.model.KoreanVoice
import com.topikmock.topik.domain.model.ListeningTurn
import com.topikmock.topik.domain.model.MonologueSetResponseDto
import com.topikmock.topik.domain.model.QuestionAudioSpec
import com.topikmock.topik.domain.model.QuestionOption
import com.topikmock.topik.domain.model.ReadingFillBatchResponseDto
import com.topikmock.topik.domain.model.ReadingPassageSetResponseDto
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import java.util.UUID
import kotlin.random.Random

/** 検証済み DTO を [ExamQuestion] に変換する。 */
internal object GeminiQuestionMapper {
    private const val DIALOGUE_ANSWER_PAUSE_SECONDS = 5
    private const val AUDIO_SET_PREREAD_SECONDS = 10
    private const val AUDIO_SET_ANSWER_PAUSE_SECONDS = 8
    private const val SPEAKER_FEMALE = "SPEAKER_A"
    private const val SPEAKER_MALE = "SPEAKER_B"

    fun mapDialogueBatch(
        dto: DialogueBatchResponseDto,
        part: TopikPart,
        unit: ExamUnit,
        startIndex: Int,
        startGlobal: Int,
        level: TopikLevel,
        random: Random = Random.Default
    ): List<ExamQuestion> = dto.questions.mapIndexed { idx, q ->
        val rawOptions = q.options.map { opt ->
            QuestionOption(opt.label, opt.text, opt.translationJa, opt.distractorTrapType, opt.romanization)
        }
        val (shuffledOptions, shuffledCorrectIdx) = randomizeOptionOrder(rawOptions, q.correctIndex, random)
        val turns = q.turns.map { turn ->
            val isFemale = turn.speaker.contains("여")
            ListeningTurn(
                speakerId = if (isFemale) SPEAKER_FEMALE else SPEAKER_MALE,
                roleName = turn.speaker.trim(),
                voice = if (isFemale) KoreanVoice.FEMALE_WARM else KoreanVoice.MALE_CALM,
                text = turn.text.trim(),
                translationJa = turn.translationJa.trim(),
                romanization = turn.romanization.trim(),
                ttsStyleHint = "natural conversational Korean"
            )
        }
        ExamQuestion(
            questionId = UUID.randomUUID().toString(),
            setGroupId = "${part.name.lowercase()}_${startIndex + idx}",
            section = ExamSection.LISTENING,
            unit = unit,
            part = part,
            indexInUnit = startIndex + idx,
            globalNumber = startGlobal + idx,
            level = level,
            topic = q.scenario,
            prompt = joinScript(turns) { it.text },
            promptRomanization = joinScript(turns) { it.romanization },
            promptJa = joinScript(turns) { it.translationJa },
            options = shuffledOptions,
            correctIndex = shuffledCorrectIdx,
            explanationJa = q.explanationJa,
            listeningTurns = turns,
            audioSpec = QuestionAudioSpec(
                audioGroupId = "${part.name.lowercase()}_${startIndex + idx}",
                postAnswerPauseSeconds = DIALOGUE_ANSWER_PAUSE_SECONDS,
                voicesLabel = turns.joinToString("/") { it.voice.code }
            )
        )
    }

    private fun joinScript(turns: List<ListeningTurn>, selector: (ListeningTurn) -> String): String =
        turns.joinToString("\n") { turn ->
            "${turn.roleName}: ${selector(turn)}".trimEnd()
        }

    fun mapConversationSet(
        dto: ConversationSetResponseDto,
        part: TopikPart,
        unit: ExamUnit,
        startIndex: Int,
        startGlobal: Int,
        level: TopikLevel,
        random: Random = Random.Default
    ): List<ExamQuestion> {
        val groupId = "${part.name.lowercase()}_${UUID.randomUUID()}"
        val speakerMeta = dto.speakers.associateBy { it.speakerId }
        val turns = dto.turns.map { t ->
            val spk = speakerMeta[t.speakerId]
            ListeningTurn(
                speakerId = t.speakerId,
                roleName = spk?.roleName ?: t.speakerId,
                voice = parseVoice(spk?.voice ?: "F1"),
                text = t.text,
                translationJa = t.translationJa,
                ttsStyleHint = t.ttsStyleHint
            )
        }
        val graphic = dto.graphic?.toGraphicTableData()
        val voiceLabel = dto.speakers.joinToString(" / ") { parseVoice(it.voice).code }
        return dto.questions.mapIndexed { idx, q ->
            val rawOptions = q.options.map {
                QuestionOption(it.label, it.text, it.translationJa, romanization = it.romanization)
            }
            val (shuffledOptions, shuffledCorrectIdx) = randomizeOptionOrder(rawOptions, q.correctIndex, random)
            ExamQuestion(
                questionId = UUID.randomUUID().toString(),
                setGroupId = groupId,
                section = ExamSection.LISTENING,
                unit = unit,
                part = part,
                indexInUnit = startIndex + idx,
                globalNumber = startGlobal + idx,
                level = level,
                topic = dto.topic,
                prompt = q.question,
                promptRomanization = q.questionRomanization,
                promptJa = q.questionJa,
                options = shuffledOptions,
                correctIndex = shuffledCorrectIdx,
                explanationJa = q.explanationJa,
                evidenceQuote = q.evidenceQuote,
                graphicTable = graphic,
                listeningTurns = turns,
                audioSpec = QuestionAudioSpec(
                    audioGroupId = groupId,
                    preReadSeconds = if (idx == 0) AUDIO_SET_PREREAD_SECONDS else 0,
                    postAnswerPauseSeconds = AUDIO_SET_ANSWER_PAUSE_SECONDS,
                    voicesLabel = voiceLabel
                ),
                vocabulary = dto.vocabulary
            )
        }
    }

    fun mapMonologueSet(
        dto: MonologueSetResponseDto,
        part: TopikPart,
        unit: ExamUnit,
        startIndex: Int,
        startGlobal: Int,
        level: TopikLevel,
        random: Random = Random.Default
    ): List<ExamQuestion> {
        val groupId = "${part.name.lowercase()}_${UUID.randomUUID()}"
        val voice = parseVoice(dto.speaker.voice)
        val turns = dto.segments.map { seg ->
            ListeningTurn("SPEAKER", dto.speaker.roleName, voice, seg.text, seg.translationJa, seg.ttsStyleHint)
        }
        val graphic = dto.graphic?.toGraphicTableData()
        return dto.questions.mapIndexed { idx, q ->
            val rawOptions = q.options.map {
                QuestionOption(it.label, it.text, it.translationJa, romanization = it.romanization)
            }
            val (shuffledOptions, shuffledCorrectIdx) = randomizeOptionOrder(rawOptions, q.correctIndex, random)
            ExamQuestion(
                questionId = UUID.randomUUID().toString(),
                setGroupId = groupId,
                section = ExamSection.LISTENING,
                unit = unit,
                part = part,
                indexInUnit = startIndex + idx,
                globalNumber = startGlobal + idx,
                level = level,
                topic = dto.topic,
                prompt = q.question,
                promptRomanization = q.questionRomanization,
                promptJa = q.questionJa,
                options = shuffledOptions,
                correctIndex = shuffledCorrectIdx,
                explanationJa = q.explanationJa,
                evidenceQuote = q.evidenceQuote,
                graphicTable = graphic,
                listeningTurns = turns,
                audioSpec = QuestionAudioSpec(
                    audioGroupId = groupId,
                    preReadSeconds = if (idx == 0) AUDIO_SET_PREREAD_SECONDS else 0,
                    postAnswerPauseSeconds = AUDIO_SET_ANSWER_PAUSE_SECONDS,
                    voicesLabel = voice.code
                ),
                vocabulary = dto.vocabulary
            )
        }
    }

    fun mapReadingFillBatch(
        dto: ReadingFillBatchResponseDto,
        part: TopikPart,
        unit: ExamUnit,
        startIndex: Int,
        startGlobal: Int,
        level: TopikLevel,
        random: Random = Random.Default
    ): List<ExamQuestion> = dto.questions.mapIndexed { idx, q ->
        val rawOptions = q.options.map {
            QuestionOption(it.label, it.text, noteJa = it.partOfSpeech, romanization = it.romanization)
        }
        val (shuffledOptions, shuffledCorrectIdx) = randomizeOptionOrder(rawOptions, q.correctIndex, random)
        ExamQuestion(
            questionId = UUID.randomUUID().toString(),
            setGroupId = "${part.name.lowercase()}_${startIndex + idx}",
            section = ExamSection.READING,
            unit = unit,
            part = part,
            indexInUnit = startIndex + idx,
            globalNumber = startGlobal + idx,
            level = level,
            topic = q.grammarCategory,
            prompt = q.sentenceWithBlank,
            promptJa = q.translationJa,
            options = shuffledOptions,
            correctIndex = shuffledCorrectIdx,
            explanationJa = q.explanationJa,
            distractorNotesJa = q.distractorNotesJa
        )
    }

    fun mapReadingPassageSet(
        dto: ReadingPassageSetResponseDto,
        part: TopikPart,
        unit: ExamUnit,
        startIndex: Int,
        startGlobal: Int,
        level: TopikLevel,
        domain: String,
        random: Random = Random.Default
    ): List<ExamQuestion> {
        val groupId = "${part.name.lowercase()}_${UUID.randomUUID()}"
        val passages = dto.documents.map { doc ->
            DocumentPassage(
                docLabel = doc.docLabel,
                docType = doc.docType,
                titleOrSubject = doc.titleOrSubject,
                metadataLines = doc.metadataPairs.map { "${it.key}: ${it.value}" },
                bodyText = doc.bodyText,
                tableData = doc.tableData?.let { tbl ->
                    GraphicTableData("TABLE", doc.titleOrSubject, headers = tbl.headers, rows = tbl.rows)
                },
                translationJa = doc.translationJa
            )
        }
        return dto.questions.mapIndexed { idx, q ->
            val rawOptions = q.options.map {
                QuestionOption(it.label, it.text, it.translationJa, romanization = it.romanization)
            }
            val (shuffledOptions, shuffledCorrectIdx) = randomizeOptionOrder(rawOptions, q.correctIndex, random)
            ExamQuestion(
                questionId = UUID.randomUUID().toString(),
                setGroupId = groupId,
                section = ExamSection.READING,
                unit = unit,
                part = part,
                indexInUnit = startIndex + idx,
                globalNumber = startGlobal + idx,
                level = level,
                topic = domain,
                prompt = q.question,
                promptRomanization = q.questionRomanization,
                promptJa = q.questionJa,
                options = shuffledOptions,
                correctIndex = shuffledCorrectIdx,
                explanationJa = q.explanationJa,
                evidenceQuote = q.evidenceQuote,
                evidenceDocIndex = q.evidenceDocIndex,
                passages = passages,
                vocabulary = dto.vocabulary
            )
        }
    }

    internal fun randomizeOptionOrder(
        options: List<QuestionOption>,
        originalCorrectIndex: Int,
        random: Random = Random.Default
    ): Pair<List<QuestionOption>, Int> {
        if (options.isEmpty()) return options to originalCorrectIndex
        val indexed = options.mapIndexed { idx, opt -> idx to opt }.shuffled(random)
        val relabeled = indexed.mapIndexed { newIdx, (_, opt) ->
            opt.copy(label = ('A' + newIdx).toString())
        }
        val newCorrectIdx = indexed.indexOfFirst { it.first == originalCorrectIndex }.coerceAtLeast(0)
        return relabeled to newCorrectIdx
    }

    private fun GraphicDto.toGraphicTableData(): GraphicTableData =
        GraphicTableData(graphicType, title, subtitle, headers, rows, footnote)

    internal fun parseVoice(raw: String): KoreanVoice =
        KoreanVoice.entries.firstOrNull { it.code.equals(raw.trim(), ignoreCase = true) }
            ?: KoreanVoice.FEMALE_WARM
}
