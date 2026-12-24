package com.twentyflags.poketdogam

import java.text.Normalizer

/** 카드 글자에서 찾은 이름. [alias]는 도감 DB의 `alias_norm` 값이다. */
data class CardNameHit(val alias: String, val confidence: Double)

/**
 * 카드에서 읽은 글자로 포켓몬 이름을 찾는다. Android 없이 단위 테스트로 확인한다.
 *
 * 0.9 이상은 이름을 분명히 읽은 경우이고 앱이 바로 발견 화면을 연다.
 * 그보다 낮으면 후보로만 보여 주고 사용자가 고르게 한다.
 */
object CardNameFinder {
    private const val EXACT = 1.0
    private const val CLEAR = 0.9
    private const val ONE_LETTER_OFF = 0.8
    private const val PART_OF_WORD = 0.75

    private val ignored = Regex("[^0-9a-z가-힣ぁ-んァ-ン一-龯]")
    private val hangulOnly = Regex("[가-힣]+")
    private val latinOnly = Regex("[a-z]+")

    /** 글자 모양을 통일하고 기호와 빈칸을 없앤다. DB의 `alias_norm`과 같은 규칙이다. */
    fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(), Normalizer.Form.NFKC).replace(ignored, "")

    /**
     * 이름을 믿을 만한 순서로 돌려준다.
     *
     * 카드 이름은 맨 위에 있고 설명문에는 다른 포켓몬 이름이 나올 수 있어, 먼저 나온 이름을 앞에 둔다.
     * 분명히 읽은 이름이 없을 때만 한글 이름의 한 글자 오독을 찾는다.
     *
     * @param text [CardText.withoutEvolutionNote]를 거친 글자
     * @param aliases 도감 DB의 모든 `alias_norm`
     */
    fun find(text: String, aliases: Collection<String>): List<CardNameHit> {
        val joined = normalize(text)
        if (joined.isEmpty()) return emptyList()
        val lowered = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFKC)
        val (clear, partial) = aliases
            .filter { it.isNotEmpty() && it in joined }
            .sortedWith(compareBy<String> { joined.indexOf(it) }.thenByDescending { it.length })
            .partition { standsAlone(lowered, it) }
        val clearHits = clear.map { CardNameHit(it, if (it == joined) EXACT else CLEAR) }
        val misread = if (clear.isEmpty()) findMisread(text, aliases) else emptyList()
        return (clearHits + misread + partial.map { CardNameHit(it, PART_OF_WORD) }).distinctBy { it.alias }
    }

    /** '우르'가 '우르반'에서 나온 것처럼, 짧은 이름이 다른 낱말의 일부인지 확인한다. */
    private fun standsAlone(text: String, alias: String): Boolean {
        val letters = when {
            alias.length <= 2 && hangulOnly.matches(alias) -> "가-힣"
            alias.length <= 5 && latinOnly.matches(alias) -> "a-z"
            else -> return true
        }
        return Regex("(?<![$letters])$alias(?![$letters])").containsMatchIn(text)
    }

    /**
     * '크로맷'을 '크로뱃'으로 고치듯 초성·중성·종성이 조금 다른 이름을 찾는다.
     * 세 글자 이름은 한 곳, 네 글자부터는 두 곳까지 다른 것을 허용한다. 두 글자 이름은 오답이 많아 제외한다.
     */
    private fun findMisread(text: String, aliases: Collection<String>): List<CardNameHit> {
        val names = aliases.filter { it.length >= 3 && hangulOnly.matches(it) }
        val best = mutableMapOf<String, Pair<Int, Int>>()
        text.lines().forEachIndexed { lineNumber, line ->
            val letters = line.filter { it in '가'..'힣' }
            names.forEach { name ->
                val allowed = if (name.length == 3) 1 else 2
                for (start in 0..letters.length - name.length) {
                    val difference = difference(letters, start, name, allowed)
                    val known = best[name]
                    if (difference <= allowed && (known == null || difference < known.first)) {
                        best[name] = difference to lineNumber
                    }
                }
            }
        }
        return best.entries
            .sortedWith(
                compareBy<Map.Entry<String, Pair<Int, Int>>> { it.value.first }
                    .thenBy { it.value.second }
                    .thenByDescending { it.key.length },
            )
            .map { CardNameHit(it.key, ONE_LETTER_OFF) }
    }

    /** 다른 초성·중성·종성의 수를 센다. [limit]을 넘으면 바로 멈춘다. */
    private fun difference(letters: String, start: Int, name: String, limit: Int): Int {
        var total = 0
        for (index in name.indices) {
            val left = letters[start + index] - '가'
            val right = name[index] - '가'
            if (left / 588 != right / 588) total += 1
            if (left % 588 / 28 != right % 588 / 28) total += 1
            if (left % 28 != right % 28) total += 1
            if (total > limit) return total
        }
        return total
    }
}
