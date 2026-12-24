package com.twentyflags.poketdogam

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 로토무의 한마디: 섞여 나오고, 소리 파일이 없으면 내장 음성으로 말해야 한다. */
class RotomCheerTest {
    private fun many(moment: CheerMoment, hasClip: Boolean, canSay: Boolean): List<Cheer> {
        val picker = CheerPicker(Random(7))
        return List(1000) { picker.pick(moment, hasClip, canSay, nowMillis = it * 60_000L) }
    }

    @Test
    fun clipsAndShortLinesAreMixed() {
        CheerMoment.entries.forEach { moment ->
            val picked = many(moment, hasClip = true, canSay = true)
            assertTrue(picked.contains(Cheer.Clip(moment.clip)))
            assertTrue(picked.containsAll(moment.lines.map(Cheer::Say)))
            assertEquals(moment.clipChance + moment.sayChance < 1.0, picked.contains(Cheer.Quiet))
        }
    }

    @Test
    fun registeringNeverRepeatsTheSameLineInARow() {
        val picked = many(CheerMoment.Register, hasClip = true, canSay = true)
        assertFalse(picked.zipWithNext().any { (before, after) -> before == after })
    }

    @Test
    fun departingStaysQuietRightAfterAnotherLine() {
        repeat(200) { seed ->
            val picker = CheerPicker(Random(seed))
            // 등록할 때는 반드시 말하므로, 그 직후의 1분을 확인한다.
            picker.pick(CheerMoment.Register, hasClip = true, canSay = true, nowMillis = 1_000)
            assertEquals(Cheer.Quiet, picker.pick(CheerMoment.Depart, hasClip = true, canSay = true, nowMillis = 60_999))
        }
    }

    @Test
    fun withoutClipFilesTheBuiltInVoiceSpeaks() {
        val picked = many(CheerMoment.Register, hasClip = false, canSay = true)
        assertTrue(picked.all { it is Cheer.Say })
    }

    @Test
    fun withoutAnyVoiceItStaysQuiet() {
        CheerMoment.entries.forEach { moment ->
            assertTrue(many(moment, hasClip = false, canSay = false).all { it == Cheer.Quiet })
        }
    }
}
