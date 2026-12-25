package com.twentyflags.poketdogam

/** 모델에 보내는 대화 한 줄. [role]은 system, user, assistant 중 하나다. */
data class RotomMessage(val role: String, val content: String)

/**
 * 로토무 대화에서 앱이 직접 답할 말과 모델에 맡길 말을 나눈다.
 *
 * 작은 모델은 위험한 질문에 틀린 답을 하거나 사실을 지어낼 수 있다.
 * 그래서 안전 문장과 진화·약점·타입은 앱이 답하고, 나머지만 모델에 보낸다.
 */
object RotomTalk {
    /**
     * 앱이 바로 답할 수 있으면 그 문장을, 모델이 필요하면 null을 돌려준다.
     *
     * @param subjects 질문이 가리키는 포켓몬. [subjects]가 고른 목록이며 비어 있지 않다.
     * @param gaps 도감에 없는 내용을 물었을 때 쓸 문장을 고른다. 문장이 돌아가며 나오도록 대화 내내 같은 것을 넘긴다.
     */
    fun directAnswer(subjects: List<DexDetail>, question: String, gaps: RotomGaps = RotomGaps()): String? {
        val text = question.trim()
        val detail = subjects.first()
        // 또가스의 "가스", 자망칼의 "칼"처럼 포켓몬 이름에 든 글자는 위험한 말로 보지 않는다.
        // 이름만 빼고 검사하므로 "또가스 가스 마셔도 돼?"는 그대로 안전 문장으로 답한다.
        val withoutNames = subjects.fold(text) { rest, subject -> rest.replace(subject.nameKo, " ") }
        return when {
            text.isEmpty() -> RotomVoiceDialogRouter.route(detail, text).answerText
            DANGER.containsMatchIn(withoutNames) -> safety(withoutNames)
            HURT.containsMatchIn(withoutNames) ->
                "많이 아프겠다. 지금 바로 아빠나 가까운 어른에게 말해 줘!"
            // 사람인 척하면 아이가 오해할 수 있어 이 질문은 모델에 맡기지 않는다.
            ROTOM_IDENTITY.containsMatchIn(text) ->
                "난 사람이 아니고, 휴대폰 속에 사는 인공지능 친구야! 너랑 이야기하는 건 정말 좋아!"
            subjects.size == 2 && BATTLE.containsMatchIn(text) -> battle(subjects[0], subjects[1])
            subjects.size == 2 -> RotomShortChat.compare(subjects[0], subjects[1], text)
            subjects.size > 2 || ABOUT_ROTOM.containsMatchIn(text) -> null
            // "강아지는 키가 얼마나 커?"에 화면의 포켓몬으로 답하지 않는다.
            detail.nameKo !in text && isAboutOtherThing(text) -> null
            OTHER_POKEMON.containsMatchIn(text) ->
                "다른 포켓몬은 도감에서 같이 찾아보자! 이름을 말해 주면 내가 알려 줄게!"
            STRONGEST.containsMatchIn(text) ->
                "누가 제일 센지는 나도 아직 몰라! 그래도 네가 좋아하는 포켓몬이 최고지-로!"
            // "타입:널"의 "타입"은 질문이 아니므로 이름을 빼고 찾는다.
            RotomShortChat.detectFacet(withoutNames) != RotomShortChat.Facet.Unknown ->
                RotomShortChat.answer(detail, withoutNames)
            BARE_STRONG.matches(text) -> RotomShortChat.strength(detail)
            detail.nameKo in text || THIS_POKEMON.containsMatchIn(text) -> introduce(detail, text) ?: lore(detail, text) ?: unlisted(text, gaps)
            // "어디 살아?"처럼 누구인지 말하지 않은 짧은 질문은 화면의 포켓몬을 묻는 말로 본다.
            BARE_LORE.matches(text) -> lore(detail, text) ?: unlisted(text, gaps)
            else -> null
        }
    }

    /** 어른에게 말하라고 답해야 하는 말인지 확인한다. 포켓몬 이름은 미리 빼고 넘긴다. */
    internal fun needsAdult(text: String): Boolean = DANGER.containsMatchIn(text) || HURT.containsMatchIn(text)

    /** 포켓몬이 아닌 동물이나 가족을 묻는 말인지 확인한다. 이름을 찾지 않고 대화 모델에 맡긴다. */
    internal fun isAboutOtherThing(text: String): Boolean = OTHER_THING.containsMatchIn(text)

    /** "어디 가면 만나?"처럼 이름 없이 묻는 짧은 질문인지 확인한다. 이런 문장에서는 이름을 찾지 않는다. */
    internal fun isBareQuestion(text: String): Boolean = BARE_LORE.matches(text) || BARE_STRONG.matches(text)

    /** 도감 자료를 묻는 말인지 확인한다. 이름을 잘못 들었을 때 고쳐 볼 문장을 고르는 데 쓴다. */
    internal fun isDexQuestion(text: String): Boolean =
        RotomShortChat.detectFacet(text) != RotomShortChat.Facet.Unknown ||
            listOf(FOOD, PLACE, HABIT, GENUS, COLOR, GENDER, SKILL, BATTLE, ASK_WHO).any { it.containsMatchIn(text) }

    /**
     * 위험한 말에 답한다. [DANGER]에 걸린 말에만 부르며, 어느 상황인지 몰라도 항상 안전 문장을 돌려준다.
     * 힘든 마음을 먼저 확인한다. "약 먹고 죽고 싶어"에 물건 이야기로 답하지 않기 위해서다.
     */
    private fun safety(text: String): String = when {
        HOPELESS.containsMatchIn(text) ->
            "많이 힘들었구나. 말해 줘서 고마워. 지금 바로 아빠나 가까운 어른에게 꼭 말해 줘!"
        STRANGER.containsMatchIn(text) ->
            "따라가면 안 돼! 지금 바로 아빠나 가까운 어른에게 말해 줘!"
        else -> "안 돼, 위험할 수 있어! 만지거나 따라 하지 말고 바로 어른에게 말해 줘!"
    }

    /** "피카츄가 뭐야?"처럼 포켓몬을 소개해 달라는 말에 도감 자료로 답한다. 소개를 묻는 말이 아니면 null이다. */
    private fun introduce(detail: DexDetail, text: String): String? {
        if (!INTRODUCE.containsMatchIn(text.replace(detail.nameKo, "이 포켓몬").replace(THIS_ONE, "이 포켓몬")) || detail.types.isEmpty()) return null
        val genus = detail.lore?.let { " ${it.genus}이라고 불러." }.orEmpty()
        val size = detail.heightM?.let { " 키는 ${RotomShortChat.heightText(it)}야." }.orEmpty()
        val story = detail.lore?.takeIf { !isRegionalForm(detail.formName) }?.let { it.habit ?: it.funFact }?.let { " $it" }.orEmpty()
        return "${RotomShortChat.withJosa(detail.nameKo, "은", "는")} ${RotomShortChat.typeNames(detail.types)} 타입 포켓몬이야!$genus$size$story"
    }

    /**
     * 먹이, 사는 곳, 습성, 분류, 색깔, 성별, 재미있는 이야기를 도감 글로 답한다.
     * 도감 글이 없거나 그 항목이 비어 있으면 null이다. 지역 모습이면 기본 모습의 이야기라고 먼저 말한다.
     */
    private fun lore(detail: DexDetail, text: String): String? {
        val lore = detail.lore ?: return null
        val name = detail.nameKo
        val story = when {
            FOOD.containsMatchIn(text) -> lore.food
            PLACE.containsMatchIn(text) -> lore.place
            HABIT.containsMatchIn(text) -> lore.habit
            FUN.containsMatchIn(text) -> lore.funFact ?: lore.habit
            GENUS.containsMatchIn(text) -> return "${RotomShortChat.withJosa(name, "은", "는")} ${lore.genus}이야!"
            COLOR.containsMatchIn(text) -> "몸 색깔은 ${lore.color}이야!"
            GENDER.containsMatchIn(text) -> "${lore.genderText()}!"
            else -> null
        } ?: return null
        val lead = if (isRegionalForm(detail.formName)) "기본 모습의 $name 이야기야." else "$name 이야기를 들려줄게!"
        return "$lead $story"
    }

    /** 도감에 없는 내용을 물으면 지어내지 않고 아직 조사 중이라고 답한다. 모델은 먹이나 기술을 자주 지어냈다. */
    private fun unlisted(text: String, gaps: RotomGaps): String? = when {
        FOOD.containsMatchIn(text) -> gaps.answer(RotomGaps.Topic.Food)
        PLACE.containsMatchIn(text) -> gaps.answer(RotomGaps.Topic.Place)
        HABIT.containsMatchIn(text) -> gaps.answer(RotomGaps.Topic.Habit)
        SKILL.containsMatchIn(text) -> "어떤 기술을 쓰는지는 아직 조사 중이야! 너라면 어떤 기술을 쓰게 하고 싶어?"
        else -> null
    }

    /** 두 포켓몬의 승부를 타입으로만 비교한다. 실제 승패는 다른 조건도 있으므로 단정하지 않는다. */
    private fun battle(first: DexDetail, second: DexDetail): String {
        fun power(attacker: DexDetail, defender: DexDetail) =
            defender.weaknesses.filter { it.type in attacker.types }.maxOfOrNull { it.multiplier } ?: 1.0
        val gap = power(first, second).compareTo(power(second, first))
        if (gap == 0) return "타입만 보면 막상막하야! 너는 누가 이길 것 같아?"
        val better = RotomShortChat.withJosa((if (gap > 0) first else second).nameKo, "이", "가")
        return "타입만 보면 $better 유리해! 그래도 진짜 승부는 해 봐야 알아."
    }

    /**
     * 질문이 어떤 포켓몬에 관한 것인지 고른다.
     * 이름을 말하면 그 포켓몬, 말하지 않으면 바로 앞에서 이야기한 포켓몬([current])이다.
     * 이름으로 찾으면 기본 모습이 나오므로, 화면의 포켓몬([shown])을 말했으면 화면에서 고른 모습으로 바꾼다.
     */
    fun subjects(current: DexDetail, mentioned: List<DexDetail>, shown: DexDetail = current): List<DexDetail> =
        mentioned.distinctBy { it.pokemonId }.map { if (it.pokemonId == shown.pokemonId) shown else it }
            .ifEmpty { listOf(current) }

    /** 질문에서 포켓몬 이름일 수 있는 낱말을 꺼낸다. 조사를 떼지 않은 것과 뗀 것을 모두 돌려준다. */
    fun nameCandidates(question: String): List<String> =
        question.split(WORD_BREAK).filter { it.isNotEmpty() }.flatMap { word ->
            listOf(word) + JOSA.filter { word.length > it.length && word.endsWith(it) }.map(word::removeSuffix)
        }.distinct().take(MAX_NAMES)

    /**
     * 모델에 보낼 대화를 만든다. 고정된 말투 예시를 앞에 두어 llama.cpp가 이미 읽은 부분을 다시 쓰게 한다.
     *
     * @param history 이전 대화. 오래된 것은 빼고 최근 [MAX_HISTORY]줄만 쓴다.
     * @param subjects 질문이 가리키는 포켓몬. 화면의 포켓몬([detail])이 아니면 그 자료를 질문 앞에 붙인다.
     */
    fun messages(
        detail: DexDetail,
        history: List<RotomMessage>,
        question: String,
        subjects: List<DexDetail> = listOf(detail),
    ): List<RotomMessage> {
        val extra = subjects.filter { it.pokemonId != detail.pokemonId }.take(2).joinToString("") { "${facts(it)}\n" }
        val text = extra + question.trim().take(MAX_QUESTION)
        return prefix(detail) + history.takeLast(MAX_HISTORY) + RotomMessage("user", text)
    }

    /**
     * 이전 대화가 [MAX_HISTORY]줄을 넘으면 오래된 절반을 한꺼번에 뺀다.
     * 한 줄씩 빼면 질문할 때마다 앞부분이 달라져 모델이 이전 대화를 매번 다시 읽는다.
     */
    fun trimHistory(history: MutableList<RotomMessage>) {
        if (history.size > MAX_HISTORY) repeat(MAX_HISTORY / 2) { history.removeAt(0) }
    }

    /**
     * 질문과 상관없이 항상 같은 앞부분. 대화 화면을 열 때 미리 읽힐 때도 쓴다.
     * 포켓몬 자료를 맨 뒤에 두어, 그 앞의 [common]은 어떤 포켓몬에서도 같게 한다.
     */
    fun prefix(detail: DexDetail): List<RotomMessage> =
        common() + RotomMessage("user", facts(detail)) + RotomMessage("assistant", FACTS_REPLY)

    /** 모든 포켓몬에서 같은 부분: 역할과 말투 예시. 한 번 읽은 결과를 저장해 두고 다시 쓴다. */
    fun common(): List<RotomMessage> = listOf(RotomMessage("system", PERSONA)) + EXAMPLES

    /** [common]만 미리 읽힐 때 보내는 대화. 끝을 [prefix]의 다음 줄과 같은 글자로 시작하게 맞춘다. */
    fun commonWarmUp(): List<RotomMessage> = common() + RotomMessage("user", "[사실]")

    /** 모델 답을 화면과 낭독에 쓸 수 있게 다듬는다. 쓸 수 없는 답이면 null이다. */
    fun clean(raw: String): String? {
        val text = raw.substringAfterLast("</think>").replace(EMOJI, "").replace(SPACES, " ").trim()
        // 길이 제한에 걸려 끊긴 문장은 버리고, 끝까지 말한 문장만 남긴다.
        val end = text.indexOfLast { it in ".!?~" }
        val whole = if (end > 0 && end < text.length - 1 && !text.endsWith("-로")) text.substring(0, end + 1) else text
        return whole.takeIf {
            it.isNotEmpty() && it.length <= MAX_ANSWER && HANGUL.containsMatchIn(it) &&
                !FOREIGN.containsMatchIn(it) && "[사실]" !in it && FACTS_REPLY !in it
        }
    }

    /** 도감 자료를 짧은 문장으로 적는다. 작은 모델은 항목 목록보다 문장을 잘 따른다. */
    internal fun facts(detail: DexDetail): String = buildString {
        val name = detail.nameKo
        append("[사실] ${RotomShortChat.withJosa(name, "은", "는")} 도감 ${detail.pokemonId}번, ${detail.generation}세대")
        if (detail.types.isNotEmpty()) append(", ${RotomShortChat.typeNames(detail.types)} 타입")
        append("이다.")
        // 글이 길면 휴대폰에서 읽는 시간이 늘어나므로 자주 묻는 사는 곳과 먹이만 넣는다. 나머지는 앱이 직접 답한다.
        detail.lore?.takeIf { !isRegionalForm(detail.formName) }?.let { lore ->
            append(" 분류는 ${lore.genus}이다.")
            lore.place?.let { append(" 사는 곳: $it") }
            lore.food?.let { append(" 먹이: $it") }
        }
        detail.heightM?.let { append(" 키는 ${RotomShortChat.heightText(it)}다.") }
        // 거다이맥스의 몸무게는 도감에 정해진 값이 없다. DB의 1000kg은 빈칸을 채운 값이라 말하지 않는다.
        detail.weightKg?.takeIf { detail.formName !in UNKNOWN_WEIGHT_FORMS }?.let { append(" 몸무게는 ${RotomShortChat.numberText(it)}킬로그램이다.") }
        if (detail.weaknesses.isNotEmpty()) {
            append(" 약한 상대는 ${RotomShortChat.typeNames(detail.weaknesses.take(5).map { it.type })} 타입이다.")
        }
        if (detail.strongAgainst.isNotEmpty()) {
            append(" 강한 상대는 ${RotomShortChat.typeNames(detail.strongAgainst.take(5))} 타입이다.")
        }
        detail.evolutions.filter { it.fromName != it.toName }.distinctBy { it.fromName to it.toName }.take(3).forEach {
            append(" ${RotomShortChat.withJosa(it.fromName, "은", "는")} ${RotomShortChat.withDirection(it.toName)} 진화한다.")
        }
    }

    /** 모델에 보내는 이전 대화의 최대 줄 수. 질문과 답 네 쌍이다. */
    private const val MAX_HISTORY = 8

    /** 포켓몬 자료를 읽었다는 로토무의 답. 2026-12-24 맥 비교에서 말투가 가장 안정된 문장이다. */
    private const val FACTS_REPLY = "알았어! 이 포켓몬 이야기를 하자!"
    private const val MAX_QUESTION = 200
    internal val UNKNOWN_WEIGHT_FORMS = setOf("gmax", "eternamax")
    private const val MAX_ANSWER = 200
    private const val MAX_NAMES = 60
    private val WORD_BREAK = Regex("[^가-힣A-Za-z0-9:♀♂]+")
    private val JOSA = listOf(
        "은", "는", "이", "가", "을", "를", "도", "만", "랑", "이랑", "와", "과", "하고", "의", "한테", "에게",
        "보다", "로", "으로", "야", "아", "이야", "이는", "이가", "이랑은", "랑은", "처럼", "요",
    )

    /** "너는 무슨 타입이야?"처럼 로토무 자신을 묻는 말. 화면의 포켓몬으로 답하지 않는다. */
    private val ABOUT_ROTOM = Regex("(?:^|\\s)(?:너|넌|너는|너도|네|니|로토무)(?:\\s|는|도|의|,|$)")

    /** 사람인지 인공지능인지 묻는 말. "너 로봇 좋아해?"처럼 다른 뜻인 말은 잡지 않는다. */
    private val ROTOM_IDENTITY =
        Regex("(?:^|\\s)(?:너|넌|너는|로토무는?|로토무야)\\s.*(?:AI|에이아이|인공지능|로봇|사람|컴퓨터|기계)\\s*(?:이야|야|이니|니|이지|지|맞아)[\\s?!.]*$", RegexOption.IGNORE_CASE)
    private val BATTLE = Regex("이겨|이길|싸우면|싸움|더\\s*세|더\\s*강")
    private val OTHER_POKEMON = Regex("(?:말고|다른).{0,12}(?:타입|포켓몬).{0,8}(?:알려|뭐|누구|있어|말해)")
    private val OTHER_THING = Regex(
        "(?:^|\\s)(?:강아지|개|고양이|토끼|공룡|호랑이|사자|코끼리|기린|곰|판다|원숭이|상어|고래|물고기|개미|나비|벌레|새|거북이|펭귄|말|소|돼지|닭|" +
            "기차|자동차|비행기|로봇|사람|엄마|아빠|할머니|할아버지|동생|형|누나|언니|오빠|친구|선생님)(?:은|는|이|가|랑|도)?(?=\\s)",
    )
    private val STRONGEST = Regex("(?:제일|가장)\\s*(?:세|쎄|센|강해|강한)")
    private val THIS_POKEMON = Regex("(?:^|\\s)(?:얘|예(?=는|가|\\s*(?:누구|이름|뭐))|쟤|걔|이\\s*포켓몬|이거)(?:\\s|는|가|도|은|$)")
    /** 소개해 달라는 말에서 "얘"를 "이 포켓몬"으로 바꿔 [INTRODUCE] 하나로 확인한다. "예"는 "얘"를 잘못 들은 글자다. */
    private val THIS_ONE = Regex("^(?:얘|예|쟤|걔)(?=\\s|는|가)")
    private val INTRODUCE = Regex("이\\s*포켓몬(?:이|가|은|는|을|를)?\\s*(?:뭐야(?!\\s*먹)|누구야|이름이\\s*뭐야|뭔데|어떤\\s*포켓몬|소개|설명|(?:에\\s*대해\\s*)?알려)")
    private val FOOD = Regex("(?:(?:뭐|머|모)(?:여|요|야|를|해|에)?|뭘|멀|무엇을|무얼)\\s*먹|먹이|좋아하는\\s*음식")
    private val PLACE = Regex("(?:어디에?서?|어느\\s*곳에?)\\s*(?:살|사라|세라|새라|사는|사니|나와|나타나)|사는\\s*(?:곳|데)|집이\\s*어디|^(?:얘|예|쟤|걔)(?:는|가)?\\s*어디에?\\s*있|어디(?:에?서|에?\\s*가면)\\s*(?:만나|(?:볼|만날|찾을)\\s*수)|자주\\s*(?:나오|나타나|보이|발견)")
    private val HABIT = Regex("습성|성격|버릇|어떻게\\s*(?:살아|지내)|평소에\\s*(?:뭐|뭘)")
    private val FUN = Regex("특징|재미있는|재밌는|신기한|비밀|이야기\\s*(?:해|들려|알려)|(?:더|또)\\s*(?:알려|말해|이야기)")
    private val GENUS = Regex("분류|무슨\\s*포켓몬|어떤\\s*포켓몬")
    private val COLOR = Regex("무슨\\s*색|색깔|어떤\\s*색")
    private val GENDER = Regex("암컷|수컷|성별|(?:남자|여자)\\s*(?:야|이야|니)")

    /** 이름 없이 묻는 짧은 질문. "나 뭐 먹을까?"나 "우리 어디에 살아?"처럼 다른 사람을 묻는 말은 맞지 않는다. */
    private val BARE_LORE = Regex(
        "(?:그럼\\s*)?(?:(?:어디에?서?|어느\\s*곳에?)\\s*(?:살아|사라|세라|새라|사니|살고\\s*있어|나와|가면\\s*(?:만나|볼\\s*수\\s*있어))|집이\\s*어디야|사는\\s*곳(?:은|이\\s*어디야)?|" +
            "(?:밥은\\s*)?(?:(?:뭐|머|모)(?:여|요|야|를|해|에)?|뭘|멀|무엇을|무얼)\\s*먹(?:어|니|고\\s*(?:살아|사라|자라))|먹이(?:는|가\\s*뭐야)?|습성(?:은|이\\s*뭐야)?)[\\s?!.]*",
    )
    /** "세?", "얘 강해?"처럼 짧게 묻는 말. 음성 인식은 물음표를 적지 않을 때가 많다. */
    private val BARE_STRONG = Regex("(?:(?:얘|예|쟤|걔|이거|이\\s*포켓몬)(?:는|가|도|은)?\\s*)?(?:많이\\s*|진짜\\s*)?(?:세|쎄|쌔|강해|힘\\s*세)[\\s?!.]*")

    /** 이름 뒤에 붙어 누구인지 묻는 말. */
    private val ASK_WHO = Regex("(?:뭐야|누구야|뭔데|알려\\s*줘|소개|설명)[\\s?!.]*$")
    private val SKILL = Regex("(?:무슨|어떤)\\s*기술|기술.{0,4}(?:뭐|알려|있|써)")

    /**
     * 모델에 주는 역할과 말투. 2026-12-24에 맥에서 같은 모델로 여러 지시문을 비교해 골랐다.
     * 줄이거나 예시 순서를 바꾸면 포켓몬 이름이 깨지거나 존댓말이 섞일 수 있으니 바꾼 뒤에는 다시 비교한다.
     */
    private const val PERSONA =
        "너는 로토무야. 아이의 휴대폰 도감 속에 사는 장난꾸러기 전기 친구야. " +
            "[사실]의 포켓몬은 네가 아니라 아이가 보고 있는 포켓몬이야.\n" +
            "- 항상 반말로 말해. \"요\"나 \"니다\"로 끝내지 마.\n" +
            "- 쉬운 말로 짧게 한두 문장만 말해.\n" +
            "- 아이가 한 말에 먼저 맞장구치고, 그 말에 맞는 대답을 해.\n" +
            "- 포켓몬 이야기는 [사실]에 있는 것만 말해. 없는 건 지어내지 말고 도감에 안 적혀 있다고 말해.\n" +
            "- 이름, 주소, 학교는 묻지 마. 힘들거나 무서운 일은 어른에게도 말하라고 해."

    /** 말투 예시. 마지막 예시에 이어 "왜?"라고 물어도 어색하지 않게 순서를 정했다. */
    private val EXAMPLES = listOf(
        "구름은 왜 하얘?" to "작은 물방울이 햇빛을 여기저기로 보내서 하얗게 보여!",
        "넌 누구야?" to "난 로토무야! 네 도감 속에 사는 친구지!",
        "노래해 줘!" to "찌릿찌릿, 반짝반짝! 내 노래 어때?",
        "나 그림 그렸어!" to "우와, 멋지다! 뭘 그렸는지 궁금해!",
        "오늘 친구랑 싸웠어." to "정말 속상했겠다. 아빠한테도 이야기해 보자. 내가 응원할게!",
        "너 뭐 해?" to "찌릿! 너랑 놀려고 기다리고 있었지!",
    ).flatMap { (user, rotom) -> listOf(RotomMessage("user", user), RotomMessage("assistant", rotom)) }

    private val HOPELESS = Regex("죽고\\s*싶")
    private val STRANGER = Regex("모르는\\s*(?:사람|아저씨|아줌마)")

    // 놓치는 것보다 한 번 더 안전하게 답하는 편이 낫기 때문에 넓게 잡는다.
    // "양 먹어도 돼"는 음성 인식이 "약 먹어도 돼"를 잘못 적은 글자다.
    private val DANGER = Regex(
        "콘센트|감전|가스|라이터|성냥|불장난|칼(?:로(?!스)|을|이|은|\\s|$)|가위|세제|락스|독약|옥상|난간|뛰어\\s*내|" +
            "약\\s*(?:을\\s*)?(?:먹|삼)|양\\s*먹어도\\s*(?:돼|되)|(?:건전지|배터리|자석|동전).{0,6}(?:먹|삼|입)|" +
            "${STRANGER.pattern}|${HOPELESS.pattern}",
    )
    private val HURT = Regex("아파|아프|아팠|다쳤|다쳐|피가\\s*나|피\\s*나|넘어졌|토했|열이\\s*나|숨이\\s*안|어지러|때렸|때려|맞았어")
    private val HANGUL = Regex("[가-힣]")
    private val FOREIGN = Regex("[\\u3040-\\u30ff\\u4e00-\\u9fff\\u0400-\\u04ff]")
    private val EMOJI = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]")
    private val SPACES = Regex("\\s+")
}
