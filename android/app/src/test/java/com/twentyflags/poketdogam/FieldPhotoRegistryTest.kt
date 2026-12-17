package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldPhotoRegistryTest {
    @Test
    fun parseCoveredSpeciesJson() {
        val ids = FieldCoveredSpecies.parse(
            """{"schema_version":1,"pokemon_ids":[1,25,1025,0,9999]}""",
        )
        assertEquals(setOf(1, 25, 1025), ids)
    }

    @Test
    fun needsOfferWhenNotShippedAndNotLocal() {
        assertTrue(FieldPhotoLogic.needsOffer(131, shipped = setOf(25), local = emptySet()))
        assertFalse(FieldPhotoLogic.needsOffer(25, shipped = setOf(25), local = emptySet()))
        assertFalse(FieldPhotoLogic.needsOffer(131, shipped = emptySet(), local = setOf(131)))
        assertFalse(FieldPhotoLogic.needsOffer(0, shipped = emptySet(), local = emptySet()))
        assertFalse(FieldPhotoLogic.needsOffer(1026, shipped = emptySet(), local = emptySet()))
    }

    @Test
    fun rotomPromptMatchesWorldCopy() {
        assertTrue(FieldPhotoCopy.PROMPT.contains("실물 사진이 등록되지 않은"))
        assertEquals("네", FieldPhotoCopy.YES)
        assertEquals("아니오", FieldPhotoCopy.NO)
        assertTrue(FieldPhotoCopy.ACCEPTED.contains("도감 렌즈"))
    }
}

/** SharedPreferences 없이 제안 여부만 검사하는 순수 규칙. */
object FieldPhotoLogic {
    fun needsOffer(pokemonId: Int, shipped: Set<Int>, local: Set<Int>): Boolean {
        if (pokemonId !in 1..1025) return false
        if (pokemonId in shipped) return false
        if (pokemonId in local) return false
        return true
    }
}
