package com.twentyflags.poketdogam

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoAdapterTest {
    /** 2차원, 2종짜리 작은 자료. 보정은 첫째 값을 둘째 값으로 옮긴다. */
    private fun sample(): ByteArray = ByteBuffer.allocate(16 + 4 * (3 * 2 + 2 * 2 + 1) + 4 + 4)
        .order(ByteOrder.LITTLE_ENDIAN).apply {
            put("PKPA".toByteArray())
            putInt(1); putInt(2); putInt(2)
            putFloat(0f); putFloat(0f) // 평균
            putFloat(0.01f); putFloat(0.01f) // 보정 비율
            putInt(25); putInt(133) // 도감 번호
            putFloat(0.01f); putFloat(0.01f) // 종별 비율
            putFloat(1f); putFloat(0f) // 포켓몬 판단
            putFloat(-0.5f)
            put(byteArrayOf(-100, 100, 0, 0))
            put(byteArrayOf(100, 0, 0, 100))
        }.array()

    @Test
    fun movesPhotoFeatureTowardLearnedSpecies() {
        val adapter = PhotoAdapter.parse(sample())
        val centered = adapter.center(floatArrayOf(3f, 0f))!!
        assertEquals(1f, centered[0], 1e-6f)
        val scores = adapter.speciesScores(listOf(adapter.transform(centered)))
        assertEquals(0.0, scores.getValue(25), 1e-6)
        assertEquals(1.0, scores.getValue(133), 1e-6)
    }

    @Test
    fun separatesPokemonFromObjects() {
        val adapter = PhotoAdapter.parse(sample())
        assertTrue(adapter.looksLikePokemon(listOf(floatArrayOf(1f, 0f))))
        assertFalse(adapter.looksLikePokemon(listOf(floatArrayOf(0f, 1f))))
        assertFalse(adapter.looksLikePokemon(emptyList()))
    }

    @Test
    fun rejectsBrokenInput() {
        assertThrows(IllegalArgumentException::class.java) { PhotoAdapter.parse(sample().copyOf(40)) }
        assertThrows(IllegalArgumentException::class.java) { PhotoAdapter.parse(ByteArray(64)) }
        val adapter = PhotoAdapter.parse(sample())
        assertNull(adapter.center(floatArrayOf(1f)))
        assertNull(adapter.center(floatArrayOf(0f, 0f)))
    }
}
