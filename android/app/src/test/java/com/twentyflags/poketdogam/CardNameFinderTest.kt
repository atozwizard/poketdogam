package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardNameFinderTest {
    private val names = listOf(
        "쏘드라", "크로뱃", "블래키", "한카리아스", "개굴닌자", "아이스크", "껍질몬", "뮤", "뮤츠", "우르", "피카츄", "mew", "mewtwo",
    )

    private fun first(text: String) = CardNameFinder.find(text, names).firstOrNull()

    @Test
    fun fixesOneMisreadLetterButLeavesTheChoiceToTheUser() {
        listOf(
            "쓰드라\n가만히있기" to "쏘드라",
            "크로맷\n밤공작" to "크로뱃",
            "들래키 2800" to "블래키",
            "난천의 한카리이스330" to "한카리아스",
            "메카개굴년자" to "개굴닌자",
        ).forEach { (text, name) ->
            val hit = first(text)
            assertEquals(name, hit?.alias)
            assertTrue(hit!!.confidence < 0.9)
        }
    }

    @Test
    fun namePrintedFirstWinsOverNameInDescription() {
        assertEquals("아이스크", first("아이스크\n자신의 덱에서 「껍질몬」을 선택한다")?.alias)
        assertEquals("뮤츠", first("뮤츠 ex\n피카츄를 선택한다")?.alias)
        assertEquals("mewtwo", first("Mewtwo\n120 HP")?.alias)
    }

    @Test
    fun shortNameInsideAnotherWordIsNotClear() {
        assertTrue(first("어린이의자\n우르반\n화이트")!!.confidence < 0.9)
        assertEquals(0.9, first("기본 우르 HP 60")!!.confidence, 0.0)
        assertEquals(0.9, first("뮤 ex\nHP 180")!!.confidence, 0.0)
    }

    @Test
    fun unrelatedTextFindsNothing() {
        assertTrue(CardNameFinder.find("수납상자+뚜껑\n38x76x30 cm 화이트", names).isEmpty())
        assertTrue(CardNameFinder.find("", names).isEmpty())
    }
}
