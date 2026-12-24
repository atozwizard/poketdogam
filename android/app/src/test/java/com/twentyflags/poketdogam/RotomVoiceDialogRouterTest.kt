package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RotomVoiceDialogRouterTest {
    @Test
    fun routesKoreanWeaknessQuestion() {
        val turn = RotomVoiceDialogRouter.route(sampleDetail(), "약점 알려줘")
        assertEquals(RotomShortChat.Facet.Weakness, turn.facet)
        assertTrue(turn.answerText.contains("땅"))
        assertEquals("약점 알려줘", turn.heardText)
    }

    @Test
    fun routesEvolutionQuestion() {
        val detail = sampleDetail().copy(
            evolutions = listOf(EvolutionSummary("피츄", "피카츄", "친밀도")),
        )
        val turn = RotomVoiceDialogRouter.route(detail, "진화는 어떻게 돼?")
        assertEquals(RotomShortChat.Facet.Evolution, turn.facet)
        assertTrue(turn.answerText.contains("피츄가 진화하면 피카츄가 돼"))
    }

    @Test
    fun emptySpeechGetsSafePrompt() {
        val turn = RotomVoiceDialogRouter.route(sampleDetail(), "   ")
        assertEquals(RotomShortChat.Facet.Unknown, turn.facet)
        assertTrue(turn.answerText.contains("다시"))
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
