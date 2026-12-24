package com.twentyflags.poketdogam

private val typeLabels = mapOf(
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

/**
 * 도감 자료를 소리로 읽을 글로 만든다. 습성과 사는 곳 같은 도감 글을 먼저 읽고 타입, 약점, 진화를 읽는다.
 * 숫자뿐인 종족값 합계는 도감 글이 없을 때만 읽는다.
 */
fun buildNarration(detail: DexDetail): String {
    // "gmax 폼"처럼 영어 이름을 읽지 않도록 화면과 같은 한국어 모습 이름을 쓴다.
    val form = formLabel(detail.formName, detail.pokemonId, detail.nameKo).let { if (it.isEmpty()) "" else " $it" }
    val typeText = detail.types.joinToString("과 ") { typeLabels[it] ?: it }
    val weaknessText = detail.weaknesses
        .take(5)
        .joinToString(", ") { "${typeLabels[it.type] ?: it.type} ${formatMultiplier(it.multiplier)}배" }
        .ifBlank { "확인된 약점 정보 없음" }
    val evolutionText = detail.evolutions
        .take(3)
        .joinToString("; ") {
            val condition = it.triggerValue?.takeIf(String::isNotBlank)?.let { value -> ", 조건은 $value" } ?: ""
            "${it.fromName}에서 ${it.toName}${directionParticle(it.toName)}$condition"
        }
        .ifBlank { "현재 데이터에는 연결된 진화 정보 없음" }
    val bst = detail.stats["합계"]
    return buildString {
        append("찌릿! ${detail.nameKo}$form 정보를 읽을게-로. ")
        append(loreNarration(detail))
        if (typeText.isNotBlank()) append("타입은 ${typeText}. ")
        append("약점은 ${weaknessText}. ")
        append("진화는 ${evolutionText}. ")
        if (bst != null && detail.lore == null) append("종족값 합계는 ${bst}. ")
        append("지금 고른 모습 기준이야.")
    }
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

private fun formatMultiplier(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

private fun directionParticle(value: String): String {
    val last = value.lastOrNull() ?: return "으로"
    if (last !in '가'..'힣') return "로"
    val jongseong = (last.code - '가'.code) % 28
    return if (jongseong == 0 || jongseong == 8) "로" else "으로"
}
