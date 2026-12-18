package com.twentyflags.poketdogam

/**
 * Cascaded STT→Agent→TTS 경로의 순수 텍스트 라우팅.
 *
 * STT가 넘겨 준 문장과 현재 상세([DexDetail])만으로 단답을 만든다.
 * 마이크·SpeechRecognizer·네트워크에 의존하지 않아 단위 테스트가 가능하다.
 */
object RotomVoiceDialogRouter {
    data class Turn(
        val heardText: String,
        val answerText: String,
        val facet: RotomShortChat.Facet,
    )

    /**
     * 인식된 한국어(또는 혼용) 문장을 로토무 단답으로 바꾼다.
     * 빈 문장이면 안전한 안내만 반환한다.
     */
    fun route(detail: DexDetail, heardText: String): Turn {
        val trimmed = heardText.trim()
        if (trimmed.isEmpty()) {
            return Turn(
                heardText = trimmed,
                answerText = "찌릿… 말이 안 들렸어-로. 다시 한 번 말해 줘-로.",
                facet = RotomShortChat.Facet.Unknown,
            )
        }
        val facet = RotomShortChat.detectFacet(trimmed)
        val answer = RotomShortChat.answer(detail, trimmed)
        return Turn(heardText = trimmed, answerText = answer, facet = facet)
    }
}
