package com.twentyflags.poketdogam

import android.content.Context
import org.json.JSONObject

/** popular-core 이면서 실물 필드 사진이 없는 촬영 추천 종. */
data class FieldGapTarget(
    val pokemonId: Int,
    val nameKo: String,
    val nameEn: String,
    val priority: String,
)

/**
 * assets/field_gap_targets.json 로더.
 * 출처: data/vision/field_coverage_gap.csv 에서
 * status!=field_covered AND covered_core=True.
 */
object FieldGapTargets {
    const val ASSET_NAME: String = "field_gap_targets.json"
    const val SECTION_TITLE: String = "오늘 실물 등록 추천"
    const val ROTOM_LINE: String =
        "오늘은 이 인기 종들의 실물 사진을 도감에 채워 줘-로! 카드·인형을 찍고 확정한 뒤 «네»를 눌러 줘-로."

    fun loadFromAssets(context: Context, limit: Int = 10): List<FieldGapTarget> {
        return runCatching {
            context.assets.open(ASSET_NAME).bufferedReader().use { parse(it.readText(), limit) }
        }.getOrDefault(emptyList())
    }

    fun parse(raw: String, limit: Int = 10): List<FieldGapTarget> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(raw)
            val array = root.getJSONArray("targets")
            buildList {
                for (index in 0 until array.length()) {
                    if (size >= limit) break
                    val item = array.getJSONObject(index)
                    val id = item.optInt("pokemon_id", 0)
                    if (id !in 1..1025) continue
                    add(
                        FieldGapTarget(
                            pokemonId = id,
                            nameKo = item.optString("name_ko"),
                            nameEn = item.optString("name_en"),
                            priority = item.optString("priority", "core"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
