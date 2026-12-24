package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldGapTargetsTest {
    @Test
    fun parseLimitsToTopTenAndKeepsCoreFields() {
        val raw = """
            {"schema_version":1,"count":3,"targets":[
              {"pokemon_id":131,"name_ko":"라프라스","name_en":"Lapras","priority":"core"},
              {"pokemon_id":160,"name_ko":"장크로다일","name_en":"Feraligatr","priority":"core"},
              {"pokemon_id":174,"name_ko":"푸푸린","name_en":"Igglybuff","priority":"core"}
            ]}
        """.trimIndent()
        val parsed = FieldGapTargets.parse(raw, limit = 2)
        assertEquals(2, parsed.size)
        assertEquals(131, parsed[0].pokemonId)
        assertEquals("라프라스", parsed[0].nameKo)
        assertEquals("core", parsed[0].priority)
        assertTrue(FieldGapTargets.SECTION_TITLE.contains("실물 등록"))
        assertTrue(FieldGapTargets.ROTOM_LINE.contains("-로"))
    }

    @Test
    fun officialArtworkUrlMatchesPokeApiPattern() {
        assertEquals(
            "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/25.png",
            OfficialArtwork.url(25),
        )
        assertTrue(OfficialArtwork.LOAD_FAIL_MESSAGE.contains("-로"))
    }

    @Test
    fun formArtworkUrlChangesWithAlolaGalarAndGmax() {
        assertEquals(
            "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/52.png",
            OfficialArtwork.urlFor(52, "base"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/10107.png",
            OfficialArtwork.urlFor(52, "alola"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/10161.png",
            OfficialArtwork.urlFor(52, "galar"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/10200.png",
            OfficialArtwork.urlFor(52, "gmax"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/10199.png",
            OfficialArtwork.urlFor(25, "gmax"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/10099.png",
            OfficialArtwork.urlFor(25, "alola-cap"),
        )
    }
}
