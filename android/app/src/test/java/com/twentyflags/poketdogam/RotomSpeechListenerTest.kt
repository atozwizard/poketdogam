package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Test

/** 음성 인식에 넘기는 언어 태그가 나라 코드까지 있는 한국어인지 확인한다. */
class RotomSpeechListenerTest {
    @Test
    fun languageTagIncludesCountry() {
        assertEquals("ko-KR", RotomSpeechListener.LANGUAGE_TAG)
    }
}
