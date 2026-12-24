package com.twentyflags.poketdogam

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 로토무 TTS 목소리 점수: 한국어 남성 목소리가 여성 목소리보다 높아야 한다. */
class RotomTtsVoiceTest {
    @Test
    fun maleKoreanBeatsFemaleKorean() {
        val male = RotomTtsVoice.score("ko-kr-male-local", Locale.KOREA, networkRequired = false)
        val female = RotomTtsVoice.score("ko-kr-female-local", Locale.KOREA, networkRequired = false)
        val english = RotomTtsVoice.score("en-us-male", Locale.US, networkRequired = false)
        assertTrue(male > female)
        assertTrue(female > 0)
        assertTrue(english == 0)
    }

    @Test
    fun googleMaleIdsBeatFemaleIsmAndEndingsStayShortRoto() {
        val male = RotomTtsVoice.score("ko-kr-x-koc-local", Locale.KOREA, networkRequired = false)
        val otherMale = RotomTtsVoice.score("ko-kr-x-kod-local", Locale.KOREA, networkRequired = false)
        val female = RotomTtsVoice.score("ko-kr-x-ism-local", Locale.KOREA, networkRequired = false)
        val femaleAlt = RotomTtsVoice.score("ko-kr-x-kob-local", Locale.KOREA, networkRequired = false)
        val ismMale = RotomTtsVoice.score("ko-kr-x-ism#male_1-local", Locale.KOREA, networkRequired = false)
        assertTrue(male > female)
        assertTrue(otherMale > femaleAlt)
        assertTrue(ismMale > female)
        val pieces = RotomTtsVoice.pieces("피카츄 정보를 읽을게-로. 타입은 전기. 반가워-로!")
        assertEquals(
            listOf("피카츄 정보를 읽을게", "로토", "타입은 전기. 반가워", "로토"),
            pieces.map { it.text },
        )
        assertEquals(listOf(false, true, false, true), pieces.map { it.ending })
        assertEquals(listOf("세로-로봇 이야기"), RotomTtsVoice.pieces("세로-로봇 이야기").map { it.text })
        assertEquals(1.14f, RotomTtsVoice.PITCH)
        assertEquals(1.06f, RotomTtsVoice.SPEECH_RATE)
    }
}
