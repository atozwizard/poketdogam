package com.twentyflags.poketdogam

import kotlin.random.Random

/**
 * 로토무가 신나서 한마디 하는 때와 그때 쓸 말.
 *
 * [clip]은 `data/local_audio/lines/`에 있는 소리 파일 이름이다. 공개 저장소에는 올리지 않는다.
 * [lines]는 소리 파일을 고르지 않았거나 파일이 없을 때 내장 음성으로 읽는 짧은 말이다.
 * [clipChance]와 [sayChance]의 나머지는 아무 말도 하지 않는 비율이다. 매번 같은 말이 나오면 질리므로 섞는다.
 * [quietMillis]는 다른 한마디를 한 뒤 이만큼 지나야 말한다는 뜻이다. 0이면 기다리지 않는다.
 */
enum class CheerMoment(
    val clip: String,
    val lines: List<String>,
    val clipChance: Double,
    val sayChance: Double,
    val quietMillis: Long = 0,
) {
    /** 앱을 새로 열었을 때. */
    Greet("greet", listOf("안녕! 오늘은 누구를 만날까-로?", "찌릿! 오늘도 같이 찾아보자-로!"), 0.5, 0.3),

    /** 사진을 찍어 포켓몬을 찾았을 때. */
    Found("found", listOf("찌릿! 누군지 알아냈어-로!", "우아, 드디어 만났어-로!"), 0.4, 0.3),

    /** 도감에 등록했을 때. */
    Register("register", listOf("좋았어! 도감에 잘 적어 뒀어-로!", "성공이야! 정말 잘했어-로!"), 0.5, 0.5),

    /** 찍은 사진에서 포켓몬을 알아보지 못했을 때. */
    Miss("miss", listOf("앗, 누군지 잘 모르겠어-로!", "음, 다시 한번 찍어 볼까-로?"), 0.5, 0.3),

    /** 도감이나 검색을 보다가 촬영 화면으로 나설 때. 자주 여는 화면이라 가끔만 말하고, 인사 직후에는 말하지 않는다. */
    Depart("depart", listOf("좋아, 찾으러 가자-로!"), 0.2, 0.1, quietMillis = 60_000),
}

/** 이번에 할 일. */
sealed interface Cheer {
    /** 준비된 소리 파일을 그대로 재생한다. */
    data class Clip(val name: String) : Cheer

    /** 내장 음성으로 짧은 말을 읽는다. */
    data class Say(val text: String) : Cheer

    /** 아무 말도 하지 않는다. */
    data object Quiet : Cheer
}

/** 한마디를 고른다. 같은 때에 바로 앞과 똑같은 말은 고르지 않는다. */
class CheerPicker(private val random: Random = Random.Default) {
    private val last = mutableMapOf<CheerMoment, Cheer>()
    private var lastSpokenAt: Long? = null

    /**
     * 입력: [hasClip]은 소리 파일이 있는지, [canSay]는 내장 음성이 준비됐는지, [nowMillis]는 휴대폰을 켠 뒤 흐른 시간.
     * 출력: 이번에 할 한마디. 고를 말이 없으면 [Cheer.Quiet].
     */
    fun pick(moment: CheerMoment, hasClip: Boolean, canSay: Boolean, nowMillis: Long): Cheer {
        lastSpokenAt?.let { if (nowMillis - it < moment.quietMillis) return Cheer.Quiet }
        val roll = random.nextDouble()
        if (roll >= moment.clipChance + moment.sayChance) return Cheer.Quiet
        val clip = Cheer.Clip(moment.clip).takeIf { hasClip && it != last[moment] }
        val says = if (canSay) moment.lines.map(Cheer::Say).filter { it != last[moment] } else emptyList()
        val wantsClip = roll < moment.clipChance
        val picked = when {
            clip != null && (wantsClip || says.isEmpty()) -> clip
            says.isNotEmpty() -> says[random.nextInt(says.size)]
            else -> Cheer.Quiet
        }
        last[moment] = picked
        if (picked != Cheer.Quiet) lastSpokenAt = nowMillis
        return picked
    }
}
