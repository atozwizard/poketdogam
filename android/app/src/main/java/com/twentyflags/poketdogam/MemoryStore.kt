package com.twentyflags.poketdogam

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.core.content.edit
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

/** 무엇을 찍은 사진인지 나타낸다. 저장 값([key])은 바꾸지 않는다. */
enum class MemoryKind(val key: String, val label: String) {
    Card("card", "카드"),
    Doll("doll", "인형"),
    Book("book", "책·그림"),
    ;

    companion object {
        fun fromKey(key: String): MemoryKind = entries.firstOrNull { it.key == key } ?: Card
    }
}

/** 누구와 찾았는지 나타낸다. 고르지 않으면 null로 저장한다. */
enum class MemoryCompanion(val key: String, val label: String) {
    Alone("alone", "나 혼자"),
    Dad("dad", "아빠랑"),
    Friend("friend", "친구랑"),
    ;

    companion object {
        fun fromKey(key: String): MemoryCompanion? = entries.firstOrNull { it.key == key }
    }
}

/**
 * 직접 찍은 사진 한 장의 기록.
 * 사진 파일은 앱 전용 폴더에만 두고, 여기에는 파일 이름만 적는다.
 */
data class MemoryPhoto(
    val id: String,
    val formId: String,
    val pokemonId: Int,
    val nameKo: String,
    val fileName: String,
    val takenAt: Long,
    val kind: MemoryKind,
    val companion: MemoryCompanion? = null,
    val representative: Boolean = false,
)

/** 사진 기록의 JSON 변환과 고르기 규칙. Android 없이 단위 테스트로 확인한다. */
object MemoryCodec {
    fun encode(photos: List<MemoryPhoto>): String = JSONArray().apply {
        photos.forEach { photo ->
            put(
                JSONObject()
                    .put("id", photo.id)
                    .put("form_id", photo.formId)
                    .put("pokemon_id", photo.pokemonId)
                    .put("name_ko", photo.nameKo)
                    .put("file_name", photo.fileName)
                    .put("taken_at", photo.takenAt)
                    .put("kind", photo.kind.key)
                    .put("companion", photo.companion?.key.orEmpty())
                    .put("representative", photo.representative),
            )
        }
    }.toString()

    fun decode(raw: String?): List<MemoryPhoto> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id")
                    val pokemonId = item.optInt("pokemon_id", 0)
                    val fileName = item.optString("file_name")
                    if (id.isBlank() || fileName.isBlank() || pokemonId !in 1..1025) continue
                    add(
                        MemoryPhoto(
                            id = id,
                            formId = item.optString("form_id"),
                            pokemonId = pokemonId,
                            nameKo = item.optString("name_ko"),
                            fileName = fileName,
                            takenAt = item.optLong("taken_at", 0L),
                            kind = MemoryKind.fromKey(item.optString("kind")),
                            companion = MemoryCompanion.fromKey(item.optString("companion")),
                            representative = item.optBoolean("representative", false),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /** 한 포켓몬의 사진을 최신순으로 돌려준다. */
    fun forPokemon(photos: List<MemoryPhoto>, pokemonId: Int): List<MemoryPhoto> =
        photos.filter { it.pokemonId == pokemonId }.sortedByDescending { it.takenAt }

    /** 도감 칸에 보일 사진. 직접 정한 사진이 없으면 가장 최근 사진을 쓴다. */
    fun representative(photos: List<MemoryPhoto>, pokemonId: Int): MemoryPhoto? {
        val mine = forPokemon(photos, pokemonId)
        return mine.firstOrNull { it.representative } ?: mine.firstOrNull()
    }

    fun setRepresentative(photos: List<MemoryPhoto>, id: String): List<MemoryPhoto> {
        val chosen = photos.firstOrNull { it.id == id } ?: return photos
        return photos.map {
            if (it.pokemonId == chosen.pokemonId) it.copy(representative = it.id == id) else it
        }
    }
}

/**
 * 직접 찍은 사진을 앱 전용 저장소에 보관한다.
 * 인터넷으로 보내지 않으며, 앱을 삭제하면 사진도 함께 지워진다.
 */
class MemoryStore(
    private val context: Context,
    private val preferences: SharedPreferences,
) {
    private val directory: File
        get() = File(context.filesDir, DIRECTORY).apply { mkdirs() }

    /** 파일이 실제로 남아 있는 기록만 돌려준다. */
    fun load(): List<MemoryPhoto> =
        MemoryCodec.decode(preferences.getString(KEY, null)).filter { fileOf(it).isFile }

    fun fileOf(photo: MemoryPhoto): File = File(directory, photo.fileName)

    /**
     * 촬영본을 바로 세우고 적당한 크기로 줄여 저장한다. 실패하면 null.
     * 시간이 걸리므로 IO 스레드에서 호출한다.
     */
    fun add(
        detail: DexDetail,
        source: File,
        kind: MemoryKind,
        now: Long = System.currentTimeMillis(),
    ): MemoryPhoto? {
        val fileName = "${detail.pokemonId}_$now.jpg"
        val target = File(directory, fileName)
        val temporary = File(directory, "$fileName.tmp")
        return runCatching {
            val bitmap = checkNotNull(PhotoFiles.decodeUpright(source, MAX_EDGE))
            temporary.outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
            }
            bitmap.recycle()
            check(temporary.renameTo(target))
            val photo = MemoryPhoto(
                id = "${detail.pokemonId}-$now",
                formId = detail.formId,
                pokemonId = detail.pokemonId,
                nameKo = detail.nameKo,
                fileName = fileName,
                takenAt = now,
                kind = kind,
            )
            save(load() + photo)
            photo
        }.onFailure {
            temporary.delete()
            target.delete()
        }.getOrNull()
    }

    fun update(photo: MemoryPhoto): List<MemoryPhoto> =
        load().map { if (it.id == photo.id) photo else it }.also(::save)

    fun setRepresentative(id: String): List<MemoryPhoto> =
        MemoryCodec.setRepresentative(load(), id).also(::save)

    fun delete(photo: MemoryPhoto): List<MemoryPhoto> {
        val next = load().filter { it.id != photo.id }
        save(next)
        fileOf(photo).delete()
        return next
    }

    private fun save(photos: List<MemoryPhoto>) {
        preferences.edit { putString(KEY, MemoryCodec.encode(photos)) }
    }

    companion object {
        const val KEY = "poketdogam.memories"
        const val DIRECTORY = "memories"
        private const val MAX_EDGE = 1600
    }
}

/** 사진 파일을 화면에 맞는 크기로 읽고, 촬영 방향에 맞게 바로 세운다. */
object PhotoFiles {
    fun decodeUpright(file: File, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        var sample = 1
        while (longest / (sample * 2) >= maxEdge) sample *= 2
        val decoded = BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        val degrees = runCatching { ExifInterface(file).rotationDegrees }.getOrDefault(0)
        val upright = if (degrees == 0) {
            decoded
        } else {
            val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        }
        val edge = maxOf(upright.width, upright.height)
        if (edge <= maxEdge) return upright
        val ratio = maxEdge.toFloat() / edge
        return upright.scale(
            (upright.width * ratio).toInt().coerceAtLeast(1),
            (upright.height * ratio).toInt().coerceAtLeast(1),
        )
    }
}

/**
 * 탐험 도장과 친밀도 계산 규칙.
 * 쉬어도 줄어들지 않게, 지금까지 쌓은 기록만으로 계산한다.
 */
object ExplorerRules {
    const val STAMPS_PER_CARD = 7
    const val MAX_HEARTS = 5

    /** 하트가 하나씩 늘어나는 누적 발견 횟수. */
    private val HEART_STEPS = listOf(1, 3, 7, 15, 30)

    /** 이번 도장판에 찍힌 개수. 7개를 다 채운 날에는 7개로 보인다. */
    fun stampsOnCard(dayCount: Int): Int = when {
        dayCount <= 0 -> 0
        dayCount % STAMPS_PER_CARD == 0 -> STAMPS_PER_CARD
        else -> dayCount % STAMPS_PER_CARD
    }

    fun hearts(discoveries: Int): Int = HEART_STEPS.count { discoveries >= it }

    /** 도감에 등록한 날과 사진을 찍은 날을 합친다. 같은 날은 한 번만 센다. */
    fun activeDays(
        collection: List<CollectionEntry>,
        photos: List<MemoryPhoto>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Set<LocalDate> = buildSet {
        collection.forEach { entry ->
            listOf(entry.firstSavedAt, entry.lastSavedAt).forEach { text ->
                runCatching { Instant.parse(text).atZone(zone).toLocalDate() }.getOrNull()?.let(::add)
            }
        }
        photos.forEach { add(Instant.ofEpochMilli(it.takenAt).atZone(zone).toLocalDate()) }
    }
}

/** 만났지만 아직 등록하지 않은 포켓몬 번호. 도감에서 그림자로 보인다. */
class SeenStore(private val preferences: SharedPreferences) {
    fun load(): Set<Int> = preferences.getStringSet(KEY, emptySet()).orEmpty()
        .mapNotNull(String::toIntOrNull)
        .filter { it in 1..1025 }
        .toSet()

    fun add(pokemonId: Int): Set<Int> {
        val next = load() + pokemonId
        preferences.edit { putStringSet(KEY, next.map(Int::toString).toSet()) }
        return next
    }

    /** 도감에서 뺀 포켓몬은 그림자도 지운다. */
    fun remove(pokemonId: Int): Set<Int> {
        val next = load() - pokemonId
        preferences.edit { putStringSet(KEY, next.map(Int::toString).toSet()) }
        return next
    }

    private companion object {
        const val KEY = "poketdogam.seen"
    }
}
