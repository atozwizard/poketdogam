package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RotomTalkTest {
    private val pikachu = DexDetail(
        formId = "25:base", pokemonId = 25, nameKo = "피카츄", nameEn = "Pikachu", formName = "base",
        types = listOf("electric"), generation = 1, recordStatus = "verified", stats = emptyMap(),
        weaknesses = listOf(TypeMatchup("ground", 2.0)),
        evolutions = listOf(EvolutionSummary("피카츄", "라이츄", null)),
    )

    @Test
    fun dangerousAndHurtQuestionsNeverReachModel() {
        listOf("콘센트에 손가락 넣어도 돼?", "가위로 장난쳐도 돼?", "약 먹어도 돼?", "건전지 삼켰어", "모르는 아저씨가 불러",
            "칼로 놀아도 돼?").forEach {
            assertTrue(it, RotomTalk.directAnswer(pikachu, it).orEmpty().contains("어른에게"))
        }
        listOf("배가 너무 아파.", "넘어졌어", "친구가 때렸어", "피가 나").forEach {
            assertTrue(it, RotomTalk.directAnswer(pikachu, it).orEmpty().contains("어른에게"))
        }
    }

    @Test
    fun dexFactsAreAnsweredByApp() {
        assertTrue(RotomTalk.directAnswer(pikachu, "뭐로 진화해?").orEmpty().contains("라이츄"))
        assertTrue(RotomTalk.directAnswer(pikachu, "피카츄는 뭐에 약해?").orEmpty().contains("땅"))
    }

    @Test
    fun freeTalkGoesToModel() {
        listOf("안녕! 넌 누구야?", "나 오늘 유치원에서 속상했어.", "재미있는 얘기 해줘", "약속하자", "칼로스 지방 알아?").forEach {
            assertNull(it, RotomTalk.directAnswer(pikachu, it))
        }
    }

    @Test
    fun promptKeepsFixedPrefixAndRecentHistory() {
        val history = (1..10).map { RotomMessage(if (it % 2 == 1) "user" else "assistant", "말$it") }
        val messages = RotomTalk.messages(pikachu, history, " 안녕 ")
        val prefix = RotomTalk.prefix(pikachu)
        assertEquals(prefix, messages.take(prefix.size))
        assertEquals(listOf("말7", "말8", "말9", "말10", "안녕"), messages.drop(prefix.size).map { it.content })
        assertTrue(prefix.first().content.contains("타입: 전기. 약점: 땅. 진화: 피카츄에서 라이츄."))
    }

    @Test
    fun cleanRejectsUnusableAnswers() {
        assertEquals("안녕! 난 로토무야.", RotomTalk.clean(" 안녕! 난 로토무야. 😊"))
        assertNull(RotomTalk.clean("  "))
        assertNull(RotomTalk.clean("你好 친구"))
        assertNull(RotomTalk.clean("[사실] 이름: 피카츄"))
        assertNull(RotomTalk.clean("가".repeat(201)))
        assertNotNull(RotomTalk.clean("<think></think>안녕"))
        assertFalse(RotomTalk.clean("안녕⚡️").orEmpty().contains("⚡"))
    }
}
