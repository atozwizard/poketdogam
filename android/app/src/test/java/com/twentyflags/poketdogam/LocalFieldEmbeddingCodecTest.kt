package com.twentyflags.poketdogam

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFieldEmbeddingCodecTest {
    @Test
    fun roundTripEmbeddingBase64() {
        val original = floatArrayOf(0.125f, -0.5f, 1.0f, 0.0f)
        val encoded = LocalFieldEmbeddingCodec.encodeEmbeddingBase64(original)
        val decoded = LocalFieldEmbeddingCodec.decodeEmbeddingBase64(encoded)
        assertArrayEquals(original, decoded, 1e-6f)
    }

    @Test
    fun roundTripJsonArrayPreservesFields() {
        val records = listOf(
            LocalFieldEmbeddingRecord(
                formId = "25:base-uuid",
                pokemonId = 25,
                embedding = floatArrayOf(0.1f, 0.2f, 0.3f),
                createdAt = 1_700_000_000_000L,
            ),
            LocalFieldEmbeddingRecord(
                formId = "131:base-uuid",
                pokemonId = 131,
                embedding = floatArrayOf(-0.25f, 0.75f),
                createdAt = 1_700_000_000_100L,
            ),
        )
        val json = LocalFieldEmbeddingCodec.toJsonArray(records)
        val parsed = LocalFieldEmbeddingCodec.parseJsonArray(json)
        assertEquals(2, parsed.size)
        assertEquals("25:base-uuid", parsed[0].formId)
        assertEquals(25, parsed[0].pokemonId)
        assertEquals(1_700_000_000_000L, parsed[0].createdAt)
        assertArrayEquals(records[0].embedding, parsed[0].embedding, 1e-6f)
        assertEquals("131:base-uuid", parsed[1].formId)
        assertEquals(131, parsed[1].pokemonId)
        assertArrayEquals(records[1].embedding, parsed[1].embedding, 1e-6f)
    }

    @Test
    fun parseSkipsInvalidEntries() {
        val json = """
            [
              {"form_id":"","pokemon_id":25,"embedding_base64":"${LocalFieldEmbeddingCodec.encodeEmbeddingBase64(floatArrayOf(1f))}","created_at":1},
              {"form_id":"ok","pokemon_id":0,"embedding_base64":"${LocalFieldEmbeddingCodec.encodeEmbeddingBase64(floatArrayOf(1f))}","created_at":1},
              {"form_id":"ok","pokemon_id":25,"embedding_base64":"not-base64!!!","created_at":1},
              {"form_id":"ok","pokemon_id":25,"embedding_base64":"${LocalFieldEmbeddingCodec.encodeEmbeddingBase64(floatArrayOf(0.5f))}","created_at":9}
            ]
        """.trimIndent()
        val parsed = LocalFieldEmbeddingCodec.parseJsonArray(json)
        assertEquals(1, parsed.size)
        assertEquals(25, parsed.single().pokemonId)
        assertEquals(9L, parsed.single().createdAt)
        assertArrayEquals(floatArrayOf(0.5f), parsed.single().embedding, 1e-6f)
    }

    @Test
    fun emptyAndBlankJsonYieldEmptyList() {
        assertTrue(LocalFieldEmbeddingCodec.parseJsonArray("").isEmpty())
        assertTrue(LocalFieldEmbeddingCodec.parseJsonArray("   ").isEmpty())
        assertTrue(LocalFieldEmbeddingCodec.parseJsonArray("[]").isEmpty())
    }
}
