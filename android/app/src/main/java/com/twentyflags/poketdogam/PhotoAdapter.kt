package com.twentyflags.poketdogam

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * 실물 사진의 특징값을 게임 그림의 특징값과 비교할 수 있게 바꾸는 보정 자료다.
 *
 * 사진은 들어 있지 않고 학습한 숫자만 있다. 파일은 scripts/export_photo_adapter.py가 만든다.
 * Android 기능을 쓰지 않아 JVM 단위 테스트로 확인할 수 있다.
 */
class PhotoAdapter private constructor(
    private val dimension: Int,
    private val mean: FloatArray,
    private val mixScale: FloatArray,
    private val speciesIds: IntArray,
    private val speciesScale: FloatArray,
    private val pokemonWeight: FloatArray,
    private val pokemonBias: Float,
    private val mix: ByteArray,
    private val species: ByteArray,
) {
    /** 크기를 1로 맞추고 실물 사진의 평균을 뺀다. 크기가 맞지 않거나 모두 0이면 null이다. */
    fun center(raw: FloatArray): FloatArray? {
        if (raw.size != dimension) return null
        val unit = normalized(raw) ?: return null
        return normalized(FloatArray(dimension) { unit[it] - mean[it] })
    }

    /** [center]의 결과를 게임 그림 쪽 특징값으로 바꾼다. */
    fun transform(centered: FloatArray): FloatArray {
        val out = centered.copyOf()
        for (row in 0 until dimension) {
            val scale = centered[row] * mixScale[row]
            val offset = row * dimension
            for (column in 0 until dimension) out[column] += scale * mix[offset + column]
        }
        return normalized(out) ?: out
    }

    /** 바꾼 특징값 여러 장의 평균 점수를 전국도감 번호별로 돌려준다. */
    fun speciesScores(views: List<FloatArray>): Map<Int, Double> {
        if (views.isEmpty()) return emptyMap()
        return speciesIds.indices.associate { index ->
            val offset = index * dimension
            val total = views.sumOf { view ->
                var dot = 0f
                for (column in 0 until dimension) dot += view[column] * species[offset + column]
                (dot * speciesScale[index]).toDouble()
            }
            speciesIds[index] to total / views.size
        }
    }

    /** [center]의 결과로 포켓몬이 찍힌 사진인지 판단한다. 가구 같은 물건이면 false다. */
    fun looksLikePokemon(centeredViews: List<FloatArray>): Boolean {
        if (centeredViews.isEmpty()) return false
        val total = centeredViews.sumOf { dot(it, pokemonWeight) } / centeredViews.size
        return total + pokemonBias >= 0
    }

    companion object {
        private const val MAGIC = 0x41504B50 // 파일 첫 네 글자 "PKPA"
        private const val VERSION = 1

        /** 파일 내용을 읽는다. 형식이나 크기가 다르면 IllegalArgumentException이 난다. */
        fun parse(bytes: ByteArray): PhotoAdapter {
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(bytes.size > 16 && buffer.int == MAGIC && buffer.int == VERSION) {
                "사진 보정 자료의 형식이 다릅니다."
            }
            val dimension = buffer.int
            val count = buffer.int
            require(dimension in 1..4096 && count in 1..4096) { "사진 보정 자료의 크기가 다릅니다." }
            val expected = 16L + 4L * (3 * dimension + 2 * count + 1) +
                dimension.toLong() * dimension + count.toLong() * dimension
            require(bytes.size.toLong() == expected) { "사진 보정 자료의 길이가 다릅니다." }
            fun floats(size: Int) = FloatArray(size) { buffer.float }
            return PhotoAdapter(
                dimension = dimension,
                mean = floats(dimension),
                mixScale = floats(dimension),
                speciesIds = IntArray(count) { buffer.int },
                speciesScale = floats(count),
                pokemonWeight = floats(dimension),
                pokemonBias = buffer.float,
                mix = ByteArray(dimension * dimension).also(buffer::get),
                species = ByteArray(count * dimension).also(buffer::get),
            )
        }

        fun dot(left: FloatArray, right: FloatArray): Double {
            var total = 0.0
            for (index in left.indices) total += left[index] * right[index]
            return total
        }

        private fun normalized(values: FloatArray): FloatArray? {
            val length = sqrt(dot(values, values))
            return if (length == 0.0) null else FloatArray(values.size) { (values[it] / length).toFloat() }
        }
    }
}
