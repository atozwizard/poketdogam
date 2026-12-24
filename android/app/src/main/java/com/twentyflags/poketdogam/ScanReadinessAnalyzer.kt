package com.twentyflags.poketdogam

import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import java.nio.ByteBuffer
import kotlin.math.abs

/** 미리보기 한 장의 밝기와 선명함을 계산한다. Android 없이 단위 테스트로 확인한다. */
object FrameCheck {
    /** 0(검정)~255(흰색)에서 이 값보다 밝으면 찍기 좋은 밝기로 본다. */
    const val MIN_BRIGHTNESS = 65.0

    /** 이웃한 점의 밝기 차이 평균이 이 값보다 크면 초점이 맞은 것으로 본다. */
    const val MIN_SHARPNESS = 3.2

    data class Result(val brightness: Double, val sharpness: Double) {
        val bright: Boolean get() = brightness >= MIN_BRIGHTNESS
        val sharp: Boolean get() = sharpness >= MIN_SHARPNESS
    }

    /** 화면 가운데 절반만 4픽셀 간격으로 살펴본다. 입력은 밝기(Y) 값이다. */
    fun measure(luma: ByteBuffer, width: Int, height: Int, rowStride: Int): Result {
        var sum = 0L
        var difference = 0L
        var count = 0
        for (y in height / 4 until height * 3 / 4 step 4) {
            for (x in width / 4 until width * 3 / 4 - 2 step 4) {
                val here = luma.get(y * rowStride + x).toInt() and 0xFF
                val next = luma.get(y * rowStride + x + 2).toInt() and 0xFF
                sum += here
                difference += abs(here - next)
                count += 1
            }
        }
        if (count == 0) return Result(0.0, 0.0)
        return Result(sum.toDouble() / count, difference.toDouble() / count)
    }
}

/**
 * 카메라 미리보기를 살펴 셔터 고리와 안내 문구를 갱신한다.
 * 글자 인식은 약 1초에 한 번만 하며, 화면은 저장하지 않는다.
 */
class ScanReadinessAnalyzer(
    private val hasPokemonName: (String) -> Boolean,
    private val onChange: (ScanReadiness) -> Unit,
) : ImageAnalysis.Analyzer, AutoCloseable {
    private val recognizer = TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
    private var lastCheck = 0L
    private var lastText = 0L
    @Volatile private var nameSeen = false
    @Volatile private var closed = false

    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        if (closed || now - lastCheck < CHECK_INTERVAL_MS) {
            image.close()
            return
        }
        lastCheck = now
        val plane = image.planes[0]
        val result = FrameCheck.measure(plane.buffer, image.width, image.height, plane.rowStride)
        onChange(ScanReadiness(result.bright, result.sharp, nameSeen))
        if (!result.bright || !result.sharp || now - lastText < TEXT_INTERVAL_MS) {
            image.close()
            return
        }
        lastText = now
        val input = runCatching {
            InputImage.fromBitmap(image.toBitmap(), image.imageInfo.rotationDegrees)
        }.getOrNull()
        image.close()
        if (input == null) return
        runCatching {
            recognizer.process(input).addOnSuccessListener(Runnable::run) { text ->
                if (!closed) nameSeen = text.text.isNotBlank() && runCatching { hasPokemonName(text.text) }.getOrDefault(false)
            }
        }
    }

    override fun close() {
        closed = true
        recognizer.close()
    }

    private companion object {
        const val CHECK_INTERVAL_MS = 200L
        const val TEXT_INTERVAL_MS = 1_000L
    }
}
