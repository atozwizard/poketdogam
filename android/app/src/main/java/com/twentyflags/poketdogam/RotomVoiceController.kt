package com.twentyflags.poketdogam

import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
    private val cheerPicker = CheerPicker()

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
     * [moment]에 맞는 짧은 한마디를 하고, 잠깐 쉰 뒤 [then]을 부른다.
     * 한마디 도중 다른 소리를 시작하거나 멈추면 [then]을 부르지 않아 소리가 겹치지 않는다.
     */
    fun cheer(moment: CheerMoment, then: () -> Unit = {}) {
        val token = beginPlayback()
        fun rest() {
            mainHandler.postDelayed({ if (isCurrent(token)) then() }, CHEER_REST_MILLIS)
        }
        val picked = cheerPicker.pick(
            moment,
            hasClip = audioPlayer.hasLine(moment.clip),
            canSay = isTtsReady(),
            nowMillis = SystemClock.elapsedRealtime(),
        )
        when (val cheer = picked) {
            Cheer.Quiet -> then()
            is Cheer.Clip -> audioPlayer.playLine(cheer.name) { rest() }
            is Cheer.Say -> {
                val lastId = RotomTtsVoice.speak(textToSpeech, cheer.text, "rotom-cheer-$token", brightness.sessionId)
                if (lastId == null) then() else whenSpoken(lastId, token) { rest() }
            }
        }
    }

    /** 울음소리만 들려준다. 인터넷이 안 되거나 소리를 못 찾으면 알려 준다. */
    fun playCry(detail: DexDetail) {
        val token = beginPlayback()
        audioPlayer.playCry(detail.pokemonId) { played ->
            if (!played && isCurrent(token)) {
                mainHandler.post { onStatus("이 친구의 울음소리는 아직 못 구했어-로!") }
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
            onStatus("지금은 읽어 줄 말이 없어-로!")
            onFinished()
            return
        }
        if (!isTtsReady()) {
            onStatus("목소리를 가다듬고 있어! 잠깐만 기다려 줘-로!")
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
            whenSpoken(lastId, token) {
                // 말끝이 아직 들릴 때 마이크를 켜면 로토무의 목소리를 질문으로 들을 수 있어 잠깐 쉰다.
                mainHandler.postDelayed({ if (isCurrent(token)) finishSpeaking(onFinished) }, LISTEN_REST_MILLIS)
            }
        }
    }

    /** 마지막 조각 [lastId]를 다 읽거나 오류로 끝나면 [action]을 한 번 부른다. 다른 소리로 바뀌었으면 부르지 않는다. */
    private fun whenSpoken(lastId: String, token: Int, action: () -> Unit) {
        textToSpeech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finish(utteranceId)

            @Deprecated("이전 TTS 오류 콜백")
            override fun onError(utteranceId: String?) = finish(utteranceId)

            private fun finish(utteranceId: String?) {
                if (utteranceId != lastId) return
                mainHandler.post { if (isCurrent(token)) action() }
            }
        })
    }

    /** 말을 다 하면 "대답하는 중"이나 "이야기를 들려줄게" 안내를 지운다. 빈 글은 안내를 지우라는 뜻이다. */
    private fun finishSpeaking(onFinished: () -> Unit = {}) {
        onStatus("")
        onFinished()
    }

    private fun speakNarrationInternal(detail: DexDetail, token: Int) {
        if (!isCurrent(token)) return
        if (audioPlayer.hasLocalNarration(detail.pokemonId)) {
            onStatus("${detail.nameKo} 이야기를 들려줄게-로!")
            audioPlayer.playLocalNarration(detail.pokemonId) { played ->
                if (!isCurrent(token)) return@playLocalNarration
                mainHandler.post {
                    if (!isCurrent(token)) return@post
                    if (played) finishSpeaking() else speakWithTts(detail, token)
                }
            }
            return
        }
        speakWithTts(detail, token)
    }

    private fun speakWithTts(detail: DexDetail, token: Int) {
        if (!isCurrent(token)) return
        if (!isTtsReady()) {
            onStatus("목소리를 가다듬고 있어! 잠깐만 기다려 줘-로!")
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
                val lastId = RotomTtsVoice.speak(
                    textToSpeech,
                    text,
                    "poketdogam-${detail.formId}-$token",
                    brightness.sessionId,
                )
                if (lastId == null) finishSpeaking() else whenSpoken(lastId, token) { finishSpeaking() }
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

    private companion object {
        /** 한마디 뒤에 쉬는 시간. 목소리가 갑자기 바뀌는 느낌을 줄인다. */
        const val CHEER_REST_MILLIS = 600L

        /** 대답을 마치고 다시 듣기 전에 쉬는 시간. 블루투스 이어폰은 소리가 조금 늦게 끝난다. */
        const val LISTEN_REST_MILLIS = 300L
    }
}
