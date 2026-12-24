package com.twentyflags.poketdogam

import android.content.Context
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/**
 * 기기 inbox에 올린 실물 촬영본의 온디바이스 시각 임베딩 한 건.
 * 번들 gen 인덱스와 같은 little-endian float32 + base64 형식이다.
 */
data class LocalFieldEmbeddingRecord(
    val formId: String,
    val pokemonId: Int,
    val embedding: FloatArray,
    val createdAt: Long,
)

/**
 * JSON ↔ 임베딩 변환 순수 헬퍼.
 * MediaPipe·Android Context 없이 JVM 단위 테스트에서 검증한다.
 */
object LocalFieldEmbeddingCodec {
    fun encodeEmbeddingBase64(embedding: FloatArray): String {
        val bytes = ByteBuffer.allocate(embedding.size * 4)
            .order(ByteOrder.LITTLE_ENDIAN)
        embedding.forEach { bytes.putFloat(it) }
        return Base64.getEncoder().encodeToString(bytes.array())
    }

    fun decodeEmbeddingBase64(raw: String): FloatArray? {
        if (raw.isBlank()) return null
        return runCatching {
            val bytes = Base64.getDecoder().decode(raw)
            if (bytes.isEmpty() || bytes.size % 4 != 0) return@runCatching null
            val floats = ByteBuffer.wrap(bytes)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asFloatBuffer()
            FloatArray(floats.remaining()).also { floats.get(it) }
        }.getOrNull()
    }

    fun toJsonArray(records: List<LocalFieldEmbeddingRecord>): String {
        val array = JSONArray()
        records.forEach { record ->
            array.put(
                JSONObject()
                    .put("form_id", record.formId)
                    .put("pokemon_id", record.pokemonId)
                    .put("embedding_base64", encodeEmbeddingBase64(record.embedding))
                    .put("created_at", record.createdAt),
            )
        }
        return array.toString()
    }

    fun parseJsonArray(raw: String): List<LocalFieldEmbeddingRecord> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val formId = item.optString("form_id").trim()
                    val pokemonId = item.optInt("pokemon_id", 0)
                    val createdAt = item.optLong("created_at", 0L)
                    val embedding = decodeEmbeddingBase64(item.optString("embedding_base64"))
                    if (formId.isBlank() || pokemonId !in 1..1025 || embedding == null || embedding.isEmpty()) {
                        continue
                    }
                    add(
                        LocalFieldEmbeddingRecord(
                            formId = formId,
                            pokemonId = pokemonId,
                            embedding = embedding,
                            createdAt = createdAt,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * 실물 등록(«네») 시 기기 로컬에 시각 임베딩을 쌓아
 * 다음 스캔에서 해당 폼 매칭을 보강한다.
 */
class LocalFieldEmbeddingStore(
    private val context: Context,
) {
    fun storeFile(): File =
        File(context.filesDir, STORE_RELATIVE).also { it.parentFile?.mkdirs() }

    fun loadAll(): List<LocalFieldEmbeddingRecord> {
        val file = storeFile()
        if (!file.isFile) return emptyList()
        return LocalFieldEmbeddingCodec.parseJsonArray(file.readText(Charsets.UTF_8))
    }

    /**
     * formId/pokemonId에 대한 임베딩을 목록 끝에 추가하고 디스크에 기록한다.
     * @return 저장된 레코드. 입력이 비정상이면 null.
     */
    fun append(
        formId: String,
        pokemonId: Int,
        embedding: FloatArray,
        createdAt: Long = System.currentTimeMillis(),
    ): LocalFieldEmbeddingRecord? {
        val trimmed = formId.trim()
        if (trimmed.isEmpty() || pokemonId !in 1..1025 || embedding.isEmpty()) return null
        val record = LocalFieldEmbeddingRecord(
            formId = trimmed,
            pokemonId = pokemonId,
            embedding = embedding.copyOf(),
            createdAt = createdAt,
        )
        val next = loadAll() + record
        return runCatching {
            storeFile().writeText(LocalFieldEmbeddingCodec.toJsonArray(next), Charsets.UTF_8)
            record
        }.getOrNull()
    }

    /** 사진을 지울 때 그 사진으로 배운 인식 정보도 함께 지운다. */
    fun removeCreatedAt(pokemonId: Int, createdAt: Long) {
        val records = loadAll()
        val next = records.filterNot { it.pokemonId == pokemonId && it.createdAt == createdAt }
        if (next.size == records.size) return
        runCatching { storeFile().writeText(LocalFieldEmbeddingCodec.toJsonArray(next), Charsets.UTF_8) }
    }

    companion object {
        const val STORE_RELATIVE: String = "field_contributions/local_embeddings.json"
    }
}
