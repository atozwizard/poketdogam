package com.twentyflags.poketdogam

/**
 * 도감 자료([DexDetail])만으로 만드는 짧은 답이다.
 *
 * 작은 대화 모델은 숫자와 이름을 자주 틀린다. 답이 도감에 있는 질문은 여기서 정해진 문장으로 답한다.
 * 소리로도 읽어 주므로 화살표나 곱하기 같은 기호를 쓰지 않는다.
 */
object RotomShortChat {
    /** 대화 창에 바로 보여 줄 제안 질문. */
    fun suggestedQuestions(detail: DexDetail): List<String> {
        val name = detail.nameKo
        // 자료가 있는 도감 이야기를 먼저 권한다. 없으면 예전처럼 타입을 권한다.
        val loreQuestions = listOfNotNull(
            detail.lore?.place?.let { "$name 어디 살아?" },
            detail.lore?.food?.let { "$name 뭐 먹어?" },
        )
        return (loreQuestions + listOf("$name 진화는?", "$name 약점은?", "$name 타입은?")).take(MAX_SUGGESTIONS)
    }

    /** 질문에서 의도를 고르고 도감 자료로 답한다. 알 수 없는 질문이면 물어볼 수 있는 것을 알려 준다. */
    fun answer(detail: DexDetail, question: String): String = when (detectFacet(question)) {
        Facet.Evolution -> answerEvolution(detail)
        Facet.Weakness -> answerWeakness(detail)
        Facet.Strength -> answerStrength(detail)
        Facet.Height -> detail.heightM?.let {
            "${withJosa(detail.nameKo, "은", "는")} 키가 ${heightText(it)}야!"
        } ?: missing(detail, "키")
        Facet.Weight -> detail.weightKg?.takeIf { detail.formName !in RotomTalk.UNKNOWN_WEIGHT_FORMS }?.let {
            "${withJosa(detail.nameKo, "은", "는")} 몸무게가 ${numberText(it)}킬로그램이야!"
        } ?: missing(detail, "몸무게")
        Facet.Number -> "${withJosa(detail.nameKo, "은", "는")} 도감 ${detail.pokemonId}번이야!"
        Facet.Type -> answerType(detail)
        Facet.Unknown -> "그건 나도 아직 몰라! 진화, 약점, 타입, 키, 몸무게를 물어봐 줘-로!"
    }

    /**
     * 두 포켓몬의 키나 몸무게를 비교한다. 비교하는 질문이 아니거나 자료가 없으면 null이다.
     */
    fun compare(first: DexDetail, second: DexDetail, question: String): String? {
        val byWeight = Regex("무거|가벼|몸무게").containsMatchIn(question)
        val byHeight = Regex("(?:더|제일|누가|뭐가|누구|중에?)\\s*(?:커|크|큰|작)|키\\s*(?:가|는|차이)").containsMatchIn(question)
        if (!byWeight && !byHeight) return null
        val value: (DexDetail) -> Double? = { if (byWeight) it.weightKg else it.heightM }
        val text: (Double) -> String = { if (byWeight) "${numberText(it)}킬로그램" else heightText(it) }
        val a = value(first) ?: return null
        val b = value(second) ?: return null
        val measure = if (byWeight) "몸무게" else "키"
        if (a == b) return "둘 다 $measure ${text(a)}로 똑같아!"
        val (big, small) = if (a > b) first to second else second to first
        return "${withJosa(big.nameKo, "이", "가")} 더 ${if (byWeight) "무거워" else "커"}! " +
            "${withJosa(big.nameKo, "은", "는")} ${text(maxOf(a, b))}, " +
            "${withJosa(small.nameKo, "은", "는")} ${text(minOf(a, b)).let { withJosa(it, "이야", "야") }}."
    }

    internal fun detectFacet(question: String): Facet {
        val q = question.trim()
        return PATTERNS.firstOrNull { (_, pattern) -> pattern.containsMatchIn(q) }?.first ?: Facet.Unknown
    }

    private fun answerEvolution(detail: DexDetail): String {
        val name = detail.nameKo
        val next = detail.evolutions.filter { it.fromName == name && it.toName != name }.distinctBy { it.toName }
        val before = detail.evolutions.firstOrNull { it.toName == name && it.fromName != name }?.fromName
        val first = next.firstOrNull()
        val nextText = when {
            first == null -> null
            next.size == 1 -> "${withJosa(name, "은", "는")} ${withDirection(first.toName)} 진화해!" +
                conditionText(first.triggerValue).orEmpty()
            else -> {
                val names = next.take(MAX_NAMES).map { it.toName }
                val last = if (next.size > MAX_NAMES) "${names.last()} 말고도 여러 포켓몬으로" else withDirection(names.last())
                "${withJosa(name, "은", "는")} ${(names.dropLast(1) + last).joinToString(", ")} 진화할 수 있어!"
            }
        }
        return when {
            nextText != null && before != null -> "$nextText 진화하기 전에는 ${wasText(before)}"
            nextText != null -> nextText
            before != null -> "${withJosa(before, "이", "가")} 진화하면 ${withJosa(name, "이", "가")} 돼! 그다음 진화는 아직 알려진 게 없어."
            else -> "${withJosa(name, "은", "는")} 아직 알려진 진화가 없어-로!"
        }
    }

    private fun wasText(name: String) = if (endsWithConsonant(name)) "${name}이었어." else "${name}였어."

    /** 도감의 진화 조건을 아이가 알아듣는 말로 바꾼다. 풀어 쓰기 어려운 조건은 말하지 않는다. */
    private fun conditionText(condition: String?): String? {
        val text = condition.orEmpty()
        if ("지역" in text || "지니기" in text) return null
        Regex("레벨 (\\d+)").find(text)?.let { return " 레벨 ${it.groupValues[1]}이 되면 할 수 있어." }
        Regex("^(\\S+) 사용$").find(text)?.let { return " ${withJosa(it.groupValues[1], "을", "를")} 쓰면 돼." }
        return when {
            "친밀도" in text -> " 아주 친해지면 할 수 있어."
            "통신교환" in text -> " 친구와 통신교환을 하면 돼."
            else -> null
        }
    }

    private fun answerWeakness(detail: DexDetail): String {
        if (detail.weaknesses.isEmpty()) return missing(detail, "약점")
        val severe = detail.weaknesses.filter { it.multiplier >= 4.0 }.map { it.type }
        val text = "${withJosa(detail.nameKo, "은", "는")} " +
            "${typeNames(detail.weaknesses.take(MAX_TYPES).map { it.type })} 타입 기술에 약해!"
        return if (severe.isEmpty() || severe.size == detail.weaknesses.size) text
        else "$text 특히 ${typeNames(severe)} 타입을 조심해야 해."
    }

    /** 어떤 타입에게 강한지 답한다. */
    internal fun strength(detail: DexDetail): String = answerStrength(detail)

    private fun answerStrength(detail: DexDetail): String =
        // 노말 타입처럼 두 배로 통하는 상대가 원래 없는 타입도 있다.
        if (detail.strongAgainst.isEmpty()) "${withJosa(detail.nameKo, "이", "가")} 특별히 강한 타입은 아직 못 찾았어-로!"
        else "${withJosa(detail.nameKo, "은", "는")} ${typeNames(detail.strongAgainst.take(MAX_TYPES))} 타입에게 강해!"

    private fun answerType(detail: DexDetail): String =
        if (detail.types.isEmpty()) missing(detail, "타입")
        else "찌릿! ${withJosa(detail.nameKo, "은", "는")} ${typeNames(detail.types)} 타입이야-로!"

    private fun missing(detail: DexDetail, what: String) = "${detail.nameKo}의 ${withJosa(what, "은", "는")} 아직 조사 중이야-로!"

    /** 타입 식별자 목록을 한국어 이름으로 이어 붙인다. */
    internal fun typeNames(types: List<String>): String = types.joinToString(", ") { TYPE_LABELS[it] ?: it }

    /** 1미터보다 작으면 센티미터로 말한다. */
    internal fun heightText(meters: Double): String =
        if (meters < 1.0) "${Math.round(meters * 100)}센티미터" else "${numberText(meters)}미터"

    internal fun numberText(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

    /** 받침이 있으면 [closed], 없으면 [open]을 붙인다. 예: 피카츄는, 꼬북은 */
    internal fun withJosa(word: String, closed: String, open: String): String =
        word + if (endsWithConsonant(word)) closed else open

    /** '로'와 '으로' 중 맞는 것을 붙인다. ㄹ 받침 뒤에는 '로'를 쓴다. */
    internal fun withDirection(word: String): String =
        word + if (finalConsonant(word).let { it == 0 || it == 8 }) "로" else "으로"

    private fun endsWithConsonant(word: String) = finalConsonant(word) != 0

    private fun finalConsonant(word: String): Int {
        val last = word.lastOrNull() ?: return 0
        return if (last in '가'..'힣') (last.code - '가'.code) % 28 else 0
    }

    enum class Facet { Evolution, Weakness, Strength, Height, Weight, Number, Type, Unknown }

    private const val MAX_TYPES = 5
    private const val MAX_SUGGESTIONS = 4
    private const val MAX_NAMES = 4

    // 앞에 있는 것부터 확인한다.
    private val PATTERNS = listOf(
        Facet.Evolution to Regex("진화|(?:뭐로|뭘로|뭐가|무엇으로)\\s*(?:변해|변신|바뀌|돼)|evol", RegexOption.IGNORE_CASE),
        Facet.Weakness to Regex("약점|약하|약해|약한|불리|상성|뭐가\\s*무서워|(?:뭐|뭘|누구)\\s*한테\\s*(?:져|저|쳐)|weak", RegexOption.IGNORE_CASE),
        Facet.Strength to Regex("(?:뭐|무엇|무슨|어떤|누구|타입).{0,8}(?:강해|강하|강한|세(?:[\\s?]|$)|이겨)"),
        Facet.Weight to Regex("몸무게|무게|무거워|몇\\s*킬로"),
        Facet.Height to Regex("(?:^|\\s)키(?:가|는|도|\\s|\\?|$)|얼마나\\s*(?:커|크|큰)|^(?:얘|쟤)(?:는|가)?\\s*커[\\s?]*$|몇\\s*(?:미터|센티)"),
        Facet.Number to Regex("몇\\s*번|번호"),
        Facet.Type to Regex("타입|속성|type", RegexOption.IGNORE_CASE),
    )

    private val TYPE_LABELS = mapOf(
        "normal" to "노말",
        "fire" to "불꽃",
        "water" to "물",
        "electric" to "전기",
        "grass" to "풀",
        "ice" to "얼음",
        "fighting" to "격투",
        "poison" to "독",
        "ground" to "땅",
        "flying" to "비행",
        "psychic" to "에스퍼",
        "bug" to "벌레",
        "rock" to "바위",
        "ghost" to "고스트",
        "dragon" to "드래곤",
        "dark" to "악",
        "steel" to "강철",
        "fairy" to "페어리",
    )
}
