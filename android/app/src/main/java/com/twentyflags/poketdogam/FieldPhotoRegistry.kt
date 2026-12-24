package com.twentyflags.poketdogam

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * 로토무 세계관용 실물 사진(필드 기여) 안내 문구.
 * 도감 종 행은 이미 있고, 인식용 실물 사진만 없을 때 쓴다.
 */
object FieldPhotoCopy {
    const val PROMPT: String =
        "도감에 등록되어 있지만 실물 사진이 등록되지 않은 개체입니다. 등록하시겠습니까?"
    const val YES: String = "네"
    const val NO: String = "아니오"
    const val ACCEPTED: String =
        "실물 데이터를 도감 렌즈에 넣었어-로. 고마워-로!"
    const val DECLINED: String = "이번엔 실물 사진을 건너뛸게-로."
    const val MISSING_CAPTURE: String = "등록할 촬영본이 없어-로. 다시 촬영한 뒤 확정해 줘-로."
}

/**
 * 앱 컬렉션 확정 직후 로토무 발견 카피.
 * Yes/No 실물 사진 대화창 문구([FieldPhotoCopy])와 섞지 않는다.
 */
object RotomDiscoveryCopy {
    fun recorded(nameKo: String, formName: String, discoveredCount: Int): String {
        val form = if (formName == "base") "" else " · $formName"
        return if (discoveredCount <= 1) {
            "${nameKo}${form}을(를) 도감에 기록했어-로!"
        } else {
            "${nameKo}${form}을(를) 다시 찾았어-로! (${discoveredCount}회)"
        }
    }
}

/**
 * 공개 필드 커버리지 + 기기 로컬 기여를 합쳐
 * «실물 사진 등록 제안» 여부를 판단한다.
 */
class FieldPhotoRegistry(
    private val context: Context,
    private val preferences: SharedPreferences,
    shippedCoveredIds: Set<Int>? = null,
) {
    private val shippedCovered: Set<Int> =
        shippedCoveredIds ?: FieldCoveredSpecies.loadFromAssets(context)

    /** 공개 인덱스 또는 로컬 기여에 실물 사진이 있으면 true. */
    fun hasFieldPhoto(pokemonId: Int): Boolean {
        if (pokemonId !in 1..1025) return false
        if (pokemonId in shippedCovered) return true
        return pokemonId in loadLocalRegisteredIds()
    }

    /** 도감 종은 있으나 실물 사진이 없을 때 제안한다. */
    fun needsOffer(pokemonId: Int): Boolean =
        pokemonId in 1..1025 && !hasFieldPhoto(pokemonId)

    /**
     * 촬영본을 기기 inbox에 복사하고 로컬 등록 목록에 넣는다.
     * 신종 ID를 만들지 않는다.
     */
    fun registerFromCapture(pokemonId: Int, source: File): File? {
        if (pokemonId !in 1..1025) return null
        if (!source.isFile || source.length() <= 0L) return null
        val inbox = File(context.filesDir, INBOX_RELATIVE).apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val dest = File(inbox, "${pokemonId}_field_$stamp.jpg")
        return runCatching {
            source.copyTo(dest, overwrite = true)
            markLocalRegistered(pokemonId)
            dest
        }.getOrNull()
    }

    fun markLocalRegistered(pokemonId: Int) {
        if (pokemonId !in 1..1025) return
        val next = loadLocalRegisteredIds().toMutableSet().apply { add(pokemonId) }
        preferences.edit {
            putString(PREF_LOCAL_IDS, JSONArray(next.sorted()).toString())
        }
    }

    fun loadLocalRegisteredIds(): Set<Int> {
        val raw = preferences.getString(PREF_LOCAL_IDS, null) ?: return emptySet()
        return runCatching {
            val array = JSONArray(raw)
            buildSet {
                for (index in 0 until array.length()) {
                    val id = array.optInt(index, 0)
                    if (id in 1..1025) add(id)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun inboxDir(): File = File(context.filesDir, INBOX_RELATIVE).apply { mkdirs() }

    /** 앱에 든 인식 자료에 이 포켓몬의 실물 사진이 없으면 true. 기기에서 이미 보낸 적이 있는지는 보지 않는다. */
    fun lacksShippedPhoto(pokemonId: Int): Boolean = pokemonId in 1..1025 && pokemonId !in shippedCovered

    /**
     * 내보내려고 복사해 둔 사진과 이미 만든 묶음 파일을 모두 지운다. 도감 사진 원본은 건드리지 않는다.
     * 사진을 지웠을 때와 묶음을 새로 만들기 직전에 부른다.
     */
    fun clearInbox() {
        inboxDir().listFiles()?.forEach { it.delete() }
        FieldContributionExport.clearShared(FieldContributionExport.shareDir(context))
    }

    companion object {
        const val PREF_LOCAL_IDS: String = "field_photo_local_pokemon_ids"
        const val INBOX_RELATIVE: String = "field_contributions/inbox"
    }
}

/** assets/field_covered_species.json 의 pokemon_ids 파서. */
object FieldCoveredSpecies {
    fun loadFromAssets(context: Context): Set<Int> {
        return runCatching {
            context.assets.open(ASSET_NAME).bufferedReader().use { parse(it.readText()) }
        }.getOrDefault(emptySet())
    }

    fun parse(raw: String): Set<Int> {
        if (raw.isBlank()) return emptySet()
        return runCatching {
            val root = JSONObject(raw)
            val array = when {
                root.has("pokemon_ids") -> root.getJSONArray("pokemon_ids")
                else -> JSONArray(raw)
            }
            buildSet {
                for (index in 0 until array.length()) {
                    val id = array.optInt(index, 0)
                    if (id in 1..1025) add(id)
                }
            }
        }.getOrDefault(emptySet())
    }

    const val ASSET_NAME: String = "field_covered_species.json"
}
