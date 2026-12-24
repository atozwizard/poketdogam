package com.twentyflags.poketdogam

/** 카드에서 읽은 글자를 이름 찾기 전에 다듬는다. Android 없이 단위 테스트로 확인한다. */
object CardText {
    /**
     * "리자드에서 진화"처럼 진화 전 이름을 알려 주는 문구다.
     * "진화"는 "지하"나 "진회"로, "에서"는 앞 글자가 다르게 읽히기도 해서 비슷한 글자까지 받아들인다.
     * 같은 줄에 카드 이름이 함께 읽힐 수 있어 줄 전체가 아니라 문구만 고른다.
     */
    private val evolutionNote = Regex(
        """\S+[ \t]*서[ \t]*[진지][가-힣]\S*|evolves[ \t]+from[ \t]+(?:(?:mr|mime)\.?[ \t]+)?\S+|\S+から[ \t]*進化""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * 진화 전 이름이 카드 이름보다 앞에 나오지 않도록 진화 문구를 지운 글자를 돌려준다.
     * 문구가 없으면 입력을 그대로 돌려준다.
     */
    fun withoutEvolutionNote(text: String): String = evolutionNote.replace(text, " ")
}
