package com.topikmock.topik.domain.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KoreanScriptGuardTest {
    @Test
    fun normalHangul_isSpeakable() {
        assertTrue(KoreanScriptGuard.isSpeakableKorean("회의는 오후 세 시에 시작합니다."))
        assertTrue(KoreanScriptGuard.isSpeakableKorean("AI 기술이 빠르게 발전하고 있습니다."))
    }

    @Test
    fun ipaNotation_isRejected() {
        assertFalse(KoreanScriptGuard.isSpeakableKorean("안녕하세요 [ˈan.njʌ.ŋ]"))
        assertTrue(KoreanScriptGuard.hasIpa("회의 [ˈhoi]"))
    }

    @Test
    fun romanizedOnly_isRejected() {
        assertFalse(KoreanScriptGuard.isSpeakableKorean("annyeonghaseyo"))
        assertTrue(KoreanScriptGuard.isRomanizedOnly("annyeonghaseyo"))
    }

    @Test
    fun parentheticalRomanization_isRejected() {
        assertFalse(KoreanScriptGuard.isSpeakableKorean("안녕하세요 (annyeonghaseyo)"))
    }

    @Test
    fun numbersAndPunctuation_areAllowed() {
        assertTrue(KoreanScriptGuard.isSpeakableKorean("3시에 2번 출구에서 만납시다!"))
        assertTrue(KoreanScriptGuard.isSpeakableKorean(""))
    }
}
