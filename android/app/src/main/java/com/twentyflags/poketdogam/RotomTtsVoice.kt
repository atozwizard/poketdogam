package com.twentyflags.poketdogam

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.util.Log
import java.util.Locale

/**
 * 로토무 TTS 음색을 고른다.
 *
 * 공식 성우 음색을 복제하지 않는다. 기기에 있는 한국어 남성 목소리를 고르고,
 * 음높이와 빠르기를 기본값보다 조금만 올려 어른보다 어린 소리로 읽는다.
 * 2026-12-24에 사용자가 여러 번 들어 보고 음높이 1.38, 빠르기 1.14, 높은 소리 보강 3dB로 정했다.
 */
object RotomTtsVoice {
    /** 문장과 말끝의 음높이. 1.0이 Android 기본 높이다. 1.38은 남성 목소리를 소년에 가깝게 올린 값이다. */
    const val PITCH = 1.38f

    /** 문장과 말끝의 빠르기. 1.0이 Android 기본 빠르기다. */
    const val SPEECH_RATE = 1.14f

    /** 화면의 «-로»를 읽을 때 쓰는 짧은 말끝. 사용자가 «로토오오»가 아니라 «로토»를 골랐다. */
    const val ENDING = "로토"

    private val ENDING_MARK = Regex("""\s*-로(?=[\s.!?~…]|$)[.!?~…]*\s*""")

    /** 한 번에 읽을 조각. [ending]이면 말끝 «로토»다. */
    data class Piece(val text: String, val ending: Boolean)

    /**
     * 화면 글의 «-로»를 짧은 «로토»로 바꾸고, 조각을 나눈다.
     * 말끝도 문장과 같은 음높이로 읽는다.
     */
    fun pieces(text: String): List<Piece> = buildList {
        var from = 0
        ENDING_MARK.findAll(text).forEach { match ->
            text.substring(from, match.range.first).trim().takeIf(String::isNotEmpty)?.let { add(Piece(it, false)) }
            add(Piece(ENDING, true))
            from = match.range.last + 1
        }
        text.substring(from).trim().takeIf(String::isNotEmpty)?.let { add(Piece(it, false)) }
    }

    /** 앞서 읽던 말을 멈추고 [text]를 로토무 목소리로 읽는다. [sessionId]는 [Brightness]와 같은 값을 쓴다. */
    fun speak(tts: TextToSpeech, text: String, utteranceId: String, sessionId: Int): String? {
        apply(tts)
        val spoken = pieces(text)
        if (spoken.isEmpty()) return null
        val options = Bundle().apply {
            if (sessionId > 0) putInt(TextToSpeech.Engine.KEY_PARAM_SESSION_ID, sessionId)
        }
        spoken.forEachIndexed { index, piece ->
            tts.setPitch(PITCH)
            tts.setSpeechRate(SPEECH_RATE)
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts.speak(piece.text, mode, options, "$utteranceId-$index")
        }
        return "$utteranceId-${spoken.lastIndex}"
    }

    /** 밝은 소리를 내려고 2kHz 위의 높은 소리만 키우는 정도(1/100 dB). 300은 3dB다. */
    private const val BRIGHTNESS_MILLIBEL: Short = 300
    private const val BRIGHT_FROM_MILLIHERTZ = 2_000_000

    /**
     * 로토무 목소리에만 높은 소리를 조금 보태 밝게 들리게 하는 장치.
     * 이 기능을 지원하지 않는 휴대폰에서는 보정 없이 원래 소리로 읽는다.
     */
    class Brightness(audioManager: android.media.AudioManager?) : AutoCloseable {
        val sessionId: Int = audioManager?.generateAudioSessionId()?.takeIf { it > 0 } ?: 0
        private val equalizer: android.media.audiofx.Equalizer? = if (sessionId == 0) null else runCatching {
            android.media.audiofx.Equalizer(0, sessionId).apply {
                val highest = bandLevelRange[1]
                for (band in 0 until numberOfBands) {
                    if (getCenterFreq(band.toShort()) >= BRIGHT_FROM_MILLIHERTZ) {
                        setBandLevel(band.toShort(), minOf(BRIGHTNESS_MILLIBEL, highest))
                    }
                }
                enabled = true
            }
        }.getOrNull()

        override fun close() {
            equalizer?.release()
        }
    }

    /**
     * TTS 엔진에 한국어 남성 목소리와 조금 높인 피치·속도를 적용한다.
     * 남성 목소리가 없으면 다른 한국어 목소리를 고른다.
     */
    fun apply(tts: TextToSpeech) {
        tts.language = Locale.KOREAN
        tts.setPitch(PITCH)
        tts.setSpeechRate(SPEECH_RATE)
        val chosen = pickVoice(tts.voices.orEmpty())
        if (chosen != null) {
            tts.voice = chosen
        }
        Log.i(TAG, "voice=${chosen?.name ?: "default"} pitch=$PITCH rate=$SPEECH_RATE")
    }

    /**
     * 후보 목소리 중 로토무용 한국어 목소리를 고른다.
     * 입력: 엔진이 알려 준 Voice 목록. 출력: 선택된 Voice 또는 null.
     */
    fun pickVoice(voices: Collection<Voice>): Voice? {
        val ranked = voices
            .map { voice ->
                voice to score(
                    voice.name,
                    voice.locale,
                    voice.isNetworkConnectionRequired,
                    voice.features.orEmpty(),
                )
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
        return ranked.firstOrNull()?.first
    }

    /**
     * 목소리 이름·로케일·성별로 점수를 매긴다. 테스트에서 이름만으로도 호출한다.
     * 한국어가 아니면 0. 남성 표지와 Google 남성 이름은 가점, 여성 표지와 Google 여성 이름은 감점.
     */
    fun score(
        name: String,
        locale: Locale,
        networkRequired: Boolean,
        features: Collection<String> = emptyList(),
    ): Int {
        val lang = locale.language.lowercase(Locale.ROOT)
        if (lang != "ko" && lang != "kor") return 0
        val token = name.lowercase(Locale.ROOT)
        var score = 10
        if (locale.country.equals("KR", ignoreCase = true)) score += 4
        if (!networkRequired) score += 3
        val featureTokens = features.map { it.lowercase(Locale.ROOT) }
        val maleHint = MALE_MARKERS.any { token.contains(it) } || featureTokens.any { it == "gender=male" }
        val femaleHint = FEMALE_MARKERS.any { token.contains(it) } || featureTokens.any { it == "gender=female" }
        // "female" 안에 "male" 글자가 들어 있으므로 여성 표지를 먼저 본다.
        when {
            femaleHint -> score -= 10
            maleHint -> score += 25
            FEMALE_GOOGLE_IDS.any { token.contains(it) } -> score -= 10
            MALE_GOOGLE_IDS.any { token.contains(it) } -> score += 25
        }
        // 같은 남성 목소리면 공개 샘플에서 male_1로 적힌 koc를 조금 더 앞에 둔다.
        if (token.contains("x-koc")) score += 5
        return score
    }

    private val FEMALE_MARKERS = listOf(
        "female", "woman", "girl", "여성", "#female", "-female", "_female",
    )
    private val MALE_MARKERS = listOf(
        "male", "man", "boy", "남성", "#male", "-male", "_male",
    )

    /** Google 한국어 이름. 공개 목록은 koc·kod를 남성, ism·kob를 여성으로 적는다. */
    private val MALE_GOOGLE_IDS = listOf("x-koc", "x-kod")
    private val FEMALE_GOOGLE_IDS = listOf("x-ism", "x-kob")
    private const val TAG = "RotomTtsVoice"
}
