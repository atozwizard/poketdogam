package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalLlmClientTest {
    @Test
    fun templateNarrationUsesBuildNarration() {
        val detail = sampleDetail()
        val client = TemplateLocalLlmClient()
        assertTrue(client.isAvailable())
        assertEquals(buildNarration(detail), client.narrate(detail))
    }

    @Test
    fun blankHttpEndpointIsUnavailable() {
        val client = HttpLocalLlmClient("")
        assertFalse(client.isAvailable())
        assertEquals(null, client.narrate(sampleDetail()))
    }

    @Test
    fun cascadeFallsBackToTemplateWhenPrimaryReturnsNull() {
        val detail = sampleDetail()
        val primary = object : LocalLlmClient {
            override fun isAvailable(): Boolean = true
            override fun narrate(detail: DexDetail): String? = null
        }
        val client = CascadingLocalLlmClient(primary, TemplateLocalLlmClient())
        assertEquals(buildNarration(detail), client.narrate(detail))
    }

    @Test
    fun cascadeFallsBackToTemplateWhenPrimaryThrows() {
        val detail = sampleDetail()
        val primary = object : LocalLlmClient {
            override fun isAvailable(): Boolean = true
            override fun narrate(detail: DexDetail): String? {
                throw IllegalStateException("llm down")
            }
        }
        val client = CascadingLocalLlmClient(primary, TemplateLocalLlmClient())
        assertEquals(buildNarration(detail), client.narrate(detail))
    }

    @Test
    fun cascadeFallsBackWhenPrimaryReturnsBlank() {
        val detail = sampleDetail()
        val primary = object : LocalLlmClient {
            override fun isAvailable(): Boolean = true
            override fun narrate(detail: DexDetail): String? = "   "
        }
        val client = CascadingLocalLlmClient(primary, TemplateLocalLlmClient())
        assertEquals(buildNarration(detail), client.narrate(detail))
    }

    @Test
    fun pokeApiCryUrlMatchesWebConvention() {
        assertEquals(
            "https://raw.githubusercontent.com/PokeAPI/cries/main/cries/pokemon/latest/25.ogg",
            LocalAudioPlayer.pokeApiCryUrl(25),
        )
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
