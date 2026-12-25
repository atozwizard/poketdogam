package com.twentyflags.poketdogam

/**
 * 음성 인식이 틀리게 적은 포켓몬 이름을 소리가 비슷한 도감 이름으로 고친다.
 *
 * 음성 인식기는 "이브이"를 "이 부위"나 "EV"로, "꼬부기"를 "고부기"로 적곤 한다.
 * 글자 대신 발음을 비교하고, 확실할 때만 고친다. 애매하면 [Heard.maybe]에 이름을 담아 되묻게 한다.
 * Android 없이 단위 테스트로 확인한다.
 *
 * @param names 도감에 있는 모든 한국어 이름
 */
class RotomHearing(names: List<String>) {
    /**
     * 알아들은 결과.
     * @property text 답을 만들 때 쓸 문장. [maybe]가 있으면 아이가 맞다고 했을 때 쓸 문장이다.
     * @property maybe 이 포켓몬이 맞는지 되물어야 하면 그 이름, 아니면 null
     * @property unclear 이름을 말한 것 같은데 누구인지 모르면 true. 화면의 포켓몬으로 잘못 답하지 않고 다시 묻는다.
     */
    data class Heard(val text: String, val maybe: String? = null, val unclear: Boolean = false)

    private class Entry(val name: String, val sound: IntArray)
    private class Match(val name: String, val distance: Double, val text: String)

    private val entries = names.flatMap { name -> spoken(name).map { Entry(name, sound(it)) } }
    private val known = names.toSet()

    /**
     * 인식 후보에서 가장 알맞은 문장을 고른다.
     *
     * @param candidates 인식기가 준 후보. 앞에 있을수록 믿을 만하다. 글로 쓴 질문이면 하나만 넘긴다.
     * @param likely 화면의 포켓몬과 바로 앞에서 이야기한 포켓몬. 비슷하면 다른 이름보다 먼저 고른다.
     */
    fun understand(candidates: List<String>, likely: Set<String> = emptySet()): Heard {
        val texts = candidates.map(String::trim).filter(String::isNotEmpty).distinct()
        val first = texts.firstOrNull() ?: return Heard("")
        // 후보 하나라도 위험하거나 아프다는 말이면 이름을 고치지 않고 그대로 안전 문장으로 보낸다.
        texts.firstOrNull { RotomTalk.needsAdult(withoutNames(it)) }?.let { return Heard(it) }
        // "타입 널"의 "타입"은 질문이 아니므로 소리가 똑같은 이름부터 고친다.
        exactName(first)?.let { return Heard(it) }
        // 첫 후보에서 질문을 못 찾았을 때만 다음 후보를 본다.
        val asked = texts.firstOrNull(RotomTalk::isDexQuestion)
        val base = asked ?: first
        if (hasName(base) || RotomTalk.isBareQuestion(base) || RotomTalk.isAboutOtherThing(base)) return Heard(base)

        val matches = texts.filter { asked == null || RotomTalk.isDexQuestion(it) }
            .flatMapIndexed { order, text -> matches(text, likely).map { Match(it.name, it.distance + order * LATER_COST, it.text) } }
            .groupBy { it.name }.map { (_, same) -> same.minBy { it.distance } }
            .sortedWith(compareBy<Match> { it.distance }.thenByDescending { it.name.length })
        val best = matches.firstOrNull() ?: return Heard(base, unclear = asked != null && namesSomeone(base))
        // "폴리곤"과 "폴리곤2"처럼 한 이름이 다른 이름에 들어 있으면 긴 쪽을 고르고 짧은 쪽은 견주지 않는다.
        val gap = (matches.drop(1).firstOrNull { it.name !in best.name }?.distance ?: 1.0) - best.distance
        return when {
            // 질문을 못 찾은 긴 문장은 보통 자유로운 이야기다. 이름이 길고 아주 비슷할 때만 고친다.
            asked == null && first.length > MAX_NAME_ONLY && sound(best.name).size <= SHORT_SOUND + 1 -> Heard(base)
            best.distance <= SURE && gap >= CLEAR_GAP -> Heard(best.text)
            // 질문 없이 이름만 말한 것 같을 때는 "안녕" 같은 인사를 이름으로 바꾸지 않도록 되묻지 않는다.
            asked != null && best.distance <= MAYBE -> Heard(best.text, best.name)
            else -> Heard(base, unclear = asked != null && namesSomeone(base))
        }
    }

    /** "○○는 약점이 뭐야?"처럼 누군가를 가리키는 낱말이 있는지 본다. 그 낱말이 "얘"나 "약점"이면 해당하지 않는다. */
    private fun namesSomeone(text: String): Boolean = WORD.findAll(text).any { word ->
        val stem = TOPIC.find(word.value)?.groupValues?.get(1) ?: return@any false
        stem !in COMMON && !QUESTION_WORD.containsMatchIn(word.value) && !RotomTalk.isDexQuestion(stem)
    }

    /**
     * 띄어쓰기나 표기만 다르고 소리가 똑같은 이름을 도감 이름으로 바꾼다. 없으면 null이다.
     * "폴리곤 2"의 "폴리곤"처럼 앞부분이 다른 이름과 같을 수 있어 가장 긴 이름을 고른다.
     * 짧은 이름은 흔한 말과 소리가 같을 수 있어("맞아"와 "마자") 도감 질문일 때만 바꾼다.
     */
    private fun exactName(text: String): String? = matches(text, emptySet())
        .filter { it.distance == 0.0 && (sound(it.name).size > SHORT_SOUND || RotomTalk.isDexQuestion(text)) }
        .maxByOrNull { it.name.length }?.takeIf { it.name !in text }?.text

    private fun hasName(text: String) = RotomTalk.nameCandidates(text).any { it in known }

    private fun withoutNames(text: String) =
        RotomTalk.nameCandidates(text).filter { it in known }.fold(text) { rest, name -> rest.replace(name, " ") }

    /** 낱말의 처음부터 끝(또는 조사 앞)까지를 이름과 비교한다. 이름이 띄어 적힌 경우를 위해 세 낱말까지 붙여 본다. */
    private fun matches(text: String, likely: Set<String>): List<Match> {
        val words = WORD.findAll(text).toList()
        val spans = words.indices.flatMap { start ->
            (start..minOf(start + 2, words.lastIndex)).flatMap { end ->
                val last = words[end].value
                val cuts = listOf("") + ENDINGS.filter { last.length > it.length && last.endsWith(it) }
                cuts.map { words[start].range.first to words[end].range.last + 1 - it.length }
            }
        }.distinct()
        return spans.flatMap { (from, to) ->
            val part = text.substring(from, to)
            val plain = part.replace(" ", "")
            if (plain.length < 2 || plain in COMMON) return@flatMap emptyList()
            // "타입 널"처럼 이름에 질문 낱말이 든 경우가 있어, 그런 낱말은 소리가 똑같을 때만 이름으로 본다.
            val questionWord = QUESTION_WORD.containsMatchIn(part)
            val heard = sound(plain)
            entries.mapNotNull { entry ->
                // 짧은 이름은 "만나"와 "몽나"처럼 다른 낱말과 헷갈리기 쉬워 문장 첫머리에서만 찾는다.
                if (from != words.first().range.first && entry.sound.size <= SHORT_SOUND + 1) return@mapNotNull null
                val size = maxOf(entry.sound.size, heard.size)
                if (minOf(entry.sound.size, heard.size) < size * 0.6) return@mapNotNull null
                val ratio = distance(heard, entry.sound) / size
                // 짧은 이름은 우연히 비슷한 말이 많아 더 엄격하게 본다.
                val strict = if (entry.sound.size <= SHORT_SOUND) ratio * SHORT_COST else ratio
                val score = if (entry.name in likely) strict * LIKELY_COST else strict
                if (score > MAYBE || (questionWord && score > 0.0)) null
                else Match(entry.name, score, text.replaceRange(from, to, entry.name))
            }
        }
    }

    companion object {
        /** 이보다 비슷하면 묻지 않고 고친다. 0이면 발음이 같다. */
        private const val SURE = 0.12
        /** 이보다 비슷하면 "혹시 ○○ 말한 거야?"라고 되묻는다. */
        private const val MAYBE = 0.30
        /** 두 번째로 비슷한 이름과 이만큼 차이가 나야 묻지 않고 고친다. */
        private const val CLEAR_GAP = 0.06
        private const val LATER_COST = 0.01
        private const val LIKELY_COST = 0.6
        private const val SHORT_SOUND = 4
        private const val SHORT_COST = 1.5
        private const val MAX_NAME_ONLY = 8

        const val SAY_AGAIN = "알았어! 포켓몬 이름을 다시 한번 말해 줘-로!"
        const val UNCLEAR = "앗, 누구 이야기인지 내가 잘 못 들었어! 포켓몬 이름을 다시 한번 말해 줘-로!"

        /** 이름이 맞는지 되묻는 문장. */
        fun askBack(name: String): String = "혹시 ${RotomShortChat.withJosa(name, "을", "를")} 말한 거야?"

        private val YES = Regex("(?:(?:응+|웅|어+|예|네+|그래|맞아|맞아요|맞어|마자|당연하지|그거야?)\\s*)+[\\s!.]*")
        private val NO = Regex("(?:(?:아니+|아냐|아니야|아니요|틀렸어|땡|그거\\s*말고)\\s*)+[\\s!.]*")

        /** 되물은 말에 맞다고 했으면 true, 아니라고 했으면 false, 다른 말이면 null이다. */
        fun agreed(text: String): Boolean? = when {
            YES.matches(text.trim()) -> true
            NO.matches(text.trim()) -> false
            else -> null
        }

        private val WORD = Regex("[가-힣A-Za-z0-9]+")
        private val ENDINGS = listOf("은", "는", "이", "가", "을", "를", "도", "의", "랑", "이랑", "하고", "야", "이야", "닌", "님", "넌", "닝", "넨", "씨가")
        private val TOPIC = Regex("^(.{2,}?)(?:이는|은|는|이|가)$")
        /** 이름으로 바꾸면 안 되는 흔한 말. 사람이나 앞에서 말한 것을 가리킨다. */
        private val COMMON = setOf(
            "우리", "얘네", "쟤네", "이거", "저거", "그거", "이건", "저건", "그건", "이게", "그게", "그럼", "그러면", "근데", "그런데",
            "엄마", "아빠", "할머니", "할아버지", "누나", "언니", "오빠", "동생", "친구", "선생님", "아기", "사람", "로토무",
            "나는", "너는", "걔네", "여기", "거기", "다음", "레벨", "무게", "기술", "이름", "처음", "마지막", "공격", "방어", "속도", "상대", "내가", "네가", "진짜", "정말", "제일", "가장", "포켓몬", "이포켓몬",
        )
        private val QUESTION_WORD =
            Regex("뭐|뭘|무슨|무엇|먹|어디|어떤|얼마|어떻게|누구|누가|몇|진화|약점|약해|타입|몸무게|키가|키는|살아|이름|번호|습성|색깔")

        /** 소리 내어 읽는 이름. 기호와 숫자는 말하는 대로 바꾼다. */
        private fun spoken(name: String): List<String> = when {
            name.endsWith("2") -> listOf(name.dropLast(1) + "투", name.dropLast(1) + "이")
            name.endsWith("Z") -> listOf(name.dropLast(1) + "제트", name.dropLast(1) + "지")
            // 수컷과 암컷은 소리가 같다. 구분해 말하지 않으면 암컷으로 답한다.
            name.endsWith("♂") -> listOf(name.dropLast(1) + "수컷")
            name.endsWith("♀") -> listOf(name.dropLast(1), name.dropLast(1) + "암컷")
            else -> listOf(name.replace(":", ""))
        }

        private val LETTERS = ("에이 비 씨 디 이 에프 지 에이치 아이 제이 케이 엘 엠 엔 오 피 큐 알 에스 티 유 브이 더블유 엑스 와이 제트").split(' ')
        private val DIGITS = "영 일 이 삼 사 오 육 칠 팔 구".split(' ')

        // 발음 번호. 자음은 초성 순서(0~18), 모음은 100 + 중성 순서로 적는다.
        private const val VOWEL = 100
        private const val SILENT = 11
        /** 받침(1~27)을 이어지는 말 앞에서 소리 나는 초성으로 바꾼 표. 겹받침은 뒤 자음을 쓴다. */
        private val FINAL_LINKED = intArrayOf(-1, 0, 1, 9, 2, 12, 18, 3, 5, 0, 6, 7, 9, 16, 17, 18, 6, 7, 9, 9, 10, 20, 12, 14, 15, 16, 17, 18)
        /** 받침을 그 자리에서 소리 나는 대표음으로 바꾼 표. ㅇ 받침은 20이다. */
        private val FINAL_CLOSED = intArrayOf(-1, 0, 0, 0, 2, 2, 2, 3, 5, 0, 6, 5, 5, 5, 7, 5, 6, 7, 7, 3, 3, 20, 3, 3, 0, 3, 7, 3)

        /** 글자를 발음 번호로 바꾼다. "꼬북이"와 "꼬부기", "ㅐ"와 "ㅔ"가 같아진다. */
        internal fun sound(text: String): IntArray {
            val hangul = buildString {
                text.forEach { char ->
                    when (char) {
                        in '가'..'힣' -> append(char)
                        in 'a'..'z' -> append(LETTERS[char - 'a'])
                        in 'A'..'Z' -> append(LETTERS[char - 'A'])
                        in '0'..'9' -> append(DIGITS[char - '0'])
                    }
                }
            }
            val out = ArrayList<Int>(hangul.length * 3)
            var carried = -1
            hangul.forEachIndexed { index, char ->
                val code = char - '가'
                val initial = code / 588
                if (carried >= 0) out += carried else if (initial != SILENT) out += initial
                carried = -1
                out += VOWEL + when (val vowel = code % 588 / 28) {
                    1 -> 5 // ㅐ는 ㅔ와 같게
                    3 -> 7 // ㅒ는 ㅖ와 같게
                    10, 15 -> 11 // ㅙ, ㅞ는 ㅚ와 같게
                    else -> vowel
                }
                val last = code % 28
                if (last != 0) {
                    val nextSilent = hangul.getOrNull(index + 1)?.let { (it - '가') / 588 == SILENT } == true
                    if (nextSilent && last != 21) carried = FINAL_LINKED[last] else out += FINAL_CLOSED[last]
                }
            }
            return out.toIntArray()
        }

        /** 서로 헷갈리기 쉬운 소리 묶음. 묶음 안에서 바뀌면 적게 센다. */
        private val CLOSE = listOf(
            setOf(0, 1, 15), setOf(3, 4, 16), setOf(7, 8, 17), setOf(12, 13, 14), setOf(9, 10), setOf(2, 6, 20), setOf(2, 5),
            setOf(100, 102), setOf(104, 106), setOf(108, 112), setOf(113, 117), setOf(104, 108), setOf(104, 118), setOf(113, 118),
            setOf(108, 113), setOf(105, 107), setOf(105, 111), setOf(116, 120), setOf(119, 120), setOf(105, 120),
        )

        /** 두 소리를 바꾸는 값을 미리 셈해 둔 표. 이름 1,025개와 견주므로 휴대폰에서 매번 셈하면 느리다. */
        private val CHANGE = Array(VOWEL + 21) { a -> DoubleArray(VOWEL + 21) { b -> changeCost(a, b) } }

        private fun changeCost(a: Int, b: Int): Double = when {
            a == b -> 0.0
            CLOSE.any { a in it && b in it } -> 0.35
            (a >= VOWEL) != (b >= VOWEL) -> 1.5
            else -> 1.0
        }

        /** 한쪽 발음을 다른 쪽으로 바꾸는 데 드는 값. 헷갈리기 쉬운 소리끼리는 적게 든다. */
        internal fun distance(a: IntArray, b: IntArray): Double {
            var previous = DoubleArray(b.size + 1) { it.toDouble() }
            for (i in a.indices) {
                val row = DoubleArray(b.size + 1)
                row[0] = i + 1.0
                for (j in b.indices) {
                    row[j + 1] = minOf(previous[j + 1] + 1, row[j] + 1, previous[j] + CHANGE[a[i]][b[j]])
                }
                previous = row
            }
            return previous[b.size]
        }
    }
}
