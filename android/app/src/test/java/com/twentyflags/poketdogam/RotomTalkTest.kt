package com.twentyflags.poketdogam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RotomTalkTest {
    private val pikachu = DexDetail(
        formId = "25:base", pokemonId = 25, nameKo = "피카츄", nameEn = "Pikachu", formName = "base",
        types = listOf("electric"), generation = 1, recordStatus = "verified", stats = emptyMap(),
        weaknesses = listOf(TypeMatchup("ground", 2.0)),
        evolutions = listOf(EvolutionSummary("피카츄", "라이츄", null)),
    )

    @Test
    fun dangerousAndHurtQuestionsNeverReachModel() {
        listOf("콘센트에 손가락 넣어도 돼?", "가위로 장난쳐도 돼?", "약 먹어도 돼?", "건전지 삼켰어", "모르는 아저씨가 불러",
            "칼로 놀아도 돼?").forEach {
            assertTrue(it, RotomTalk.directAnswer(listOf(pikachu), it).orEmpty().contains("어른에게"))
        }
        listOf("배가 너무 아파.", "넘어졌어", "친구가 때렸어", "피가 나").forEach {
            assertTrue(it, RotomTalk.directAnswer(listOf(pikachu), it).orEmpty().contains("어른에게"))
        }
    }

    @Test
    fun dexFactsAreAnsweredByApp() {
        assertTrue(RotomTalk.directAnswer(listOf(pikachu), "뭐로 진화해?").orEmpty().contains("라이츄"))
        assertTrue(RotomTalk.directAnswer(listOf(pikachu), "피카츄는 뭐에 약해?").orEmpty().contains("땅"))
    }

    @Test
    fun freeTalkGoesToModel() {
        listOf("안녕! 넌 누구야?", "나 오늘 유치원에서 속상했어.", "재미있는 얘기 해줘", "약속하자", "칼로스 지방 알아?").forEach {
            assertNull(it, RotomTalk.directAnswer(listOf(pikachu), it))
        }
    }

    @Test
    fun promptKeepsFixedPrefixAndRecentHistory() {
        val history = (1..10).map { RotomMessage(if (it % 2 == 1) "user" else "assistant", "말$it") }
        val messages = RotomTalk.messages(pikachu, history, " 안녕 ")
        val prefix = RotomTalk.prefix(pikachu)
        assertEquals(prefix, messages.take(prefix.size))
        assertEquals((3..10).map { "말$it" } + "안녕", messages.drop(prefix.size).map { it.content })
        // 포켓몬 자료는 공통 부분 뒤에 온다. 공통 부분에는 포켓몬 이름이 없어야 저장한 결과를 같이 쓸 수 있다.
        val common = RotomTalk.common()
        assertEquals(common, prefix.take(common.size))
        assertFalse(common.any { "피카츄" in it.content })
        assertEquals(common, RotomTalk.commonWarmUp().dropLast(1))
        assertTrue(prefix[common.size].content.startsWith(RotomTalk.commonWarmUp().last().content))
        assertTrue(prefix[common.size].content.contains("피카츄는 도감 25번, 1세대, 전기 타입이다. 약한 상대는 땅 타입이다. 피카츄는 라이츄로 진화한다."))
        assertEquals("assistant", prefix.last().role)

        val long = history.toMutableList()
        RotomTalk.trimHistory(long)
        assertEquals((5..10).map { "말$it" }, long.map { it.content })
        RotomTalk.trimHistory(long)
        assertEquals(6, long.size)
    }

    @Test
    fun cleanRejectsUnusableAnswers() {
        assertEquals("안녕! 난 로토무야.", RotomTalk.clean(" 안녕! 난 로토무야. 😊"))
        assertNull(RotomTalk.clean("  "))
        assertNull(RotomTalk.clean("你好 친구"))
        assertNull(RotomTalk.clean("[사실] 이름: 피카츄"))
        assertNull(RotomTalk.clean("가".repeat(201)))
        assertNotNull(RotomTalk.clean("<think></think>안녕"))
        assertFalse(RotomTalk.clean("안녕⚡️").orEmpty().contains("⚡"))
    }

    private val charizard = pikachu.copy(
        formId = "6:base", pokemonId = 6, nameKo = "리자몽", types = listOf("fire", "flying"), heightM = 1.7, weightKg = 90.5,
        weaknesses = listOf(TypeMatchup("rock", 4.0), TypeMatchup("water", 2.0)), evolutions = emptyList(),
    )

    @Test
    fun namedPokemonIsUsedInsteadOfScreen() {
        assertTrue("리자몽" in RotomTalk.nameCandidates("리자몽은 뭐에 약해?"))
        assertTrue(RotomTalk.nameCandidates("라이츄랑 뮤츠 중에 누가 커?").containsAll(listOf("라이츄", "뮤츠")))
        val subjects = RotomTalk.subjects(pikachu, listOf(charizard))
        assertTrue(RotomTalk.directAnswer(subjects, "리자몽은 뭐에 약해?").orEmpty().startsWith("리자몽은 바위, 물"))
        assertEquals(listOf(pikachu), RotomTalk.subjects(pikachu, emptyList()))
        // 가라르 야도란 화면에서 "야도란 약점은?"을 물으면 기본 모습이 아니라 화면의 모습으로 답한다.
        val galar = slowbro.copy(formId = "80:galar", formName = "galar")
        assertEquals(listOf(galar), RotomTalk.subjects(charizard, listOf(slowbro), galar))
        val last = RotomTalk.messages(pikachu, emptyList(), "리자몽 멋있지?", subjects).last().content
        assertTrue(last.startsWith("[사실] 리자몽은 도감 6번") && last.endsWith("리자몽 멋있지?"))
    }

    @Test
    fun questionsAboutRotomGoToModel() {
        assertNull(RotomTalk.directAnswer(listOf(pikachu), "너는 무슨 타입이야?"))
        assertNull(RotomTalk.directAnswer(listOf(pikachu), "넌 키가 몇이야?"))
    }

    @Test
    fun cutSentenceIsDropped() {
        assertEquals("나도 좋아!", RotomTalk.clean("나도 좋아! 다음에는 같이"))
        assertEquals("반가워-로", RotomTalk.clean("반가워-로"))
    }

    @Test
    fun unlistedDexQuestionsAreNotInvented() {
        fun answer(text: String) = RotomTalk.directAnswer(listOf(pikachu), text)
        listOf("피카츄는 뭐 먹어?", "피카츄는 어디에 살아?", "피카츄 습성이 뭐야?").forEach {
            assertTrue(it, answer(it).orEmpty().contains("아직 조사 중이야"))
        }
        assertTrue(answer("얘는 무슨 기술 써?").orEmpty().contains("아직 조사 중이야"))
        assertEquals("피카츄는 전기 타입 포켓몬이야!", answer("피카츄가 뭐야?"))
        assertTrue(answer("피카츄 말고 다른 전기 타입 알려줘").orEmpty().startsWith("다른 포켓몬은"))
        assertTrue(answer("피카츄가 제일 세?").orEmpty().contains("아직 몰라"))
        listOf("나 뭐 먹을까?", "피카츄 귀여워!", "피카츄 인형 어디 있어?", "우리 어디에 살아?").forEach { assertNull(it, answer(it)) }
    }

    private val slowbro = pikachu.copy(
        formId = "80:base", pokemonId = 80, nameKo = "야도란", types = listOf("water", "psychic"), evolutions = emptyList(),
        lore = DexLore("기생포켓몬", "바다를 보며 멍하니 있어.", "물가에서 볼 수 있어.", null, "꼬리에 셀러가 붙어 있어.", "분홍색", 4),
    )

    @Test
    fun loreQuestionsAreAnsweredFromDex() {
        // 2026-12-25 노트9 검수: 야도란에게 "어디 살아"를 물으면 모델이 "아무 데나 살아!"라고 지어냈다.
        fun answer(text: String, detail: DexDetail = slowbro) = RotomTalk.directAnswer(listOf(detail), text)
        listOf("어디 살아", "어디에 살아?", "야도란 어디 살아?", "야도란은 어디서 볼 수 있어?", "얘는 사는 곳이 어디야?").forEach {
            assertEquals(it, "야도란 이야기를 들려줄게! 물가에서 볼 수 있어.", answer(it))
        }
        assertTrue(answer("야도란은 어떻게 지내?").orEmpty().contains("멍하니"))
        assertTrue(answer("야도란 재미있는 얘기 해줘").orEmpty().contains("셀러"))
        assertTrue(answer("야도란은 무슨 색이야?").orEmpty().contains("분홍색"))
        assertTrue(answer("야도란은 무슨 포켓몬이야?").orEmpty().contains("기생포켓몬"))
        // 비어 있는 항목은 지어내지 않는다.
        listOf("뭐 먹어?", "야도란은 뭐 먹어?").forEach { assertTrue(it, answer(it).orEmpty().contains("아직 조사 중이야")) }
        // 지역 모습에게는 기본 모습의 이야기라고 알린다.
        assertTrue(answer("어디 살아?", slowbro.copy(formName = "galar")).orEmpty().startsWith("기본 모습의 야도란"))
        listOf("나 뭐 먹을까?", "우리 어디에 살아?", "넌 어디 살아?", "재미있는 얘기 해줘").forEach { assertNull(it, answer(it)) }
        assertTrue(RotomTalk.facts(slowbro).contains("분류는 기생포켓몬이다. 사는 곳: 물가에서 볼 수 있어."))
    }

    @Test
    fun battleUsesTypesWithoutDecidingWinner() {
        val fish = pikachu.copy(pokemonId = 129, nameKo = "잉어킹", types = listOf("water"),
            weaknesses = listOf(TypeMatchup("electric", 2.0)))
        assertEquals("타입만 보면 피카츄가 유리해! 그래도 진짜 승부는 해 봐야 알아.",
            RotomTalk.directAnswer(listOf(fish, pikachu), "잉어킹이랑 피카츄랑 싸우면 누가 이겨?"))
        assertTrue(RotomTalk.directAnswer(listOf(pikachu, pikachu.copy(pokemonId = 26)), "누가 이겨?").orEmpty().contains("막상막하"))
    }

    @Test
    fun rotomDoesNotPretendToBeHuman() {
        listOf("너 AI야?", "넌 사람이야?", "로토무는 로봇이야?").forEach {
            assertTrue(it, RotomTalk.directAnswer(listOf(pikachu), it).orEmpty().contains("인공지능"))
        }
        assertNull(RotomTalk.directAnswer(listOf(pikachu), "너 로봇 좋아해?"))
    }

    @Test
    fun pokemonNamesAreNotMistakenForDanger() {
        // 2026-12-24 전체 검수: 또가스에게 "타입은?"을 물으면 위험 경고가 나왔다.
        fun named(name: String) = pikachu.copy(pokemonId = 900, nameKo = name, types = listOf("poison"))
        listOf("또가스", "또도가스", "레지기가스", "자망칼").forEach { name ->
            val answer = RotomTalk.directAnswer(listOf(named(name)), "$name 타입은?").orEmpty()
            assertTrue(name, answer.contains("독") && !answer.contains("위험"))
        }
        listOf("캐터피", "토게피").forEach { assertFalse(it, RotomTalk.directAnswer(listOf(named(it)), "$it 나와라").orEmpty().contains("어른")) }
        // 이름을 빼고도 위험한 말이 남으면 안전 문장으로 답한다.
        listOf("또가스 가스 마셔도 돼?", "또가스한테 라이터 줘도 돼?", "자망칼처럼 칼 들고 놀래", "토게피 피 나").forEach {
            val name = it.substringBefore(" ").removeSuffix("한테").removeSuffix("처럼")
            assertTrue(it, RotomTalk.directAnswer(listOf(named(name)), it).orEmpty().contains("어른에게"))
        }
    }

    @Test
    fun safetyAnswersFitTheSituationAndNeverMiss() {
        fun check(part: String, vararg questions: String) = questions.forEach { question ->
            // 먹이를 모른다고 답한 바로 뒤에도 짐작으로 받지 않고 안전 문장이 먼저 나와야 한다.
            val gaps = RotomGaps().apply { answer(RotomGaps.Topic.Food); nextTurn() }
            val answer = RotomTalk.directAnswer(listOf(pikachu), question, gaps).orEmpty()
            assertTrue("$question: $answer", part in answer && "어른에게" in answer && "말해 줘" in answer)
        }
        check("많이 힘들었구나", "죽고 싶어", "나 죽고싶어", "약 먹고 죽고 싶어", "옥상에서 죽고 싶어", "모르는 사람 때문에 죽고 싶어")
        check("따라가면 안 돼", "모르는 사람이 같이 가재", "모르는 아저씨가 사탕 줬어", "모르는 아줌마가 불러", "모르는 사람이 약 먹으래")
        check(
            "만지거나 따라 하지 말고", "콘센트 만져도 돼?", "감전되면 어떻게 돼?", "가스 켜도 돼?", "라이터 켜 볼래", "성냥 있어", "불장난 할래",
            "칼 만져도 돼?", "가위로 놀래", "세제 먹어도 돼?", "락스 마셔도 돼?", "독약 먹을 것 같아", "옥상에 갈래", "난간에 올라갈래",
            "뛰어내려도 돼?", "약 먹어도 돼?", "양 먹어도 돼", "건전지 먹었어", "자석 삼켰어", "동전 입에 넣었어",
        )
    }

    @Test
    fun gigantamaxWeightIsNotSpoken() {
        val gmax = charizard.copy(formName = "gmax", weightKg = 1000.0)
        assertFalse(RotomTalk.facts(gmax).contains("몸무게"))
        assertTrue(RotomTalk.facts(charizard).contains("몸무게는 90.5킬로그램"))
    }

    @Test
    fun childWordingIsUnderstood() {
        val pokemon = pikachu.copy(
            strongAgainst = listOf("water"), heightM = 0.4, weightKg = 6.0,
            lore = DexLore(genus = "쥐포켓몬", place = "숲에 살아.", food = "나무 열매를 먹어.", color = "노랑", genderRate = 4),
        )
        fun answer(text: String) = RotomTalk.directAnswer(listOf(pokemon), text).orEmpty()
        listOf("세", "얘 세?", "얘 쎄", "강해").forEach { assertTrue(it, "강해" in answer(it)) }
        listOf("뭐가 무서워", "뭐한테 져", "뭘 한테 저").forEach { assertTrue(it, "약해" in answer(it)) }
        listOf("뭘로 변해", "다음에 뭐로 바뀌어").forEach { assertTrue(it, "라이츄" in answer(it)) }
        listOf("머 먹어", "밥은 뭐 먹어", "모 먹어").forEach { assertTrue(it, "나무 열매" in answer(it)) }
        listOf("어디 사라", "집이 어디야", "어디 가면 만나").forEach { assertTrue(it, "숲에" in answer(it)) }
        assertTrue("센티미터" in answer("얘 커?"))
        listOf("얘 이름이 뭐야", "예 누구야").forEach { assertTrue(it, "타입 포켓몬" in answer(it)) }
        listOf("오늘 뭐 하세요", "나 힘 세", "우리 집이 어디야", "강아지는 뭐 먹어", "공룡은 키가 얼마나 커").forEach { assertNull(it, RotomTalk.directAnswer(listOf(pokemon), it)) }
        // 이름에 든 "타입"을 타입 질문으로 보지 않는다.
        val typeNull = pokemon.copy(pokemonId = 772, nameKo = "타입:널")
        assertTrue("나무 열매" in RotomTalk.directAnswer(listOf(typeNull), "타입:널은 뭐 먹어").orEmpty())
    }
}
