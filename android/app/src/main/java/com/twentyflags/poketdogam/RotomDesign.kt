package com.twentyflags.poketdogam

import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 로토무폰 시안의 색. 모든 화면이 이 값을 함께 쓴다. */
object RotomColors {
    val Ink = Color(0xFF14212B)
    val Shell = Color(0xFFCF3A22)
    val Coral = Color(0xFFF0573A)
    val Yellow = Color(0xFFFFD23F)
    val Cyan = Color(0xFF19C2D1)
    val Panel = Color(0xFFEAF8FA)
    val Blank = Color(0xFFD3EEF1)
    val Shadow = Color(0xFFA9D5DC)
    val Muted = Color(0xFF35606B)
    val Dash = Color(0xFF6E9CA6)
    val Track = Color(0xFFC5E3E8)
    val Leaf = Color(0xFFBDEBA0)
    val Ready = Color(0xFF8FE05A)
    val DeepTeal = Color(0xFF0B5F69)
}

/** 제목 글꼴. 시안과 같은 Jua(SIL OFL 1.1, 라이선스는 assets/licenses_jua_OFL.txt)를 쓴다. */
val TitleFont: FontFamily = FontFamily(Font(R.font.jua_regular))

/** 타입의 한국어 이름과 시안 색. */
data class TypeStyle(val label: String, val color: Color)

private val typeStyles = mapOf(
    "normal" to TypeStyle("노말", Color(0xFFD5D3C4)),
    "fire" to TypeStyle("불꽃", Color(0xFFFFA45C)),
    "water" to TypeStyle("물", Color(0xFF8CC4FF)),
    "electric" to TypeStyle("전기", Color(0xFFFFDC4A)),
    "grass" to TypeStyle("풀", Color(0xFF8FD96B)),
    "ice" to TypeStyle("얼음", Color(0xFF9DE8EC)),
    "fighting" to TypeStyle("격투", Color(0xFFF0A08C)),
    "poison" to TypeStyle("독", Color(0xFFDDA6EE)),
    "ground" to TypeStyle("땅", Color(0xFFE5C687)),
    "flying" to TypeStyle("비행", Color(0xFFB5C8FF)),
    "psychic" to TypeStyle("에스퍼", Color(0xFFFFA9C6)),
    "bug" to TypeStyle("벌레", Color(0xFFC6D94A)),
    "rock" to TypeStyle("바위", Color(0xFFD3C08A)),
    "ghost" to TypeStyle("고스트", Color(0xFFBBA9E0)),
    "dragon" to TypeStyle("드래곤", Color(0xFFA9B0FF)),
    "dark" to TypeStyle("악", Color(0xFFB9B2AE)),
    "steel" to TypeStyle("강철", Color(0xFFC3D3DD)),
    "fairy" to TypeStyle("페어리", Color(0xFFFFBDE6)),
)

fun typeStyle(raw: String?): TypeStyle = typeStyles[raw] ?: TypeStyle(raw ?: "?", Color(0xFFD5D3C4))

private val formWords = mapOf(
    "mega" to "메가", "mega-x" to "메가 X", "mega-y" to "메가 Y", "mega-z" to "메가 Z",
    "gmax" to "거다이맥스의 모습", "eternamax" to "무한다이맥스",
    "alola" to "알로라의 모습", "galar" to "가라르의 모습", "galar-standard" to "가라르의 모습",
    "hisui" to "히스이의 모습", "paldea" to "팔데아의 모습",
    "paldea-combat-breed" to "팔데아의 모습 컴뱃종",
    "paldea-blaze-breed" to "팔데아의 모습 블레이즈종",
    "paldea-aqua-breed" to "팔데아의 모습 워터종",
    "primal" to "원시회귀의 모습", "origin" to "오리진폼", "therian" to "영물폼",
    "totem" to "주인", "totem-alola" to "알로라의 모습 주인",
    "totem-disguised" to "둔갑한 모습 주인", "totem-busted" to "들킨 모습 주인",
    "rock-star" to "하드록", "belle" to "마담", "pop-star" to "아이돌", "phd" to "닥터",
    "libre" to "마스크드", "cosplay" to "옷갈아입기",
    "original-cap" to "오리지널캡", "hoenn-cap" to "호연캡", "sinnoh-cap" to "신오캡",
    "unova-cap" to "하나캡", "kalos-cap" to "칼로스캡", "alola-cap" to "알로라캡",
    "partner-cap" to "너로정했다캡", "world-cap" to "월드캡", "starter" to "파트너",
    "10" to "10%폼", "10-power-construct" to "10%폼", "50-power-construct" to "50%폼",
    "complete" to "퍼펙트폼", "ash" to "지우개굴닌자", "battle-bond" to "유대변화",
    "attack" to "어택폼", "defense" to "디펜스폼", "speed" to "스피드폼",
    "sandy" to "모래땅도롱", "trash" to "슈레도롱",
    "heat" to "히트로토무", "wash" to "워시로토무", "frost" to "프로스트로토무",
    "fan" to "스핀로토무", "mow" to "커트로토무",
    "sunny" to "태양의 모습", "rainy" to "빗방울의 모습", "snowy" to "설운의 모습",
    "west" to "서쪽바다", "east" to "동쪽바다",
    "plant" to "초목도롱", "sand" to "모래땅도롱",
    "altered" to "어나더폼", "sky" to "스카이폼",
    "land" to "랜드폼", "sky-forme" to "스카이폼",
    "incarnate" to "화신폼",
    "ordinary" to "일반폼", "resolute" to "각오의 모습",
    "aria" to "보이스폼", "pirouette" to "스텝폼",
    "shield" to "실드폼", "blade" to "블레이드폼",
    "average" to "보통 사이즈", "small" to "작은 사이즈", "large" to "큰 사이즈", "super" to "특대 사이즈",
    "baile" to "이글이글스타일", "pom-pom" to "파칙파칙스타일", "pau" to "훌라훌라스타일", "sensu" to "하늘하늘스타일",
    "midday" to "한낮의 모습", "midnight" to "한밤중의 모습", "dusk" to "황혼의 모습",
    "red-meteor" to "유성의 모습", "orange-meteor" to "유성의 모습", "yellow-meteor" to "유성의 모습",
    "green-meteor" to "유성의 모습", "blue-meteor" to "유성의 모습", "indigo-meteor" to "유성의 모습",
    "violet-meteor" to "유성의 모습",
    "red" to "빨간 꽃", "orange" to "오렌지색 꽃", "yellow" to "노란 꽃",
    "blue" to "파란 꽃", "white" to "하얀 꽃",
    "red-striped" to "적색근의 모습", "blue-striped" to "청색근의 모습", "white-striped" to "백색근의 모습",
    "solo" to "홀로 모습", "school" to "군집의 모습",
    "midnight-form" to "한밤중의 모습",
    "disguised" to "둔갑한 모습", "busted" to "들킨 모습",
    "amped" to "하이한 모습", "low-key" to "로우한 모습",
    "amped-gmax" to "하이한 모습 거다이맥스", "low-key-gmax" to "로우한 모습 거다이맥스",
    "full-belly" to "배부른 모양", "hangry" to "배고픈 모양",
    "ice" to "아이스페이스", "noice" to "나이스페이스",
    "crowned" to "왕", "shadow" to "흑마 탄 모습",
    "single-strike" to "일격의 태세", "rapid-strike" to "연격의 태세",
    "single-strike-gmax" to "일격의 태세 거다이맥스", "rapid-strike-gmax" to "연격의 태세 거다이맥스",
    "hero" to "마이티폼",
    "family-of-three" to "세 식구", "family-of-four" to "네 식구",
    "two-segment" to "두 마디", "three-segment" to "세 마디",
    "curly" to "젖힌 모습", "droopy" to "늘어진 모습", "stretchy" to "뻗은 모습",
    "curly-mega" to "메가 젖힌 모습", "droopy-mega" to "메가 늘어진 모습", "stretchy-mega" to "메가 뻗은 모습",
    "green-plumage" to "그린 페더", "blue-plumage" to "블루 페더",
    "yellow-plumage" to "옐로 페더", "white-plumage" to "화이트 페더",
    "chest" to "상자폼", "roaming" to "도보폼",
    "limited-build" to "완전형태", "sprinting-build" to "달리기 모습",
    "swimming-build" to "헤엄 모습", "gliding-build" to "활공 모습",
    "low-power-mode" to "저전력 모드", "drive-mode" to "드라이브 모드",
    "aquatic-mode" to "물 모드", "glide-mode" to "활공 모드",
    "normal" to "노말폼", "terastal" to "테라스탈폼", "stellar" to "스텔라폼",
    "teal-mask" to "벽록의가면", "wellspring-mask" to "우물의가면",
    "hearthflame-mask" to "화덕의가면", "cornerstone-mask" to "주춧돌의가면",
    "bloodmoon" to "붉은 달",
    "female" to "암컷의 모습", "male" to "수컷의 모습",
    "female-mega" to "메가 암컷", "male-mega" to "메가 수컷",
    "original" to "500년 전의 색", "original-mega" to "메가 500년 전의 색",
    "own-tempo" to "마이페이스",
    "dada" to "아빠",
    "galar-zen" to "가라르 달마모드", "zen" to "달마모드",
    "unbound" to "굴레를 벗어난 후파", "confined" to "굴레에 빠진 후파",
    "50" to "50%폼",
    "complete-forme" to "퍼펙트폼",
    "dawn" to "새벽의 날개", "ultra" to "울트라네크로즈마",
    "dusk-mane" to "황혼의 갈기", "dawn-wings" to "새벽의 날개",
    "black" to "블랙큐레무", "white-kyurem" to "화이트큐레무",
    "ice-rider" to "백마 탄 모습", "shadow-rider" to "흑마 탄 모습",
    "hero-form" to "마이티폼",
    "zero" to "나이브폼",
    "family3" to "세 식구",
    "droopy-form" to "늘어진 모습",
    "stretchy-form" to "뻗은 모습",
    "curly-form" to "젖힌 모습",
    "low-key-form" to "로우한 모습",
    "amped-form" to "하이한 모습",
    "gorging" to "통째로 삼킨 모습", "gulping" to "그대로 삼킨 모습",
    "noice-face" to "나이스페이스",
    "hangry-mode" to "배고픈 모양",
    "antique" to "골동품", "phony" to "모조품",
    "arcade" to "아케이드",
    "fan-rotom" to "스핀로토무",
    "heat-rotom" to "히트로토무",
    "wash-rotom" to "워시로토무",
    "frost-rotom" to "프로스트로토무",
    "mow-rotom" to "커트로토무",
    "sandy-cloak" to "모래땅도롱", "trash-cloak" to "슈레도롱", "plant-cloak" to "초목도롱",
    "overcast" to "포지티브",
    "sunshine" to "네거티브",
    "west-sea" to "서쪽바다", "east-sea" to "동쪽바다",
    "altered-forme" to "어나더폼", "origin-forme" to "오리진폼",
    "land-forme" to "랜드폼",
    "incarnate-forme" to "화신폼", "therian-forme" to "영물폼",
    "ordinary-form" to "일반폼", "resolute-form" to "각오의 모습",
    "aria-forme" to "보이스폼", "pirouette-forme" to "스텝폼",
    "shield-forme" to "실드폼", "blade-forme" to "블레이드폼",
    "baile-style" to "이글이글스타일",
    "pom-pom-style" to "파칙파칙스타일",
    "pau-style" to "훌라훌라스타일",
    "sensu-style" to "하늘하늘스타일",
    "midday-form" to "한낮의 모습",
    "meteor" to "유성의 모습",
    "red-core" to "빨간색 코어", "orange-core" to "주황색 코어", "yellow-core" to "노란색 코어",
    "green-core" to "초록색 코어", "blue-core" to "옥색 코어", "indigo-core" to "파란색 코어",
    "violet-core" to "보라색 코어",
    "red-flower" to "빨간 꽃",
    "blue-flower" to "파란 꽃",
    "orange-flower" to "오렌지색 꽃",
    "white-flower" to "하얀 꽃",
    "yellow-flower" to "노란 꽃",
    "eternal-flower" to "영원의 꽃",
    "eternal" to "영원의 꽃",
    "10-forme" to "10%폼",
    "complete-zygarde" to "퍼펙트폼",
    "ash-greninja" to "지우개굴닌자",
    "partner" to "파트너",
    "rock-star-pikachu" to "하드록",
    "belle-pikachu" to "마담",
    "pop-star-pikachu" to "아이돌",
    "phd-pikachu" to "닥터",
    "libre-pikachu" to "마스크드",
    "cosplay-pikachu" to "옷갈아입기",
    "original-cap-pikachu" to "오리지널캡",
    "hoenn-cap-pikachu" to "호연캡",
    "sinnoh-cap-pikachu" to "신오캡",
    "unova-cap-pikachu" to "하나캡",
    "kalos-cap-pikachu" to "칼로스캡",
    "alola-cap-pikachu" to "알로라캡",
    "partner-cap-pikachu" to "너로정했다캡",
    "world-cap-pikachu" to "월드캡",
    "gigantamax" to "거다이맥스의 모습",
    "gmax-form" to "거다이맥스의 모습",
    "mega-form" to "메가",
    "alolan" to "알로라의 모습",
    "galarian" to "가라르의 모습",
    "hisuian" to "히스이의 모습",
    "paldean" to "팔데아의 모습",
    "totem-form" to "주인",
    "primal-reversion" to "원시회귀의 모습",
    "blue-striped-form" to "청색근의 모습",
    "red-striped-form" to "적색근의 모습",
    "white-striped-form" to "백색근의 모습",
    "school-form" to "군집의 모습",
    "solo-form" to "홀로 모습",
    "disguised-form" to "둔갑한 모습",
    "busted-form" to "들킨 모습",
    "ice-face" to "아이스페이스",
    "noice-form" to "나이스페이스",
    "crowned-sword" to "검왕",
    "crowned-shield" to "방패왕",
    "ice-rider-form" to "백마 탄 모습",
    "shadow-rider-form" to "흑마 탄 모습",
    "rapid-strike-style" to "연격의 태세",
    "single-strike-style" to "일격의 태세",
    "hero-palafin" to "마이티폼",
    "family-of-3" to "세 식구",
    "three-segment-form" to "세 마디",
    "two-segment-form" to "두 마디",
    "chest-form" to "상자폼",
    "roaming-form" to "도보폼",
    "terastal-form" to "테라스탈폼",
    "stellar-form" to "스텔라폼",
    "blood-moon" to "붉은 달",
    "teal" to "벽록의가면",
    "wellspring" to "우물의가면",
    "hearthflame" to "화덕의가면",
    "cornerstone" to "주춧돌의가면",
    "own-tempo-form" to "마이페이스",
    "original-color" to "500년 전의 색",
    "family-of-four-form" to "네 식구",
    "green" to "초록색 코어",
    "indigo" to "파란색 코어",
    "violet" to "보라색 코어",
    "red-striped-basculin" to "적색근의 모습",
    "blue-striped-basculin" to "청색근의 모습",
    "white-striped-basculin" to "백색근의 모습",
)

/**
 * 폼 이름을 화면용 한국어로 바꾼다.
 * 기본 모습이면 빈 문자열이다. 종마다 뜻이 다른 이름은 번호로 가른다.
 */
fun formLabel(formName: String, pokemonId: Int = 0, nameKo: String = ""): String {
    if (formName == "base") return ""
    when (formName) {
        "crowned" -> return if (pokemonId == 889) "방패왕" else "검왕"
        "dusk" -> return if (pokemonId == 800) "황혼의 갈기" else "황혼의 모습"
        "ice" -> return if (pokemonId == 898) "백마 탄 모습" else "아이스페이스"
        "white" -> return if (pokemonId == 646) "화이트큐레무" else "하얀 꽃"
        "mega" -> return if (nameKo.isBlank()) "메가" else "메가$nameKo"
        "mega-x" -> return if (nameKo.isBlank()) "메가 X" else "메가${nameKo}X"
        "mega-y" -> return if (nameKo.isBlank()) "메가 Y" else "메가${nameKo}Y"
        "mega-z" -> return if (nameKo.isBlank()) "메가 Z" else "메가${nameKo}Z"
    }
    return formWords[formName] ?: formName.replace('-', ' ')
}

/** 기본 모습과 다른 타입·키·몸무게·종족값을 한 줄로 적는다. 같으면 옷차림만 다른 모습이라고 적는다. */
fun formDifference(form: FormSummary, base: FormSummary?): String {
    if (base == null || form.formName == "base") {
        return bodyLine(form)
    }
    val parts = buildList {
        if (form.types != base.types) add(form.types.joinToString("·") { typeStyle(it).label })
        if (form.heightM != null && form.heightM != base.heightM) add(heightText(form))
        val weight = weightText(form)
        if (weight != null && weight != weightText(base)) add(weight)
        if (form.stats.isNotEmpty() && base.stats.isNotEmpty() && form.stats != base.stats) {
            add("종족값이 기본 모습과 다르다")
        }
    }
    return if (parts.isEmpty()) "타입과 키, 몸무게는 기본 모습과 같다" else parts.joinToString(" · ")
}

/** 거다이맥스는 공식 도감이 키를 21.0m~처럼 적는다. 그 모습만 물결표를 붙인다. */
fun heightText(form: FormSummary): String? {
    val height = form.heightM ?: return null
    val suffix = if (form.formName == "gmax" || form.formName == "eternamax") "m~" else "m"
    return "키 ${trimMeter(height)}$suffix"
}

/**
 * 거다이맥스 몸무게는 공식 한국 도감이 ???.?kg로 적는다.
 * 도감 DB의 1000kg는 게임 자료의 빈칸 값이므로 화면에 그대로 쓰지 않는다.
 */
fun weightText(form: FormSummary): String? {
    if (form.formName == "gmax" || form.formName == "eternamax") return "몸무게 ???.?kg"
    val weight = form.weightKg ?: return null
    return "몸무게 ${trimMeter(weight)}kg"
}

/** 피카츄처럼 사용자가 지역 모습을 기대할 수 있는 종에 게임 사실을 짧게 적는다. */
fun speciesFormNote(pokemonId: Int): String? = when (pokemonId) {
    25 -> "게임에서 알로라 지방의 모습은 피카츄가 아니라 라이츄에 있다. 피카츄에는 알로라캡처럼 모자를 쓴 모습이 있다."
    else -> null
}

private fun bodyLine(form: FormSummary): String {
    val parts = buildList {
        if (form.types.isNotEmpty()) add(form.types.joinToString("·") { typeStyle(it).label })
        heightText(form)?.let(::add)
        weightText(form)?.let(::add)
    }
    return parts.joinToString(" · ")
}

private fun trimMeter(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

/** 24×24 좌표의 선 그림. */
object RotomIcons {
    const val CAMERA = "M4 8h4l2-3h4l2 3h4v11H4z M15.5 13a3.5 3.5 0 1 1-7 0a3.5 3.5 0 1 1 7 0"
    const val SEARCH = "M16.5 10.5a6 6 0 1 1-12 0a6 6 0 1 1 12 0 M15 15l5 5"
    const val DEX = "M4 4h7v7H4z M13 4h7v7h-7z M4 13h7v7H4z M13 13h7v7h-7z"
    const val ALBUM = "M4 5h16v14H4z M5 17l5-5 4 4 2-2 4 4"
    const val SOUND = "M4 10v4h4l5 4V6L8 10z M16 9q2 3 0 6 M19 7q3 5 0 10"
    const val CHAT = "M4 5h16v11H11l-5 4v-4H4z"
    const val CHECK = "M4 12l6 6L20 6"
    const val BACK = "M15 5l-7 7 7 7"
    const val BOLT = "M14 1L4 14h7l-2 9L20 9h-7z"
    const val HEART = "M12 21C-4 10 5 0 12 7C19 0 28 10 12 21Z"
}

private fun parse(data: String): Path = PathParser().parsePathString(data).toPath()

@Composable
fun LineIcon(data: String, tint: Color, size: Dp = 24.dp) {
    Canvas(Modifier.size(size)) {
        scale(this.size.minDimension / 24f, Offset.Zero) {
            drawPath(parse(data), tint, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun FilledIcon(data: String, fill: Color, size: Dp, modifier: Modifier = Modifier, stroke: Float = 1.8f) {
    Canvas(modifier.size(size)) {
        scale(this.size.minDimension / 24f, Offset.Zero) {
            val path = parse(data)
            drawPath(path, fill)
            drawPath(path, RotomColors.Ink, style = Stroke(stroke, join = StrokeJoin.Round))
        }
    }
}

/**
 * 타입을 나타내는 단순한 그림(96×96 좌표). 공식 그림을 앱에 넣지 않으려고 직접 그린 모양이다.
 * [shadow]를 주면 한 가지 색의 그림자로 그린다.
 */
@Composable
fun TypeSymbol(type: String?, size: Dp, shadow: Color? = null) {
    val label = typeStyle(type).label
    Canvas(Modifier.size(size).semantics { contentDescription = "$label 타입 그림" }) {
        scale(this.size.minDimension / 96f, Offset.Zero) {
            val shape = parse(typeShapes[type] ?: typeShapes.getValue("normal"))
            drawPath(shape, shadow ?: deepTypeColor(type))
            if (shadow == null) {
                drawPath(shape, RotomColors.Ink, style = Stroke(3f, join = StrokeJoin.Round))
                typeLines[type]?.let {
                    drawPath(parse(it), RotomColors.Ink, style = Stroke(4f, cap = StrokeCap.Round))
                }
            }
        }
    }
}

private const val DROP = "M48 8C62 30 78 44 78 62A30 28 0 1 1 18 62C18 44 34 30 48 8Z"
private const val STAR = "M48 8L59 36L89 38L66 57L74 87L48 70L22 87L30 57L7 38L37 36Z"
private val typeShapes = mapOf(
    "grass" to "M50 88C10 70 12 28 58 8C86 36 84 72 50 88Z",
    "fire" to "M50 90C20 88 12 64 28 42C32 54 38 54 38 46C36 26 48 14 58 6C56 26 82 38 80 62C79 80 66 90 50 90Z",
    "water" to DROP,
    "electric" to "M58 4L18 54H44L36 92L80 36H52Z",
    "ice" to "M48 6L84 27V69L48 90L12 69V27Z",
    "poison" to "M20 56a16 16 0 1 1 8-30a22 22 0 0 1 42 4a16 16 0 0 1 4 30l-6 14l6 12l-14-6l-10 10l-8-12l-14 6l2-14Z",
    "flying" to "M8 60C24 24 56 14 90 16C84 26 78 30 70 33C76 34 80 34 84 34C76 46 66 50 56 50C60 53 64 54 68 54C56 72 30 76 8 60Z",
    "bug" to "M48 18C72 18 82 40 78 60C74 80 60 88 48 88C36 88 22 80 18 60C14 40 24 18 48 18Z",
    "rock" to "M20 80L8 52L28 22L62 12L86 40L82 74L56 88Z",
    "ground" to "M6 82L34 26L50 50L62 34L90 82Z",
    "psychic" to "M4 48C20 22 76 22 92 48C76 74 20 74 4 48Z",
    "ghost" to "M18 88V44A30 34 0 0 1 78 44V88L66 78L57 88L48 78L39 88L30 78Z",
    "dragon" to "M14 84L22 34L10 14L38 28L48 8L58 28L86 14L74 34L82 84L48 66Z",
    "dark" to "M66 10A40 40 0 1 0 86 66A34 34 0 0 1 66 10Z",
    "steel" to "M34 8H62L88 34V62L62 88H34L8 62V34Z",
    "fairy" to STAR,
    "fighting" to "M20 40Q20 24 34 26Q38 16 48 22Q58 14 64 26Q78 24 78 40V62Q78 84 54 86H42Q20 84 20 62Z",
    "normal" to "M48 12A36 36 0 1 1 47.9 12Z",
)
private val typeLines = mapOf(
    "grass" to "M50 88C48 62 52 40 58 8M50 66L30 52M51 50L69 40",
    "bug" to "M48 20V86M36 20L28 6M60 20L68 6M32 48H33M64 48H65M34 66H35M62 66H63",
    "ice" to "M48 24V72M28 36L68 60M68 36L28 60",
    "psychic" to "M48 36A12 12 0 1 1 47.9 36Z",
    "ghost" to "M37 44V52M59 44V52",
    "steel" to "M48 34A14 14 0 1 1 47.9 34Z",
    "fighting" to "M36 42V26M50 42V22M64 42V28",
    "normal" to "M48 34A14 14 0 1 1 47.9 34Z",
    "rock" to "M28 22L44 46L82 74M44 46L20 80",
)

/** 그림에 쓰는 조금 더 진한 타입 색. */
private fun deepTypeColor(type: String?): Color {
    val base = typeStyle(type).color
    return Color(base.red * 0.82f, base.green * 0.82f, base.blue * 0.82f)
}

/** 상황에 맞는 로토무 표정. */
enum class RotomMood(val description: String) {
    Focus("집중한 로토무"),
    Wow("깜짝 놀란 로토무"),
    Happy("활짝 웃는 로토무"),
}

private const val FACE_BOX =
    "M42 31H78A12 12 0 0 1 90 43V81A12 12 0 0 1 78 93H42A12 12 0 0 1 30 81V43A12 12 0 0 1 42 31Z"

/** 시안의 로토무 얼굴(120×112 좌표). 모두 코드로 그린다. */
@Composable
fun RotomFace(mood: RotomMood, modifier: Modifier = Modifier) {
    Canvas(modifier.semantics { contentDescription = mood.description }) {
        scale(size.width / 120f, Offset.Zero) { drawRotom(mood) }
    }
}

private fun DrawScope.drawRotom(mood: RotomMood) {
    val ink = RotomColors.Ink
    val up = mood != RotomMood.Focus
    val arm = if (up) {
        listOf(32 to 68, 14 to 62, 19 to 55, -2 to 30, 28 to 45, 22 to 52, 32 to 56)
    } else {
        listOf(32 to 52, 13 to 60, 20 to 67, -2 to 90, 29 to 76, 21 to 69, 32 to 66)
    }
    listOf(false, true).forEach { mirrored ->
        val path = Path().apply {
            arm.forEachIndexed { index, (x, y) ->
                val px = (if (mirrored) 120 - x else x).toFloat()
                if (index == 0) moveTo(px, y.toFloat()) else lineTo(px, y.toFloat())
            }
            close()
        }
        drawPath(path, Color(0xFFB8F4F8))
        drawPath(path, ink, style = Stroke(2.5f, join = StrokeJoin.Round))
    }
    rotate(-4f, Offset(60f, 60f)) {
        val glow = Color(0xFF8FEAF1)
        val parts = listOf(
            parse("M51 36L56 16L66 19L76 1L74 25L65 22L66 36Z"),
            parse("M52 90L68 90L59 111Z"),
            parse(FACE_BOX),
        )
        parts.forEach { drawPath(it, glow, style = Stroke(10f, join = StrokeJoin.Round)) }
        parts.forEach {
            drawPath(it, Color(0xFFF47B50))
            drawPath(it, ink, style = Stroke(3f, join = StrokeJoin.Round))
        }
        drawCircle(Color(0xFFB9472B), 24f, Offset(60f, 66f), style = Stroke(1.6f))
        drawCircle(Color(0xFF3F6FB5), 3.6f, Offset(82f, 39f))
        drawCircle(ink, 3.6f, Offset(82f, 39f), style = Stroke(1.6f))
        drawEye(46f, -12f, mood)
        drawEye(74f, 12f, mood)
        when (mood) {
            RotomMood.Focus -> {
                drawLine(ink, Offset(41f, 42f), Offset(55f, 46f), 3.5f, StrokeCap.Round)
                drawLine(ink, Offset(65f, 46f), Offset(76f, 43f), 3.5f, StrokeCap.Round)
                drawPath(parse("M53 77Q60 82 67 77"), Color.White, style = Stroke(4f, cap = StrokeCap.Round))
            }
            RotomMood.Wow -> {
                drawOval(Color.White, Offset(54.5f, 72.5f), Size(11f, 15f))
                drawOval(ink, Offset(54.5f, 72.5f), Size(11f, 15f), style = Stroke(2f))
            }
            RotomMood.Happy -> {
                val mouth = parse("M45 74Q60 80 75 74Q71 89 60 89Q49 89 45 74Z")
                drawPath(mouth, Color.White)
                drawPath(mouth, ink, style = Stroke(2f, join = StrokeJoin.Round))
            }
        }
    }
}

private fun DrawScope.drawEye(x: Float, tilt: Float, mood: RotomMood) {
    val grow = when (mood) {
        RotomMood.Focus -> 1f
        RotomMood.Wow -> 1.13f
        RotomMood.Happy -> 1.03f
    }
    val rx = 9f * grow
    val ry = (if (mood == RotomMood.Focus) 11f else 13f) * grow
    rotate(tilt, Offset(x, 57f)) {
        val topLeft = Offset(x - rx, 57f - ry)
        val oval = Size(rx * 2, ry * 2)
        drawOval(Color.White, topLeft, oval)
        drawOval(RotomColors.Ink, topLeft, oval, style = Stroke(2f))
        drawOval(Color(0xFF25A9B4), Offset(x - rx * .6f, 57f - ry * .74f), Size(rx * 1.2f, ry * 1.48f))
        val shine = Path().apply {
            moveTo(x - 1.5f, 57f - ry * .72f)
            lineTo(x + 3f, 57f - ry * .6f)
            lineTo(x + 1f, 57f + ry * .7f)
            lineTo(x - 3.5f, 57f + ry * .55f)
            close()
        }
        drawPath(shine, Color(0xFFC9F8FA))
    }
}

/** 시안의 제목 글씨. */
@Composable
fun TitleText(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = RotomColors.Ink,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text,
        modifier = modifier,
        color = color,
        fontFamily = TitleFont,
        fontWeight = FontWeight.Black,
        fontSize = size,
        lineHeight = size * 1.2f,
        textAlign = align,
        maxLines = maxLines,
    )
}

@Composable
fun BodyText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 14.sp,
    color: Color = RotomColors.Ink,
    bold: Boolean = false,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text,
        modifier = modifier,
        color = color,
        fontSize = size,
        lineHeight = size * 1.4f,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = align,
        maxLines = maxLines,
    )
}

@Composable
fun TypeChip(type: String, suffix: String = "") {
    val style = typeStyle(type)
    BodyText(
        style.label + suffix,
        bold = true,
        modifier = Modifier
            .background(style.color, RoundedCornerShape(14.dp))
            .padding(horizontal = 11.dp, vertical = 4.dp),
    )
}

/** 화면에서 가장 중요한 행동 하나에 쓰는 빨간 버튼. */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (enabled) RotomColors.Shell else RotomColors.Muted)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { TitleText(text, 21.sp, color = Color.White, align = TextAlign.Center) }
}

/** 테두리가 있는 보조 버튼. [selected]이면 노란색으로 채운다. */
@Composable
fun OutlineButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: String? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) RotomColors.Yellow else Color.White)
            .border(2.dp, RotomColors.Ink, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) LineIcon(icon, RotomColors.Ink, 22.dp)
        BodyText(text, size = 15.sp, bold = true, align = TextAlign.Center)
    }
}

/** 어른용 기능을 여는 데 필요한 누르고 있는 시간. 아이가 실수로 열지 않게 한다. */
const val HOLD_TO_OPEN_MS = 3_000

/**
 * [HOLD_TO_OPEN_MS] 동안 누르고 있어야 [onHeld]가 실행되는 버튼.
 * 누르는 동안 노란색이 왼쪽부터 차오르고, 중간에 손을 떼면 처음으로 돌아간다.
 * 화면 읽기 기능을 쓰는 사람은 길게 누르기 동작으로 열 수 있다.
 */
@Composable
fun HoldButton(text: String, modifier: Modifier = Modifier, onHeld: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val latestOnHeld by rememberUpdatedState(onHeld)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(Color.White)
            .drawBehind { drawRect(RotomColors.Yellow, size = Size(size.width * progress.value, size.height)) }
            .border(2.dp, RotomColors.Ink, shape)
            .semantics {
                role = Role.Button
                onLongClick("열기") {
                    latestOnHeld()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val filling = scope.launch {
                        progress.snapTo(0f)
                        progress.animateTo(1f, tween(HOLD_TO_OPEN_MS, easing = LinearEasing))
                        latestOnHeld()
                    }
                    waitForUpOrCancellation()
                    filling.cancel()
                    scope.launch { progress.snapTo(0f) }
                }
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BodyText(text, size = 15.sp, bold = true, align = TextAlign.Center)
    }
}

fun Modifier.dashedBorder(color: Color, radius: Dp): Modifier = drawBehind {
    val width = 2.dp.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
    )
}

/** 화면 위쪽의 로토무와 말풍선. 로토무를 누르면 메뉴가 열린다. */
@Composable
fun RotomHeader(mood: RotomMood, title: String, body: String, onRotomClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(end = 10.dp, top = 6.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RotomFace(
            mood,
            Modifier
                .size(width = 116.dp, height = 108.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "로토무 메뉴 열기",
                    role = Role.Button,
                    onClick = onRotomClick,
                ),
        )
        Column(
            Modifier
                .weight(1f)
                .background(Color.White, RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            TitleText(title, 19.sp)
            // 줄이 바뀔 때 말끝 "-로"가 둘로 갈라지지 않게, 화면에서만 줄바꿈 없는 붙임표(U+2011)로 바꿔 보여 준다.
            BodyText(body.replace("-로", "\u2011로"))
        }
    }
}

@Composable
fun RowScope.NavItem(label: String, icon: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tint = if (selected) RotomColors.Ink else Color.White
    Column(
        modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) RotomColors.Yellow else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LineIcon(icon, tint)
        BodyText(label, size = 13.sp, color = tint, bold = true)
    }
}
