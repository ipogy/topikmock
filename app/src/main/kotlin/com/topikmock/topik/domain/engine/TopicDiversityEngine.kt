package com.topikmock.topik.domain.engine

import com.topikmock.topik.domain.model.KoreanVoice
import kotlin.random.Random

/** 韓国の日常生活・学習・仕事の場面、文法項目、資料形式を供給する。 */
object TopicDiversityEngine {
    private val concreteScenarios = listOf(
        "大学の食堂でメニューを選びながら友人と話す",
        "図書館のグループ学習室を予約する",
        "宅配便の配達員が置き配の場所を確認する",
        "会社の同僚と週末の登山計画を相談する",
        "カフェで店員におすすめの飲み物を聞く",
        "不動産屋でワンルームの内見をする",
        "病院の受付で診療時間を確認する",
        "地下鉄の駅で乗り換え経路を尋ねる",
        "ジムの受付で会員券とプログラムを説明する",
        "銀行窓口で定期預金を申し込む",
        "駅の窓口で KTX の切符を変更する",
        "携帯ショップで新しいスマートフォンを比較する",
        "友人と済州島旅行の日程を決める",
        "学校の保護者会で担任と面談する",
        "フードデリバリーの配達状況を問い合わせる",
        "コンビニで返品と交換を依頼する",
        "会議室で四半期プロジェクトの分担を決める",
        "旅行会社でソウル市内観光のコースを相談する",
        "マンション管理事務所が断水のお知らせを出す",
        "美容室で希望のヘアスタイルを伝える",
        "映画館で上映中の作品を選ぶ",
        "オンラインショップの客服にサイズ交換を依頼する",
        "教習所で学科試験の注意事項を聞く",
        "博物館の学芸員が特別展を案内する",
        "空港のチェックインカウンターで荷物を預ける",
        "スーパーのレジで会員ポイントを確認する",
        "会社の受付が来客を担当者に取り次ぐ",
        "隣人と共用廊下の清掃当番を相談する",
        "歯科医院で治療の予約を取る",
        "伝統茶のお店で店主がお茶を勧める",
        "シェアサイクルのアプリが使えないと相談する",
        "就職説明会で応募条件を尋ねる",
        "宅配ロッカーに残った荷物を探す",
        "飲食店で料理が遅いとクレームを言う",
        "大家とエアコンの修理日程を調整する",
        "友人にノートを借りて試験範囲を確認する",
        "地域のボランティアが分別収集を案内する",
        "ホテルのフロントで早めのチェックインを頼む",
        "花屋で誕生日の花束を注文する",
        "会社でプロジェクターの故障を報告する",
        "ソウルの路地裏にある有名な食堂を紹介する",
        "韓国の勤務文化と残業について同僚と話す",
        "地方都市への移住を考えている人の相談に乗る",
        "語学堂のレベルテストを受ける留学生",
        "韓国料理のレシピを母に教える",
        "環境問題に関心を持つ大学生の討論"
    )

    private val dialogueInteractionAngles = listOf(
        "WH 疑問文に答えて具体的な時間・場所・人物を伝える",
        "是非疑問文に対して婉曲な否定や補足を加えて答える",
        "選択疑問文で一方を選び、理由を添える",
        "間接依頼（~주시겠어요? / ~해 주세요）への承諾・変更",
        "数字・価格・時間の聞き取りで紛らわしい選択肢を作る",
        "方向・位置の説明から最終的な行き先を判断する",
        "誘い・提案への承諾・断り・代替案",
        "陈述文への自然な応答で話し手の意図を理解する"
    )

    private val readingFillCategories = listOf(
        "조사",
        "어미",
        "연결어",
        "높임법",
        "시제",
        "부사",
        "유의어",
        "반의어",
        "속담",
        "관용구",
        "단위명사",
        "피동·사동"
    )

    private val passageDocumentFormats = listOf(
        "NOTICE",
        "EMAIL",
        "CHAT_THREAD",
        "ARTICLE",
        "ADVERTISEMENT",
        "SCHEDULE_OR_TABLE",
        "MENU_OR_RECEIPT",
        "WEBPAGE"
    )

    fun pickDomains(count: Int, avoidTopics: List<String>, random: Random = Random.Default): List<String> {
        val avoidLower = avoidTopics.map { it.lowercase() }
        val fresh = concreteScenarios.filterNot { scenario ->
            val words = scenario.split(' ', '、', '，', '。').filter { it.length >= MIN_MATCH_WORD_LEN }
            avoidLower.any { prev -> words.count { w -> prev.contains(w) } >= 2 }
        }
        val pool = (if (fresh.size >= count) fresh else concreteScenarios).shuffled(random)
        return List(count) { idx -> pool[idx % pool.size] }
    }

    fun pickDialogueInteractions(count: Int, random: Random = Random.Default): List<String> {
        val shuffled = dialogueInteractionAngles.shuffled(random)
        return List(count) { idx -> shuffled[idx % shuffled.size] }
    }

    fun pickReadingFillCategories(count: Int, random: Random = Random.Default): List<String> {
        val shuffled = readingFillCategories.shuffled(random)
        return List(count) { idx -> shuffled[idx % shuffled.size] }
    }

    fun pickPassageFormat(index: Int, random: Random = Random.Default): String =
        passageDocumentFormats[(index + random.nextInt(passageDocumentFormats.size)) % passageDocumentFormats.size]

    fun balancedVoices(count: Int, random: Random = Random.Default): List<KoreanVoice> {
        val base = KoreanVoice.entries.shuffled(random)
        return List(count) { idx -> base[idx % base.size] }
    }

    fun freshSeedTag(random: Random = Random.Default): Int = random.nextInt(MIN_SEED, MAX_SEED)

    private const val MIN_MATCH_WORD_LEN = 2
    private const val MIN_SEED = 100_000
    private const val MAX_SEED = 999_999
}
