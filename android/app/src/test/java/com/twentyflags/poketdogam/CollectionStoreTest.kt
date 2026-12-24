package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionStoreTest {
    @Test
    fun upsertIncrementsDuplicateForm() {
        val detail = sampleDetail()
        val first = CollectionCodec.upsertFromDetail(emptyList(), detail, now = "t1")!!
        assertEquals(1, first.single().discoveredCount)
        assertEquals("t1", first.single().firstSavedAt)

        val second = CollectionCodec.upsertFromDetail(first, detail, now = "t2")!!
        assertEquals(1, second.size)
        assertEquals(2, second.single().discoveredCount)
        assertEquals("t1", second.single().firstSavedAt)
        assertEquals("t2", second.single().lastSavedAt)
    }

    @Test
    fun upsertRejectsOutOfDexRange() {
        val invalid = sampleDetail().copy(pokemonId = 0)
        assertNull(CollectionCodec.upsertFromDetail(emptyList(), invalid))
        val tooHigh = sampleDetail().copy(pokemonId = 1026)
        assertNull(CollectionCodec.upsertFromDetail(emptyList(), tooHigh))
    }

    @Test
    fun encodeDecodeRoundTripKeepsDexSpeciesOnly() {
        val detail = sampleDetail()
        val items = CollectionCodec.upsertFromDetail(emptyList(), detail, now = "t1")!!
        val encoded = CollectionCodec.encode(items, savedAt = "t1")
        val decoded = CollectionCodec.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals("25:base", decoded.single().formId)
        assertEquals(25, decoded.single().pokemonId)
        assertEquals(1, decoded.single().generation)

        val withJunk = """
            {"schema_version":2,"items":[
              {"form_id":"25:base","pokemon_id":25,"name_ko":"피카츄","types":["electric"],
               "discovered_count":1,"generation":1,"first_saved_at":"t1","last_saved_at":"t1"},
              {"form_id":"ghost","pokemon_id":9999,"name_ko":"유령","types":[],"discovered_count":1}
            ]}
        """.trimIndent()
        val filtered = CollectionCodec.decode(withJunk)
        assertEquals(1, filtered.size)
        assertEquals(25, filtered.single().pokemonId)
    }

    @Test
    fun generationProgressCountsUniqueSpecies() {
        val items = listOf(
            entry("25:base", 25, 1),
            entry("25:cosplay", 25, 1),
            entry("152:base", 152, 2),
        )
        val progress = CollectionCodec.generationProgress(items)
        assertEquals(9, progress.size)
        assertEquals(1, progress.first { it.generation == 1 }.owned)
        assertEquals(151, progress.first { it.generation == 1 }.total)
        assertEquals(1, progress.first { it.generation == 2 }.owned)
        assertEquals(100, progress.first { it.generation == 2 }.total)
        assertEquals(0, progress.first { it.generation == 3 }.owned)
        assertEquals(2, CollectionCodec.uniqueSpeciesCount(items))
    }

    @Test
    fun removeDropsMatchingForm() {
        val items = listOf(entry("25:base", 25, 1), entry("1:base", 1, 1))
        val next = CollectionCodec.remove(items, "25:base")
        assertEquals(listOf("1:base"), next.map { it.formId })
    }

    @Test
    fun recoveryTipsCoverAtLeastThreeNeedles() {
        assertTrue(RotomScanTips.recoveryTips.size >= 3)
        val joined = RotomScanTips.recoveryTips.joinToString("\n")
        assertTrue(joined.contains("조명"))
        assertTrue(joined.contains("70%"))
        assertTrue(joined.contains("카드명"))
        assertTrue(joined.contains("실물 사진") || joined.contains("OCR"))
        assertTrue(joined.contains("배경") || joined.contains("이름"))
        assertTrue(RotomScanTips.searchFallbackCta.contains("이름"))
        assertTrue(joined.contains(RotomScanTips.searchFallbackCta))
        assertTrue(RotomScanTips.isLowConfidence(emptyList()))
        assertTrue(
            RotomScanTips.isLowConfidence(
                listOf(
                    DexCandidate(
                        formId = "25:base",
                        pokemonId = 25,
                        nameKo = "피카츄",
                        formName = "base",
                        types = listOf("electric"),
                        confidence = 0.2,
                    ),
                ),
            ),
        )
    }

    private fun entry(formId: String, pokemonId: Int, generation: Int) = CollectionEntry(
        formId = formId,
        pokemonId = pokemonId,
        nameKo = "테스트",
        types = listOf("normal"),
        generation = generation,
        discoveredCount = 1,
        firstSavedAt = "t0",
        lastSavedAt = "t0",
    )

    private fun sampleDetail() = DexDetail(
        formId = "25:base",
        pokemonId = 25,
        nameKo = "피카츄",
        nameEn = "Pikachu",
        formName = "base",
        types = listOf("electric"),
        generation = 1,
        recordStatus = "complete",
        stats = emptyMap(),
        weaknesses = emptyList(),
        evolutions = emptyList(),
    )
}
