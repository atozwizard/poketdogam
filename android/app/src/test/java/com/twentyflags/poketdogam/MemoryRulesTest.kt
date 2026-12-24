package com.twentyflags.poketdogam

import java.nio.ByteBuffer
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 사진 기록, 도감 순서, 도장과 친밀도, 촬영 안내의 규칙을 확인한다. */
class MemoryRulesTest {
    private fun photo(id: String, pokemonId: Int, takenAt: Long, representative: Boolean = false) = MemoryPhoto(
        id = id,
        formId = "form-$pokemonId",
        pokemonId = pokemonId,
        nameKo = "피카츄",
        fileName = "$id.jpg",
        takenAt = takenAt,
        kind = MemoryKind.Doll,
        companion = MemoryCompanion.Dad,
        representative = representative,
    )

    @Test
    fun photosSurviveEncodingAndBrokenDataIsIgnored() {
        val photos = listOf(photo("a", 25, 10), photo("b", 152, 20).copy(companion = null))
        assertEquals(photos, MemoryCodec.decode(MemoryCodec.encode(photos)))
        assertEquals(emptyList<MemoryPhoto>(), MemoryCodec.decode("not json"))
        assertEquals(emptyList<MemoryPhoto>(), MemoryCodec.decode(MemoryCodec.encode(listOf(photo("x", 2000, 1)))))
    }

    @Test
    fun latestPhotoIsShownUntilOneIsChosen() {
        val photos = listOf(photo("old", 25, 10), photo("new", 25, 20), photo("other", 1, 30, true))
        assertEquals("new", MemoryCodec.representative(photos, 25)?.id)
        val chosen = MemoryCodec.setRepresentative(photos, "old")
        assertEquals("old", MemoryCodec.representative(chosen, 25)?.id)
        assertEquals("other", MemoryCodec.representative(chosen, 1)?.id)
        assertNull(MemoryCodec.representative(photos, 7))
    }

    @Test
    fun stampsAndHeartsNeverShrink() {
        assertEquals(listOf(0, 1, 6, 7, 1, 7), listOf(0, 1, 6, 7, 8, 14).map(ExplorerRules::stampsOnCard))
        assertEquals(listOf(0, 1, 1, 2, 5, 5), listOf(0, 1, 2, 3, 30, 99).map(ExplorerRules::hearts))
    }

    @Test
    fun activeDaysCountsEachDayOnce() {
        val entry = CollectionEntry("f", 25, "피카츄", listOf("electric"), 1, 1, "2026-12-24T00:09:22Z", "2026-12-24T00:09:22Z")
        val sameDay = photo("a", 25, 1_798_074_000_000)
        val days = ExplorerRules.activeDays(listOf(entry), listOf(sameDay), ZoneId.of("Asia/Seoul"))
        assertEquals(setOf(LocalDate.of(2026, 12, 24)), days)
    }

    @Test
    fun myPokemonComeFirstThenShadows() {
        val species = (1..5).map { SpeciesSummary(it, "f$it", "이름$it", "grass") }
        assertEquals(listOf(4, 2, 1, 3, 5), dexOrder(species, setOf(4), setOf(2, 4)).map { it.pokemonId })
    }

    @Test
    fun frameCheckSeparatesDarkBlurredAndReadyFrames() {
        fun frame(value: (Int) -> Int): FrameCheck.Result {
            val bytes = ByteArray(64 * 64) { value(it % 64).toByte() }
            return FrameCheck.measure(ByteBuffer.wrap(bytes), 64, 64, 64)
        }
        assertFalse(frame { 10 }.bright)
        assertTrue(frame { 150 }.bright)
        assertFalse(frame { 150 }.sharp)
        assertTrue(frame { if (it % 4 < 2) 100 else 160 }.let { it.bright && it.sharp })
    }

    @Test
    fun particleFollowsFinalConsonant() {
        assertEquals("피카츄를", withObjectParticle("피카츄"))
        assertEquals("리자몽을", withObjectParticle("리자몽"))
    }

    @Test
    fun artworkIsShrunkForListsAndKeptPerPokemon() {
        assertEquals(listOf(1, 2, 4, 1), listOf(200, 475, 950, 100).map { OfficialArtwork.sampleSize(it, 192) })
        val file = OfficialArtwork.cacheFile(java.io.File("/cache"), 133)
        assertEquals("/cache/artwork/133.png", file.path)
    }

    @Test
    fun adultMenuNeedsThreeSecondHold() {
        assertEquals(3_000, HOLD_TO_OPEN_MS)
    }
}
