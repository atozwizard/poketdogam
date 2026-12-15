package com.twentyflags.poketdogam

import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.concurrent.Executors

/**
 * 인식 확정 후 울음소리 → (로컬 낭독 오디오 | LLM/템플릿 + TTS) 순서로 재생한다.
 *
 * 웹 우선순위와 같다. 로컬 팩·TTS만으로도 오프라인 동작하고,
 * 선택적 HTTP LLM은 Termux/`llama.cpp`가 떠 있을 때만 문장을 다듬는다.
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

    /**
     * 울음소리를 재생한 뒤 낭독(로컬 오디오 우선, 없으면 TTS)을 이어간다.
     */
    fun playCryThenNarration(detail: DexDetail) {
        audioPlayer.playCry(detail.pokemonId) {
            mainHandler.post { speakNarration(detail) }
        }
    }

    /**
     * 로컬 낭독 오디오가 있으면 재생하고, 없으면 LLM/템플릿 문장을 TTS로 읽는다.
     */
    fun speakNarration(detail: DexDetail) {
        if (audioPlayer.hasLocalNarration(detail.pokemonId)) {
            onStatus("${detail.nameKo} 로컬 낭독을 재생합니다.")
            audioPlayer.playLocalNarration(detail.pokemonId) { played ->
                mainHandler.post {
                    if (!played) {
                        speakWithTts(detail)
                    }
                }
            }
            return
        }
        speakWithTts(detail)
    }

    private fun speakWithTts(detail: DexDetail) {
        if (!isTtsReady()) {
            onStatus("기기 음성 엔진을 준비 중입니다.")
            return
        }
        onStatus("${detail.nameKo} 설명을 읽습니다.")
        llmExecutor.execute {
            val text = runCatching { llmClient.narrate(detail) }
                .getOrNull()
                ?: buildNarration(detail)
            mainHandler.post {
                textToSpeech.language = Locale.KOREAN
                textToSpeech.setPitch(1.14f)
                textToSpeech.setSpeechRate(1.04f)
                textToSpeech.speak(
                    text,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "poketdogam-${detail.formId}",
                )
            }
        }
    }

    fun stop() {
        audioPlayer.stop()
        textToSpeech.stop()
    }

    override fun close() {
        stop()
        llmExecutor.shutdownNow()
    }
}
