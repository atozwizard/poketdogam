package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardTextTest {
    @Test
    fun removesPreviousEvolutionNameOnly() {
        val korean = CardText.withoutEvolutionNote("2진화 리자몽 ex\n리자드에서 진화\nHP 330")
        assertTrue("리자몽" in korean)
        assertFalse("리자드" in korean)

        val english = CardText.withoutEvolutionNote("Charizard\nEvolves from Charmeleon\n120 HP")
        assertTrue("Charizard" in english)
        assertFalse("Charmeleon" in english)
    }

    @Test
    fun keepsCardNameOnTheSameLine() {
        val text = CardText.withoutEvolutionNote("리자몽 리자드에서 진화 HP 330")
        assertTrue("리자몽" in text)
        assertFalse("리자드" in text)
    }

    @Test
    fun removesMisreadEvolutionNote() {
        listOf("고우스트에서 지하", "고우스트에서 진회", "고우스트EO서지회").forEach { note ->
            val text = CardText.withoutEvolutionNote("팬텀\n$note\n이 포켓몬이 있는 한")
            assertTrue("팬텀" in text)
            assertFalse("고우스트" in text)
        }
    }

    @Test
    fun leavesOtherTextUntouched() {
        val text = "피카츄\n10만볼트\n숲에서 만난 친구"
        assertEquals(text, CardText.withoutEvolutionNote(text))
    }
}
