package com.twentyflags.poketdogam

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Phase C V-1 임시 STT 훅.
 *
 * 기본 엔진은 Android [SpeechRecognizer](한국어)다.
 * Note9에서는 Google 음성 인식·한국어 언어팩이 필요할 수 있다(완전 오프라인 아님).
 * 이후 sherpa-onnx 등 온디바이스 엔진으로 교체할 수 있도록 [Engine] 인터페이스로 분리한다.
 *
 * 이름 힌트(`EXTRA_BIASING_STRINGS`)는 Android 13부터 있어 Android 10인 Note9에서는 쓸 수 없다.
 * 대신 인식 후보를 모두 넘기고 [RotomHearing]이 이름을 고친다.
 *
 * 인식 언어는 [LANGUAGE_TAG]다. `Locale.KOREAN`은 `ko`만 넘겨 Note9 Google 인식기가
 * 언어를 지원하지 않는다고 거절했다.
 */
class RotomSpeechListener(
    private val context: Context,
    private val onPartial: (String) -> Unit = {},
    private val onFinal: (List<String>) -> Unit,
    private val onError: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit = {},
) : AutoCloseable {
    interface Engine {
        fun startListening()
        fun stopListening()
        fun destroy()
    }

    private val listening = AtomicBoolean(false)
    private var engine: Engine? = null

    /** 사용 중인 STT 백엔드 이름(로그·상태 표시용). */
    val engineName: String
        get() = when (engine) {
            is AndroidSpeechRecognizerEngine -> "SpeechRecognizer(ko-KR, interim)"
            is SherpaOnnxPlaceholderEngine -> "sherpa-onnx(placeholder)"
            else -> "none"
        }

    /**
     * 마이크 청취를 시작한다.
     * [preferOfflinePlaceholder]가 true이면 sherpa-onnx 자리표시만 쓰고 실제 인식은 하지 않는다.
     */
    fun start(preferOfflinePlaceholder: Boolean = false) {
        if (!listening.compareAndSet(false, true)) return
        onListeningChanged(true)
        val chosen: Engine = when {
            preferOfflinePlaceholder -> SherpaOnnxPlaceholderEngine(
                onError = { message ->
                    listening.set(false)
                    onListeningChanged(false)
                    onError(message)
                },
            )
            SpeechRecognizer.isRecognitionAvailable(context) -> AndroidSpeechRecognizerEngine(
                context = context,
                onPartial = onPartial,
                onFinal = { texts ->
                    listening.set(false)
                    onListeningChanged(false)
                    onFinal(texts)
                },
                onError = { message ->
                    listening.set(false)
                    onListeningChanged(false)
                    onError(message)
                },
            )
            else -> {
                listening.set(false)
                onListeningChanged(false)
                onError("이 휴대폰에서는 말을 들을 수 없어! 글로 써 주거나 질문을 눌러 줘-로!")
                return
            }
        }
        engine?.destroy()
        engine = chosen
        chosen.startListening()
    }

    fun stop() {
        engine?.stopListening()
        if (listening.compareAndSet(true, false)) {
            onListeningChanged(false)
        }
    }

    /**
     * 듣기를 그만두고, 지금까지 들은 말도 버린다.
     * [stop]은 인식기가 늦게 결과나 오류를 보낼 수 있어, 글이나 버튼으로 물은 뒤에는 그 결과가 답을 덮어쓴다.
     */
    fun cancel() {
        engine?.destroy()
        engine = null
        if (listening.compareAndSet(true, false)) onListeningChanged(false)
    }

    override fun close() = cancel()

    companion object {
        /** Google 음성 인식에 넘기는 한국어 태그. 나라 코드가 있어야 Note9가 한국어로 듣는다. */
        const val LANGUAGE_TAG = "ko-KR"
        /** 받을 인식 후보 수. 첫 후보가 틀려도 다음 후보에 맞는 이름이 있을 때가 많다. */
        private const val MAX_RESULTS = 5
        private const val TAG = "RotomSpeechListener"
    }

    /**
     * Android OS SpeechRecognizer 래퍼.
     * 네트워크/Google 언어팩에 의존할 수 있어 Note9 임시 경로다.
     */
    private class AndroidSpeechRecognizerEngine(
        context: Context,
        private val onPartial: (String) -> Unit,
        private val onFinal: (List<String>) -> Unit,
        private val onError: (String) -> Unit,
    ) : Engine {
        private val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        private val finished = AtomicBoolean(false)

        init {
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onPartialResults(partialResults: Bundle?) {
                    val text = firstResult(partialResults) ?: return
                    onPartial(text)
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onResults(results: Bundle?) {
                    if (!finished.compareAndSet(false, true)) return
                    val texts = allResults(results)
                    if (texts.isEmpty()) {
                        onError("찌릿… 내가 잘 못 들었어! 다시 한번 말해 줘-로!")
                    } else {
                        onFinal(texts)
                    }
                }
                override fun onError(error: Int) {
                    if (!finished.compareAndSet(false, true)) return
                    Log.w(TAG, "speech error=$error language=$LANGUAGE_TAG")
                    onError(errorMessage(error))
                }
            })
        }

        override fun startListening() {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE_TAG)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LANGUAGE_TAG)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, MAX_RESULTS)
                // 오프라인만 쓰면 Note9에 한국어 언어팩이 없을 때 바로 실패한다. 네트워크 인식도 허용한다.
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            }
            recognizer.startListening(intent)
        }

        override fun stopListening() {
            runCatching { recognizer.stopListening() }
        }

        override fun destroy() {
            finished.set(true)
            runCatching { recognizer.cancel() }
            runCatching { recognizer.destroy() }
        }

        private fun firstResult(bundle: Bundle?): String? = allResults(bundle).firstOrNull()

        /** 인식 후보를 믿을 만한 순서로 모두 꺼낸다. */
        private fun allResults(bundle: Bundle?): List<String> =
            bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().map(String::trim).filter(String::isNotEmpty)

        private fun errorMessage(code: Int): String = when (code) {
            SpeechRecognizer.ERROR_AUDIO -> "지금은 마이크를 쓸 수 없어! 조금 있다가 다시 말해 줘-로!"
            SpeechRecognizer.ERROR_CLIENT -> "앗, 듣다가 멈췄어! 버튼을 누르고 다시 말해 줘-로!"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "마이크가 꺼져 있어서 네 목소리가 안 들려! 어른에게 켜 달라고 하거나 글로 써 줘-로!"
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            -> "인터넷이 잘 안 돼서 못 들었어! 조금 있다가 다시 말하거나 질문을 눌러 줘-로!"
            SpeechRecognizer.ERROR_NO_MATCH -> "찌릿… 내가 잘 못 들었어! 다시 한번 말해 줘-로!"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "아직 들을 준비를 하고 있어! 조금 있다가 다시 눌러 줘-로!"
            SpeechRecognizer.ERROR_SERVER -> "앗, 지금은 말을 듣기 어려워! 조금 있다가 다시 말하거나 질문을 눌러 줘-로!"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "아직 아무 말도 못 들었어! 말하고 싶을 때 버튼을 눌러 줘-로!"
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            -> "한국말을 들을 준비가 아직 안 됐어! 어른에게 인터넷을 켜 달라고 해 줘-로!"
            else -> "앗, 듣다가 문제가 생겼어! 버튼을 누르고 다시 말해 줘-로!"
        }
    }

    /**
     * sherpa-onnx 온디바이스 STT 자리표시.
     * 모델 번들·네이티브 바인딩이 붙기 전에는 실제 인식을 하지 않는다.
     */
    private class SherpaOnnxPlaceholderEngine(
        private val onError: (String) -> Unit,
    ) : Engine {
        override fun startListening() {
            onError(
                "sherpa-onnx 온디바이스 STT는 아직 자리만 있어-로. " +
                    "지금은 SpeechRecognizer(한국어) 임시 경로를 써 줘-로.",
            )
        }

        override fun stopListening() = Unit
        override fun destroy() = Unit
    }
}
