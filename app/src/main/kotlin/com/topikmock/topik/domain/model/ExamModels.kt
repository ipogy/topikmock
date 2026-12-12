package com.topikmock.topik.domain.model

import kotlinx.serialization.Serializable

/** TOPIK の評価領域。 */
@Serializable
enum class ExamSection {
    LISTENING,
    READING,
    WRITING
}

/**
 * このアプリが扱う TOPIK の種類。
 *
 * PBT の公式構成に合わせ、TOPIK I は 듣기30＋읽기40、TOPIK II は
 * 듣기50＋쓰기4＋읽기50 とする。
 */
@Serializable
enum class TopikExamType(
    val label: String,
    val labelJa: String,
    val listeningCount: Int,
    val readingCount: Int,
    val writingCount: Int,
    val listeningSeconds: Int,
    val readingSeconds: Int,
    val writingSeconds: Int,
    val maxListeningScore: Int,
    val maxReadingScore: Int,
    val maxWritingScore: Int,
    val minLevel: Int,
    val maxLevel: Int
) {
    TOPIK_I(
        label = "TOPIK I",
        labelJa = "TOPIK I（初級）",
        listeningCount = 30,
        readingCount = 40,
        writingCount = 0,
        listeningSeconds = 40 * 60,
        readingSeconds = 60 * 60,
        writingSeconds = 0,
        maxListeningScore = 100,
        maxReadingScore = 100,
        maxWritingScore = 0,
        minLevel = 1,
        maxLevel = 2
    ),
    TOPIK_II(
        label = "TOPIK II",
        labelJa = "TOPIK II（中上級）",
        listeningCount = 50,
        readingCount = 50,
        writingCount = 4,
        listeningSeconds = 60 * 60,
        readingSeconds = 70 * 60,
        writingSeconds = 50 * 60,
        maxListeningScore = 100,
        maxReadingScore = 100,
        maxWritingScore = 100,
        minLevel = 3,
        maxLevel = 6
    );

    val totalQuestions: Int
        get() = listeningCount + readingCount + writingCount

    val maxTotalScore: Int
        get() = maxListeningScore + maxReadingScore + maxWritingScore

    val hasWriting: Boolean
        get() = writingCount > 0

    /** 設定画面などに表示する公式構成の説明。 */
    val descriptionJa: String
        get() = if (this == TOPIK_I) {
            "듣기 30問（40分）＋읽기 40問（60分）= 全70問／200点満点。書き取りはありません。"
        } else {
            "듣기 50問（60分）＋쓰기 4問（50分）＋읽기 50問（70分）= 全104問／300点満点。"
        }

    companion object {
        fun fromBuildValue(value: String?): TopikExamType =
            if (value.equals("II", ignoreCase = true)) TOPIK_II else TOPIK_I
    }
}

/** 目標級。問題生成時の難易度と、結果画面の級判定に使う。 */
@Serializable
enum class TopikLevel(val level: Int, val minScore: Int, val maxScore: Int) {
    LEVEL_1(level = 1, minScore = 80, maxScore = 139),
    LEVEL_2(level = 2, minScore = 140, maxScore = 200),
    LEVEL_3(level = 3, minScore = 120, maxScore = 149),
    LEVEL_4(level = 4, minScore = 150, maxScore = 189),
    LEVEL_5(level = 5, minScore = 190, maxScore = 229),
    LEVEL_6(level = 6, minScore = 230, maxScore = 300);

    val title: String
        get() = "${level}급"

    val labelJa: String
        get() = "TOPIK ${level}級"

    companion object {
        fun fromNumber(level: Int): TopikLevel = entries.firstOrNull { it.level == level } ?: LEVEL_1

        fun targetFor(type: TopikExamType, number: Int): TopikLevel =
            fromNumber(number.coerceIn(type.minLevel, type.maxLevel))

        /** 総合得点から級を返す。最低級に届かない場合は null。 */
        fun fromScore(type: TopikExamType, score: Int): TopikLevel? = entries
            .filter { it.level in type.minLevel..type.maxLevel && score >= it.minScore }
            .maxByOrNull { it.level }
    }
}

/**
 * TOPIK の大問。公式の番号範囲は PBT の構成に合わせている。
 *
 * 同じ enum を TOPIK I / II で共有するため、範囲は [rangeFor] で切り替える。
 */
@Serializable
enum class TopikPart(val section: ExamSection, val labelJa: String, val labelKo: String) {
    LISTENING_SHORT(ExamSection.LISTENING, "듣기 · 短い会話", "듣기 단답"),
    LISTENING_CONVERSATION(ExamSection.LISTENING, "듣기 · 会話文", "듣기 대화"),
    LISTENING_MONOLOGUE(ExamSection.LISTENING, "듣기 · 談話", "듣기 담화"),
    LISTENING_SET(ExamSection.LISTENING, "듣기 · 複合設問", "듣기 복합"),

    READING_SHORT(ExamSection.READING, "읽기 · 短文", "읽기 단문"),
    READING_FILL(ExamSection.READING, "읽기 · 空欄補充", "읽기 빈칸"),
    READING_NOTICE(ExamSection.READING, "읽기 · 案内文・図表", "읽기 안내문·도표"),
    READING_MAIN_IDEA(ExamSection.READING, "읽기 · 中心思想", "읽기 중심 생각"),
    READING_PASSAGE(ExamSection.READING, "읽기 · 本文理解", "읽기 본문 이해"),
    READING_ORDER(ExamSection.READING, "읽기 · 文の順序", "읽기 순서 배열"),
    READING_LONG(ExamSection.READING, "읽기 · 長文", "읽기 장문"),

    WRITING_51(ExamSection.WRITING, "쓰기 51 · 短文完成", "쓰기 51"),
    WRITING_52(ExamSection.WRITING, "쓰기 52 · 短文完成", "쓰기 52"),
    WRITING_53(ExamSection.WRITING, "쓰기 53 · 説明文", "쓰기 53"),
    WRITING_54(ExamSection.WRITING, "쓰기 54 · 論述文", "쓰기 54");

    fun rangeFor(type: TopikExamType): IntRange {
        val table = when (type) {
            TopikExamType.TOPIK_I -> TopikNumbering.topikI
            TopikExamType.TOPIK_II -> TopikNumbering.topikII
        }
        return table[this] ?: IntRange.EMPTY
    }

    fun labelFor(type: TopikExamType): String {
        val range = rangeFor(type)
        if (range.isEmpty()) return labelJa
        return if (range.first == range.last) "$labelJa（${range.first}番）" else "$labelJa（${range.first}〜${range.last}番）"
    }

    /** 1つの音声で複数問を解く聴解パートかどうか。 */
    val isListeningSet: Boolean
        get() = this == LISTENING_CONVERSATION || this == LISTENING_MONOLOGUE || this == LISTENING_SET

    companion object {
        fun objectiveParts(type: TopikExamType): List<TopikPart> =
            entries.filter { it.section != ExamSection.WRITING && it.rangeFor(type).isEmpty().not() }

        fun writingParts(type: TopikExamType): List<TopikPart> =
            entries.filter { it.section == ExamSection.WRITING && it.rangeFor(type).isEmpty().not() }
    }
}

/** TOPIK I / II の公式問題番号。 */
private object TopikNumbering {
    val topikI: Map<TopikPart, IntRange> = mapOf(
        TopikPart.LISTENING_SHORT to 1..14,
        TopikPart.LISTENING_CONVERSATION to 15..24,
        TopikPart.LISTENING_MONOLOGUE to 25..30,
        TopikPart.READING_SHORT to 31..33,
        TopikPart.READING_FILL to 34..39,
        TopikPart.READING_NOTICE to 40..45,
        TopikPart.READING_MAIN_IDEA to 46..48,
        TopikPart.READING_PASSAGE to 49..56,
        TopikPart.READING_ORDER to 57..58,
        TopikPart.READING_LONG to 59..70
    )

    val topikII: Map<TopikPart, IntRange> = mapOf(
        TopikPart.LISTENING_SHORT to 1..20,
        TopikPart.LISTENING_CONVERSATION to 21..30,
        TopikPart.LISTENING_MONOLOGUE to 31..40,
        TopikPart.LISTENING_SET to 41..50,
        TopikPart.READING_FILL to 1..12,
        TopikPart.READING_ORDER to 13..18,
        TopikPart.READING_PASSAGE to 19..30,
        TopikPart.READING_LONG to 31..50,
        TopikPart.WRITING_51 to 51..51,
        TopikPart.WRITING_52 to 52..52,
        TopikPart.WRITING_53 to 53..53,
        TopikPart.WRITING_54 to 54..54
    )
}

/** 試験の進行段階。TOPIK には CAT がないため、듣기→쓰기→읽기 の直列フロー。 */
@Serializable
enum class ExamStage {
    GENERATING_L_U1,
    LISTENING_U1,
    LISTENING_BRIDGE,
    GENERATING_L_U2,
    LISTENING_U2,
    GENERATING_R_U1,
    READING_U1,
    GENERATING_R_U2,
    READING_U2,
    GENERATING_WRITING,
    WRITING,
    GRADING_WRITING,
    COMPLETED
}

/** 1回の模試セッション内での生成チャンク。 */
@Serializable
enum class ExamUnit {
    UNIT_1,
    UNIT_2
}

/** 練習モードか本番形式か。 */
@Serializable
enum class ExamMode {
    MOCK_EXAM,
    PART_PRACTICE
}

/**
 * 韓国語 TTS の話者プロファイル。実際の声質はプロバイダ側が決めるが、
 * 出題側と音声合成側で話者を一致させるためにコードを共有する。
 */
@Serializable
enum class KoreanVoice(val code: String, val displayLabel: String, val styleDirective: String) {
    FEMALE_WARM("F1", "女性 A", "warm standard Korean female voice, natural conversational pace"),
    FEMALE_CLEAR("F2", "女性 B", "clear standard Korean female narrator, exam-announcer pace"),
    MALE_CALM("M1", "男性 A", "calm standard Korean male voice, natural conversational pace"),
    MALE_YOUNG("M2", "男性 B", "young standard Korean male voice, light and clear")
}

/** 選択肢。 */
@Serializable
data class QuestionOption(
    val label: String,
    val text: String,
    val translationJa: String = "",
    val noteJa: String = "",
    val romanization: String = ""
)

/** 復習用の重要語彙。 */
@Serializable
data class VocabularyEntry(val word: String, val romanization: String = "", val meaningJa: String)

/** Compose で描画する表・図表。 */
@Serializable
data class GraphicTableData(
    val graphicType: String = "TABLE",
    val title: String,
    val subtitle: String = "",
    val headers: List<String>,
    val rows: List<List<String>>,
    val footnote: String = ""
)

/** 読解の資料。 */
@Serializable
data class DocumentPassage(
    val docLabel: String,
    val docType: String,
    val titleOrSubject: String = "",
    val metadataLines: List<String> = emptyList(),
    val bodyText: String,
    val tableData: GraphicTableData? = null,
    val translationJa: String = ""
)

/** 聴解の1発話。TTS と復習表示の両方に使う。 */
@Serializable
data class ListeningTurn(
    val speakerId: String,
    val roleName: String = "",
    val voice: KoreanVoice = KoreanVoice.FEMALE_WARM,
    val text: String,
    val translationJa: String = "",
    val romanization: String = "",
    val ttsStyleHint: String = ""
)

/** 聴解音声の生成・再生条件。 */
@Serializable
data class QuestionAudioSpec(
    val audioGroupId: String,
    val mainAudioPath: String? = null,
    val optionAudioPaths: List<String> = emptyList(),
    val segmentAudioPaths: List<String> = emptyList(),
    val questionPromptAudioPath: String? = null,
    val preReadSeconds: Int = 0,
    val postAnswerPauseSeconds: Int = 5,
    val voicesLabel: String = "F1"
)

/** DB に保存し、試験画面・復習画面で共通に使う問題単位。 */
@Serializable
data class ExamQuestion(
    val questionId: String,
    val setGroupId: String,
    val section: ExamSection,
    val unit: ExamUnit,
    val part: TopikPart,
    val indexInUnit: Int,
    val globalNumber: Int,
    val level: TopikLevel,
    val topic: String,
    val prompt: String,
    val promptRomanization: String = "",
    val promptJa: String = "",
    val options: List<QuestionOption>,
    val correctIndex: Int,
    val explanationJa: String,
    val distractorNotesJa: String = "",
    val evidenceQuote: String = "",
    val evidenceDocIndex: Int = 0,
    val graphicTable: GraphicTableData? = null,
    val passages: List<DocumentPassage> = emptyList(),
    val listeningTurns: List<ListeningTurn> = emptyList(),
    val audioSpec: QuestionAudioSpec? = null,
    val vocabulary: List<VocabularyEntry> = emptyList(),
    val blankMarkerNumber: Int? = null
)

/** ユーザーの解答と見直し状態。 */
@Serializable
data class UserAnswerRecord(
    val selectedIndex: Int? = null,
    val eliminatedIndices: Set<Int> = emptySet(),
    val isFlagged: Boolean = false
)

/** 大問ごとの正答率。 */
@Serializable
data class PartAccuracyStat(val part: TopikPart, val correctCount: Int, val totalCount: Int) {
    val accuracyPercent: Int
        get() = if (totalCount == 0) 0 else ((correctCount * PERCENT_SCALE) / totalCount).toInt()

    private companion object {
        const val PERCENT_SCALE = 100.0
    }
}

/** TOPIK II の書き取り設問種別。 */
@Serializable
enum class WritingTaskType {
    SHORT_51,
    SHORT_52,
    EXPLANATORY_53,
    ARGUMENTATIVE_54
}

/** AI が生成した書き取り設問。 */
@Serializable
data class WritingTask(
    val taskId: String,
    val number: Int,
    val type: WritingTaskType,
    val part: TopikPart,
    val promptKo: String,
    val promptJa: String,
    val requirements: List<String> = emptyList(),
    val minChars: Int,
    val maxChars: Int,
    val maxScore: Int,
    val referenceAnswer: String = "",
    val keyPoints: List<String> = emptyList(),
    val sourceText: String = ""
)

/** AI 採点結果。score は 0〜100 の素点で、最終換算は [WritingTask.maxScore] を使う。 */
@Serializable
data class WritingGrade(
    val taskId: String,
    val score: Int,
    val feedbackJa: String,
    val strengthsJa: List<String> = emptyList(),
    val improvementsJa: List<String> = emptyList(),
    val correctedText: String = "",
    val modelAnswer: String = ""
)

/** 試験終了時に表示する推定得点。 */
@Serializable
data class EstimatedScoreSummary(
    val totalScore: Int,
    val listeningScore: Int,
    val readingScore: Int,
    val writingScore: Int,
    val writingTaskScores: List<Int> = emptyList(),
    val writingTaskMaxScores: List<Int> = emptyList(),
    val writingTaskLabels: List<String> = emptyList(),
    val writingGraded: Boolean = false,
    val writingFeedbackJa: List<String> = emptyList(),
    val lUnit1Correct: Int,
    val lUnit1Total: Int,
    val lUnit2Correct: Int,
    val lUnit2Total: Int,
    val rUnit1Correct: Int,
    val rUnit1Total: Int,
    val rUnit2Correct: Int,
    val rUnit2Total: Int,
    val level: Int,
    val partStats: List<PartAccuracyStat>,
    val examType: TopikExamType
) {
    val totalCorrect: Int
        get() = lUnit1Correct + lUnit2Correct + rUnit1Correct + rUnit2Correct

    val totalQuestions: Int
        get() = lUnit1Total + lUnit2Total + rUnit1Total + rUnit2Total

    val maxTotalScore: Int
        get() = examType.maxTotalScore

    val levelLabel: String
        get() = if (level <= 0) "급수 미달" else "${level}급"

    val passed: Boolean
        get() = level >= examType.minLevel
}

/** 中断・再開可能な模試セッション。 */
@Serializable
data class ExamSessionState(
    val sessionId: String,
    val title: String,
    val mode: ExamMode,
    val examType: TopikExamType,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val stage: ExamStage,
    val practicePart: TopikPart? = null,
    val targetLevel: TopikLevel = TopikLevel.LEVEL_1,
    val listeningUnit1: List<ExamQuestion> = emptyList(),
    val listeningUnit2: List<ExamQuestion> = emptyList(),
    val readingUnit1: List<ExamQuestion> = emptyList(),
    val readingUnit2: List<ExamQuestion> = emptyList(),
    val writingTasks: List<WritingTask> = emptyList(),
    val answers: Map<String, UserAnswerRecord> = emptyMap(),
    val writingAnswers: Map<String, String> = emptyMap(),
    val writingGrades: Map<String, WritingGrade> = emptyMap(),
    val currentListeningIndexInUnit: Int = 0,
    val currentReadingIndexInUnit: Int = 0,
    val readingRemainingSeconds: Int = 0,
    val writingRemainingSeconds: Int = 0,
    val summary: EstimatedScoreSummary? = null,
    val useExistingPoolOnly: Boolean = false
) {
    fun allQuestions(): List<ExamQuestion> = listeningUnit1 + listeningUnit2 + readingUnit1 + readingUnit2

    fun currentUnitQuestions(): List<ExamQuestion> = when (stage) {
        ExamStage.LISTENING_U1 -> listeningUnit1
        ExamStage.LISTENING_U2 -> listeningUnit2
        ExamStage.READING_U1 -> readingUnit1
        ExamStage.READING_U2 -> readingUnit2
        else -> emptyList()
    }

    fun writingAnswer(taskId: String): String = writingAnswers[taskId].orEmpty()
}

// =========================================================================
// Gemini Structured Output DTOs
// =========================================================================

@Serializable
data class DialogueOptionDto(
    val label: String,
    val text: String,
    val romanization: String = "",
    val translationJa: String,
    val distractorTrapType: String = ""
)

@Serializable
data class DialogueTurnDto(
    val speaker: String,
    val text: String,
    val romanization: String = "",
    val translationJa: String = ""
)

@Serializable
data class DialogueQuestionDto(
    val scenario: String,
    val turns: List<DialogueTurnDto>,
    val options: List<DialogueOptionDto>,
    val correctIndex: Int,
    val explanationJa: String
)

@Serializable
data class DialogueBatchResponseDto(val questions: List<DialogueQuestionDto>)

@Serializable
data class ConversationSpeakerDto(val speakerId: String, val roleName: String, val gender: String, val voice: String)

@Serializable
data class ConversationTurnDto(
    val speakerId: String,
    val text: String,
    val romanization: String = "",
    val ttsStyleHint: String,
    val translationJa: String
)

@Serializable
data class GraphicDto(
    val graphicType: String,
    val title: String,
    val subtitle: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val footnote: String
)

@Serializable
data class AudioSetOptionDto(
    val label: String,
    val text: String,
    val romanization: String = "",
    val translationJa: String
)

@Serializable
data class AudioSetQuestionDto(
    val questionCategory: String,
    val question: String,
    val questionRomanization: String = "",
    val questionJa: String,
    val options: List<AudioSetOptionDto>,
    val correctIndex: Int,
    val evidenceQuote: String,
    val explanationJa: String
)

@Serializable
data class ConversationSetResponseDto(
    val topic: String,
    val speakers: List<ConversationSpeakerDto>,
    val turns: List<ConversationTurnDto>,
    val hasGraphic: Boolean,
    val graphic: GraphicDto? = null,
    val questions: List<AudioSetQuestionDto>,
    val vocabulary: List<VocabularyEntry>
)

@Serializable
data class MonologueSpeakerDto(val roleName: String, val gender: String, val voice: String, val speechCategory: String)

@Serializable
data class MonologueSegmentDto(
    val text: String,
    val romanization: String = "",
    val ttsStyleHint: String,
    val translationJa: String
)

@Serializable
data class MonologueSetResponseDto(
    val topic: String,
    val speaker: MonologueSpeakerDto,
    val segments: List<MonologueSegmentDto>,
    val hasGraphic: Boolean,
    val graphic: GraphicDto? = null,
    val questions: List<AudioSetQuestionDto>,
    val vocabulary: List<VocabularyEntry>
)

@Serializable
data class ReadingFillOptionDto(
    val label: String,
    val text: String,
    val romanization: String = "",
    val partOfSpeech: String
)

@Serializable
data class ReadingFillQuestionDto(
    val grammarCategory: String,
    val sentenceWithBlank: String,
    val translationJa: String,
    val options: List<ReadingFillOptionDto>,
    val correctIndex: Int,
    val explanationJa: String,
    val distractorNotesJa: String
)

@Serializable
data class ReadingFillBatchResponseDto(val questions: List<ReadingFillQuestionDto>)

@Serializable
data class PassageTableDto(val headers: List<String>, val rows: List<List<String>>)

@Serializable
data class PassageMetadataPairDto(val key: String, val value: String)

@Serializable
data class PassageDocumentDto(
    val docLabel: String,
    val docType: String,
    val titleOrSubject: String,
    val metadataPairs: List<PassageMetadataPairDto>,
    val bodyText: String,
    val tableData: PassageTableDto? = null,
    val translationJa: String
)

@Serializable
data class PassageQuestionDto(
    val questionType: String,
    val question: String,
    val questionRomanization: String = "",
    val questionJa: String,
    val options: List<AudioSetOptionDto>,
    val correctIndex: Int,
    val evidenceDocIndex: Int,
    val evidenceQuote: String,
    val explanationJa: String
)

@Serializable
data class ReadingPassageSetResponseDto(
    val passageSetType: String,
    val documents: List<PassageDocumentDto>,
    val questions: List<PassageQuestionDto>,
    val vocabulary: List<VocabularyEntry>
)

@Serializable
data class SolverCheckResponseDto(val selectedIndex: Int, val isUnambiguous: Boolean, val reason: String)

@Serializable
data class WritingTaskDto(
    val type: String,
    val promptKo: String,
    val promptJa: String,
    val requirements: List<String>,
    val minChars: Int,
    val maxChars: Int,
    val maxScore: Int,
    val keyPoints: List<String>,
    val referenceAnswer: String,
    val sourceText: String = ""
)

@Serializable
data class WritingTaskSetResponseDto(val tasks: List<WritingTaskDto>)

@Serializable
data class WritingGradeResponseDto(
    val score: Int,
    val feedbackJa: String,
    val strengthsJa: List<String>,
    val improvementsJa: List<String>,
    val correctedText: String,
    val modelAnswer: String
)
