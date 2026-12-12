package com.topikmock.topik.data.remote.gemini

import com.topikmock.topik.domain.engine.PassageSetSpec
import com.topikmock.topik.domain.engine.TopicDiversityEngine
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.KoreanVoice
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.domain.model.WritingTask

/**
 * TOPIK PBT の設問を生成するためのプロンプト群。
 *
 * 公式問題文は再現せず、各領域の設問パターン（聞き取りの応答・場所・話題、
 * 読解の空欄補充・内容一致・順序、書き取りの55字/200〜300字/600〜700字）を指示する。
 */
object GeminiPromptFactory {
    private const val CLICHE_GUARD =
        "「ソウルに住む大学生キムさん」「週末に友達と映画を見る」のような教科書的な例を連発しない。" +
            "実在しそうな職業・地域・店名・数字を使い、現代韓国の具体的な生活を描く（架空でよい）。"

    private const val DISTRACTOR_RULES =
        "誤答は1つの次元だけをずらし、正解と同じくらいの長さ・文型にする：" +
            "①主語や動作主を入れ替える ②数字・時間・範囲を変える ③原因と結果、順序を逆にする " +
            "④本文で否定された内容を肯定にする ⑤本文にない比較や評価を加える ⑥一部分を全体に拡大する。"

    private const val PARAPHRASE_RULE =
        "正解は本文の言い換え・要約で表現し、聞き取り/本文の文をそのままコピーしない。" +
            "言い換え後も本文だけから一意に支持されること。「반드시」「항상」「전혀」などの絶対表現は本文にない限り使わない。"

    private fun difficultyRule(type: TopikExamType, level: TopikLevel): String = if (type == TopikExamType.TOPIK_I) {
        "難易度は TOPIK I（初級、目標${level.title}）。" +
            "語彙は初級〜中級前半（1,500〜2,000語レベル）、文は短く、一回で理解できる内容にする。" +
            "ただし選択肢の言い換えは易しすぎず、初級学習者が迷う程度の類似表現を含める。"
    } else {
        "難易度は TOPIK II（中上級、目標${level.title}）。" +
            "語彙は中級〜高級（3,000〜6,000語レベル）、新聞・講義・職場で使う表現を含める。" +
            "1文に理解の山を1つだけ置き、方言や専門用語の詰め込みは避ける。"
    }

    val systemInstruction: String = """
        あなたは韓国語能力試験 TOPIK PBT の作題委員である。TOPIK I/II の模擬問題を作成する。
        必ず守ること：
        1. 指定された JSON Schema に完全に一致する JSON だけを出力する。前後に説明文を付けない。
        2. 問題文・選択肢・聞き取り台本・読解本文は、自然で規範的な現代韓国語（ハングル）で書く。
        3. 各問には明確に正しい選択肢が1つだけあり、残りはもっともらしいが明確に誤りであること。
        4. 日本語訳と解説は正確・自然・簡潔にし、日本人学習者向けに書く。
        5. text フィールドに「(A)」「A.」などの選択肢記号を入れない。記号は生成後に付与する。
        6. explanationJa では「選択肢A」などの記号ではなく、実際の韓国語表現を引用して説明する。
        7. romanization には韓国語のローマ字表記（例：annyeonghaseyo）を入れる。不要なら空文字でよい。
        8. 話題・場面・話者を多様にし、同じ人物設定や展開を繰り返さない。$CLICHE_GUARD
    """.trimIndent()

    // ---------------------------------------------------------------------
    // 聴解・短い会話（応答・場所・話題）
    // ---------------------------------------------------------------------
    fun listeningShortPrompt(
        count: Int,
        type: TopikExamType,
        level: TopikLevel,
        startNumber: Int,
        avoidTopics: List<String>
    ): String {
        val seed = TopicDiversityEngine.freshSeedTag()
        val interactions = TopicDiversityEngine.pickDialogueInteractions(count)
        val domains = TopicDiversityEngine.pickDomains(count, avoidTopics)
        val rangeText = "$startNumber〜${startNumber + count - 1}番"
        val typeHint = if (type == TopikExamType.TOPIK_I) {
            "1〜4番：会話の応答として最も自然なものを選ぶ。5〜6番：女/男の話に続く発話を選ぶ。" +
                "7〜10番：会話が行われる場所を選ぶ。11〜14番：二人が話している話題を選ぶ。"
        } else {
            "1〜3番：応答。4〜8番：続く発話。9〜12番：場所。13〜16番：話題。17〜20番：内容一致。"
        }
        return """
            韓国語 TOPIK 聴解の短い会話問題を $count 問生成する（$rangeText、[Variation #$seed]）。
            目標：${type.labelJa} / ${level.title}。
            場面候補：${domains.joinToString(" | ")}。
            設問タイプの目安：$typeHint
            会話の切り口：${interactions.joinToString(" | ")}。

            作題ルール：
            - 会話は turns 配列で表す。2〜6発話（1〜3往復）、各 text は20〜45字程度。
            - turns[].speaker は「남자」「여자」のいずれか。1問の中で両方を必ず使う。
            - turns[].text には話者名や「남자:」「여자:」などのラベル・記号を入れない（そのまま音声合成される）。
            - 1問につき1つの聞き取りポイント（応答・場所・話題・内容）だけを問う。
            - 応答問題では、最後の turn に相手の発話を置き、options を4つの応答文にする。
            - 場所問題では options を場所名（カフェ、図書館、病院など）にし、会話中の手がかりから1つに絞れるようにする。
            - 話題問題では options を「〜について」の名詞句にする。
            - 内容一致問題では options を平叙文にし、正解だけが会話の内容と一致するようにする。
            - $DISTRACTOR_RULES
            - $PARAPHRASE_RULE

            scenario には場面を日本語で短く書く。turns[].translationJa には各発話の日本語訳を入れる。
            explanationJa は正解の根拠となる発話を引用し、代表的な誤答がどこでずれるかを説明する。
            ${difficultyRule(type, level)}
            $CLICHE_GUARD
        """.trimIndent()
    }

    // ---------------------------------------------------------------------
    // 聴解・会話文
    // ---------------------------------------------------------------------
    fun conversationSetPrompt(
        type: TopikExamType,
        level: TopikLevel,
        domain: String,
        voices: List<KoreanVoice>,
        includeGraphic: Boolean,
        avoidTopics: List<String>,
        questionCount: Int
    ): String {
        val seed = TopicDiversityEngine.freshSeedTag()
        return """
            韓国語 TOPIK 聴解の会話問題を1組生成する（[Variation #$seed]）。
            目標：${type.labelJa} / ${level.title}。
            場面：$domain。
            話者：男性1名＋女性1名。音色は ${voices.joinToString(" / ") { it.code }} から選ぶ。

            会話の構成：
            - 6〜10往復。導入 → 具体的な用件・困りごと → 提案・交渉 → 結論。
            - 二人の関係（友人・同僚・店員と客など）を冒頭で分かるようにする。
            - 数字・時間・場所の情報を2〜3個入れ、そのうち1つを設問の根拠にする。
            - 話し手の中心的な考え（여자의 중심 생각）を問えるように、意見をはっきり述べる箇所を入れる。

            設問（$questionCount 問、会話の流れ順）：
            - 1問目：具体的な事実（いつ・どこ・何を）を問う。
            - 2問目以降：理由、内容一致、女/男の中心考え、次の行動のいずれかを問う。
            - questionCategory は DETAIL / REASON / MAIN_TOPIC / ATTITUDE / INFERENCE / NEXT_ACTION から選ぶ。
            - 正解は会話の言い換え。誤答は会話の別部分や、話者が否定した内容から作る。
            - $DISTRACTOR_RULES
            - $PARAPHRASE_RULE

            hasGraphic は $includeGraphic。${if (includeGraphic) "図表は3〜5行の表にし、1問は図表と会話の両方を見ないと解けないようにする。" else "graphic は null。"}
            evidenceQuote は会話台本の完全な部分文字列にする。
            話題の重複回避：${formatAvoidList(avoidTopics)}。
            ${difficultyRule(type, level)}
            $CLICHE_GUARD
        """.trimIndent()
    }

    // ---------------------------------------------------------------------
    // 聴解・談話
    // ---------------------------------------------------------------------
    fun monologueSetPrompt(
        type: TopikExamType,
        level: TopikLevel,
        domain: String,
        voice: KoreanVoice,
        includeGraphic: Boolean,
        avoidTopics: List<String>,
        questionCount: Int
    ): String {
        val seed = TopicDiversityEngine.freshSeedTag()
        return """
            韓国語 TOPIK 聴解の談話問題を1組生成する（[Variation #$seed]）。
            目標：${type.labelJa} / ${level.title}。
            内容：$domain。 話者音色：${voice.code}。

            談話の構成：
            - 4〜7段落、全体で350〜550字。一人語り（講義・アナウンス・インタビュー抜粋・体験談など）。
            - 冒頭で話題を提示し、中盤に具体例・数字・理由を2〜3個、最後にまとめや意見を置く。
            - 「예를 들어」で始まる例示を1箇所入れ、その目的を問えるようにする。
            - 数字は2〜3個入れるが、設問に関係するのは1個だけにする。
            - speechCategory は ANNOUNCEMENT / LECTURE / BROADCAST / INTERVIEW / EXPERIENCE / TALK から選ぶ。

            設問（$questionCount 問、談話の順序）：
            - 1問目：主旨・目的（MAIN_TOPIC）。
            - 2問目：詳細（DETAIL）。
            - 3問目：例示の目的（EXAMPLE_PURPOSE）または理由（REASON）。
            - 4問目以降：態度・推論（ATTITUDE / INFERENCE）。
            - 正解は言い換え。誤答は数字変更・対象入れ替え・因果逆転・未提及情報で作る。
            - $DISTRACTOR_RULES
            - $PARAPHRASE_RULE

            hasGraphic は $includeGraphic。${if (includeGraphic) "図表は3〜5行の表にし、1問は図表を参照しないと解けないようにする。" else "graphic は null。"}
            evidenceQuote は談話本文の完全な部分文字列にする。
            話題の重複回避：${formatAvoidList(avoidTopics)}。
            ${difficultyRule(type, level)}
            $CLICHE_GUARD
        """.trimIndent()
    }

    // ---------------------------------------------------------------------
    // 読解・空欄補充
    // ---------------------------------------------------------------------
    fun readingFillPrompt(
        count: Int,
        type: TopikExamType,
        level: TopikLevel,
        grammarCategories: List<String>,
        domains: List<String>,
        avoidTopics: List<String>
    ): String {
        val seed = TopicDiversityEngine.freshSeedTag()
        return """
            韓国語 TOPIK 読解の空欄補充問題を $count 問生成する（[Variation #$seed]）。
            目標：${type.labelJa} / ${level.title}。
            場面：${domains.joinToString(" | ")}。
            文法・語彙の観点：${grammarCategories.joinToString(" | ")}。

            作題ルール：
            - sentenceWithBlank は1〜2文の自然な韓国語。空欄は「____」を1回だけ入れる。
            - 空欄には1語（助詞・語尾・副詞・慣用句など）が入る。文脈から一意に決まること。
            - options は4つ。品詞と長さを揃え、空欄の前後と文法的に接続できる形にする。
            - 正解と誤答の関係は、助詞の選択、語尾の時制・尊敬、接続詞の意味、類義語のニュアンス、慣用句の固定性のいずれか。
            - 誤答は初級〜中級学習者が実際に混同するものを選ぶ。珍しい単語は使わない。
            - $DISTRACTOR_RULES

            translationJa は文全体の自然な日本語訳。explanationJa は正解が成立する理由と、最も紛らわしい誤答がなぜ不成立かを説明する。
            distractorNotesJa は誤答の典型的な誤用を一文でまとめる。
            話題の重複回避：${formatAvoidList(avoidTopics)}。
            ${difficultyRule(type, level)}
            $CLICHE_GUARD
        """.trimIndent()
    }

    // ---------------------------------------------------------------------
    // 読解・資料/長文
    // ---------------------------------------------------------------------
    fun readingPassagePrompt(
        spec: PassageSetSpec,
        type: TopikExamType,
        level: TopikLevel,
        domain: String,
        part: TopikPart,
        avoidTopics: List<String>,
        preferredDocFormat: String = TopicDiversityEngine.pickPassageFormat(0)
    ): String {
        val seed = TopicDiversityEngine.freshSeedTag()
        val lengthHint = when (part) {
            TopikPart.READING_SHORT -> "各資料100〜200字。1資料1問。"
            TopikPart.READING_NOTICE -> "各資料150〜300字。案内文・掲示・表を組み合わせ、1資料2問。"
            TopikPart.READING_MAIN_IDEA -> "各資料200〜350字。1資料1問。"
            TopikPart.READING_PASSAGE -> "各資料300〜500字。1資料2問。"
            TopikPart.READING_LONG -> "各資料500〜800字。1資料4問。"
            else -> "各資料300〜600字。"
        }
        val questionHint = when (part) {
            TopikPart.READING_NOTICE -> "1問は図表の数値や条件を問い、もう1問は案内の内容一致を問う。"
            TopikPart.READING_MAIN_IDEA -> "中心思想・筆者の立場を問う。"
            TopikPart.READING_LONG -> " DETAIL / INFERENCE / MAIN_TOPIC / ATTITUDE を各1問。"
            else -> "DETAIL / NOT_TRUE / INFERENCE / PURPOSE を混ぜる。"
        }
        return """
            韓国語 TOPIK 読解の資料問題を1組生成する（[Variation #$seed]）。
            passageSetType：${spec.passageSetType}（${spec.passageCount}資料、${spec.questionCount}問）。
            目標：${type.labelJa} / ${level.title}。
            大問：${part.labelJa}。 場面：$domain。 資料形式の目安：$preferredDocFormat。

            資料の長さ：$lengthHint
            構成：導入 → 具体例・数値・関係者の意見 → 結論。新聞・案内・掲示・インタビューを意識した自然な文章にする。
            設問：$questionHint
            - 設問順は資料の流れ順。正解は本文の言い換えで、本文をそのままコピーしない。
            - 誤答は絶対表現、因果逆転、他人の意見を筆者の意見にする、本文にない比較を加える、のいずれかで作る。
            - $DISTRACTOR_RULES
            - $PARAPHRASE_RULE
            - evidenceDocIndex は根拠資料の番号。evidenceQuote は本文の完全な部分文字列。
            話題の重複回避：${formatAvoidList(avoidTopics)}。
            ${difficultyRule(type, level)}
            $CLICHE_GUARD
        """.trimIndent()
    }

    // ---------------------------------------------------------------------
    // 読解・文の順序
    // ---------------------------------------------------------------------
    fun readingOrderPrompt(type: TopikExamType, level: TopikLevel, domain: String, avoidTopics: List<String>): String {
        val seed = TopicDiversityEngine.freshSeedTag()
        return """
            韓国語 TOPIK 読解の「文の順序」問題を1問生成する（[Variation #$seed]）。
            目標：${type.labelJa} / ${level.title}。 話題：$domain。

            資料の作り方：
            - bodyText に4つの文を「(가) … (나) … (다) … (라) …」の順で並べる。ただしこの並びは正しい順序ではない。
            - 4文は1つのまとまった段落になる。指示語・接続詞・時間順・因果関係で順序を一意に決められるようにする。
            - 各文は25〜50字。文をまたぐ指示語（이것, 그런데, 따라서など）を1〜2個入れる。
            - 正しい順序は4文すべてを使う。選択肢は4つの順序列（例：(나)-(가)-(라)-(다)）にする。

            設問：
            - question は「다음 글의 순서로 가장 자연스러운 것을 고르십시오.」
            - options は4つの順序列。正解以外は、隣接文の入れ替え・指示語の対象誤り・因果の逆転で作る。
            - questionType は ORDERING。evidenceQuote は正解順に並べた本文の一部。
            話題の重複回避：${formatAvoidList(avoidTopics)}。
            ${difficultyRule(type, level)}
            $CLICHE_GUARD
        """.trimIndent()
    }

    // ---------------------------------------------------------------------
    // 書き取り（51〜54）
    // ---------------------------------------------------------------------
    fun writingTaskSetPrompt(level: TopikLevel, avoidTopics: List<String>): String {
        val seed = TopicDiversityEngine.freshSeedTag()
        val domains = TopicDiversityEngine.pickDomains(4, avoidTopics)
        return """
            TOPIK II 書き取り（51〜54番）の4問を生成する（[Variation #$seed]）。
            目標：${level.title}。 話題候補：${domains.joinToString(" / ")}。

            51番（SHORT_51、10点）：
            - 日常生活の短い会話文。空欄「____」を1つ含む文を promptKo に置く。
            - 学習者が10〜20字程度で自然に補える内容。requirements に文法条件を1〜2個。
            - minChars=10, maxChars=40, maxScore=10。referenceAnswer は模範解答1文。
            52番（SHORT_52、10点）：
            - 51番とは別の場面。案内文・メール・掲示の一部に空欄「____」を1つ置く。
            - 丁寧さ・接続表現・語彙の選択を問う。minChars=10, maxChars=40, maxScore=10。
            53番（EXPLANATORY_53、30点）：
            - グラフ・調査結果・日常生活の現象を説明する資料を提示し、200〜300字で説明させる。
            - promptKo に資料の内容を文章で示し、必ず含める要素を2〜3個指示する。
            - minChars=200, maxChars=300, maxScore=30。
            54番（ARGUMENTATIVE_54、50点）：
            - 社会・教育・技術・環境から賛否が分かれるテーマを提示し、600〜700字で自分の意見を論述させる。
            - 立場・理由2つ以上・具体例・反論への言及を requirements に入れる。
            - minChars=600, maxChars=700, maxScore=50。

            各問の referenceAnswer は、その配点に見合う模範解答（51/52は1文、53は250字前後、54は650字前後）。
            keyPoints は採点で見る要素を3〜5個。sourceText は 51/52 の空欄入り文、53 の資料説明、54 は空文字でよい。
            話題の重複回避：${formatAvoidList(avoidTopics)}。
            $CLICHE_GUARD
        """.trimIndent()
    }

    fun writingGradePrompt(task: WritingTask, answer: String): String = """
        あなたは TOPIK II 書き取りの採点官である。以下の解答を0〜100の素点で評価し、日本語でフィードバックする。

        問題番号：${task.number}番（${task.part.labelKo}、配点 ${task.maxScore}点）
        課題：${task.promptKo}
        条件：${task.requirements.joinToString(" / ")}
        字数：${task.minChars}〜${task.maxChars}字

        評価の観点（100点換算）：
        1. 課題遂行（40点）：問われた内容に答え、必要な要素をすべて含んでいるか。
        2. 構成・結束性（25点）：文のつながり、指示語・接続表現、段落分けが適切か。
        3. 語彙・文法（30点）：TOPIK II 相応の語彙・文法を正確に使えているか。誤用は減点。
        4. 字数・表記（5点）：指定字数に近いか。極端に短い場合は大きく減点。

        判定ルール：
        - 整数で採点する。空欄・完全な脱線は20点以下。
        - 内容の賛否ではなく、韓国語の正確さと課題達成度で評価する。
        - feedbackJa は3〜5文。まず良かった点、次に最も減点につながった問題を述べる。
        - strengthsJa は1〜3個、improvementsJa は1〜4個。考生の表現を引用して具体的に直す。
        - correctedText は考生の意図を保ったまま韓国語の誤りだけを直した全文。
        - modelAnswer はこの課題の高得点模範例。

        考生の解答：
        $answer
    """.trimIndent()

    fun solverValidationPrompt(question: ExamQuestion): String {
        val passageContext = if (question.passages.isNotEmpty()) {
            question.passages.joinToString("\n\n") { "${it.docLabel}\n${it.bodyText}" }
        } else if (question.listeningTurns.isNotEmpty()) {
            question.listeningTurns.joinToString("\n") { "${it.speakerId}: ${it.text}" }
        } else {
            ""
        }
        val choicesText = question.options.mapIndexed { idx, opt ->
            "[$idx] (${opt.label}) ${opt.text}"
        }.joinToString("\n")

        return """
            次の TOPIK 問題を、ヒントなしで独立に解き、正解が1つだけか判定しなさい。
            資料：
            $passageContext

            問題：${question.prompt}
            選択肢：
            $choicesText
        """.trimIndent()
    }

    private fun formatAvoidList(avoidTopics: List<String>): String =
        avoidTopics.take(MAX_AVOID_ITEMS).ifEmpty { listOf("（なし）") }.joinToString(" | ")

    private const val MAX_AVOID_ITEMS = 12
}
