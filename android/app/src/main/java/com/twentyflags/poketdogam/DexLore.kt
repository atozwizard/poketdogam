package com.twentyflags.poketdogam

/**
 * 한 종의 도감 글. 화면, 낭독, 로토무 대화가 같은 문장을 쓴다.
 *
 * 원본은 `data/dex_lore.tsv`다. 자료를 찾지 못한 칸은 null이며, 화면에서 그 항목을 빼고 보여 준다.
 *
 * @property genus 분류. 예: 쥐포켓몬
 * @property genderRate 암컷 비율(8분의 몇). 성별이 없으면 -1이다.
 * @property rarity baby, legendary, mythical 중 하나. 보통 포켓몬이면 null이다.
 */
data class DexLore(
    val genus: String,
    val habit: String? = null,
    val place: String? = null,
    val food: String? = null,
    val funFact: String? = null,
    val color: String,
    val genderRate: Int,
    val rarity: String? = null,
) {
    /** 화면에 보여 줄 제목과 글. 자료가 없는 항목은 넣지 않는다. */
    fun sections(): List<Pair<String, String>> = listOfNotNull(
        habit?.let { "습성" to it },
        place?.let { "사는 곳" to it },
        food?.let { "먹이와 힘" to it },
        funFact?.let { "재미있는 이야기" to it },
    )

    /** 분류 옆에 붙이는 말. 보통 포켓몬이면 null이다. */
    fun rarityText(): String? = when (rarity) {
        "baby" -> "아기 포켓몬"
        "legendary" -> "전설의 포켓몬"
        "mythical" -> "환상의 포켓몬"
        else -> null
    }

    /** 암컷과 수컷의 비율을 쉬운 말로 바꾼다. */
    fun genderText(): String = when (genderRate) {
        -1 -> "암컷과 수컷이 따로 없어"
        0 -> "모두 수컷이야"
        8 -> "모두 암컷이야"
        4 -> "암컷과 수컷이 반반이야"
        in 1..3 -> "수컷이 더 많아"
        else -> "암컷이 더 많아"
    }
}

/**
 * 알로라, 가라르, 히스이, 팔데아의 지역 모습인지 확인한다.
 * 도감 글은 기본 모습을 보고 썼으므로 지역 모습에서는 화면과 낭독에 그 사실을 알린다.
 * 알로라캡 피카츄는 모자만 쓴 기본 모습이라 지역 모습으로 보지 않는다.
 */
fun isRegionalForm(formName: String): Boolean =
    formName != "alola-cap" && formName.split('-').any { it in setOf("alola", "galar", "hisui", "paldea") }
