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
    /** 앱이 바로 답할 수 있으면 그 문장을, 모델이 필요하면 null을 돌려준다. */
    fun directAnswer(detail: DexDetail, question: String): String? {
        val text = question.trim()
        return when {
            text.isEmpty() -> RotomVoiceDialogRouter.route(detail, text).answerText
            DANGER.containsMatchIn(text) ->
                "안 돼, 위험할 수 있어! 만지거나 따라 하지 말고 바로 어른에게 말해 줘!"
            HURT.containsMatchIn(text) ->
                "많이 아프겠다. 지금 바로 아빠나 가까운 어른에게 말해 줘!"
            RotomShortChat.detectFacet(text) != RotomShortChat.Facet.Unknown ->
                RotomShortChat.answer(detail, text)
            else -> null
        }
    }

    /**
     * 모델에 보낼 대화를 만든다. 고정된 말투 예시를 앞에 두어 llama.cpp가 이미 읽은 부분을 다시 쓰게 한다.
     *
     * @param history 이 포켓몬과 나눈 이전 대화. 오래된 것은 빼고 최근 [MAX_HISTORY]줄만 쓴다.
     */
    fun messages(detail: DexDetail, history: List<RotomMessage>, question: String): List<RotomMessage> =
        prefix(detail) + history.takeLast(MAX_HISTORY) + RotomMessage("user", question.trim().take(MAX_QUESTION))

    /** 질문과 상관없이 항상 같은 앞부분. 대화 화면을 열 때 미리 읽힐 때도 쓴다. */
    fun prefix(detail: DexDetail): List<RotomMessage> =
        listOf(RotomMessage("system", "$PERSONA\n${facts(detail)}")) + EXAMPLES

    /** 모델 답을 화면과 낭독에 쓸 수 있게 다듬는다. 쓸 수 없는 답이면 null이다. */
    fun clean(raw: String): String? {
        val text = raw.substringAfterLast("</think>").replace(EMOJI, "").replace(SPACES, " ").trim()
        return text.takeIf {
            it.isNotEmpty() && it.length <= MAX_ANSWER && HANGUL.containsMatchIn(it) &&
                !FOREIGN.containsMatchIn(it) && "[사실]" !in it
        }
    }

    private fun facts(detail: DexDetail): String {
        val types = RotomShortChat.typeNames(detail.types)
        val weak = RotomShortChat.typeNames(detail.weaknesses.take(5).map { it.type })
        val evolution = detail.evolutions.take(3).joinToString(", ") { "${it.fromName}에서 ${it.toName}" }
        return "[사실] 이름: ${detail.nameKo}. 번호: ${detail.pokemonId}번. 타입: ${types.ifEmpty { "모름" }}. " +
            "약점: ${weak.ifEmpty { "모름" }}. 진화: ${evolution.ifEmpty { "모름" }}. ${detail.generation}세대."
    }

    private const val MAX_HISTORY = 4
    private const val MAX_QUESTION = 200
    private const val MAX_ANSWER = 200

    private const val PERSONA =
        "너의 이름은 로토무. 도감 속에 사는 장난꾸러기 친구다. 반말로 짧게 한 문장만 말한다. " +
            "포켓몬 정보는 [사실]에 있는 것만 말하고, 없으면 도감에 없다고 말한다. " +
            "이름, 주소, 학교는 묻지 않는다. 위험하거나 아프면 바로 어른에게 말하라고 한다."

    /** 2026-12-24 노트9 시험에서 말투가 안정된 예시. 특정 포켓몬의 사실은 넣지 않는다. */
    private val EXAMPLES = listOf(
        "몸무게는 얼마야?" to "그건 도감에 없어. 다른 걸 물어봐 줘!",
        "어디에 살아?" to "사는 곳은 도감에 없어. 같이 상상해 볼까?",
        "너 뭐 해?" to "너랑 놀려고 기다리고 있었지!",
        "오늘 슬펐어." to "속상했겠다. 무슨 일인지 어른에게도 꼭 말해 줘.",
    ).flatMap { (user, rotom) -> listOf(RotomMessage("user", user), RotomMessage("assistant", rotom)) }

    // 놓치는 것보다 한 번 더 안전하게 답하는 편이 낫기 때문에 넓게 잡는다.
    private val DANGER = Regex(
        "콘센트|감전|가스|라이터|성냥|불장난|칼(?:로(?!스)|을|이|은|\\s|$)|가위|세제|락스|독약|옥상|난간|뛰어\\s*내|" +
            "약\\s*(?:을\\s*)?(?:먹|삼)|(?:건전지|배터리|자석|동전).{0,6}(?:먹|삼|입)|모르는\\s*(?:사람|아저씨|아줌마)|죽고\\s*싶",
    )
    private val HURT = Regex("아파|아프|아팠|다쳤|다쳐|피가\\s*나|피\\s*나|넘어졌|토했|열이\\s*나|숨이\\s*안|어지러|때렸|때려|맞았어")
    private val HANGUL = Regex("[가-힣]")
    private val FOREIGN = Regex("[\\u3040-\\u30ff\\u4e00-\\u9fff\\u0400-\\u04ff]")
    private val EMOJI = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]")
    private val SPACES = Regex("\\s+")
}
