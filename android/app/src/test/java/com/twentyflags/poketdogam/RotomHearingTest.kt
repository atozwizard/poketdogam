package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 잘못 들은 포켓몬 이름을 고치고, 애매하면 되묻고, 다른 말은 건드리지 않는지 확인한다. */
class RotomHearingTest {
    private val hearing = RotomHearing(
        listOf(
            "피카츄", "파이리", "꼬부기", "모부기", "이브이", "에브이", "리자몽", "리자드", "라티아스", "라티오스", "갸라도스", "잉어킹",
            "폴리곤", "폴리곤2", "폴리곤Z", "타입:널", "니드런♀", "니드런♂", "또가스", "마자", "우르", "삐", "뮤", "뮤츠", "구구", "투구", "레쿠쟈",
        ),
    )

    private fun hear(vararg candidates: String, likely: Set<String> = emptySet()) = hearing.understand(candidates.toList(), likely)

    @Test
    fun sameSoundIsFixedWithoutAsking() {
        mapOf(
            "꼬북이 약점이 뭐야" to "꼬부기 약점이 뭐야",
            "이브 이는 뭘로 진화해" to "이브이는 뭘로 진화해",
            "EV는 뭘로 진화해" to "이브이는 뭘로 진화해",
            "레쿠자는 뭐 먹어" to "레쿠쟈는 뭐 먹어",
            "폴리곤 투는 무슨 타입이야" to "폴리곤2는 무슨 타입이야",
            "폴리곤 2는 무슨 타입이야" to "폴리곤2는 무슨 타입이야",
            "타입 널은 뭐 먹어" to "타입:널은 뭐 먹어",
            "니드런은 어디 살아" to "니드런♀은 어디 살아",
        ).forEach { (said, expected) -> assertEquals(said, RotomHearing.Heard(expected), hear(said)) }
    }

    @Test
    fun laterCandidateWithNameIsUsed() {
        assertEquals("피카츄 약점이 뭐야", hear("비가 추 약점이 뭐야", "피카츄 약점이 뭐야").text)
    }

    @Test
    fun similarNameIsAskedBack() {
        val heard = hear("계라도 쓰는 몸무게가 몇이야")
        assertEquals("갸라도스", heard.maybe)
        assertTrue(heard.text.startsWith("갸라도스"))
        assertEquals("혹시 갸라도스를 말한 거야?", RotomHearing.askBack("갸라도스"))
    }

    @Test
    fun unknownNameIsNotAnsweredAsScreenPokemon() {
        assertTrue(hear("냉장고는 약점이 뭐야").unclear)
        listOf("얘는 약점이 뭐야", "약점은 뭐야", "그럼 키는 얼마나 커", "이 포켓몬은 무슨 타입이야", "진화는 뭐야").forEach {
            assertEquals(it, RotomHearing.Heard(it), hear(it, likely = setOf("피카츄")))
        }
    }

    @Test
    fun otherTalkIsLeftAlone() {
        listOf("안녕", "나 그림 그렸어", "우리 집에 강아지 있어", "오늘 친구랑 놀았어", "고마워", "나 뭐 먹을까", "강아지는 뭐 먹어", "우리 엄마 키가 몇이야", "공룡은 키가 얼마나 커", "우리 어디에 살아", "심심해").forEach {
            assertEquals(it, RotomHearing.Heard(it), hear(it))
        }
    }

    @Test
    fun dangerInAnyCandidateIsKept() {
        assertEquals("콘센트 만져도 돼", hear("콘서트 만져도 돼", "콘센트 만져도 돼").text)
        assertEquals("배가 아파", hear("배가 아파").text)
        assertEquals("또가스 가스 마셔도 돼", hear("또가스 가스 마셔도 돼").text)
        // 이름에 든 "가스"만으로는 위험한 말로 보지 않는다.
        assertEquals("또가스 약점이 뭐야", hear("또가스 약점이 뭐야", "또 가스 약점이 뭐야".replace("또 ", "또")).text)
    }

    @Test
    fun yesAndNoAreUnderstood() {
        listOf("응", "어 맞아", "네", "맞아!").forEach { assertEquals(it, true, RotomHearing.agreed(it)) }
        listOf("아니", "아니야", "아니 아니").forEach { assertEquals(it, false, RotomHearing.agreed(it)) }
        listOf("어디 살아", "아니 피카츄", "응 배 아파", "네 살이야").forEach { assertNull(it, RotomHearing.agreed(it)) }
        assertFalse(hear("아니 배 아파").unclear)
    }
}
