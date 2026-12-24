package com.twentyflags.poketdogam

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 도감 칸에 필요한 최소 정보. */
data class SpeciesSummary(val pokemonId: Int, val formId: String, val nameKo: String, val type: String)

fun dexNumber(pokemonId: Int): String = pokemonId.toString().padStart(4, '0')

fun koreanDate(takenAt: Long): String {
    val date = Instant.ofEpochMilli(takenAt).atZone(ZoneId.systemDefault()).toLocalDate()
    return "${date.monthValue}월 ${date.dayOfMonth}일"
}

/** 받침에 맞는 목적격 조사를 붙인다. */
fun withObjectParticle(name: String): String {
    val last = name.lastOrNull() ?: return name
    val hasFinal = last in '가'..'힣' && (last.code - '가'.code) % 28 != 0
    return name + if (hasFinal) "을" else "를"
}

/** 작은 도감 사진을 다시 읽지 않도록 메모리에 잠시 둔다. */
private val photoCache = object : LruCache<String, Bitmap>(24 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
}

/** 저장된 사진을 IO 스레드에서 읽어 보여 준다. 읽는 동안에는 빈 배경이 보인다. */
@Composable
fun PhotoImage(file: File, description: String, maxEdge: Int, modifier: Modifier = Modifier) {
    val key = "${file.path}:${file.lastModified()}:$maxEdge"
    val image by produceState<ImageBitmap?>(photoCache.get(key)?.asImageBitmap(), key) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching { PhotoFiles.decodeUpright(file, maxEdge) }.getOrNull()
            }?.also { photoCache.put(key, it) }?.asImageBitmap()
        }
    }
    Box(modifier.background(Color(0xFF2B4350))) {
        image?.let {
            Image(it, description, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/**
 * 사진이 없을 때 보이는 그림. 인터넷이 되면 도감 그림을 불러오고, 안 되면 타입 그림을 보인다.
 * 공식 그림은 앱에 저장하지 않는다.
 */
@Composable
fun DexPicture(pokemonId: Int, nameKo: String, type: String?, size: Dp, formName: String = "base") {
    val remote by produceState<ImageBitmap?>(null, pokemonId, formName) {
        value = withContext(Dispatchers.IO) { OfficialArtwork.downloadBitmap(pokemonId, formName) }?.asImageBitmap()
    }
    val loaded = remote
    if (loaded != null) {
        Image(
            loaded,
            "$nameKo 도감 그림",
            Modifier.size(size).testTag("dex_detail_artwork"),
            contentScale = ContentScale.Fit,
        )
    } else {
        TypeSymbol(type, size * 0.85f)
    }
}

/** 목록에 쓰는 작은 공식 그림. 한 번 받은 그림은 휴대폰에 보관해 다시 쓴다. */
@Composable
private fun ArtworkThumbnail(pokemonId: Int, nameKo: String, type: String?, size: Dp) {
    val cacheDir = LocalContext.current.cacheDir
    val picture by produceState<ImageBitmap?>(null, pokemonId) {
        value = withContext(Dispatchers.IO) { OfficialArtwork.thumbnail(cacheDir, pokemonId) }?.asImageBitmap()
    }
    val loaded = picture
    if (loaded != null) {
        Image(loaded, "$nameKo 그림", Modifier.size(size), contentScale = ContentScale.Fit)
    } else {
        TypeSymbol(type, size * 0.75f)
    }
}

/** 발견 화면의 햇살 배경. */
@Composable
private fun SunRays(color: Color, modifier: Modifier) {
    Canvas(modifier.background(color)) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = size.width + size.height
        repeat(16) { index ->
            val from = Math.toRadians(index * 22.5)
            val to = Math.toRadians(index * 22.5 + 11.25)
            drawPath(
                Path().apply {
                    moveTo(center.x, center.y)
                    lineTo(center.x + radius * cos(from).toFloat(), center.y + radius * sin(from).toFloat())
                    lineTo(center.x + radius * cos(to).toFloat(), center.y + radius * sin(to).toFloat())
                    close()
                },
                Color.White.copy(alpha = 0.32f),
            )
        }
    }
}

/** 카메라 화면이 지금 얼마나 찍기 좋은지 나타낸다. */
data class ScanReadiness(val bright: Boolean = false, val sharp: Boolean = false, val nameSeen: Boolean = false) {
    val ready: Boolean get() = bright && sharp
    val fill: Float get() = (if (bright) 0.5f else 0f) + (if (sharp) 0.5f else 0f)
    val hint: String
        get() = when {
            ready && nameSeen -> "이름 선명! 밝기 좋음!"
            ready -> "초점 좋음! 밝기 좋음!"
            !bright -> "조금 더 밝은 곳으로!"
            else -> "잠깐 멈춰 줘!"
        }
}

@Composable
fun ScanScreen(
    hasPermission: Boolean,
    readiness: ScanReadiness,
    analyzing: Boolean,
    photoOnlyName: String?,
    onAskPermission: () -> Unit,
    onCapture: () -> Unit,
    onAlbum: () -> Unit,
    onSearch: () -> Unit,
    onCancelPhotoOnly: () -> Unit,
    preview: @Composable (Modifier) -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color(0xFF22343F))) {
        if (hasPermission) {
            preview(Modifier.fillMaxSize().testTag("camera_preview"))
            ScanFrame(analyzing)
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TitleText("카메라를 켜게 해 줘!", 22.sp, color = Color.White)
                BodyText("포켓몬을 찾으려면 카메라가 필요해-로.", color = Color.White, align = TextAlign.Center)
                PrimaryButton("카메라 켜기", Modifier.fillMaxWidth(), onClick = onAskPermission)
            }
        }
        val label = when {
            analyzing -> "찌릿찌릿… 살펴보는 중!"
            photoOnlyName != null -> "$photoOnlyName 사진 찍기"
            hasPermission -> readiness.hint
            else -> null
        }
        if (label != null) {
            BodyText(
                label,
                bold = true,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 14.dp)
                    .background(RotomColors.Yellow, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 5.dp)
                    .testTag("scan_hint"),
            )
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (photoOnlyName == null) {
                SideButton("사진첩", RotomIcons.ALBUM, "album_button", !analyzing, onAlbum)
            } else {
                SideButton("그만두기", RotomIcons.BACK, "photo_only_cancel", !analyzing, onCancelPhotoOnly)
            }
            ShutterButton(if (analyzing) 0f else readiness.fill, hasPermission && !analyzing, onCapture)
            if (photoOnlyName == null) {
                SideButton("이름 찾기", RotomIcons.SEARCH, "name_search_shortcut", !analyzing, onSearch)
            } else {
                Box(Modifier.size(74.dp))
            }
        }
    }
}

@Composable
private fun ScanFrame(analyzing: Boolean) {
    val sweep = if (analyzing) {
        val move by rememberInfiniteTransition(label = "scan").animateFloat(
            initialValue = 0.08f,
            targetValue = 0.92f,
            animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Reverse),
            label = "scan",
        )
        move
    } else {
        null
    }
    Canvas(Modifier.fillMaxSize()) {
        val left = size.width * 0.13f
        val right = size.width - left
        val top = 58.dp.toPx()
        val bottom = size.height - 172.dp.toPx()
        if (bottom <= top) return@Canvas
        val arm = 38.dp.toPx()
        val round = 16.dp.toPx()
        val line = Stroke(5.dp.toPx())
        listOf(
            Triple(left, top, 1f to 1f),
            Triple(right, top, -1f to 1f),
            Triple(left, bottom, 1f to -1f),
            Triple(right, bottom, -1f to -1f),
        ).forEach { (x, y, direction) ->
            val (dx, dy) = direction
            drawPath(
                Path().apply {
                    moveTo(x, y + arm * dy)
                    lineTo(x, y + round * dy)
                    quadraticTo(x, y, x + round * dx, y)
                    lineTo(x + arm * dx, y)
                },
                RotomColors.Cyan,
                style = line,
            )
        }
        if (sweep != null) {
            val y = top + (bottom - top) * sweep
            drawLine(Color(0x5519C2D1), Offset(left, y), Offset(right, y), 18.dp.toPx())
            drawLine(Color(0xFF6FF2FF), Offset(left, y), Offset(right, y), 4.dp.toPx())
        }
    }
}

@Composable
private fun SideButton(label: String, icon: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .size(width = 74.dp, height = 66.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LineIcon(icon, RotomColors.Ink)
        BodyText(label, size = 13.sp, bold = true, maxLines = 1)
    }
}

/** 셔터 버튼. 밝기와 초점이 맞을수록 초록 고리가 차지만, 덜 차도 언제든 찍을 수 있다. */
@Composable
private fun ShutterButton(fill: Float, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(124.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "촬영하기" }
            .testTag("capture_button"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = 1.dp.toPx()
            drawCircle(RotomColors.Ink, 62 * unit)
            drawCircle(Color(0xFF4C6573), 59 * unit)
            drawArc(RotomColors.Ready, -90f, 360f * fill, true, Offset(center.x - 59 * unit, center.y - 59 * unit),
                androidx.compose.ui.geometry.Size(118 * unit, 118 * unit))
            drawCircle(RotomColors.Ink, 50 * unit)
            drawCircle(Color.White, 46 * unit)
            drawCircle(RotomColors.Coral, 40 * unit)
        }
        FilledIcon(RotomIcons.BOLT, RotomColors.Yellow, 42.dp, stroke = 1.5f)
    }
}

/** 후보가 여럿일 때 하나를 고르는 화면. 고르기 전에는 도감에 저장하지 않는다. */
@Composable
fun ChooseScreen(candidates: List<DexCandidate>, onPick: (DexCandidate) -> Unit, onSearch: () -> Unit, onRetry: () -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().background(RotomColors.Panel).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 16.dp),
    ) {
        if (candidates.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TitleText("이렇게 하면 잘 보여!", 21.sp)
                    listOf("밝은 곳에서 찍기", "포켓몬을 화면에 크게 담기", "카드는 이름이 보이게 찍기").forEach {
                        BodyText("· $it", size = 16.sp)
                    }
                }
            }
        }
        items(candidates) { CandidateRow(it, onPick) }
        item {
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlineButton("이름으로 찾기", Modifier.fillMaxWidth().testTag("name_search_fallback_cta"), RotomIcons.SEARCH, onClick = onSearch)
                OutlineButton("다시 찍기", Modifier.fillMaxWidth().testTag("retry_scan"), RotomIcons.CAMERA, onClick = onRetry)
            }
        }
    }
}

@Composable
private fun CandidateRow(candidate: DexCandidate, onPick: (DexCandidate) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White)
            .border(2.dp, RotomColors.Ink, shape)
            .clickable(role = Role.Button) { onPick(candidate) }
            .testTag("candidate_${candidate.formId}")
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 공식 그림으로 서로 구별하게 한다. 그림을 못 받으면 타입 그림이 대신 보인다.
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(typeStyle(candidate.types.firstOrNull()).color.copy(alpha = 0.28f)),
            contentAlignment = Alignment.Center,
        ) {
            ArtworkThumbnail(candidate.pokemonId, candidate.nameKo, candidate.types.firstOrNull(), 58.dp)
        }
        Column(Modifier.weight(1f)) {
            val form = formLabel(candidate.formName, candidate.pokemonId, candidate.nameKo)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TitleText(candidate.nameKo, 20.sp)
                TypeSymbol(candidate.types.firstOrNull(), 24.dp)
            }
            BodyText("${dexNumber(candidate.pokemonId)}${if (form.isEmpty()) "" else " · $form"}", bold = true, color = RotomColors.Muted)
        }
        candidate.types.firstOrNull()?.let { TypeChip(it) }
    }
}

@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<DexCandidate>?,
    onSearch: () -> Unit,
    onPick: (DexCandidate) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().background(RotomColors.Panel).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TitleText("이름으로 찾기", 22.sp)
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth().testTag("name_search_input"),
                    placeholder = { BodyText("예: 피카츄", size = 17.sp, color = RotomColors.Muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                )
                PrimaryButton("찾기", Modifier.fillMaxWidth().testTag("name_search_button"), onClick = onSearch)
            }
        }
        if (results != null && results.isEmpty()) {
            item { BodyText("그 이름은 내가 못 찾았어! 앞 글자만 적어서 다시 찾아볼까-로?", size = 16.sp) }
        }
        items(results.orEmpty()) { CandidateRow(it, onPick) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeaknessRow(detail: DexDetail) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        BodyText("약점", bold = true)
        detail.weaknesses.forEach { TypeChip(it.type) }
        if (detail.weaknesses.isEmpty()) BodyText("없음")
    }
}

/** 찾은 포켓몬을 보여 주는 화면. «등록» 버튼을 눌러야만 도감에 저장된다. */
@Composable
fun FoundScreen(
    detail: DexDetail,
    capture: File?,
    alreadyOwned: Boolean,
    onCry: () -> Unit,
    onTalk: () -> Unit,
    onRegister: () -> Unit,
    onNotThis: () -> Unit,
    onSelectForm: (String) -> Unit = {},
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White)) {
        val heroHeight = (maxHeight * 0.44f).coerceIn(200.dp, 326.dp)
        val ring = heroHeight * 0.76f
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(heroHeight), contentAlignment = Alignment.Center) {
                SunRays(typeStyle(detail.types.firstOrNull()).color, Modifier.fillMaxSize())
                Box(
                    Modifier
                        .size(ring)
                        .background(RotomColors.Ink, CircleShape)
                        .padding(12.dp)
                        .background(RotomColors.Cyan, CircleShape)
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE9FAE0)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (capture != null) {
                        PhotoImage(capture, "방금 찍은 사진", 900, Modifier.fillMaxSize())
                    } else {
                        DexPicture(detail.pokemonId, detail.nameKo, detail.types.firstOrNull(), ring * 0.62f, detail.formName)
                    }
                }
                FilledIcon(RotomIcons.BOLT, RotomColors.Yellow, 58.dp, Modifier.align(Alignment.TopStart).offset(22.dp, 60.dp), 1.5f)
                FilledIcon(RotomIcons.BOLT, RotomColors.Yellow, 58.dp, Modifier.align(Alignment.BottomEnd).offset((-18).dp, (-22).dp), 1.5f)
                TitleText(
                    if (alreadyOwned) "또 만났다!" else "NEW!",
                    18.sp,
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .rotate(5f)
                        .background(RotomColors.Yellow, RoundedCornerShape(12.dp))
                        .padding(horizontal = 13.dp, vertical = 5.dp),
                )
            }
            Column(
                Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f)) {
                        val form = formLabel(detail.formName, detail.pokemonId, detail.nameKo)
                        BodyText(
                            "No.${dexNumber(detail.pokemonId)} · ${detail.generation}세대${if (form.isEmpty()) "" else " · $form"}",
                            bold = true,
                            color = Color(0xFF0B6570),
                        )
                        TitleText(detail.nameKo, 34.sp, Modifier.testTag("found_name"))
                    }
                    detail.types.forEach { TypeChip(it, if (detail.types.size == 1) " 타입" else "") }
                }
                WeaknessRow(detail)
                // 모습이 많은 포켓몬도 등록 버튼이 바로 보이도록, 다른 모습 목록은 버튼 아래에 둔다.
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlineButton("울음소리", Modifier.weight(1f).testTag("cry_button"), RotomIcons.SOUND, onClick = onCry)
                    OutlineButton("로토무와 대화", Modifier.weight(1f).testTag("talk_button"), RotomIcons.CHAT, onClick = onTalk)
                }
                PrimaryButton(
                    when {
                        !alreadyOwned -> "내 도감에 등록!"
                        capture != null -> "이 사진도 도감에 넣기"
                        else -> "또 만났다고 적기"
                    },
                    Modifier.fillMaxWidth().testTag("register_button"),
                    onClick = onRegister,
                )
                BodyText(
                    "이 포켓몬이 아니야",
                    bold = true,
                    color = RotomColors.DeepTeal,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onNotThis)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("not_this_button"),
                )
                LoreFacts(detail)
                FormFacts(detail, onSelectForm)
            }
        }
    }
}

/** 방금 등록한 사진에 추억을 적는 화면. */
@Composable
fun MemoryScreen(
    photo: MemoryPhoto,
    photoFile: File,
    ownedKinds: Set<MemoryKind>,
    hearts: Int,
    onCompanion: (MemoryCompanion) -> Unit,
    onKind: (MemoryKind) -> Unit,
    onOpenDex: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Color.White)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(226.dp).background(Color(0xFF8FD9E2)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawPath(
                        Path().apply {
                            moveTo(0f, size.height * .78f)
                            quadraticTo(size.width * .25f, size.height * .62f, size.width * .55f, size.height * .78f)
                            quadraticTo(size.width * .8f, size.height * .9f, size.width, size.height * .7f)
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()
                        },
                        Color(0xFF6CC7D2),
                    )
                    drawCircle(Color(0xFFB9EAF0), 15.dp.toPx(), Offset(size.width * .12f, size.height * .31f))
                    drawCircle(Color(0xFFB9EAF0), 24.dp.toPx(), Offset(size.width * .87f, size.height * .43f))
                }
                Column(
                    Modifier
                        .rotate(-3f)
                        .size(width = 206.dp, height = 210.dp)
                        .background(Color.White, RoundedCornerShape(12.dp))
                        .border(3.dp, RotomColors.Ink, RoundedCornerShape(12.dp))
                        .padding(start = 11.dp, end = 11.dp, top = 11.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PhotoImage(photoFile, "내가 찍은 ${photo.nameKo} 사진", 700, Modifier.fillMaxWidth().height(126.dp).clip(RoundedCornerShape(6.dp)))
                    TitleText("${withObjectParticle(photo.nameKo)} 만난 날", 17.sp, Modifier.padding(top = 7.dp), align = TextAlign.Center, maxLines = 1)
                    BodyText(koreanDate(photo.takenAt), size = 13.sp)
                }
            }
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemoryCompanion.entries.forEach { companion ->
                        OutlineButton(
                            companion.label,
                            Modifier.weight(1f).testTag("companion_${companion.key}"),
                            selected = photo.companion == companion,
                        ) { onCompanion(companion) }
                    }
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    TitleText("${photo.nameKo} 모으기", 19.sp, Modifier.weight(1f))
                    BodyText("${ownedKinds.size} / 3", bold = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    MemoryKind.entries.forEach { kind ->
                        KindTile(kind, kind in ownedKinds, kind == photo.kind, Modifier.weight(1f)) { onKind(kind) }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().background(RotomColors.Panel, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BodyText("로토무와 친해졌어!", Modifier.weight(1f), size = 15.sp, bold = true)
                    Row(
                        Modifier.semantics { contentDescription = "친밀도 하트 5개 중 ${hearts}개" },
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        repeat(ExplorerRules.MAX_HEARTS) {
                            FilledIcon(RotomIcons.HEART, if (it < hearts) RotomColors.Coral else Color.White, 24.dp, stroke = 2f)
                        }
                    }
                }
            }
        }
        PrimaryButton(
            "도감에서 보기",
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp).testTag("memory_done"),
            onClick = onOpenDex,
        )
    }
}

@Composable
private fun KindTile(kind: MemoryKind, owned: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val tint = if (owned) RotomColors.Ink else RotomColors.Muted
    Column(
        modifier
            .height(98.dp)
            .clip(shape)
            .background(if (owned) RotomColors.Leaf else RotomColors.Blank)
            .then(
                if (owned) {
                    Modifier.border(if (selected) 4.dp else 2.dp, if (selected) RotomColors.Coral else RotomColors.Ink, shape)
                } else {
                    Modifier.dashedBorder(RotomColors.Dash, 18.dp)
                },
            )
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("kind_${kind.key}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LineIcon(kindIcons.getValue(kind), tint, 42.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            BodyText(kind.label, bold = true, color = tint, maxLines = 1)
            if (owned) LineIcon(RotomIcons.CHECK, tint, 16.dp)
        }
    }
}

private val kindIcons = mapOf(
    MemoryKind.Card to "M6 2.5h12v19H6z M8.5 7h7v6h-7z M8.5 16.5h7",
    MemoryKind.Doll to "M9.5 5a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0 M19.500 5a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0 M17.500 9a5.500 5.500 0 1 1-11 0a5.500 5.500 0 1 1 11 0 M7.500 13.500c-3.500 4.500-2 8 4.500 8s8-3.500 4.500-8",
    MemoryKind.Book to "M12 6C9 3.500 5.500 3.500 2.500 4.500v15c3-1 6.500-1 9.500 1.500 3-2.500 6.500-2.500 9.500-1.500v-15C18.500 3.500 15 3.500 12 6z M12 6v15",
)

/** 도감 화면에 필요한 상태. */
data class DexScreenState(
    val generation: Int,
    val species: List<SpeciesSummary>,
    val ownedIds: Set<Int>,
    val seenIds: Set<Int>,
    val photos: List<MemoryPhoto>,
    val stampDays: Int,
)

/** 내 포켓몬, 그림자, 아직 못 만난 포켓몬 순서로 놓는다. 같은 묶음 안에서는 번호 순서다. */
fun dexOrder(species: List<SpeciesSummary>, ownedIds: Set<Int>, seenIds: Set<Int>): List<SpeciesSummary> =
    species.sortedWith(
        compareBy<SpeciesSummary> {
            when (it.pokemonId) {
                in ownedIds -> 0
                in seenIds -> 1
                else -> 2
            }
        }.thenBy { it.pokemonId },
    )

@Composable
fun DexScreen(
    state: DexScreenState,
    goal: String,
    photoFile: (MemoryPhoto) -> File,
    onGeneration: (Int) -> Unit,
    onOpen: (SpeciesSummary) -> Unit,
    onShadow: (SpeciesSummary) -> Unit,
    onBlank: (SpeciesSummary) -> Unit,
    onGoal: () -> Unit,
) {
    val ordered = dexOrder(state.species, state.ownedIds, state.seenIds)
    val total = CollectionCodec.GENERATION_TOTALS[state.generation] ?: 0
    val owned = state.species.count { it.pokemonId in state.ownedIds }
    Column(
        Modifier.fillMaxSize().background(RotomColors.Panel).padding(top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            (1..9).forEach { generation ->
                val selected = generation == state.generation
                Box(
                    Modifier
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) RotomColors.Ink else Color.White)
                        .clickable(role = Role.Tab) { onGeneration(generation) }
                        .testTag("generation_$generation")
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BodyText("${generation}세대", bold = true, color = if (selected) Color.White else RotomColors.Ink)
                }
            }
        }
        Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                TitleText("${state.generation}세대 탐험", 23.sp, Modifier.weight(1f))
                BodyText("$owned / ${total}마리", size = 15.sp, bold = true, modifier = Modifier.testTag("collection_species_count"))
            }
            Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                drawRoundRect(RotomColors.Track, cornerRadius = radius)
                if (owned > 0 && total > 0) {
                    val width = (size.width * owned / total).coerceAtLeast(size.height)
                    drawRoundRect(RotomColors.Coral, size = size.copy(width = width), cornerRadius = radius)
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            items(ordered.take(6), key = { it.pokemonId }) { DexTile(it, state, photoFile, onOpen, onShadow, onBlank) }
            item(span = { GridItemSpan(maxLineSpan) }) { StampCard(state.stampDays) }
            items(ordered.drop(6), key = { it.pokemonId }) { DexTile(it, state, photoFile, onOpen, onShadow, onBlank) }
        }
        Row(
            Modifier
                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                .fillMaxWidth()
                .background(RotomColors.Yellow, RoundedCornerShape(18.dp))
                .padding(start = 15.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                BodyText("오늘의 탐험 목표", size = 13.sp, bold = true)
                TitleText(goal, 17.sp)
            }
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(RotomColors.Ink)
                    .clickable(role = Role.Button, onClick = onGoal)
                    .padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
            ) { BodyText("찾으러 가기", size = 15.sp, bold = true, color = Color.White) }
        }
    }
}

@Composable
private fun DexTile(
    species: SpeciesSummary,
    state: DexScreenState,
    photoFile: (MemoryPhoto) -> File,
    onOpen: (SpeciesSummary) -> Unit,
    onShadow: (SpeciesSummary) -> Unit,
    onBlank: (SpeciesSummary) -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val number = dexNumber(species.pokemonId)
    val base = Modifier.height(120.dp).fillMaxWidth().clip(shape)
    when (species.pokemonId) {
        in state.ownedIds -> {
            val photos = MemoryCodec.forPokemon(state.photos, species.pokemonId)
            val photo = MemoryCodec.representative(state.photos, species.pokemonId)
            Column(
                base
                    .background(Color.White)
                    .border(3.dp, RotomColors.Ink, shape)
                    .clickable(role = Role.Button) { onOpen(species) }
                    .testTag("dex_owned_${species.pokemonId}"),
            ) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(3.dp).clip(RoundedCornerShape(15.dp, 15.dp)), contentAlignment = Alignment.Center) {
                    if (photo != null) {
                        PhotoImage(photoFile(photo), "내가 찍은 ${species.nameKo} 사진", 320, Modifier.fillMaxSize())
                        BodyText(
                            "${photos.size}장",
                            size = 12.sp,
                            bold = true,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .background(RotomColors.Yellow, RoundedCornerShape(10.dp))
                                .border(2.dp, RotomColors.Ink, RoundedCornerShape(10.dp))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    } else {
                        Column(
                            Modifier.fillMaxSize().background(RotomColors.Leaf),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            LineIcon(RotomIcons.CAMERA, RotomColors.Ink, 30.dp)
                            BodyText("사진 찍어 줘!", size = 12.sp, bold = true)
                        }
                    }
                }
                TitleText(species.nameKo, 15.sp, Modifier.fillMaxWidth(), align = TextAlign.Center, maxLines = 1)
                BodyText(number, Modifier.fillMaxWidth().padding(bottom = 5.dp), size = 11.sp, bold = true, align = TextAlign.Center)
            }
        }
        in state.seenIds -> Column(
            base
                .background(RotomColors.Shadow)
                .border(2.dp, RotomColors.Muted, shape)
                .clickable(role = Role.Button) { onShadow(species) }
                .testTag("dex_seen_${species.pokemonId}"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            TypeSymbol(species.type, 50.dp, shadow = Color(0xFF35505B))
            BodyText("봤어!", size = 13.sp, bold = true)
            BodyText(number, size = 12.sp, bold = true)
        }
        else -> Column(
            base
                .background(RotomColors.Blank)
                .dashedBorder(RotomColors.Dash, 18.dp)
                .clickable(role = Role.Button) { onBlank(species) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            TitleText("?", 38.sp, color = RotomColors.Muted)
            BodyText(number, size = 12.sp, bold = true, color = RotomColors.Muted)
        }
    }
}

@Composable
private fun StampCard(dayCount: Int) {
    val stamps = ExplorerRules.stampsOnCard(dayCount)
    Column(
        Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            TitleText("탐험 도장", 18.sp, Modifier.weight(1f))
            BodyText("$stamps / ${ExplorerRules.STAMPS_PER_CARD}", bold = true)
        }
        Row(
            Modifier.fillMaxWidth().semantics { contentDescription = "도장 7개 중 ${stamps}개" },
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            repeat(ExplorerRules.STAMPS_PER_CARD) { index ->
                Box(
                    Modifier.size(40.dp).then(
                        if (index < stamps) {
                            Modifier.background(RotomColors.Cyan, CircleShape).border(3.dp, RotomColors.Ink, CircleShape)
                        } else {
                            Modifier.background(RotomColors.Panel, CircleShape).dashedBorder(RotomColors.Dash, 20.dp)
                        },
                    ),
                    contentAlignment = Alignment.Center,
                ) { if (index < stamps) FilledIcon(RotomIcons.BOLT, RotomColors.Yellow, 22.dp) }
            }
        }
        BodyText("며칠 쉬어도 도장은 그대로야-로!", size = 13.sp)
    }
}

/** 등록한 포켓몬 한 마리의 사진과 정보를 보여 주는 화면. */
@Composable
fun PokemonScreen(
    detail: DexDetail,
    photos: List<MemoryPhoto>,
    selected: MemoryPhoto?,
    representativeId: String?,
    photoFile: (MemoryPhoto) -> File,
    onSelect: (MemoryPhoto) -> Unit,
    onTakePhoto: () -> Unit,
    onSetRepresentative: () -> Unit,
    onCry: () -> Unit,
    onNarrate: () -> Unit,
    onTalk: () -> Unit,
    onEditMemory: () -> Unit,
    onDeletePhoto: () -> Unit,
    onRemovePokemon: () -> Unit,
    onSelectForm: (String) -> Unit = {},
) {
    val frame = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxSize()
            .background(RotomColors.Panel)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("dex_detail_card"),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.35f).clip(frame).background(typeStyle(detail.types.firstOrNull()).color).border(4.dp, RotomColors.Ink, frame),
            contentAlignment = Alignment.Center,
        ) {
            if (selected != null) {
                PhotoImage(photoFile(selected), "내가 찍은 ${detail.nameKo} 사진", 1200, Modifier.fillMaxSize().padding(4.dp).clip(RoundedCornerShape(18.dp)))
                if (selected.id == representativeId) {
                    BodyText(
                        "도감 대표 사진",
                        bold = true,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(14.dp)
                            .background(RotomColors.Yellow, RoundedCornerShape(14.dp))
                            .border(2.dp, RotomColors.Ink, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            } else {
                DexPicture(detail.pokemonId, detail.nameKo, detail.types.firstOrNull(), 210.dp, detail.formName)
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            TitleText(detail.nameKo, 24.sp, Modifier.weight(1f))
            BodyText(
                selected?.let { listOfNotNull(koreanDate(it.takenAt), it.companion?.label).joinToString(" · ") }
                    ?: listOfNotNull(
                        "No.${dexNumber(detail.pokemonId)}",
                        formLabel(detail.formName, detail.pokemonId, detail.nameKo).takeIf { it.isNotEmpty() },
                    ).joinToString(" · "),
                bold = true,
            )
        }
        if (photos.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                photos.forEach { photo ->
                    val chosen = photo.id == selected?.id
                    val shape = RoundedCornerShape(18.dp)
                    Column(
                        Modifier
                            .size(width = 114.dp, height = 142.dp)
                            .clip(shape)
                            .background(Color.White)
                            .border(if (chosen) 4.dp else 3.dp, if (chosen) RotomColors.Coral else RotomColors.Ink, shape)
                            .clickable(role = Role.Button) { onSelect(photo) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PhotoImage(photoFile(photo), "${photo.kind.label} 사진", 320, Modifier.fillMaxWidth().height(94.dp).padding(4.dp).clip(RoundedCornerShape(14.dp, 14.dp)))
                        BodyText(photo.kind.label, bold = true)
                        BodyText(koreanDate(photo.takenAt), size = 12.sp)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            OutlineButton(if (photos.isEmpty()) "사진 찍기" else "더 찍기", Modifier.weight(1f).testTag("take_photo"), RotomIcons.CAMERA, onClick = onTakePhoto)
            if (selected != null && photos.size > 1 && selected.id != representativeId) {
                PrimaryButton("이 사진으로 정하기", Modifier.weight(1.5f).testTag("set_representative"), onClick = onSetRepresentative)
            }
        }
        PokemonFacts(detail, onCry, onNarrate, onTalk, onSelectForm)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            if (selected != null) {
                TextAction("추억 고치기", onEditMemory)
                TextAction("이 사진 지우기", onDeletePhoto)
            }
            TextAction("도감에서 빼기", onRemovePokemon)
        }
    }
}

@Composable
private fun TextAction(label: String, onClick: () -> Unit) {
    BodyText(
        label,
        bold = true,
        color = RotomColors.DeepTeal,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
    )
}

@Composable
private fun ColumnScope.PokemonFacts(
    detail: DexDetail,
    onCry: () -> Unit,
    onNarrate: () -> Unit,
    onTalk: () -> Unit,
    onSelectForm: (String) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TitleText("포켓몬 정보", 19.sp, Modifier.weight(1f))
            detail.types.forEach { TypeChip(it) }
        }
        // 아이가 도감답게 읽도록 습성과 사는 곳을 먼저, 능력치를 나중에 보여 준다.
        LoreFacts(detail)
        EvolutionFacts(detail)
        WeaknessRow(detail)
        FormFacts(detail, onSelectForm)
        detail.stats.forEach { (label, value) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BodyText(label, Modifier.weight(0.3f), bold = true)
                if (label != "합계") {
                    Box(Modifier.weight(0.55f).height(10.dp).background(RotomColors.Track, CircleShape)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth((value / 200f).coerceIn(0.03f, 1f)).background(RotomColors.Cyan, CircleShape))
                    }
                } else {
                    Box(Modifier.weight(0.55f))
                }
                BodyText(value.toString(), Modifier.weight(0.15f), bold = true, align = TextAlign.End)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            OutlineButton("울음소리", Modifier.weight(1f), RotomIcons.SOUND, onClick = onCry)
            OutlineButton("설명 듣기", Modifier.weight(1f).testTag("speak_button"), RotomIcons.SOUND, onClick = onNarrate)
        }
        OutlineButton("로토무와 대화", Modifier.fillMaxWidth(), RotomIcons.CHAT, onClick = onTalk)
    }
}

/** 분류, 키와 몸무게, 습성, 사는 곳, 먹이, 재미있는 이야기를 보여 준다. 자료가 없는 항목은 뺀다. */
@Composable
private fun LoreFacts(detail: DexDetail) {
    val size = detail.forms.firstOrNull { it.formId == detail.formId }
        ?.let { listOfNotNull(heightText(it), weightText(it)).joinToString(" · ") }.orEmpty()
    val lore = detail.lore
    Column(Modifier.fillMaxWidth().testTag("lore_facts"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (lore != null) TitleText(listOfNotNull(lore.genus, lore.rarityText()).joinToString(" · "), 17.sp)
        if (size.isNotEmpty()) BodyText(size, bold = true)
        if (lore == null) return@Column
        BodyText("몸 색깔은 ${lore.color} · ${lore.genderText()}")
        if (isRegionalForm(detail.formName)) {
            BodyText("아래는 기본 모습의 이야기야.", size = 13.sp, color = RotomColors.Muted)
        }
        lore.sections().forEach { (label, text) ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BodyText(label, bold = true, color = RotomColors.DeepTeal)
                BodyText(text, size = 16.sp)
            }
        }
    }
}

/** 진화 관계를 보여 준다. 진화하지 않는 포켓몬이면 아무것도 보여 주지 않는다. */
@Composable
private fun EvolutionFacts(detail: DexDetail) {
    if (detail.evolutions.isEmpty()) return
    BodyText("진화", bold = true, color = RotomColors.DeepTeal)
    detail.evolutions.take(8).forEach { evolution ->
        val condition = evolution.triggerValue?.takeIf(String::isNotBlank)?.let { " ($it)" }.orEmpty()
        BodyText("${evolution.fromName} → ${evolution.toName}$condition")
    }
}

/** 같은 번호의 다른 모습을 보여 준다. 누르면 그 모습의 타입과 크기로 바꾼다. */
@Composable
private fun FormFacts(detail: DexDetail, onSelectForm: (String) -> Unit) {
    val current = detail.forms.firstOrNull { it.formId == detail.formId }
    val base = detail.forms.firstOrNull { it.formName == "base" }
    speciesFormNote(detail.pokemonId)?.let { BodyText(it, size = 13.sp, color = RotomColors.Muted) }
    if (detail.forms.size <= 1) return
    BodyText("다른 모습", bold = true)
    BodyText("누르면 그 모습의 타입, 키, 몸무게, 종족값을 보여 줄게-로!", size = 13.sp, color = RotomColors.Muted)
    detail.forms.forEach { form ->
        val chosen = form.formId == detail.formId
        val label = formLabel(form.formName, detail.pokemonId, detail.nameKo).ifEmpty { "기본 모습" }
        val shape = RoundedCornerShape(14.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (chosen) RotomColors.Yellow.copy(alpha = 0.35f) else Color.White)
                .border(if (chosen) 3.dp else 2.dp, RotomColors.Ink, shape)
                .clickable(role = Role.Button) { onSelectForm(form.formId) }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("form_${form.formName}"),
        ) {
            BodyText(label, bold = true)
            BodyText(formDifference(form, base ?: current), size = 13.sp, color = RotomColors.Muted)
        }
    }
}
