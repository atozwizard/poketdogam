package com.twentyflags.poketdogam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder
import java.io.File
import java.util.concurrent.locks.ReentrantLock
import kotlin.math.sqrt
import kotlin.concurrent.withLock

/** 등록한 실물 사진의 특징값. [query]는 보정 자료를 적용한 값이다. */
private data class LocalReference(
    val formId: String,
    val pokemonId: Int,
    val query: FloatArray,
)

/** 사진에서 찾은 닮은 포켓몬과, 포켓몬이 찍힌 사진인지에 대한 판단. */
data class VisualResult(
    val candidates: List<DexCandidate>,
    val looksLikePokemon: Boolean,
)

class VisualMatcher(
    private val context: Context,
    private val repository: DexRepository,
    private val localEmbeddingStore: LocalFieldEmbeddingStore = LocalFieldEmbeddingStore(context),
) : AutoCloseable {
    private val assetIntegrity = AssetIntegrity(context)
    private val adapter: PhotoAdapter by lazy {
        PhotoAdapter.parse(context.assets.open("photo_adapter.bin").use { it.readBytes() })
    }
    // 보정 계산은 무거워서 앱을 켤 때 하지 않고 첫 인식 때 한 번만 한다. null이면 다시 계산한다.
    @Volatile private var localReferences: List<LocalReference>? = null
    private var embedderInstance: ImageEmbedder? = null
    private val lifecycleLock = ReentrantLock()
    @Volatile private var closeRequested = false

    private fun getEmbedder(): ImageEmbedder {
        embedderInstance?.let { return it }
        assetIntegrity.requireVerified("mobilenet_v3_small.tflite")
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("mobilenet_v3_small.tflite")
            .build()
        val options = ImageEmbedder.ImageEmbedderOptions.builder()
            .setBaseOptions(baseOptions)
            .setL2Normalize(true)
            .setQuantize(false)
            .build()
        return ImageEmbedder.createFromOptions(context, options).also { embedderInstance = it }
    }

    /** 등록 사진이 바뀌었음을 알린다. 다음 인식 때 디스크에서 다시 읽는다. */
    fun reloadLocalReferences() {
        localReferences = null
    }

    private fun currentLocalReferences(): List<LocalReference> =
        localReferences ?: localEmbeddingStore.loadAll().mapNotNull { record ->
            adapter.center(record.embedding)?.let {
                LocalReference(record.formId, record.pokemonId, adapter.transform(it))
            }
        }.also { localReferences = it }

    /**
     * 사진 전체에서 보정 전 특징값을 뽑는다. 실물 등록(«네») 직후 저장하는 값이다.
     * 보정 전 값을 저장하므로 보정 자료가 바뀌어도 예전에 등록한 사진을 계속 쓸 수 있다.
     */
    fun embedFile(imageFile: File): FloatArray? = lifecycleLock.withLock {
        if (closeRequested) return@withLock null
        try {
            embedFileLocked(imageFile)
        } finally {
            if (closeRequested) closeEmbedderLocked()
        }
    }

    fun match(imageFile: File, limit: Int = 5): VisualResult = lifecycleLock.withLock {
        if (closeRequested) return@withLock VisualResult(emptyList(), looksLikePokemon = false)
        try {
            matchLocked(imageFile, limit)
        } finally {
            if (closeRequested) closeEmbedderLocked()
        }
    }

    private fun embedFileLocked(imageFile: File): FloatArray? {
        if (!imageFile.isFile || imageFile.length() <= 0L) return null
        val decoded = BitmapFactory.decodeFile(imageFile.path) ?: return null
        val oriented = orientBitmap(decoded, imageFile)
        val bitmap = downscaleForEmbedding(oriented).also {
            if (it !== oriented) oriented.recycle()
        }
        return try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            try {
                val raw = getEmbedder().embed(mpImage)
                    .embeddingResult()
                    .embeddings()
                    .firstOrNull()
                    ?.floatEmbedding()
                    ?: return null
                val norm = l2Norm(raw)
                if (norm == 0.0) null else FloatArray(raw.size) { raw[it] / norm.toFloat() }
            } finally {
                mpImage.close()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun matchLocked(imageFile: File, limit: Int): VisualResult {
        val nothing = VisualResult(emptyList(), looksLikePokemon = false)
        val decoded = BitmapFactory.decodeFile(imageFile.path) ?: return nothing
        val oriented = orientBitmap(decoded, imageFile)
        val bitmap = downscaleForEmbedding(oriented).also {
            if (it !== oriented) oriented.recycle()
        }
        val views = listOf(centerSquare(bitmap), paddedSquare(bitmap))
        val centered = try {
            views.mapNotNull { view ->
                val mpImage = BitmapImageBuilder(view).build()
                try {
                    getEmbedder().embed(mpImage)
                        .embeddingResult()
                        .embeddings()
                        .firstOrNull()
                        ?.floatEmbedding()
                        ?.let(adapter::center)
                } finally {
                    mpImage.close()
                }
            }
        } finally {
            views.filter { it !== bitmap }.forEach(Bitmap::recycle)
            bitmap.recycle()
        }
        if (centered.isEmpty()) return nothing
        val queries = centered.map(adapter::transform)

        // 포켓몬마다 가장 높은 점수 하나만 남긴다. 등록한 사진이 더 비슷하면 그 모습(form)을 쓴다.
        val best = adapter.speciesScores(queries)
            .mapValues { (_, score) -> score to null as String? }
            .toMutableMap()
        currentLocalReferences().forEach { reference ->
            val score = LOCAL_WEIGHT * queries.sumOf { PhotoAdapter.dot(it, reference.query) } / queries.size
            if (score > (best[reference.pokemonId]?.first ?: Double.NEGATIVE_INFINITY)) {
                best[reference.pokemonId] = score to reference.formId
            }
        }
        val candidates = best.entries
            .sortedByDescending { it.value.first }
            .take(limit)
            .mapNotNull { (pokemonId, match) ->
                val confidence = calibrate(match.first)
                match.second?.let { repository.candidate(it, confidence) }
                    ?: repository.baseCandidate(pokemonId, confidence)
            }
        return VisualResult(candidates, adapter.looksLikePokemon(centered))
    }

    override fun close() {
        closeRequested = true
        if (lifecycleLock.tryLock()) {
            try {
                closeEmbedderLocked()
            } finally {
                lifecycleLock.unlock()
            }
        }
    }

    private fun closeEmbedderLocked() {
        embedderInstance?.close()
        embedderInstance = null
    }

    private fun l2Norm(values: FloatArray): Double =
        sqrt(values.sumOf { value -> value.toDouble() * value.toDouble() })

    private fun centerSquare(bitmap: Bitmap): Bitmap {
        val side = minOf(bitmap.width, bitmap.height)
        return Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
    }

    /** 사진 전체가 들어가도록 짧은 쪽에 밝은 회색 여백을 채운다. 보정 자료를 학습할 때와 같은 색이다. */
    private fun paddedSquare(bitmap: Bitmap): Bitmap {
        val side = maxOf(bitmap.width, bitmap.height)
        return createBitmap(side, side).applyCanvas {
            drawColor(Color.rgb(245, 245, 245))
            drawBitmap(bitmap, (side - bitmap.width) / 2f, (side - bitmap.height) / 2f, null)
        }
    }

    private fun downscaleForEmbedding(bitmap: Bitmap): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= 1024) return bitmap
        val scale = 1024.0 / longest
        return bitmap.scale(
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
        )
    }

    private fun orientBitmap(bitmap: Bitmap, imageFile: File): Bitmap {
        val orientation = runCatching {
            ExifInterface(imageFile).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.preScale(-1f, 1f)
                matrix.postRotate(270f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.preScale(-1f, 1f)
                matrix.postRotate(90f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            true,
        ).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }

    private fun calibrate(similarity: Double): Double =
        ((similarity + 1.0) / 2.0).coerceIn(0.0, 1.0)

    private companion object {
        /**
         * 등록한 사진 점수에 곱하는 비중. 같은 물건은 잘 찾으면서 다른 포켓몬이
         * 등록한 물건으로 잘못 끌려가지 않는 값으로 골랐다(잘못 끌려간 사진: 비중 1.0이면 63장 중 5~7장, 0.8이면 2~3장).
         */
        const val LOCAL_WEIGHT = 0.8
    }
}
