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
    fun suggestionsStartWithAvailableLore() {
        val lore = DexLore("쥐포켓몬", place = "숲에 살아.", color = "노란색", genderRate = 4)
        assertEquals(
            listOf("피카츄 어디 살아?", "피카츄 진화는?", "피카츄 약점은?", "피카츄 타입은?"),
            RotomShortChat.suggestedQuestions(sampleDetail().copy(lore = lore)),
        )
        assertEquals(4, RotomShortChat.suggestedQuestions(sampleDetail().copy(lore = lore.copy(food = "열매를 먹어."))).size)
    }

    @Test
    fun evolutionIsSpokenNaturally() {
        val detail = sampleDetail().copy(
            evolutions = listOf(
                EvolutionSummary("피카츄", "라이츄", "천둥의돌 사용"),
                EvolutionSummary("피카츄", "라이츄", "알로라 지역, 천둥의돌 사용"),
                EvolutionSummary("피츄", "피카츄", "친밀도 220 이상"),
            ),
        )
        assertEquals(
            "피카츄는 라이츄로 진화해! 천둥의돌을 쓰면 돼. 진화하기 전에는 피츄였어.",
            RotomShortChat.answer(detail, "피카츄 진화는?"),
        )
        val eevee = sampleDetail().copy(
            nameKo = "이브이",
            evolutions = listOf("샤미드", "쥬피썬더", "부스터", "에브이", "블래키").map { EvolutionSummary("이브이", it, null) },
        )
        assertEquals(
            "이브이는 샤미드, 쥬피썬더, 부스터, 에브이 말고도 여러 포켓몬으로 진화할 수 있어!",
            RotomShortChat.answer(eevee, "뭐로 진화해?"),
        )
    }

    @Test
    fun answersEachFacetWithoutSymbols() {
        val detail = sampleDetail().copy(heightM = 0.4, weightKg = 6.0, strongAgainst = listOf("flying", "water"))
        val expected = mapOf(
            "약점은?" to "피카츄는 땅 타입 기술에 약해!",
            "뭐에 강해?" to "피카츄는 비행, 물 타입에게 강해!",
            "키가 몇이야?" to "피카츄는 키가 40센티미터야!",
            "몸무게는?" to "피카츄는 몸무게가 6킬로그램이야!",
            "몇 번이야?" to "피카츄는 도감 25번이야!",
            "타입은?" to "찌릿! 피카츄는 전기 타입이야-로!",
        )
        expected.forEach { (question, answer) -> assertEquals(answer, RotomShortChat.answer(detail, question)) }
        assertEquals("피카츄의 키는 아직 조사 중이야-로!", RotomShortChat.answer(sampleDetail(), "키는?"))
    }

    @Test
    fun comparesTwoPokemon() {
        val pikachu = sampleDetail().copy(heightM = 0.4, weightKg = 6.0)
        val snorlax = sampleDetail().copy(pokemonId = 143, nameKo = "잠만보", heightM = 2.1, weightKg = 460.0)
        assertEquals("잠만보가 더 커! 잠만보는 2.1미터, 피카츄는 40센티미터야.", RotomShortChat.compare(pikachu, snorlax, "누가 더 커?"))
        assertEquals("잠만보가 더 무거워! 잠만보는 460킬로그램, 피카츄는 6킬로그램야.".replace("그램야", "그램이야"),
            RotomShortChat.compare(pikachu, snorlax, "누가 무거워?"))
        assertEquals(null, RotomShortChat.compare(pikachu, snorlax, "누가 더 좋아?"))
    }

    @Test
    fun unknownQuestionGetsSafeFallback() {
        assertTrue(RotomShortChat.answer(sampleDetail(), "내일 날씨는?").contains("진화"))
        listOf("내일 날씨는?", "키위 좋아해?", "나랑 놀자").forEach {
            assertEquals(it, RotomShortChat.Facet.Unknown, RotomShortChat.detectFacet(it))
        }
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
