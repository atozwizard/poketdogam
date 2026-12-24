package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RotomGapsTest {
    private val topics = RotomGaps.Topic.entries

    /** 먹이를 [times]번 물어 모른다고 답한 다음 아이가 말할 차례로 만든다. */
    private fun afterGap(times: Int = 1) = RotomGaps().apply { repeat(times) { answer(RotomGaps.Topic.Food) }; nextTurn() }

    @Test
    fun answersRotateWithoutRepeating() {
        topics.forEach { topic ->
            val gaps = RotomGaps()
            val lines = List(6) { gaps.answer(topic) }
            assertEquals(3, lines.toSet().size)
            assertEquals(lines.take(3), lines.drop(3))
        }
    }

    @Test
    fun guessesAreWelcomedButNeverConfirmed() {
        listOf("사과!", "풀?", "나무열매 먹을 것 같아", "잉어킹을 먹을 것 같아", "바다에 살 것 같아", "피카츄는 전기를 먹을 거야").forEach {
            val gaps = afterGap()
            val reply = gaps.replyToGuess(it)
            assertNotNull(it, reply)
            assertTrue(reply, listOf("아직", "더 조사").any { word -> word in reply.orEmpty() })
            // 바로 다음 말에만 대꾸한다.
            gaps.nextTurn()
            assertNull(it, gaps.replyToGuess(it))
        }
        val scary = afterGap().replyToGuess("사람을 먹을 것 같아").orEmpty()
        assertFalse(scary, "그럴 수도" in scary)
        listOf("몰라", "잘 모르겠어", "너는?", "넌 뭘 먹을 것 같아?").forEach {
            assertTrue(it, afterGap().replyToGuess(it).orEmpty().contains("나도 아직 몰라"))
        }
    }

    @Test
    fun otherTalkIsNotTakenAsGuess() {
        assertNull(RotomGaps().replyToGuess("사과 먹을 것 같아"))
        listOf("왜?", "고마워!", "노래해 줘!", "응", "우리 놀자", "오늘 유치원에서 그림을 그렸는데 재미있었어").forEach {
            assertNull(it, afterGap().replyToGuess(it))
        }
        // 생각을 묻지 않은 문장 뒤에는 짧은 말을 짐작으로 보지 않는다.
        val gaps = afterGap(2)
        assertNull(gaps.replyToGuess("비행기!"))
    }
}
