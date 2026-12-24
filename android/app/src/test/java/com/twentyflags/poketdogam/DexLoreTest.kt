package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 도감 글을 화면 항목과 낭독 글로 바꾸는 규칙을 확인한다. */
class DexLoreTest {
    private val lore = DexLore("쥐포켓몬", "전기를 모아 둬.", "숲에 살아.", null, "꼬리로 인사해.", "노란색", 4)
    private val pikachu = DexDetail(
        formId = "25:base", pokemonId = 25, nameKo = "피카츄", nameEn = "Pikachu", formName = "base",
        types = listOf("electric"), generation = 1, recordStatus = "verified", stats = mapOf("합계" to 320),
        weaknesses = listOf(TypeMatchup("ground", 2.0)), evolutions = emptyList(), heightM = 0.4, weightKg = 6.0, lore = lore,
    )

    @Test
    fun emptySectionsAreHidden() {
        assertEquals(listOf("습성", "사는 곳", "재미있는 이야기"), lore.sections().map { it.first })
    }

    @Test
    fun genderAndRarityAreEasyWords() {
        assertEquals(
            listOf("암컷과 수컷이 따로 없어", "모두 수컷이야", "수컷이 더 많아", "암컷과 수컷이 반반이야", "암컷이 더 많아", "모두 암컷이야"),
            listOf(-1, 0, 1, 4, 6, 8).map { lore.copy(genderRate = it).genderText() },
        )
        assertEquals(null, lore.rarityText())
        assertEquals("전설의 포켓몬", lore.copy(rarity = "legendary").rarityText())
    }

    @Test
    fun onlyRegionalFormsAreMarked() {
        listOf("alola", "galar", "hisui", "paldea-combat-breed", "totem-alola", "galar-zen").forEach { assertTrue(it, isRegionalForm(it)) }
        listOf("base", "alola-cap", "gmax", "mega").forEach { assertFalse(it, isRegionalForm(it)) }
    }

    @Test
    fun narrationReadsLoreBeforeBattleFacts() {
        val text = buildNarration(pikachu)
        assertTrue(text.startsWith("찌릿! 피카츄 이야기를 들려줄게-로! 쥐포켓몬이야. 키는 40센티미터야. 몸무게는 6킬로그램이야. 전기를 모아 둬. 숲에 살아. 꼬리로 인사해. 전기 타입이야! 땅 타입 기술에 약해! 피카츄는 아직 알려진 진화가 없어!"))
        assertFalse(text.contains("종족값"))
        assertTrue(buildNarration(pikachu.copy(lore = null)).contains("종족값 합계는 320"))
        assertFalse(buildNarration(pikachu.copy(formName = "gmax")).contains("몸무게"))
        assertTrue(buildNarration(pikachu.copy(formName = "alola")).contains("기본 모습의 이야기를 들려줄게."))
    }
}
