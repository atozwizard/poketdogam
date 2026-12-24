package com.twentyflags.poketdogam

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/**
 * 앱 컬렉션 한 항목.
 * 종·폼은 dex.sqlite에 이미 있는 것만 저장한다. 신종 행을 만들지 않는다.
 */
data class CollectionEntry(
    val formId: String,
    val pokemonId: Int,
    val nameKo: String,
    val types: List<String>,
    val generation: Int,
    val discoveredCount: Int,
    val firstSavedAt: String,
    val lastSavedAt: String,
    val favorite: Boolean = false,
)

/** 세대별 보유 종수 / 세대 종수 진행. */
data class GenerationProgress(
    val generation: Int,
    val owned: Int,
    val total: Int,
) {
    val percent: Int
        get() = if (total <= 0) 0 else ((owned.toDouble() / total) * 100).toInt()
}

/**
 * 웹 `poketdogam.collection`과 같은 스키마의 JSON 직렬화·병합 규칙.
 * SharedPreferences / 단위 테스트 모두에서 재사용한다.
 */
object CollectionCodec {
    const val SCHEMA_VERSION = 2

    /** 웹 generationTotals와 동일 (1–9세대 종수). */
    val GENERATION_TOTALS: Map<Int, Int> = mapOf(
        1 to 151,
        2 to 100,
        3 to 135,
        4 to 107,
        5 to 156,
        6 to 72,
        7 to 88,
        8 to 96,
        9 to 120,
    )

    fun decode(raw: String?): List<CollectionEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(raw)
            val items = when {
                root.has("items") -> root.getJSONArray("items")
                else -> JSONArray(raw)
            }
            buildList {
                for (index in 0 until items.length()) {
                    val item = items.getJSONObject(index)
                    val pokemonId = item.optInt("pokemon_id", 0)
                    if (pokemonId !in 1..1025) continue
                    val formId = item.optString("form_id")
                    if (formId.isBlank()) continue
                    val generation = item.optInt(
                        "generation",
                        generationForPokemonId(pokemonId),
                    )
                    add(
                        CollectionEntry(
                            formId = formId,
                            pokemonId = pokemonId,
                            nameKo = item.optString("name_ko"),
                            types = item.optJSONArray("types").toStringList(),
                            generation = generation,
                            discoveredCount = item.optInt("discovered_count", 1).coerceAtLeast(1),
                            firstSavedAt = item.optString("first_saved_at")
                                .ifBlank { item.optString("saved_at") },
                            lastSavedAt = item.optString("last_saved_at")
                                .ifBlank { item.optString("saved_at") },
                            favorite = item.optBoolean("favorite", false),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encode(items: List<CollectionEntry>, savedAt: String = Instant.now().toString()): String {
        val array = JSONArray()
        items.forEach { entry ->
            array.put(
                JSONObject()
                    .put("form_id", entry.formId)
                    .put("pokemon_id", entry.pokemonId)
                    .put("name_ko", entry.nameKo)
                    .put("types", JSONArray(entry.types))
                    .put("discovered_count", entry.discoveredCount)
                    .put("first_saved_at", entry.firstSavedAt)
                    .put("last_saved_at", entry.lastSavedAt)
                    .put("favorite", entry.favorite)
                    .put("generation", entry.generation),
            )
        }
        return JSONObject()
            .put("schema_version", SCHEMA_VERSION)
            .put("saved_at", savedAt)
            .put("items", array)
            .toString()
    }

    /**
     * 확정된 DexDetail만 등록한다. pokemon_id 1–1025만 허용.
     * 같은 form_id가 있으면 discovered_count만 올린다.
     */
    fun upsertFromDetail(
        items: List<CollectionEntry>,
        detail: DexDetail,
        now: String = Instant.now().toString(),
    ): List<CollectionEntry>? {
        if (detail.pokemonId !in 1..1025) return null
        val existing = items.find { it.formId == detail.formId }
        val saved = CollectionEntry(
            formId = detail.formId,
            pokemonId = detail.pokemonId,
            nameKo = detail.nameKo,
            types = detail.types,
            generation = detail.generation.takeIf { it > 0 }
                ?: generationForPokemonId(detail.pokemonId),
            discoveredCount = (existing?.discoveredCount ?: 0) + 1,
            firstSavedAt = existing?.firstSavedAt?.ifBlank { null } ?: now,
            lastSavedAt = now,
            favorite = existing?.favorite == true,
        )
        return listOf(saved) + items.filter { it.formId != detail.formId }
    }

    fun remove(items: List<CollectionEntry>, formId: String): List<CollectionEntry> =
        items.filter { it.formId != formId }

    fun generationProgress(items: List<CollectionEntry>): List<GenerationProgress> {
        val ownedByGeneration = mutableMapOf<Int, MutableSet<Int>>()
        items.forEach { entry ->
            val generation = entry.generation.takeIf { it > 0 }
                ?: generationForPokemonId(entry.pokemonId)
            if (generation !in GENERATION_TOTALS) return@forEach
            if (entry.pokemonId !in 1..1025) return@forEach
            ownedByGeneration.getOrPut(generation) { mutableSetOf() }.add(entry.pokemonId)
        }
        return GENERATION_TOTALS.entries
            .sortedBy { it.key }
            .map { (generation, total) ->
                GenerationProgress(
                    generation = generation,
                    owned = ownedByGeneration[generation]?.size ?: 0,
                    total = total,
                )
            }
    }

    fun uniqueSpeciesCount(items: List<CollectionEntry>): Int =
        items.map { it.pokemonId }.filter { it in 1..1025 }.toSet().size

    fun generationForPokemonId(pokemonId: Int): Int = when {
        pokemonId in 1..151 -> 1
        pokemonId in 152..251 -> 2
        pokemonId in 252..386 -> 3
        pokemonId in 387..493 -> 4
        pokemonId in 494..649 -> 5
        pokemonId in 650..721 -> 6
        pokemonId in 722..809 -> 7
        pokemonId in 810..905 -> 8
        pokemonId in 906..1025 -> 9
        else -> 0
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (index in 0 until length()) {
                optString(index).takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
    }
}

/**
 * SharedPreferences에 컬렉션 JSON을 저장한다.
 * 키는 웹 localStorage `poketdogam.collection`과 맞춘다.
 */
class CollectionStore(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    fun load(): List<CollectionEntry> = CollectionCodec.decode(preferences.getString(KEY, null))

    fun save(items: List<CollectionEntry>) {
        preferences.edit {
            putString(KEY, CollectionCodec.encode(items))
        }
    }

    /**
     * dex에 있는 종만 등록한다. 범위를 벗어나면 null.
     */
    fun addConfirmed(detail: DexDetail): List<CollectionEntry>? {
        val next = CollectionCodec.upsertFromDetail(load(), detail) ?: return null
        save(next)
        return next
    }

    fun remove(formId: String): List<CollectionEntry> {
        val next = CollectionCodec.remove(load(), formId)
        save(next)
        return next
    }

    companion object {
        const val PREFS_NAME = "poketdogam"
        const val KEY = "poketdogam.collection"
    }
}

/**
 * low_confidence / error 경로에 노출하는 로토무 복구 팁.
 * 조명·70% 점유·카드명 OCR·실물 사진 등록 제안을 포함한다 (public_love L5).
 * 이름 검색 CTA 문구는 [searchFallbackCta]로 UI 버튼에 붙인다.
 */
object RotomScanTips {
    /** 실패·저신뢰 시 한 번 탭으로 이름 검색으로 이어가는 버튼 문구. */
    const val searchFallbackCta: String = "한/영 이름으로 찾아 등록"

    /** 후보 비교 점수가 이 값 미만이면 저신뢰로 본다 (확률 아님). */
    const val LOW_VISUAL_CONFIDENCE: Double = 0.35

    val recoveryTips: List<String> = listOf(
        "조명을 한 단계 밝게 하고, 그림자가 카드명을 가리지 않게 해줘-로.",
        "대상을 화면의 70% 이상 채우고 잠깐 멈춘 뒤 다시 찍어줘-로.",
        "카드는 한글·영문 이름이 또렷하게 보이도록 크게 찍어 줘-로. 이름은 화면 어디에 있어도 읽을 수 있어-로.",
        "인형·피규어·카드 실물을 찍었다면 확정 후 «실물 사진 등록»에 «네»를 눌러 줘-로.",
        "배경이 복잡하면 아래 «${searchFallbackCta}»를 한 번만 눌러줘-로.",
    )

    fun isLowConfidence(candidates: List<DexCandidate>): Boolean {
        if (candidates.isEmpty()) return true
        return candidates.maxOf { it.confidence } < LOW_VISUAL_CONFIDENCE
    }
}
