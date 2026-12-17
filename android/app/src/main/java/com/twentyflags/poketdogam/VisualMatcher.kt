package com.twentyflags.poketdogam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Base64
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.concurrent.locks.ReentrantLock
import kotlin.math.sqrt
import kotlin.concurrent.withLock
import org.json.JSONObject

private data class VisualReference(
    val formId: String,
    val embedding: FloatArray,
)

class VisualMatcher(
    private val context: Context,
    private val repository: DexRepository,
    private val localEmbeddingStore: LocalFieldEmbeddingStore = LocalFieldEmbeddingStore(context),
) : AutoCloseable {
    private val assetIntegrity = AssetIntegrity(context)
    private val bundledReferences: List<VisualReference> by lazy { loadBundledReferences() }
    @Volatile private var localReferences: List<VisualReference> = emptyList()
    private var embedderInstance: ImageEmbedder? = null
    private val lifecycleLock = ReentrantLock()
    @Volatile private var closeRequested = false

    init {
        reloadLocalReferences()
    }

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

    /**
     * 디스크에 쌓인 실물 등록 임베딩을 다시 읽어 매칭 후보에 합친다.
     */
    fun reloadLocalReferences() {
        localReferences = localEmbeddingStore.loadAll().map { record ->
            VisualReference(formId = record.formId, embedding = record.embedding)
        }
    }

    /**
     * match와 같은 전처리·임베더로 파일 하나에서 벡터를 뽑는다.
     * 실물 등록(«네») 직후 로컬 렌즈 보강용.
     */
    fun embedFile(imageFile: File): FloatArray? = lifecycleLock.withLock {
        if (closeRequested) return@withLock null
        try {
            embedFileLocked(imageFile)
        } finally {
            if (closeRequested) closeEmbedderLocked()
        }
    }

    fun match(imageFile: File, limit: Int = 5): List<DexCandidate> = lifecycleLock.withLock {
        if (closeRequested) return@withLock emptyList()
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

    private fun matchLocked(imageFile: File, limit: Int): List<DexCandidate> {
        val decoded = BitmapFactory.decodeFile(imageFile.path) ?: return emptyList()
        val oriented = orientBitmap(decoded, imageFile)
        val bitmap = downscaleForEmbedding(oriented).also {
            if (it !== oriented) oriented.recycle()
        }
        val views = imageViews(bitmap)
        val queries = try {
            views.mapNotNull { view ->
                val mpImage = BitmapImageBuilder(view).build()
                try {
                    getEmbedder().embed(mpImage)
                        .embeddingResult()
                        .embeddings()
                        .firstOrNull()
                        ?.floatEmbedding()
                } finally {
                    mpImage.close()
                }
            }
        } finally {
            views.filter { it !== bitmap }.forEach(Bitmap::recycle)
            bitmap.recycle()
        }
        val normalizedQueries = queries.mapNotNull { query ->
            val norm = l2Norm(query)
            if (norm == 0.0) null else FloatArray(query.size) { query[it] / norm.toFloat() }
        }
        if (normalizedQueries.isEmpty()) return emptyList()

        // 번들 인덱스 ∪ 기기 실물 임베딩. 같은 form이면 더 높은 점수가 이긴다.
        val bestByForm = mutableMapOf<String, Double>()
        allReferences().forEach { reference ->
            val compatible = normalizedQueries.filter {
                reference.embedding.size == it.size
            }
            if (compatible.isNotEmpty()) {
                val score = compatible.maxOf { query ->
                    var dot = 0.0
                    for (index in query.indices) {
                        dot += query[index] * reference.embedding[index]
                    }
                    calibrate(dot)
                }
                if (score > (bestByForm[reference.formId] ?: Double.NEGATIVE_INFINITY)) {
                    bestByForm[reference.formId] = score
                }
            }
        }
        return bestByForm.entries
            .sortedByDescending { it.value }
            .filter { it.value >= 0.08 }
            .take(limit)
            .mapNotNull { (formId, score) -> repository.candidate(formId, score) }
    }

    private fun allReferences(): List<VisualReference> = bundledReferences + localReferences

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

    /**
     * gen1은 체크섬 검증 필수. gen2–9는 assets에 있으면 병합하고, 없으면 건너뛴다.
     * 동일 form_id가 여러 파일에 있으면 나중에 읽은 쪽이 덮어쓴다.
     */
    private fun loadBundledReferences(): List<VisualReference> {
        val byForm = linkedMapOf<String, VisualReference>()
        var loadedGenerations = 0
        for (generation in 1..9) {
            val assetName = "gen${generation}_visual_index.json"
            val bytes = if (generation == 1) {
                assetIntegrity.readVerified(assetName)
            } else {
                readOptionalAsset(assetName) ?: continue
            }
            val payload = JSONObject(String(bytes, StandardCharsets.UTF_8))
            val scope = payload.optString("scope")
            require(scope.startsWith("generation_") && scope.endsWith("_all_forms")) {
                "Unexpected visual index scope for $assetName: $scope"
            }
            val items = payload.getJSONArray("items")
            var count = 0
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                val embeddingBytes = Base64.decode(item.getString("embedding_base64"), Base64.DEFAULT)
                val floats = ByteBuffer.wrap(embeddingBytes)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .asFloatBuffer()
                val embedding = FloatArray(floats.remaining())
                floats.get(embedding)
                byForm[item.getString("form_id")] =
                    VisualReference(item.getString("form_id"), embedding)
                count += 1
            }
            require(count == payload.getInt("reference_count")) {
                "reference_count mismatch in $assetName"
            }
            loadedGenerations += 1
        }
        require(loadedGenerations >= 1) { "gen1_visual_index.json is required" }
        return byForm.values.toList()
    }

    private fun readOptionalAsset(name: String): ByteArray? {
        return runCatching {
            context.assets.open(name).use { it.readBytes() }
        }.getOrNull()
    }

    private fun l2Norm(values: FloatArray): Double =
        sqrt(values.sumOf { value -> value.toDouble() * value.toDouble() })

    private fun imageViews(bitmap: Bitmap): List<Bitmap> = buildList {
        add(bitmap)
        val shortest = minOf(bitmap.width, bitmap.height)
        listOf(0.68, 0.56).forEach { fraction ->
            val side = (shortest * fraction).toInt().coerceAtLeast(1)
            val left = ((bitmap.width - side) / 2).coerceAtLeast(0)
            val top = ((bitmap.height - side) / 2).coerceAtLeast(0)
            add(Bitmap.createBitmap(bitmap, left, top, side, side))
        }
        listOf(0.50, 0.32).forEach { fraction ->
            val side = (shortest * fraction).toInt().coerceAtLeast(1)
            val maxLeft = (bitmap.width - side).coerceAtLeast(0)
            val maxTop = (bitmap.height - side).coerceAtLeast(0)
            listOf(0.0, 0.5, 1.0).forEach { topRatio ->
                listOf(0.0, 0.5, 1.0).forEach { leftRatio ->
                    val left = (maxLeft * leftRatio).toInt()
                    val top = (maxTop * topRatio).toInt()
                    add(Bitmap.createBitmap(bitmap, left, top, side, side))
                }
            }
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
}
