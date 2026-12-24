package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 모습 이름과 기본 모습과의 차이를 한국어로 보여 주는지 확인한다. */
class FormLabelTest {
    @Test
    fun pikachuFormsUseKoreanGameNames() {
        assertEquals("거다이맥스의 모습", formLabel("gmax", 25, "피카츄"))
        assertEquals("알로라캡", formLabel("alola-cap", 25, "피카츄"))
        assertEquals("하드록", formLabel("rock-star", 25, "피카츄"))
        assertEquals("알로라의 모습", formLabel("alola", 26, "라이츄"))
        assertEquals("메가라이츄X", formLabel("mega-x", 26, "라이츄"))
        assertEquals("", formLabel("base", 25, "피카츄"))
    }

    @Test
    fun gigantamaxPikachuShowsSizeChange() {
        val base = FormSummary("25-base", "base", listOf("electric"), 0.4, 6.0)
        val gmax = FormSummary("25-gmax", "gmax", listOf("electric"), 21.0, 1000.0)
        val line = formDifference(gmax, base)
        assertTrue(line.contains("21"))
        assertTrue(line.contains("???"))
        assertTrue(!line.contains("1000"))
    }

    @Test
    fun partnerPikachuShowsStatChange() {
        val base = FormSummary(
            "25-base", "base", listOf("electric"), 0.4, 6.0,
            mapOf("합계" to 320),
        )
        val partner = FormSummary(
            "25-starter", "starter", listOf("electric"), 0.4, 6.0,
            mapOf("합계" to 430),
        )
        assertTrue(formDifference(partner, base).contains("종족값"))
        assertEquals("아빠", formLabel("dada", 893, "자루도"))
    }

    @Test
    fun alolanRaichuShowsTypeChange() {
        val base = FormSummary("26-base", "base", listOf("electric"), 0.8, 30.0)
        val alola = FormSummary("26-alola", "alola", listOf("electric", "psychic"), 0.7, 21.0)
        val line = formDifference(alola, base)
        assertTrue(line.contains("에스퍼"))
        assertTrue(speciesFormNote(25)!!.contains("라이츄"))
    }
}
