package com.twentyflags.poketdogam

/**
 * 도감 자료를 소리로 읽을 글로 만든다. 습성과 사는 곳 같은 도감 글을 먼저 읽고 타입, 약점, 진화를 읽는다.
 * 숫자뿐인 종족값 합계는 도감 글이 없을 때만 읽는다.
 */
fun buildNarration(detail: DexDetail): String {
    // "gmax 폼"처럼 영어 이름을 읽지 않도록 화면과 같은 한국어 모습 이름을 쓴다.
    val form = formLabel(detail.formName, detail.pokemonId, detail.nameKo).let { if (it.isEmpty()) "" else " $it" }
    val bst = detail.stats["합계"]
    // 타입, 약점, 진화는 대화에서 답하는 말과 같은 문장을 써서 소리로 들어도 자연스럽게 한다.
    // 이름과 말끝 "-로"가 문장마다 되풀이되지 않게 뺀다.
    val subject = RotomShortChat.withJosa(detail.nameKo, "은", "는") + " "
    fun answer(topic: String) = RotomShortChat.answer(detail, topic).removePrefix("찌릿! ").replace("-로", "")
    val facts = listOf(answer("타입").removePrefix(subject), answer("약점").removePrefix(subject), answer("진화"))
    return buildString {
        append("찌릿! ${detail.nameKo}$form 이야기를 들려줄게-로! ")
        append(loreNarration(detail))
        facts.forEach { append("$it ") }
        if (bst != null && detail.lore == null) append("종족값 합계는 ${bst}점이야. ")
    }.trim()
}

/** 분류, 키와 몸무게, 습성, 사는 곳, 먹이, 재미있는 이야기를 읽을 글. 도감 글이 없으면 빈 문자열이다. */
private fun loreNarration(detail: DexDetail): String {
    val lore = detail.lore ?: return ""
    return buildString {
        append("${lore.genus}이야. ")
        detail.heightM?.let { append("키는 ${RotomShortChat.heightText(it)}야. ") }
        // 거다이맥스의 몸무게는 도감에 정해진 값이 없어 읽지 않는다.
        detail.weightKg?.takeIf { detail.formName !in RotomTalk.UNKNOWN_WEIGHT_FORMS }
            ?.let { append("몸무게는 ${RotomShortChat.numberText(it)}킬로그램이야. ") }
        if (isRegionalForm(detail.formName)) append("기본 모습의 이야기를 들려줄게. ")
        lore.sections().forEach { (_, text) -> append("$text ") }
    }
}
