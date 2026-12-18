package com.twentyflags.poketdogam

import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * 인식 확정 후 울음소리 → (로컬 낭독 오디오 | LLM/템플릿 + TTS) 순서로 재생한다.
 *
 * 웹 우선순위와 같다. 로컬 팩·TTS만으로도 오프라인 동작하고,
 * 선택적 HTTP LLM은 Termux/`llama.cpp`가 떠 있을 때만 문장을 다듬는다.
 *
 * 연속 탭으로 오디오가 겹치지 않도록, 새 재생이 시작되면 이전 재생·콜백·TTS를 무효화한다.
 */
class RotomVoiceController(
    private val audioPlayer: LocalAudioPlayer,
    private val llmClient: LocalLlmClient,
    private val textToSpeech: TextToSpeech,
    private val isTtsReady: () -> Boolean,
    private val onStatus: (String) -> Unit,
) : AutoCloseable {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val llmExecutor = Executors.newSingleThreadExecutor()
    private val playbackGeneration = AtomicInteger(0)

    /**
     * 울음소리를 재생한 뒤 낭독(로컬 오디오 우선, 없으면 TTS)을 이어간다.
     * 이미 재생 중이면 먼저 멈춘 뒤 새 세션만 이어간다.
     */
    fun playCryThenNarration(detail: DexDetail) {
        val token = beginPlayback()
        audioPlayer.playCry(detail.pokemonId) {
            if (!isCurrent(token)) return@playCry
            mainHandler.post {
                if (!isCurrent(token)) return@post
                speakNarrationInternal(detail, token)
            }
        }
    }

    /**
     * 로컬 낭독 오디오가 있으면 재생하고, 없으면 LLM/템플릿 문장을 TTS로 읽는다.
     */
    fun speakNarration(detail: DexDetail) {
        val token = beginPlayback()
        speakNarrationInternal(detail, token)
    }

    /**
     * Cascaded STT 단답 등 임의 문장을 한국어 TTS로 읽는다.
     * 울음소리·로컬 낭독 팩은 건너뛴다.
     */
    fun speakText(text: String, utteranceId: String = "rotom-dialog") {
        val token = beginPlayback()
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            onStatus("읽을 문장이 비어 있습니다.")
            return
        }
        if (!isTtsReady()) {
            onStatus("기기 음성 엔진을 준비 중입니다.")
            return
        }
        onStatus("로토무가 답합니다.")
        mainHandler.post {
            if (!isCurrent(token)) return@post
            textToSpeech.language = Locale.KOREAN
            textToSpeech.setPitch(1.14f)
            textToSpeech.setSpeechRate(1.04f)
            textToSpeech.speak(
                trimmed,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "$utteranceId-$token",
            )
        }
    }

    private fun speakNarrationInternal(detail: DexDetail, token: Int) {
        if (!isCurrent(token)) return
        if (audioPlayer.hasLocalNarration(detail.pokemonId)) {
            onStatus("${detail.nameKo} 로컬 낭독을 재생합니다.")
            audioPlayer.playLocalNarration(detail.pokemonId) { played ->
                if (!isCurrent(token)) return@playLocalNarration
                mainHandler.post {
                    if (!isCurrent(token)) return@post
                    if (!played) {
                        speakWithTts(detail, token)
                    }
                }
            }
            return
        }
        speakWithTts(detail, token)
    }

    private fun speakWithTts(detail: DexDetail, token: Int) {
        if (!isCurrent(token)) return
        if (!isTtsReady()) {
            onStatus("기기 음성 엔진을 준비 중입니다.")
            return
        }
        onStatus("${detail.nameKo} 설명을 읽습니다.")
        llmExecutor.execute {
            if (!isCurrent(token)) return@execute
            // LLM 예외·null·빈 문자열이면 항상 템플릿으로 폴백한다.
            val text = runCatching { llmClient.narrate(detail) }
                .getOrNull()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: buildNarration(detail)
            mainHandler.post {
                if (!isCurrent(token)) return@post
                textToSpeech.language = Locale.KOREAN
                textToSpeech.setPitch(1.14f)
                textToSpeech.setSpeechRate(1.04f)
                textToSpeech.speak(
                    text,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "poketdogam-${detail.formId}-$token",
                )
            }
        }
    }

    /**
     * 재생 중인 울음소리·낭독·TTS를 모두 멈춘다.
     * 대기 중인 콜백도 무효화한다.
     */
    fun stop() {
        playbackGeneration.incrementAndGet()
        audioPlayer.stop()
        textToSpeech.stop()
    }

    override fun close() {
        stop()
        llmExecutor.shutdownNow()
    }

    private fun beginPlayback(): Int {
        val token = playbackGeneration.incrementAndGet()
        audioPlayer.stop()
        textToSpeech.stop()
        return token
    }

    private fun isCurrent(token: Int): Boolean = playbackGeneration.get() == token
}
