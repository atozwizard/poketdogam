package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RotomShortChatTest {
    @Test
    fun suggestedQuestionsAreTwoToThree() {
        val questions = RotomShortChat.suggestedQuestions(sampleDetail())
        assertTrue(questions.size in 2..3)
        assertTrue(questions.any { it.contains("진화") })
        assertTrue(questions.any { it.contains("약점") })
    }

    @Test
    fun answersEvolutionFromLocalDexOnly() {
        val detail = sampleDetail().copy(
            evolutions = listOf(
                EvolutionSummary("피츄", "피카츄", "친밀도"),
                EvolutionSummary("피카츄", "라이츄", "썬더스톤"),
            ),
        )
        val answer = RotomShortChat.answer(detail, "피카츄 진화는?")
        assertTrue(answer.contains("피츄→피카츄"))
        assertTrue(answer.contains("피카츄→라이츄"))
        assertEquals(RotomShortChat.Facet.Evolution, RotomShortChat.detectFacet("evolution path?"))
    }

    @Test
    fun answersWeaknessFromLocalDexOnly() {
        val answer = RotomShortChat.answer(sampleDetail(), "약점은?")
        assertTrue(answer.contains("땅"))
        assertTrue(answer.contains("2"))
    }

    @Test
    fun unknownQuestionGetsSafeFallback() {
        val answer = RotomShortChat.answer(sampleDetail(), "내일 날씨는?")
        assertTrue(answer.contains("진화") || answer.contains("제안"))
        assertEquals(RotomShortChat.Facet.Unknown, RotomShortChat.detectFacet("내일 날씨는?"))
    }

    private fun sampleDetail() = DexDetail(
        formId = "25:base",
        pokemonId = 25,
        nameKo = "피카츄",
        nameEn = "Pikachu",
        formName = "base",
        types = listOf("electric"),
        generation = 1,
        recordStatus = "complete",
        stats = mapOf("합계" to 320),
        weaknesses = listOf(TypeMatchup("ground", 2.0)),
        evolutions = emptyList(),
    )
}
