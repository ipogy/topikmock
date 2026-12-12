package com.topikmock.topik.domain.engine

/**
 * 韓国語テキストが朗読・表示に適した表記になっているかを検査する。
 *
 * 生成モデルが誤ってローマ字表記や IPA（発音記号）を本文へ混ぜると、
 * 音声合成で不自然な読み上げになるため、生成時点で弾いて再生成させる。
 */
object KoreanScriptGuard {
    private val HANGUL = Regex("""[\uAC00-\uD7A3\u1100-\u11FF\u3130-\u318F]""")
    private val IPA = Regex("""[\u0250-\u02FF\u0300-\u036F\u1D00-\u1D7F]""")
    private val LOWERCASE_PAREN = Regex("""\([a-z][a-z\s\-',.~]*\)""")

    fun hasIpa(text: String): Boolean = IPA.containsMatchIn(text)

    /** ハングルを一切含まずラテン文字だけのテキスト（ローマ字読みのみ）か。 */
    fun isRomanizedOnly(text: String): Boolean = !HANGUL.containsMatchIn(text) && text.any { it.isLetter() }

    /** 「안녕하세요 (annyeonghaseyo)」のような小文字括弧のローマ字注記を含むか。 */
    fun hasParentheticalRomanization(text: String): Boolean = LOWERCASE_PAREN.containsMatchIn(text)

    fun isSpeakableKorean(text: String): Boolean =
        text.isBlank() || (!hasIpa(text) && !isRomanizedOnly(text) && !hasParentheticalRomanization(text))
}
