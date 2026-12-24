package com.twentyflags.poketdogam

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import java.io.File
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 기기에 올려 둔 사진을 앱과 같은 순서로 인식하고 결과를 JSON으로 남긴다.
 *
 * 앱 cache의 `bench` 폴더에 사진이 없으면 건너뛴다. 사진은 저장소에 넣지 않는다.
 * `connectedAndroidTest`는 끝난 뒤 앱과 기록을 지울 수 있으므로 쓰지 않는다.
 * APK를 `adb install -r`로 설치하고 `am instrument`로 실행한다.
 */
@RunWith(AndroidJUnit4::class)
class RecognitionBenchmarkTest {
    /** 가족이 등록한 사진 특징이 결과에 섞이지 않도록 빈 폴더를 보게 한다. */
    private class EmptyStoreContext(base: Context, private val directory: File) : ContextWrapper(base) {
        override fun getFilesDir(): File = directory
    }

    @Test
    fun recognizePhotosInBenchFolder() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.cacheDir, "bench")
        val photos = folder.listFiles { file -> file.extension == "jpg" }.orEmpty().sortedBy { it.name }
        assumeTrue("측정할 사진이 없다", photos.isNotEmpty())

        val repository = DexRepository(context)
        val emptyStore = LocalFieldEmbeddingStore(EmptyStoreContext(context, File(folder, "store")))
        val results = JSONArray()
        VisualMatcher(context, repository, emptyStore).use { matcher ->
            TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()).use { recognizer ->
                photos.forEach { photo ->
                    val visualStart = SystemClock.elapsedRealtime()
                    val visual = matcher.match(photo, limit = 5)
                    val textStart = SystemClock.elapsedRealtime()
                    val image = InputImage.fromFilePath(context, Uri.fromFile(photo))
                    val text = Tasks.await(recognizer.process(image), 30, TimeUnit.SECONDS).text
                    val names = repository.matchCard(text, limit = 5)
                    val end = SystemClock.elapsedRealtime()
                    results.put(
                        JSONObject()
                            .put("file", photo.name)
                            .put("visual_ms", textStart - visualStart)
                            .put("text_ms", end - textStart)
                            .put("text", text)
                            .put("pokemon", visual.looksLikePokemon)
                            .put("visual", visual.candidates.toJson())
                            .put("ocr", names.toJson())
                            .put("final", repository.fuse(names, visual.candidates, limit = 3).toJson()),
                    )
                }
            }
        }
        File(folder, "result.json").writeText(results.toString())
    }

    private fun List<DexCandidate>.toJson(): JSONArray = JSONArray().also { array ->
        forEach { candidate ->
            array.put(
                JSONObject()
                    .put("id", candidate.pokemonId)
                    .put("name", candidate.nameKo)
                    .put("score", candidate.confidence)
                    .put("ocr", candidate.ocrConfidence ?: JSONObject.NULL),
            )
        }
    }
}
