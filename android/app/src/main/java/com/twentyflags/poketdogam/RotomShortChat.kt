package com.twentyflags.poketdogam

/**
 * 상세 화면용 짧은 Q&A.
 * 로컬 Dex 상세([DexDetail])만 근거로 진화·타입·약점 단답을 만든다. 클라우드 호출 없음.
 */
object RotomShortChat {
    /** 상세 화면에 바로 보여 줄 제안 질문(2~3개). */
    fun suggestedQuestions(detail: DexDetail): List<String> {
        val name = detail.nameKo
        return listOf(
            "${name} 진화는?",
            "${name} 약점은?",
            "${name} 타입은?",
        )
    }

    /**
     * 질문 문장에서 의도를 고르고, Dex 근거만으로 한국어 단답을 만든다.
     * 알 수 없는 질문이면 안전한 안내만 반환한다.
     */
    fun answer(detail: DexDetail, question: String): String {
        val facet = detectFacet(question)
        return when (facet) {
            Facet.Evolution -> answerEvolution(detail)
            Facet.Weakness -> answerWeakness(detail)
            Facet.Type -> answerType(detail)
            Facet.Unknown ->
                "찌릿… 진화·약점·타입만 로컬 도감으로 답할 수 있어-로. 제안 질문을 눌러줘-로."
        }
    }

    internal fun detectFacet(question: String): Facet {
        val q = question.trim()
        if (q.isEmpty()) return Facet.Unknown
        return when {
            EVOLUTION_PATTERN.containsMatchIn(q) -> Facet.Evolution
            WEAKNESS_PATTERN.containsMatchIn(q) -> Facet.Weakness
            TYPE_PATTERN.containsMatchIn(q) -> Facet.Type
            else -> Facet.Unknown
        }
    }

    private fun answerEvolution(detail: DexDetail): String {
        val name = detail.nameKo
        val evolutions = detail.evolutions
        if (evolutions.isEmpty()) {
            return "${name} 진화 규칙은 로컬 메모리에 아직 얇아-로. 기본 정보만 잠금!"
        }
        val bits = evolutions.take(3).joinToString(" / ") { item ->
            val condition = item.triggerValue
                ?.takeIf { it.isNotBlank() }
                ?.let { " ($it)" }
                .orEmpty()
            "${item.fromName}→${item.toName}$condition"
        }
        return "찌릿! ${name} 진화 연결: ${bits}-로!"
    }

    private fun answerWeakness(detail: DexDetail): String {
        val name = detail.nameKo
        val weak = detail.weaknesses.take(5)
        if (weak.isEmpty()) {
            return "찌릿! ${name} 약점은 로컬 상성표에서 확인되지 않았어-로."
        }
        val weakText = weak.joinToString(", ") {
            "${typeLabel(it.type)} ×${formatMultiplier(it.multiplier)}"
        }
        return "찌릿! ${name} 약점 타입은 ${weakText} 쪽이야-로!"
    }

    private fun answerType(detail: DexDetail): String {
        val name = detail.nameKo
        val types = detail.types.joinToString(", ") { typeLabel(it) }.ifBlank { "미확인" }
        return "찌릿! ${name} 타입은 ${types}야-로!"
    }

    /** 타입 식별자 목록을 한국어 이름으로 이어 붙인다. */
    internal fun typeNames(types: List<String>): String = types.joinToString(", ") { typeLabel(it) }

    private fun typeLabel(raw: String): String = TYPE_LABELS[raw] ?: raw

    private fun formatMultiplier(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

    enum class Facet {
        Evolution,
        Weakness,
        Type,
        Unknown,
    }

    private val EVOLUTION_PATTERN = Regex("진화|evol", RegexOption.IGNORE_CASE)
    private val WEAKNESS_PATTERN = Regex("약점|약하|약해|불리|상성|weak", RegexOption.IGNORE_CASE)
    private val TYPE_PATTERN = Regex("타입|type", RegexOption.IGNORE_CASE)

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
