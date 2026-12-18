package com.twentyflags.poketdogam

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SCAN_TIMEOUT_MS = 15_000L
private val TipBulletColor = Color(0xFF8A4B00)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                PoketdogamScreen()
            }
        }
    }
}

@Composable
private fun PoketdogamScreen() {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val repository = remember { DexRepository(context) }
    val preferences = remember { context.getSharedPreferences(CollectionStore.PREFS_NAME, 0) }
    val localFieldEmbeddingStore = remember { LocalFieldEmbeddingStore(context) }
    val visualMatcher = remember {
        VisualMatcher(context, repository, localFieldEmbeddingStore)
    }
    val collectionStore = remember { CollectionStore(preferences) }
    val fieldPhotoRegistry = remember { FieldPhotoRegistry(context, preferences) }
    var collection by remember { mutableStateOf(collectionStore.load()) }
    var autoNarration by remember {
        mutableStateOf(preferences.getBoolean("auto_narration", false))
    }
    var localLlmEnabled by remember {
        mutableStateOf(preferences.getBoolean(LocalLlmClients.PREF_ENABLED, false))
    }
    var ttsReady by remember { mutableStateOf(false) }
    var pendingCaptureFile by remember { mutableStateOf<File?>(null) }
    var fieldPhotoOffer by remember { mutableStateOf<DexDetail?>(null) }
    val textToSpeech = remember {
        TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }
    }
    val audioPlayer = remember { LocalAudioPlayer(context) }
    val llmClient = remember(localLlmEnabled) {
        LocalLlmClients.fromPreferences(preferences)
    }
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var voiceListening by remember { mutableStateOf(false) }
    var voiceHeard by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf(emptyList<DexCandidate>()) }
    var detail by remember { mutableStateOf<DexDetail?>(null) }
    var scanInFlight by remember { mutableStateOf(false) }
    var nameQuery by remember { mutableStateOf("") }
    var showRecoveryTips by remember { mutableStateOf(false) }
    var chatAnswer by remember { mutableStateOf<String?>(null) }
    var status by remember {
        mutableStateOf("1–1025종은 이미 도감에 있습니다. 이름으로 찾거나 촬영해 등록하세요.")
    }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val nameSearchFocusRequester = remember { FocusRequester() }
    val generationProgress = remember(collection) {
        CollectionCodec.generationProgress(collection)
    }
    val uniqueSpeciesCount = remember(collection) {
        CollectionCodec.uniqueSpeciesCount(collection)
    }
    val gapShootTargets = remember { FieldGapTargets.loadFromAssets(context, limit = 10) }
    var fieldExportEpoch by remember { mutableStateOf(0) }
    val fieldPending = remember(fieldExportEpoch) {
        FieldContributionExport.pendingCounts(
            inboxDir = fieldPhotoRegistry.inboxDir(),
            embeddingRecordCount = localFieldEmbeddingStore.loadAll().size,
        )
    }
    val voiceController = remember(textToSpeech, audioPlayer, llmClient) {
        RotomVoiceController(
            audioPlayer = audioPlayer,
            llmClient = llmClient,
            textToSpeech = textToSpeech,
            isTtsReady = { ttsReady },
            onStatus = { message -> status = message },
        )
    }
    DisposableEffect(voiceController) {
        onDispose { voiceController.close() }
    }
    DisposableEffect(textToSpeech, visualMatcher, audioPlayer) {
        onDispose {
            audioPlayer.close()
            textToSpeech.stop()
            textToSpeech.shutdown()
            visualMatcher.close()
        }
    }

    fun focusNameSearchFallback() {
        showRecoveryTips = false
        status = "한/영 이름을 입력한 뒤 «이름으로 찾기»를 눌러 후보를 고르고 확정하세요."
        coroutineScope.launch {
            listState.animateScrollToItem(1)
            runCatching { nameSearchFocusRequester.requestFocus() }
        }
    }
    val cameraController = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (!granted) {
            status = "마이크 권한이 없으면 로토무에게 말할 수 없어-로."
        }
    }

    fun speak(selected: DexDetail) {
        status = "${selected.nameKo} 울음소리와 설명을 재생합니다."
        voiceController.playCryThenNarration(selected)
    }

    val speechListener = remember {
        RotomSpeechListener(
            context = context,
            onPartial = { partial -> voiceHeard = partial },
            onFinal = { heard ->
                voiceHeard = heard
                val selected = detail
                if (selected == null) {
                    status = "먼저 도감에서 종을 확정해 줘-로."
                    return@RotomSpeechListener
                }
                val turn = RotomVoiceDialogRouter.route(selected, heard)
                chatAnswer = turn.answerText
                status = "들었음: ${turn.heardText}"
                voiceController.speakText(turn.answerText, utteranceId = "rotom-stt")
            },
            onError = { message ->
                status = message
            },
            onListeningChanged = { listening ->
                voiceListening = listening
            },
        )
    }
    DisposableEffect(speechListener) {
        onDispose { speechListener.close() }
    }

    fun startRotomVoiceDialog() {
        val selected = detail
        if (selected == null) {
            status = "먼저 도감에서 종을 확정해 줘-로."
            return
        }
        if (!hasMicPermission) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        voiceController.stop()
        voiceHeard = null
        status = "로토무가 듣는 중… (${speechListener.engineName})"
        speechListener.start(preferOfflinePlaceholder = false)
    }

    fun clearPendingCapture() {
        pendingCaptureFile?.delete()
        pendingCaptureFile = null
    }

    fun declineFieldPhotoOffer() {
        fieldPhotoOffer = null
        clearPendingCapture()
        status = FieldPhotoCopy.DECLINED
    }

    fun acceptFieldPhotoOffer() {
        val selected = fieldPhotoOffer
        val capture = pendingCaptureFile
        fieldPhotoOffer = null
        if (selected == null) {
            clearPendingCapture()
            status = FieldPhotoCopy.MISSING_CAPTURE
            return
        }
        if (capture == null || !capture.isFile) {
            clearPendingCapture()
            status = FieldPhotoCopy.MISSING_CAPTURE
            return
        }
        val saved = fieldPhotoRegistry.registerFromCapture(selected.pokemonId, capture)
        clearPendingCapture()
        status = if (saved != null) {
            // inbox 저장 후 온디바이스 임베딩을 렌즈에 넣어 다음 스캔 매칭을 보강한다.
            val embedding = visualMatcher.embedFile(saved)
            if (embedding != null) {
                localFieldEmbeddingStore.append(
                    formId = selected.formId,
                    pokemonId = selected.pokemonId,
                    embedding = embedding,
                )
                visualMatcher.reloadLocalReferences()
            }
            fieldExportEpoch += 1
            FieldPhotoCopy.ACCEPTED
        } else {
            "실물 사진 저장에 실패했어-로. 저장 공간을 확인해 줘-로."
        }
    }

    fun confirmAndCollect(candidate: DexCandidate) {
        val selected = repository.detail(candidate.formId)
        if (selected == null || selected.pokemonId !in 1..1025) {
            status = "도감에 없는 종은 등록할 수 없습니다. 1–1025종만 저장합니다."
            showRecoveryTips = false
            return
        }
        detail = selected
        chatAnswer = null
        showRecoveryTips = false
        val next = collectionStore.addConfirmed(selected)
        if (next == null) {
            status = "${selected.nameKo}은(는) 도감 범위 밖이라 저장하지 않았습니다."
            return
        }
        collection = next
        val saved = next.first()
        status = RotomDiscoveryCopy.recorded(
            nameKo = selected.nameKo,
            formName = selected.formName,
            discoveredCount = saved.discoveredCount,
        )
        if (autoNarration) speak(selected)
        val capture = pendingCaptureFile
        if (capture != null && capture.isFile && fieldPhotoRegistry.needsOffer(selected.pokemonId)) {
            fieldPhotoOffer = selected
            // 실물 사진 Yes/No 대화는 지정 문구를 유지한다.
            status = FieldPhotoCopy.PROMPT
        } else if (capture != null && !fieldPhotoRegistry.needsOffer(selected.pokemonId)) {
            clearPendingCapture()
        }
    }

    if (fieldPhotoOffer != null) {
        AlertDialog(
            onDismissRequest = { declineFieldPhotoOffer() },
            title = { Text("로토무") },
            text = {
                Text(
                    FieldPhotoCopy.PROMPT,
                    modifier = Modifier.testTag("field_photo_offer_prompt"),
                )
            },
            confirmButton = {
                Button(
                    onClick = { acceptFieldPhotoOffer() },
                    modifier = Modifier.testTag("field_photo_offer_yes"),
                ) {
                    Text(FieldPhotoCopy.YES)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { declineFieldPhotoOffer() },
                    modifier = Modifier.testTag("field_photo_offer_no"),
                ) {
                    Text(FieldPhotoCopy.NO)
                }
            },
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF4F4F6))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("로토무폰", style = MaterialTheme.typography.headlineMedium, color = Color(0xFF1C1C1E))
            Text("포켓도감 · 1–9세대 · 이미지 원본 미저장", color = Color(0xFF3A3A3C))
            Text(
                "새 종을 만들지 않습니다. 이름으로 찾아 내 도감에 등록하거나, 촬영으로 후보를 고르세요.",
                color = Color(0xFF8A4B00),
            )
            Text("후보 점수는 확률이 아닙니다. 카메라 렌즈처럼 대상을 화면 안에 맞춰 주세요.", color = Color(0xFF3A3A3C))
        }
        item {
            Text("이름으로 찾아 내 도감에 등록", style = MaterialTheme.typography.titleMedium)
            Text(
                "촬영이 실패하거나 후보가 애매하면 한/영 이름 검색으로 같은 확정·저장 경로를 씁니다.",
                color = Color(0xFF3A3A3C),
            )
            OutlinedTextField(
                value = nameQuery,
                onValueChange = { nameQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(nameSearchFocusRequester)
                    .testTag("name_search_input"),
                label = { Text("한/영 포켓몬 이름") },
                singleLine = true,
            )
            Button(
                onClick = {
                    val query = nameQuery.trim()
                    if (query.isEmpty()) {
                        status = "검색할 한/영 이름을 입력하세요."
                        showRecoveryTips = false
                        return@Button
                    }
                    candidates = repository.match(query, limit = 5)
                    detail = null
                    chatAnswer = null
                    if (candidates.isEmpty()) {
                        status = "검색 결과가 없습니다. 철자를 바꿔 보세요. 1–1025종은 이미 도감에 있습니다."
                        showRecoveryTips = true
                    } else {
                        status = "후보를 고른 뒤 확정하세요. 종은 이미 도감에 있고, 발견만 기록합니다."
                        showRecoveryTips = false
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("name_search_button"),
            ) {
                Text("이름으로 찾기")
            }
        }
        item {
            if (!hasPermission) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("이미지 인식에는 카메라 권한이 필요합니다.")
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("카메라 권한 허용")
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                ) {
                    AndroidView(
                        factory = {
                            PreviewView(it).apply {
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                controller = cameraController
                                cameraController.bindToLifecycle(activity)
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("camera_preview"),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(0.72f)
                            .aspectRatio(1.62f)
                            .border(3.dp, Color(0xFFFFD54F)),
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(0.8f)
                                .fillMaxHeight(0.18f)
                                .padding(top = 10.dp)
                                .border(2.dp, Color(0xFFFFF59D)),
                        ) {
                            Text(
                                "카드명 영역",
                                color = Color.White,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                    Text(
                        "대상을 70% 이상 채우세요. 카드는 위쪽 카드명 영역에 이름을 맞추세요",
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .background(Color(0xB3000000))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
        item {
            Text(status)
            Button(
                enabled = hasPermission && !scanInFlight,
                onClick = {
                    scanInFlight = true
                    status = "OCR과 외형 임베딩을 결합하는 중…"
                    clearPendingCapture()
                    fieldPhotoOffer = null
                    captureAndRecognize(
                        activity = activity,
                        controller = cameraController,
                        repository = repository,
                        visualMatcher = visualMatcher,
                        onCandidates = { result, captureFile ->
                            scanInFlight = false
                            pendingCaptureFile = captureFile
                            candidates = result
                            detail = null
                            if (candidates.isEmpty() || RotomScanTips.isLowConfidence(candidates)) {
                                status = if (candidates.isEmpty()) {
                                    "후보를 찾지 못했어-로. 카드명이 보이면 다시 찍거나 «${RotomScanTips.searchFallbackCta}»로 이어가줘-로."
                                } else {
                                    "후보가 애매해-로. 카드명 OCR을 맞추거나 «${RotomScanTips.searchFallbackCta}»로 이어가줘-로."
                                }
                                showRecoveryTips = true
                            } else {
                                status =
                                    "Top-${candidates.size} 후보입니다. 정확한 폼을 선택해 확정하세요. " +
                                        "애매하면 «${RotomScanTips.searchFallbackCta}»로 이어가세요."
                                showRecoveryTips = false
                            }
                        },
                        onError = { message ->
                            scanInFlight = false
                            clearPendingCapture()
                            status =
                                "$message «${RotomScanTips.searchFallbackCta}»로 이어갈 수 있어-로."
                            showRecoveryTips = true
                        },
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("capture_button"),
            ) {
                Text(if (scanInFlight) "분석 중…" else "촬영하고 이름+외형 분석")
            }
        }
        if (showRecoveryTips) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rotom_recovery_tips"),
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("로토무 복구 팁", style = MaterialTheme.typography.titleSmall)
                        RotomScanTips.recoveryTips.forEach { tip ->
                            Text("· $tip", color = TipBulletColor)
                        }
                        Button(
                            onClick = { focusNameSearchFallback() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("name_search_fallback_cta"),
                        ) {
                            Text(RotomScanTips.searchFallbackCta)
                        }
                    }
                }
            }
        }
        items(candidates) { candidate ->
            OutlinedButton(
                onClick = { confirmAndCollect(candidate) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                val number = if (candidate.pokemonId > 0) {
                    "No.${candidate.pokemonId.toString().padStart(4, '0')}"
                } else {
                    "공식 발표·번호 미정"
                }
                val evidence = candidate.evidence.joinToString("+")
                Text(
                    "$number ${candidate.nameKo} · ${candidate.formName} · " +
                        "${candidate.types.joinToString("/")} · $evidence " +
                        "후보 비교 점수 ${(candidate.confidence * 100).toInt()}/100(확률 아님)"
                )
            }
        }
        detail?.let { selected ->
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dex_detail_card"),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DexDetailArtwork(
                            pokemonId = selected.pokemonId,
                            nameKo = selected.nameKo,
                        )
                        Text(selected.nameKo, style = MaterialTheme.typography.headlineSmall)
                        Text("${selected.nameEn} · ${selected.generation}세대 · ${selected.formName}")
                        Text(selected.types.joinToString(" / "))
                        Text(
                            "약점: " + selected.weaknesses.joinToString(", ") {
                                "${it.type} ×${it.multiplier}"
                            }
                        )
                        selected.stats.forEach { (label, value) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(label)
                                Text(value.toString())
                            }
                        }
                        Button(
                            onClick = { speak(selected) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("speak_button"),
                        ) {
                            Text("울음소리·로토무 설명 듣기")
                        }
                        OutlinedButton(
                            onClick = {
                                voiceController.stop()
                                status = "낭독을 멈췄습니다."
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stop_speak_button"),
                        ) {
                            Text("낭독 멈추기")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("정확한 폼 확정 후 자동 낭독")
                            Switch(
                                checked = autoNarration,
                                onCheckedChange = { checked ->
                                    autoNarration = checked
                                    preferences.edit { putBoolean("auto_narration", checked) }
                                    if (!checked) {
                                        voiceController.stop()
                                    }
                                },
                                modifier = Modifier.testTag("auto_narration_switch"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("로컬 LLM (Termux HTTP)")
                            Switch(
                                checked = localLlmEnabled,
                                onCheckedChange = { checked ->
                                    localLlmEnabled = checked
                                    preferences.edit {
                                        putBoolean(LocalLlmClients.PREF_ENABLED, checked)
                                    }
                                },
                            )
                        }
                        Text(
                            "낭독 우선순위: cry → 로컬 오디오 → " +
                                if (localLlmEnabled) "로컬 LLM+TTS(실패 시 템플릿)" else "템플릿+TTS",
                            color = Color(0xFF3A3A3C),
                        )
                        Text("짧은 질문 (로컬 도감만)", style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RotomShortChat.suggestedQuestions(selected).forEach { question ->
                                OutlinedButton(
                                    onClick = {
                                        chatAnswer = RotomShortChat.answer(selected, question)
                                    },
                                    modifier = Modifier.testTag("short_chat_suggestion"),
                                ) {
                                    Text(question)
                                }
                            }
                        }
                        Button(
                            onClick = {
                                if (voiceListening) {
                                    speechListener.stop()
                                    status = "듣기를 멈췄어-로."
                                } else {
                                    startRotomVoiceDialog()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rotom_speak_to_button"),
                        ) {
                            Text(
                                if (voiceListening) {
                                    "듣는 중… (탭하면 중지)"
                                } else {
                                    "로토무에게 말하기"
                                },
                            )
                        }
                        Text(
                            "STT→단답→TTS (V-1). 임시 엔진: Android SpeechRecognizer(한국어). " +
                                "Note9는 Google/한국어 언어팩이 필요할 수 있어-로. " +
                                "완전 오프라인은 sherpa-onnx 자리표시 후 교체 예정.",
                            color = Color(0xFF3A3A3C),
                        )
                        voiceHeard?.let { heard ->
                            Text(
                                "인식: $heard",
                                color = Color(0xFF3A3A3C),
                                modifier = Modifier.testTag("rotom_stt_heard"),
                            )
                        }
                        chatAnswer?.let { answer ->
                            Text(
                                answer,
                                color = Color(0xFF1C1C1E),
                                modifier = Modifier.testTag("short_chat_answer"),
                            )
                        }
                    }
                }
            }
        }
        if (fieldPending.hasPending) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("field_export_card"),
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            FieldContributionExportCopy.CARD_TITLE,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            FieldContributionExportCopy.badge(
                                photoCount = fieldPending.photoCount,
                                embeddingCount = fieldPending.embeddingCount,
                            ),
                            color = TipBulletColor,
                            modifier = Modifier.testTag("field_export_badge"),
                        )
                        Text(FieldContributionExportCopy.BODY, color = Color(0xFF3A3A3C))
                        Button(
                            onClick = {
                                val ok = FieldContributionExport.shareToTrainerBase(
                                    context = context,
                                    inboxDir = fieldPhotoRegistry.inboxDir(),
                                    embeddingsFile = localFieldEmbeddingStore.storeFile(),
                                )
                                status = when {
                                    ok -> FieldContributionExportCopy.SUCCESS
                                    fieldPending.photoCount <= 0 -> FieldContributionExportCopy.EMPTY
                                    else -> FieldContributionExportCopy.FAIL
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("field_export_button"),
                        ) {
                            Text(FieldContributionExportCopy.BUTTON)
                        }
                    }
                }
            }
        }
        if (gapShootTargets.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("field_gap_targets"),
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(FieldGapTargets.SECTION_TITLE, style = MaterialTheme.typography.titleMedium)
                        Text(FieldGapTargets.ROTOM_LINE, color = TipBulletColor)
                        gapShootTargets.forEach { target ->
                            Text(
                                "No.${target.pokemonId.toString().padStart(4, '0')} " +
                                    "${target.nameKo} (${target.nameEn})",
                                color = Color(0xFF1C1C1E),
                            )
                        }
                    }
                }
            }
        }
        item {
            Text("세대별 수집률", style = MaterialTheme.typography.titleMedium)
            Text(
                "내 도감 ${uniqueSpeciesCount}종 · 앱 재실행 후에도 유지",
                color = Color(0xFF3A3A3C),
                modifier = Modifier.testTag("collection_species_count"),
            )
            OutlinedButton(
                onClick = {
                    val ownedByGen = generationProgress.associate { it.generation to it.owned }
                    val ok = ShareCardRenderer.share(context, uniqueSpeciesCount, ownedByGen)
                    status = if (ok) {
                        "공유 카드를 만들었어-로. 공식 일러스트는 넣지 않았어-로."
                    } else if (uniqueSpeciesCount <= 0) {
                        "공유할 수집 종이 없어-로. 먼저 후보를 확정해 줘-로."
                    } else {
                        "공유 카드를 만들지 못했어-로. 저장 공간을 확인해 줘-로."
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share_card_button"),
            ) {
                Text("공유 카드 PNG (일러스트 없음)")
            }
        }
        items(generationProgress) { progress ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generation_progress_${progress.generation}"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${progress.generation}세대")
                    Text("${progress.owned} / ${progress.total}종 · ${progress.percent}%")
                }
                LinearProgressIndicator(
                    progress = {
                        if (progress.total <= 0) {
                            0f
                        } else {
                            progress.owned.toFloat() / progress.total.toFloat()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                )
            }
        }
        item {
            Text("내 도감 목록", style = MaterialTheme.typography.titleMedium)
            if (collection.isEmpty()) {
                Text(
                    "아직 등록한 종이 없습니다. 후보를 확정하면 여기에 쌓입니다.",
                    color = Color(0xFF3A3A3C),
                )
            }
        }
        items(collection, key = { it.formId }) { entry ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("collection_item_${entry.formId}"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val number = "No.${entry.pokemonId.toString().padStart(4, '0')}"
                        Text("$number ${entry.nameKo}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${entry.generation}세대 · ${entry.types.joinToString("/")} · ${entry.discoveredCount}회",
                            color = Color(0xFF3A3A3C),
                        )
                    }
                    TextButton(
                        onClick = {
                            collection = collectionStore.remove(entry.formId)
                            status = "${entry.nameKo}을(를) 내 도감에서 삭제했습니다."
                            if (detail?.formId == entry.formId) {
                                detail = null
                            }
                        },
                        modifier = Modifier.testTag("collection_remove_${entry.formId}"),
                    ) {
                        Text("삭제")
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

private fun captureAndRecognize(
    activity: ComponentActivity,
    controller: LifecycleCameraController,
    repository: DexRepository,
    visualMatcher: VisualMatcher,
    onCandidates: (List<DexCandidate>, File?) -> Unit,
    onError: (String) -> Unit,
) {
    val temporaryImage = runCatching {
        File.createTempFile("poketdogam-", ".jpg", activity.cacheDir)
    }.getOrElse {
        onError("임시 촬영 파일을 준비하지 못했습니다. 저장 공간을 확인해 주세요.")
        return
    }
    val output = ImageCapture.OutputFileOptions.Builder(temporaryImage).build()
    try {
        controller.takePicture(
            output,
            ContextCompat.getMainExecutor(activity),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                val recognizer = runCatching {
                    TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
                }.getOrElse {
                    temporaryImage.delete()
                    onError("문자 인식기를 시작하지 못했습니다. 앱을 다시 실행해 주세요.")
                    return
                }
                val executor = runCatching { Executors.newSingleThreadExecutor() }.getOrElse {
                    recognizer.close()
                    temporaryImage.delete()
                    onError("이미지 분석 작업을 시작하지 못했습니다. 잠시 후 다시 시도해 주세요.")
                    return
                }
                val completed = AtomicBoolean(false)
                val recognizerClosed = AtomicBoolean(false)
                val timeoutHandler = Handler(Looper.getMainLooper())
                var ocrCandidates: List<DexCandidate>? = null
                var visualCandidates: List<DexCandidate>? = null

                fun closeRecognizer() {
                    if (recognizerClosed.compareAndSet(false, true)) {
                        recognizer.close()
                    }
                }

                fun finishIfReady() {
                    val ocr = ocrCandidates ?: return
                    val visual = visualCandidates ?: return
                    if (!completed.compareAndSet(false, true)) return
                    timeoutHandler.removeCallbacksAndMessages(null)
                    executor.shutdown()
                    // 확정 후 실물 사진 제안용으로 촬영본을 남긴다.
                    val keep = if (temporaryImage.isFile && temporaryImage.length() > 0L) {
                        temporaryImage
                    } else {
                        temporaryImage.delete()
                        null
                    }
                    onCandidates(repository.fuse(ocr, visual, limit = 3), keep)
                }

                timeoutHandler.postDelayed(
                    {
                        if (completed.compareAndSet(false, true)) {
                            temporaryImage.delete()
                            executor.shutdownNow()
                            closeRecognizer()
                            onError("이미지 분석 시간이 초과되었습니다. 앱을 다시 실행한 뒤 재시도해 주세요.")
                        }
                    },
                    SCAN_TIMEOUT_MS,
                )

                runCatching {
                    executor.execute {
                        val visual = runCatching { visualMatcher.match(temporaryImage, limit = 5) }
                            .getOrDefault(emptyList())
                        ContextCompat.getMainExecutor(activity).execute {
                            visualCandidates = visual
                            finishIfReady()
                        }
                    }
                }.onFailure {
                    visualCandidates = emptyList()
                    finishIfReady()
                }

                val input = runCatching {
                    InputImage.fromFilePath(activity, android.net.Uri.fromFile(temporaryImage))
                }.getOrElse {
                    closeRecognizer()
                    ocrCandidates = emptyList()
                    finishIfReady()
                    return
                }
                runCatching {
                    recognizer.process(input)
                        .addOnSuccessListener { result ->
                            ocrCandidates = repository.match(result.text, limit = 5)
                        }
                        .addOnFailureListener {
                            ocrCandidates = emptyList()
                        }
                        .addOnCompleteListener {
                            closeRecognizer()
                            finishIfReady()
                        }
                }.onFailure {
                    closeRecognizer()
                    ocrCandidates = emptyList()
                    finishIfReady()
                }
                }

                override fun onError(exception: ImageCaptureException) {
                    temporaryImage.delete()
                    onError("촬영에 실패했습니다. 카메라 권한·조명·초점을 확인하고 배경을 단순하게 만든 뒤 다시 시도하세요.")
                }
            },
        )
    } catch (_: Exception) {
        temporaryImage.delete()
        onError("촬영을 시작하지 못했습니다. 카메라 상태를 확인한 뒤 다시 시도하세요.")
    }
}

/**
 * 도감 열람용 원격 official-artwork.
 * APK에 공식 이미지를 넣지 않으며, 실패 시 로토무 안내만 보여 준다.
 */
@Composable
private fun DexDetailArtwork(pokemonId: Int, nameKo: String) {
    var imageBitmap by remember(pokemonId) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var failed by remember(pokemonId) { mutableStateOf(false) }
    var loading by remember(pokemonId) { mutableStateOf(true) }

    LaunchedEffect(pokemonId) {
        imageBitmap = null
        failed = false
        loading = true
        val bitmap = withContext(Dispatchers.IO) {
            OfficialArtwork.downloadBitmap(pokemonId)
        }
        if (bitmap != null) {
            imageBitmap = bitmap.asImageBitmap()
            failed = false
        } else {
            failed = true
        }
        loading = false
    }

    when {
        imageBitmap != null -> {
            Image(
                bitmap = imageBitmap!!,
                contentDescription = "$nameKo 도감 일러스트",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .testTag("dex_detail_artwork"),
                contentScale = ContentScale.Fit,
            )
        }
        loading -> {
            Text(
                OfficialArtwork.LOADING_MESSAGE,
                color = Color(0xFF3A3A3C),
                modifier = Modifier.testTag("dex_detail_artwork_loading"),
            )
        }
        else -> {
            Text(
                OfficialArtwork.LOAD_FAIL_MESSAGE,
                color = TipBulletColor,
                modifier = Modifier.testTag("dex_detail_artwork_fallback"),
            )
        }
    }
}
