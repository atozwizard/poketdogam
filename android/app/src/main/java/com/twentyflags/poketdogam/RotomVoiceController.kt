package com.twentyflags.poketdogam

import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
    audioManager: AudioManager? = null,
) : AutoCloseable {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val llmExecutor = Executors.newSingleThreadExecutor()
    private val brightness = RotomTtsVoice.Brightness(audioManager)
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

    /** 울음소리만 들려준다. 인터넷이 안 되거나 소리를 못 찾으면 알려 준다. */
    fun playCry(detail: DexDetail) {
        val token = beginPlayback()
        audioPlayer.playCry(detail.pokemonId) { played ->
            if (!played && isCurrent(token)) {
                mainHandler.post { onStatus("애니 울음소리 파일이 아직 없어-로.") }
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
    fun speakText(
        text: String,
        utteranceId: String = "rotom-dialog",
        onFinished: () -> Unit = {},
    ) {
        val token = beginPlayback()
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            onStatus("읽을 말이 없어-로.")
            onFinished()
            return
        }
        if (!isTtsReady()) {
            onStatus("목소리를 준비하고 있어-로. 잠깐만!")
            onFinished()
            return
        }
        onStatus("로토무가 대답하는 중!")
        mainHandler.post {
            if (!isCurrent(token)) return@post
            val lastId = RotomTtsVoice.speak(textToSpeech, trimmed, "$utteranceId-$token", brightness.sessionId)
            if (lastId == null) {
                onFinished()
                return@post
            }
            textToSpeech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == lastId && isCurrent(token)) {
                        mainHandler.post { if (isCurrent(token)) onFinished() }
                    }
                }
                @Deprecated("이전 TTS 오류 콜백")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == lastId && isCurrent(token)) {
                        mainHandler.post { if (isCurrent(token)) onFinished() }
                    }
                }
            })
        }
    }

    private fun speakNarrationInternal(detail: DexDetail, token: Int) {
        if (!isCurrent(token)) return
        if (audioPlayer.hasLocalNarration(detail.pokemonId)) {
            onStatus("${detail.nameKo} 이야기를 들려줄게-로!")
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
            onStatus("목소리를 준비하고 있어-로. 잠깐만!")
            return
        }
        onStatus("${detail.nameKo} 이야기를 들려줄게-로!")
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
                RotomTtsVoice.speak(
                    textToSpeech,
                    text,
                    "poketdogam-${detail.formId}-$token",
                    brightness.sessionId,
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
        brightness.close()
    }

    private fun beginPlayback(): Int {
        val token = playbackGeneration.incrementAndGet()
        audioPlayer.stop()
        textToSpeech.stop()
        return token
    }

    private fun isCurrent(token: Int): Boolean = playbackGeneration.get() == token
}
