package com.twentyflags.poketdogam

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SCAN_TIMEOUT_MS = 15_000L
private const val CAPTURE_PREFIX = "poketdogam-"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = RotomColors.Shell,
                    onSurface = RotomColors.Ink,
                    surface = Color.White,
                    surfaceContainerHigh = Color.White,
                ),
            ) {
                PoketdogamApp()
            }
        }
    }
}

/** 화면 종류. 아래쪽 메뉴에는 촬영·검색·도감 세 가지만 보인다. */
private enum class Screen { Scan, Choose, Found, Memory, Search, Dex, Pokemon }

/** 되돌릴 수 없는 일을 하기 전에 묻는 질문. */
private enum class Confirm { DeletePhoto, RemovePokemon }

@Composable
private fun PoketdogamApp() {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val repository = remember { DexRepository(context) }
    val preferences = remember { context.getSharedPreferences(CollectionStore.PREFS_NAME, 0) }
    val embeddingStore = remember { LocalFieldEmbeddingStore(context) }
    val visualMatcher = remember { VisualMatcher(context, repository, embeddingStore) }
    val collectionStore = remember { CollectionStore(preferences) }
    val memoryStore = remember { MemoryStore(context, preferences) }
    val seenStore = remember { SeenStore(preferences) }
    val fieldPhotoRegistry = remember { FieldPhotoRegistry(context, preferences) }

    var collection by remember { mutableStateOf(collectionStore.load()) }
    var photos by remember { mutableStateOf(memoryStore.load()) }
    var seen by remember { mutableStateOf(seenStore.load()) }

    var screen by rememberSaveable { mutableStateOf(Screen.Scan) }
    var foundFrom by rememberSaveable { mutableStateOf(Screen.Scan) }
    var formId by rememberSaveable { mutableStateOf<String?>(null) }
    var capturePath by rememberSaveable { mutableStateOf<String?>(null) }
    var photoId by rememberSaveable { mutableStateOf<String?>(null) }
    var photoOnly by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var generation by rememberSaveable {
        mutableIntStateOf(collectionStore.load().firstOrNull()?.generation?.takeIf { it in 1..9 } ?: 1)
    }

    var detail by remember { mutableStateOf<DexDetail?>(null) }
    var candidates by remember { mutableStateOf(emptyList<DexCandidate>()) }
    var notPokemon by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<DexCandidate>?>(null) }
    var scanInFlight by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var readiness by remember { mutableStateOf(ScanReadiness()) }
    var notice by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var talkOpen by remember { mutableStateOf(false) }

    // 앱이 꺼졌다 켜져도 보던 포켓몬을 다시 연다. 도감 파일은 미리 열어 첫 검색이 멈추지 않게 한다.
    LaunchedEffect(Unit) {
        val restored = formId
        val keep = capturePath
        val loaded = withContext(Dispatchers.IO) {
            context.cacheDir.listFiles { file -> file.name.startsWith(CAPTURE_PREFIX) && file.path != keep }
                ?.forEach(File::delete)
            runCatching {
                repository.warmUp()
                restored?.let(repository::detail)
            }
        }
        loaded.onSuccess { if (detail == null) detail = it }
            .onFailure { notice = "도감이 잘 안 열려! 어른에게 저장 공간을 봐 달라고 하고 앱을 다시 켜 줘-로!" }
        if (screen == Screen.Choose) screen = Screen.Scan
    }

    // ---- 목소리 ----
    var ttsReady by remember { mutableStateOf(false) }
    val textToSpeech = remember { TextToSpeech(context) { ttsReady = it == TextToSpeech.SUCCESS } }
    val audioPlayer = remember { LocalAudioPlayer(context) }
    var autoNarration by remember { mutableStateOf(preferences.getBoolean("auto_narration", false)) }
    var cheering by remember { mutableStateOf(preferences.getBoolean("rotom_cheer", true)) }
    var greeted by rememberSaveable { mutableStateOf(false) }
    // 도감 낭독은 정해진 문장만 읽는다. 대화 모델은 RotomTalkSession이 따로 맡는다.
    val voiceController = remember(textToSpeech, audioPlayer) {
        RotomVoiceController(
            audioPlayer = audioPlayer,
            llmClient = TemplateLocalLlmClient(),
            textToSpeech = textToSpeech,
            isTtsReady = { ttsReady },
            onStatus = { notice = it.ifEmpty { null } },
            audioManager = context.getSystemService(AudioManager::class.java),
        )
    }
    DisposableEffect(voiceController) { onDispose { voiceController.close() } }
    // 앱을 새로 열었을 때 한 번만 인사한다. 화면이 다시 만들어질 때는 인사하지 않는다.
    LaunchedEffect(ttsReady) {
        if (ttsReady && !greeted) {
            greeted = true
            if (cheering && screen == Screen.Scan) voiceController.cheer(CheerMoment.Greet)
        }
    }
    DisposableEffect(textToSpeech, visualMatcher, audioPlayer) {
        onDispose {
            audioPlayer.close()
            textToSpeech.stop()
            textToSpeech.shutdown()
            visualMatcher.close()
        }
    }

    // ---- 대화 ----
    var listening by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf<String?>(null) }
    var answer by remember { mutableStateOf<String?>(null) }
    // 대화 창이 열려 있는 동안에는 로토무가 대답한 뒤 다시 듣는다. 사용자가 멈추면 끈다.
    var keepTalking by remember { mutableStateOf(false) }
    val talkSession = remember { RotomTalkSession(context, repository::detailsByName, repository::speciesNames) }
    DisposableEffect(talkSession) { onDispose { talkSession.close() } }
    val downloadingModel = talkSession.state is RotomModelState.Downloading
    val rootView = LocalView.current
    DisposableEffect(rootView, downloadingModel) {
        // 화면이 꺼지면 내려받기가 끊길 수 있어 받는 동안에만 화면을 켜 둔다.
        rootView.keepScreenOn = downloadingModel
        onDispose { rootView.keepScreenOn = false }
    }
    LaunchedEffect(talkOpen) {
        val current = detail
        if (talkOpen && current != null) talkSession.open(current) else talkSession.stop()
    }
    val latestTalkOpen by rememberUpdatedState(talkOpen)
    val latestKeepTalking by rememberUpdatedState(keepTalking)
    // 인식기는 한 번만 만든다. 답을 처리하는 함수는 아래에서 최신 값으로 바꾼다.
    val latestReply = remember { mutableStateOf<(List<String>) -> Unit>({}) }
    val speechListener = remember {
        RotomSpeechListener(
            context = context,
            onPartial = { heard = it },
            onFinal = { latestReply.value(it) },
            onError = { message ->
                keepTalking = false
                answer = message
            },
            onListeningChanged = { listening = it },
        )
    }
    DisposableEffect(speechListener) { onDispose { speechListener.close() } }
    /** 질문에 답한다. [candidates]는 음성 인식이 준 후보이며, 글이나 버튼으로 물으면 하나다. */
    fun reply(candidates: List<String>) {
        val current = detail ?: return
        voiceController.stop()
        speechListener.cancel()
        heard = talkSession.ask(current, candidates) { text, finished ->
            answer = text
            if (finished) {
                voiceController.speakText(text, utteranceId = "rotom-talk") {
                    if (latestTalkOpen && latestKeepTalking) speechListener.start()
                }
            }
        }
    }
    SideEffect { latestReply.value = ::reply }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            keepTalking = true
            speechListener.start()
        } else {
            answer = "마이크가 꺼져 있어서 네 목소리가 안 들려! 어른에게 켜 달라고 하거나 글로 써 줘-로!"
        }
    }
    fun startListening(clearHeard: Boolean) {
        voiceController.stop()
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!allowed) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        keepTalking = true
        if (clearHeard) heard = null
        speechListener.start()
    }
    fun toggleListening() {
        if (listening) {
            keepTalking = false
            speechListener.stop()
        } else {
            startListening(clearHeard = true)
        }
    }
    LaunchedEffect(talkOpen) {
        if (!talkOpen) {
            keepTalking = false
            // 창을 닫은 뒤 늦게 온 인식 결과에 답하지 않도록 듣던 말도 버린다.
            speechListener.cancel()
            return@LaunchedEffect
        }
        // 창이 뜬 뒤 바로 듣는다. 글자 입력보다 말로 묻는 쪽을 먼저 연다.
        delay(350)
        if (talkOpen) startListening(clearHeard = true)
    }

    // ---- 카메라 ----
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (!granted) notice = "카메라가 꺼져 있어서 앞이 안 보여! 어른에게 켜 달라고 하거나 이름으로 찾아 줘-로!"
    }
    val cameraController = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        ScanReadinessAnalyzer(
            hasPokemonName = { text -> repository.match(text, limit = 1).isNotEmpty() },
            onChange = { next -> mainExecutor.execute { if (readiness != next) readiness = next } },
        )
    }
    DisposableEffect(cameraController) {
        cameraController.setImageAnalysisAnalyzer(analysisExecutor, analyzer)
        onDispose {
            cameraController.clearImageAnalysisAnalyzer()
            analyzer.close()
            analysisExecutor.shutdown()
        }
    }

    // ---- 화면 이동 ----
    fun clearCapture() {
        capturePath?.let { File(it).delete() }
        capturePath = null
    }

    /**
     * 화면을 옮긴다. 보통은 나오던 소리를 멈춘다.
     * [keepSound]가 true이면 멈추지 않는다. 등록 직후 울음소리와 설명이 이어져야 할 때 쓴다.
     */
    fun go(next: Screen, keepSound: Boolean = false) {
        // 카메라로 만났지만 등록하지 않고 떠나면 도감에 그림자로 남긴다.
        val current = detail
        if (screen == Screen.Found && next in setOf(Screen.Scan, Screen.Search, Screen.Dex) &&
            current != null && capturePath != null && collection.none { it.pokemonId == current.pokemonId }
        ) {
            seen = seenStore.add(current.pokemonId)
        }
        // 떠난 뒤 다른 포켓몬에 앞서 찍은 사진이 붙지 않게 지운다. 검색으로 이어 갈 때는 남겨 둔다.
        if (next == Screen.Scan || next == Screen.Dex) clearCapture()
        if (next != Screen.Scan) photoOnly = false
        notice = null
        focusManager.clearFocus()
        if (!keepSound) voiceController.stop()
        val departing = next == Screen.Scan && screen in setOf(Screen.Search, Screen.Dex, Screen.Pokemon, Screen.Memory)
        screen = next
        if (cheering && departing) voiceController.cheer(CheerMoment.Depart)
    }

    fun openFound(candidate: DexCandidate, from: Screen) {
        scope.launch {
            val selected = withContext(Dispatchers.IO) { repository.detail(candidate.formId) }
            if (selected == null || selected.pokemonId !in 1..1025) {
                notice = "이 포켓몬은 아직 도감에 넣을 수 없어-로."
                return@launch
            }
            detail = selected
            formId = selected.formId
            foundFrom = from
            go(Screen.Found)
            // 이름을 검색해 연 때는 빼고, 사진으로 만났을 때만 놀란다.
            if (cheering && from != Screen.Search) voiceController.cheer(CheerMoment.Found)
        }
    }

    /** 상세 화면에서 고른 모습으로 타입·키·몸무게를 바꾼다. 도감 등록 번호는 그대로 둔다. */
    fun showForm(nextFormId: String) {
        scope.launch {
            val selected = withContext(Dispatchers.IO) { repository.detail(nextFormId) } ?: return@launch
            detail = selected
            formId = selected.formId
        }
    }

    /**
     * «알로라 피카츄»처럼 게임에 없는 지역 이름을 찾으면 종 이름으로 다시 찾는다.
     * 알로라 모습은 피카츄가 아니라 라이츄에 있으므로, 피카츄와 라이츄를 함께 보여 준다.
     */
    fun regionalSearchFallback(text: String): List<DexCandidate> {
        val regions = listOf("알로라", "가라르", "히스이", "팔데아", "거다이맥스", "메가")
        val stripped = regions.fold(text) { current, region -> current.replace(region, "") }.trim()
        if (stripped.isBlank() || stripped == text) return emptyList()
        val species = repository.searchByName(stripped)
        val wantsAlola = text.contains("알로라")
        val pikachu = stripped.contains("피카츄") || stripped.contains("pikachu", ignoreCase = true)
        if (wantsAlola && pikachu) {
            return (species + repository.searchByName("라이츄")).distinctBy { it.pokemonId }
        }
        return species
    }

    fun openPokemon(pokemonId: Int) {
        val entry = collection.firstOrNull { it.pokemonId == pokemonId } ?: return
        scope.launch {
            val selected = withContext(Dispatchers.IO) { repository.detail(entry.formId) } ?: return@launch
            detail = selected
            formId = selected.formId
            photoId = MemoryCodec.representative(photos, pokemonId)?.id
            go(Screen.Pokemon)
        }
    }

    /** 사진을 휴대폰에 저장하고, 다음에 더 잘 알아보도록 생김새 정보도 기기 안에 더한다. */
    fun savePhoto(current: DexDetail, source: File, kind: MemoryKind) {
        saving = true
        scope.launch {
            val saved = withContext(Dispatchers.IO) { memoryStore.add(current, source, kind) }
            saving = false
            clearCapture()
            if (saved == null) {
                go(Screen.Pokemon, keepSound = true)
                photoId = null
                notice = "앗, 사진을 저장하지 못했어! 어른에게 저장 공간을 봐 달라고 해 줘-로!"
                return@launch
            }
            photos = memoryStore.load()
            photoId = saved.id
            generation = CollectionCodec.generationForPokemonId(saved.pokemonId)
            // 등록하며 시작한 울음소리와 설명이 추억 화면으로 넘어가도 끊기지 않게 한다.
            go(Screen.Memory, keepSound = true)
            withContext(Dispatchers.IO) {
                runCatching {
                    visualMatcher.embedFile(memoryStore.fileOf(saved))?.let { embedding ->
                        embeddingStore.append(saved.formId, saved.pokemonId, embedding, saved.takenAt)
                        visualMatcher.reloadLocalReferences()
                    }
                }
            }
        }
    }

    fun register() {
        val current = detail ?: return
        if (saving) return
        val next = collectionStore.addConfirmed(current) ?: return
        collection = next
        generation = CollectionCodec.generationForPokemonId(current.pokemonId)
        val source = capturePath?.let(::File)?.takeIf(File::isFile)
        if (source != null) {
            val readName = candidates.firstOrNull { it.formId == current.formId }?.ocrConfidence != null
            savePhoto(current, source, if (readName) MemoryKind.Card else MemoryKind.Doll)
        } else {
            photoId = MemoryCodec.representative(photos, current.pokemonId)?.id
            go(Screen.Pokemon, keepSound = true)
            notice = "${withObjectParticle(current.nameKo)} 도감에 기록했어-로!"
        }
        val narrate = { if (autoNarration) voiceController.playCryThenNarration(current) }
        if (cheering) voiceController.cheer(CheerMoment.Register, then = narrate) else narrate()
    }

    fun recognize(image: File) {
        scanInFlight = true
        recognizePhoto(
            activity = activity,
            temporaryImage = image,
            repository = repository,
            visualMatcher = visualMatcher,
            onCandidates = { found, captureFile, other ->
                scanInFlight = false
                capturePath = captureFile?.path
                candidates = found
                notPokemon = other
                val best = found.firstOrNull()
                // 이름까지 읽었을 때만 바로 보여 준다. 생김새만 비슷하면 직접 고르게 한다.
                if (best != null && (best.ocrConfidence ?: 0.0) >= 0.9) {
                    openFound(best, Screen.Choose)
                } else {
                    go(Screen.Choose)
                    if (cheering && (found.isEmpty() || other)) voiceController.cheer(CheerMoment.Miss)
                }
            },
            onError = { message ->
                scanInFlight = false
                notice = message
            },
        )
    }

    fun capture() {
        if (scanInFlight || saving) return
        val target = if (photoOnly) detail else null
        scanInFlight = true
        // 찍는 동안에는 로토무의 말이 이어지지 않게 한다.
        voiceController.stop()
        notice = null
        clearCapture()
        takePhoto(
            activity = activity,
            controller = cameraController,
            onSaved = { file ->
                if (target != null) {
                    scanInFlight = false
                    savePhoto(target, file, MemoryKind.Card)
                } else {
                    recognize(file)
                }
            },
            onError = { message ->
                scanInFlight = false
                notice = message
            },
        )
    }

    val albumLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scanInFlight = true
            clearCapture()
            scope.launch {
                val copied = withContext(Dispatchers.IO) {
                    val target = newTemporaryImage(activity)
                    runCatching {
                        checkNotNull(target)
                        checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                            target.outputStream().use { input.copyTo(it) }
                        }
                        target
                    }.onFailure { target?.delete() }.getOrNull()
                }
                if (copied != null) {
                    recognize(copied)
                } else {
                    scanInFlight = false
                    notice = "그 사진은 내가 열 수 없어! 다른 사진을 골라 줘-로!"
                }
            }
        }
    }

    fun search() {
        val text = query.trim()
        focusManager.clearFocus()
        if (text.isEmpty()) {
            notice = "찾고 싶은 이름을 먼저 적어 줘-로."
            return
        }
        scope.launch {
            results = withContext(Dispatchers.IO) {
                // 이름 검색은 종마다 한 줄만 보여 준다. 별칭 표는 같은 이름을 모습마다 갖고 있다.
                val found = (repository.searchByName(text) + repository.match(text, limit = 5)).distinctBy { it.pokemonId }
                if (found.isNotEmpty()) found else regionalSearchFallback(text)
            }
            notice = null
        }
    }

    fun goBack() {
        when (screen) {
            Screen.Found -> go(if (foundFrom == Screen.Choose && candidates.isEmpty()) Screen.Scan else foundFrom)
            Screen.Memory, Screen.Pokemon -> go(Screen.Dex)
            Screen.Scan -> if (photoOnly) go(Screen.Pokemon)
            else -> go(Screen.Scan)
        }
    }
    BackHandler(enabled = screen != Screen.Scan || photoOnly) { goBack() }

    // ---- 화면 ----
    val species by produceState(emptyList<SpeciesSummary>(), generation) {
        value = withContext(Dispatchers.IO) {
            runCatching { repository.speciesOf(generation) }.getOrDefault(emptyList())
        }
    }
    val ownedIds = remember(collection) { collection.map { it.pokemonId }.toSet() }
    val shadows = species.filter { it.pokemonId in seen && it.pokemonId !in ownedIds }
    val goal = remember(species, shadows, ownedIds) { dailyGoal(species, shadows, ownedIds) }
    val hearts = ExplorerRules.hearts(maxOf(collection.sumOf { it.discoveredCount }, photos.size))
    val stampDays = remember(collection, photos) { ExplorerRules.activeDays(collection, photos).size }
    val current = detail
    val memory = photos.firstOrNull { it.id == photoId }
    val myPhotos = current?.let { MemoryCodec.forPokemon(photos, it.pokemonId) }.orEmpty()

    val speech = rotomSpeech(screen, current, candidates, notPokemon, if (screen == Screen.Dex) photos.size else myPhotos.size, photoOnly, scanInFlight, readiness, shadows)
    Column(
        Modifier
            .fillMaxSize()
            .background(RotomColors.Shell)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 10.dp)
            .padding(top = 6.dp, bottom = 8.dp),
    ) {
        RotomHeader(speech.mood, speech.title, notice ?: speech.body) { menuOpen = true }
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(RotomColors.Panel)) {
            when (screen) {
                Screen.Scan -> ScanScreen(
                    hasPermission = hasPermission,
                    readiness = readiness,
                    analyzing = scanInFlight || saving,
                    photoOnlyName = if (photoOnly) current?.nameKo else null,
                    onAskPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onCapture = ::capture,
                    onAlbum = {
                        albumLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onSearch = { go(Screen.Search) },
                    onCancelPhotoOnly = { go(Screen.Pokemon) },
                    preview = { modifier -> CameraPreview(activity, cameraController, modifier) },
                )
                Screen.Choose -> ChooseScreen(
                    candidates = candidates,
                    onPick = { openFound(it, Screen.Choose) },
                    onSearch = { go(Screen.Search) },
                    onRetry = { go(Screen.Scan) },
                )
                Screen.Found -> current?.let { found ->
                    FoundScreen(
                        detail = found,
                        capture = capturePath?.let(::File)?.takeIf(File::isFile),
                        alreadyOwned = found.pokemonId in ownedIds,
                        onCry = { voiceController.playCry(found) },
                        onTalk = { talkOpen = true },
                        onRegister = ::register,
                        onNotThis = {
                            notice = null
                            voiceController.stop()
                            screen = if (foundFrom == Screen.Search) Screen.Search else Screen.Choose
                        },
                        onSelectForm = ::showForm,
                    )
                }
                Screen.Memory -> memory?.let { photo ->
                    MemoryScreen(
                        photo = photo,
                        photoFile = memoryStore.fileOf(photo),
                        ownedKinds = photos.filter { it.pokemonId == photo.pokemonId }.map { it.kind }.toSet(),
                        hearts = hearts,
                        onCompanion = {
                            photos = memoryStore.update(photo.copy(companion = if (photo.companion == it) null else it))
                        },
                        onKind = { photos = memoryStore.update(photo.copy(kind = it)) },
                        onOpenDex = { go(Screen.Dex) },
                    )
                }
                Screen.Search -> SearchScreen(query, { query = it }, results, ::search) { openFound(it, Screen.Search) }
                Screen.Dex -> DexScreen(
                    state = DexScreenState(generation, species, ownedIds, seen, photos, stampDays),
                    goal = goal,
                    photoFile = memoryStore::fileOf,
                    onGeneration = {
                        generation = it
                        notice = null
                    },
                    onOpen = { openPokemon(it.pokemonId) },
                    onShadow = { notice = "${typeStyle(it.type).label} 타입 그림자야. 다시 만나면 꼭 등록하자-로!" },
                    onBlank = { notice = "${dexNumber(it.pokemonId)}번은 아직 못 만났어. 같이 찾아보자-로!" },
                    onGoal = { go(Screen.Scan) },
                )
                Screen.Pokemon -> current?.let { pokemon ->
                    val main = MemoryCodec.representative(photos, pokemon.pokemonId)
                    PokemonScreen(
                        detail = pokemon,
                        photos = myPhotos,
                        selected = memory?.takeIf { it.pokemonId == pokemon.pokemonId } ?: main,
                        representativeId = main?.id,
                        photoFile = memoryStore::fileOf,
                        onSelect = { photoId = it.id },
                        onTakePhoto = {
                            go(Screen.Scan)
                            photoOnly = true
                        },
                        onSetRepresentative = {
                            memory?.let {
                                photos = memoryStore.setRepresentative(it.id)
                                notice = "좋아! 이 사진을 도감에 걸어 뒀어-로!"
                            }
                        },
                        onCry = { voiceController.playCry(pokemon) },
                        onNarrate = { voiceController.speakNarration(pokemon) },
                        onTalk = { talkOpen = true },
                        onEditMemory = {
                            photoId = (memory ?: main)?.id
                            go(Screen.Memory)
                        },
                        onDeletePhoto = { confirm = Confirm.DeletePhoto },
                        onRemovePokemon = { confirm = Confirm.RemovePokemon },
                        onSelectForm = ::showForm,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val tab = when (screen) {
                Screen.Scan, Screen.Choose -> Screen.Scan
                Screen.Found -> if (foundFrom == Screen.Search) Screen.Search else Screen.Scan
                Screen.Search -> Screen.Search
                Screen.Memory, Screen.Dex, Screen.Pokemon -> Screen.Dex
            }
            val enabled = !scanInFlight && !saving
            NavItem("촬영", RotomIcons.CAMERA, tab == Screen.Scan, Modifier.testTag("nav_scan")) {
                if (enabled) {
                    go(Screen.Scan)
                    photoOnly = false
                }
            }
            NavItem("검색", RotomIcons.SEARCH, tab == Screen.Search, Modifier.testTag("nav_search")) {
                if (enabled) {
                    // 메뉴로 새로 찾을 때는 앞서 찍은 다른 사진이 붙지 않게 한다.
                    go(Screen.Search)
                    clearCapture()
                }
            }
            NavItem("도감", RotomIcons.DEX, tab == Screen.Dex, Modifier.testTag("nav_dex")) {
                if (enabled) go(Screen.Dex)
            }
        }
    }

    // ---- 창 ----
    LifecycleStartEffect(Unit) {
        // 앱이 화면에서 사라지면 대화를 닫아 모델이 메모리와 배터리를 쓰지 않게 한다.
        onStopOrDispose { talkOpen = false }
    }
    if (talkOpen && current != null) {
        TalkDialog(
            detail = current,
            listening = listening,
            heard = heard,
            answer = answer,
            onAsk = { reply(listOf(it)) },
            onMic = ::toggleListening,
            onClose = {
                talkOpen = false
                keepTalking = false
                speechListener.cancel()
                voiceController.stop()
                heard = null
                answer = null
            },
        )
    }
    if (menuOpen) {
        RotomMenu(
            autoNarration = autoNarration,
            onAutoNarration = {
                autoNarration = it
                preferences.edit { putBoolean("auto_narration", it) }
                if (!it) voiceController.stop()
            },
            cheering = cheering,
            onCheering = {
                cheering = it
                preferences.edit { putBoolean("rotom_cheer", it) }
                if (!it) voiceController.stop()
            },
            modelState = talkSession.state,
            onDownloadModel = talkSession::startDownload,
            onCancelDownload = talkSession::cancelDownload,
            onDeleteModel = talkSession::deleteModel,
            wanted = remember { FieldGapTargets.loadFromAssets(context, limit = 10) },
            onShareCard = {
                val owned = CollectionCodec.generationProgress(collection).associate { it.generation to it.owned }
                val count = CollectionCodec.uniqueSpeciesCount(collection)
                notice = when {
                    ShareCardRenderer.share(context, count, owned) -> "자랑 카드를 만들었어-로!"
                    count <= 0 -> "먼저 포켓몬을 한 마리 등록해 줘-로."
                    else -> "앗, 카드를 만들지 못했어! 어른에게 저장 공간을 봐 달라고 해 줘-로!"
                }
                menuOpen = false
            },
            onExportPhotos = {
                menuOpen = false
                scope.launch {
                    withContext(Dispatchers.IO) {
                        // 묶음은 지금 남아 있는 사진으로 매번 새로 만든다. 지운 사진이 따라 나가지 않게 한다.
                        // 인식용 사진이 아직 없는 포켓몬의 사진만 묶는다. 보낼 곳은 어른이 직접 고른다.
                        fieldPhotoRegistry.clearInbox()
                        photos.filter { fieldPhotoRegistry.lacksShippedPhoto(it.pokemonId) }.forEach {
                            fieldPhotoRegistry.registerFromCapture(it.pokemonId, memoryStore.fileOf(it))
                        }
                    }
                    val sent = FieldContributionExport.shareToTrainerBase(
                        context = context,
                        inboxDir = fieldPhotoRegistry.inboxDir(),
                        embeddingsFile = embeddingStore.storeFile(),
                    )
                    if (!sent) notice = "보낼 새 사진이 아직 없습니다."
                }
            },
            onClose = { menuOpen = false },
        )
    }
    confirm?.let { question ->
        val target = memory ?: current?.let { MemoryCodec.representative(photos, it.pokemonId) }
        ConfirmDialog(
            title = if (question == Confirm.DeletePhoto) "이 사진을 지울까?" else "${current?.nameKo}, 도감에서 뺄까?",
            text = if (question == Confirm.DeletePhoto) {
                "지운 사진은 다시 볼 수 없어-로."
            } else {
                "등록한 기록과 사진 ${myPhotos.size}장이 모두 지워져. 지우면 되돌릴 수 없어-로."
            },
            onYes = {
                confirm = null
                val doomed = if (question == Confirm.DeletePhoto) listOfNotNull(target) else myPhotos
                doomed.forEach {
                    photos = memoryStore.delete(it)
                    embeddingStore.removeCreatedAt(it.pokemonId, it.takenAt)
                }
                visualMatcher.reloadLocalReferences()
                // 예전에 내보내려고 만들어 둔 복사본도 함께 지운다.
                fieldPhotoRegistry.clearInbox()
                photoId = null
                if (question == Confirm.RemovePokemon && current != null) {
                    collection.filter { it.pokemonId == current.pokemonId }.forEach {
                        collection = collectionStore.remove(it.formId)
                    }
                    seen = seenStore.remove(current.pokemonId)
                    go(Screen.Dex)
                }
            },
            onNo = { confirm = null },
        )
    }
}

/** 로토무의 표정과 말풍선 내용. */
private data class RotomSpeech(val mood: RotomMood, val title: String, val body: String)

private fun rotomSpeech(
    screen: Screen,
    detail: DexDetail?,
    candidates: List<DexCandidate>,
    notPokemon: Boolean,
    photoCount: Int,
    photoOnly: Boolean,
    analyzing: Boolean,
    readiness: ScanReadiness,
    shadows: List<SpeciesSummary>,
): RotomSpeech = when (screen) {
    Screen.Scan -> when {
        analyzing -> RotomSpeech(RotomMood.Focus, "찌릿! 누구일까?", "잠깐만 기다려 줘-로.")
        photoOnly -> RotomSpeech(RotomMood.Focus, "${detail?.nameKo.orEmpty()} 찰칵!", "도감에 걸 사진을 찍어 줘-로.")
        readiness.ready -> RotomSpeech(RotomMood.Focus, "고리가 다 찼어. 지금이야!", "초록 고리가 보이면 찰칵 눌러 줘-로.")
        else -> RotomSpeech(RotomMood.Focus, "포켓몬을 비춰 줘!", "카드나 인형을 네모 안에 크게 담아 줘-로.")
    }
    Screen.Choose -> if (candidates.isEmpty()) {
        RotomSpeech(RotomMood.Wow, "앗, 잘 안 보여!", "다시 찍거나 이름으로 찾아 줘-로.")
    } else if (notPokemon) {
        RotomSpeech(RotomMood.Wow, "포켓몬은 아닌 것 같아!", "그래도 이 친구들을 닮았어!\n포켓몬이 맞으면 골라 줘-로.")
    } else {
        RotomSpeech(RotomMood.Wow, "이 중에 누구야?", "비슷한 친구들을 찾았어. 맞는 친구를 골라 줘-로!")
    }
    Screen.Found -> RotomSpeech(RotomMood.Wow, "찌릿! 정체는!", detail?.let(::foundLine).orEmpty())
    Screen.Memory -> RotomSpeech(RotomMood.Happy, "추억 한 장, 찰칵!", "사진은 이 휴대폰에만 둘게-로.\n누구랑, 무엇을 찾았어?")
    Screen.Search -> RotomSpeech(RotomMood.Focus, "누구를 찾을까?", "이름 앞 글자만 적어도 돼-로.")
    Screen.Dex -> if (photoCount == 0 && shadows.isEmpty()) {
        RotomSpeech(RotomMood.Happy, "우리의 도감이야!", "포켓몬을 찍으면 그 사진을 여기에 걸어 둘게-로!")
    } else if (photoCount > 0) {
        RotomSpeech(
            RotomMood.Happy,
            "네가 찍은 사진이야!",
            "도감 칸을 하나씩 채워 보자-로!" +
                (shadows.firstOrNull()?.let { "\n${typeStyle(it.type).label} 그림자는 누굴까?" } ?: ""),
        )
    } else {
        RotomSpeech(RotomMood.Happy, "이 그림자, 누굴까?", "본 적은 있는데 아직 등록 안 했어.\n같이 찾아보자-로!")
    }
    Screen.Pokemon -> when (photoCount) {
        0 -> RotomSpeech(RotomMood.Happy, "사진을 찍어 줘!", "네가 찍은 사진을 도감에 걸어 둘게-로!")
        1 -> RotomSpeech(RotomMood.Happy, "${detail?.nameKo.orEmpty()} 사진이야!", "더 찍으면 마음에 드는 걸 고를 수 있어-로.")
        else -> RotomSpeech(RotomMood.Happy, "${detail?.nameKo.orEmpty()} 사진이 ${photoCount}장!", "마음에 드는 사진을 골라 줘.\n도감에 걸어 둘게-로!")
    }
}

/** 발견 화면에서 로토무가 하는 말. 도감에 있는 진화 정보만 쓴다. */
private fun foundLine(detail: DexDetail): String {
    val nexts = detail.evolutions.filter { it.fromName == detail.nameKo }
    if (nexts.map { it.toName }.distinct().size > 1) return "${detail.nameKo}! 여러 모습으로 진화할 수 있어-로!"
    val next = nexts.firstOrNull()
    val condition = next?.triggerValue?.takeIf(String::isNotBlank)
    return when {
        next == null -> "${detail.nameKo}! 반가워-로!"
        condition == null -> "${detail.nameKo}! 다음 진화는 ${RotomShortChat.withJosa(next.toName, "이야", "야")}-로!"
        else -> "${detail.nameKo}! 다음 진화는 ${RotomShortChat.withJosa(next.toName, "이야", "야")}-로! ($condition)"
    }
}

/** 오늘의 탐험 목표. 그림자가 있으면 그림자를, 없으면 날짜마다 바뀌는 타입을 고른다. */
private fun dailyGoal(species: List<SpeciesSummary>, shadows: List<SpeciesSummary>, ownedIds: Set<Int>): String {
    shadows.firstOrNull()?.let { return "${typeStyle(it.type).label} 그림자를 찾아라!" }
    val left = species.filter { it.pokemonId !in ownedIds }
    if (left.isEmpty()) return "다른 세대로 떠나자!"
    val pick = left[(LocalDate.now().toEpochDay() * 37 % left.size).toInt()]
    return "${typeStyle(pick.type).label} 타입을 찾아라!"
}

@Composable
private fun CameraPreview(activity: ComponentActivity, controller: LifecycleCameraController, modifier: Modifier) {
    AndroidView(
        factory = {
            PreviewView(it).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                this.controller = controller
                controller.bindToLifecycle(activity)
            }
        },
        onRelease = {
            it.controller = null
            controller.unbind()
        },
        modifier = modifier,
    )
}

@Composable
private fun TalkDialog(
    detail: DexDetail,
    listening: Boolean,
    heard: String?,
    answer: String?,
    onAsk: (String) -> Unit,
    onMic: () -> Unit,
    onClose: () -> Unit,
) {
    var typed by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { TitleText("로토무에게 말해 봐!", 22.sp) },
        text = {
            // 대화 상자는 별도 창이라 바깥에서 얻은 것으로는 입력칸의 자판이 닫히지 않는다.
            val focusManager = LocalFocusManager.current
            fun send() {
                if (typed.isBlank()) return
                onAsk(typed)
                typed = ""
                // 자판이 답을 가리지 않도록 닫는다.
                focusManager.clearFocus()
            }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                PrimaryButton(
                    if (listening) "듣고 있어! (누르면 멈춤)" else "말로 물어보기",
                    Modifier.fillMaxWidth().testTag("rotom_speak_to_button"),
                    onClick = onMic,
                )
                BodyText(
                    if (listening) "지금 말하면 내가 듣고 대답할게-로!" else "버튼을 누르고 말하면 돼-로.",
                    size = 15.sp,
                    color = RotomColors.Muted,
                )
                RotomShortChat.suggestedQuestions(detail).forEach { question ->
                    OutlineButton(question, Modifier.fillMaxWidth().testTag("short_chat_suggestion")) { onAsk(question) }
                }
                // 보내기를 입력칸 옆에 둔다. 아래에 두면 자판이 버튼을 가린다. 자판의 보내기 키로도 보낼 수 있다.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        modifier = Modifier.weight(1f).testTag("rotom_talk_input"),
                        label = { BodyText("하고 싶은 말 쓰기", size = 14.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                    )
                    OutlineButton("보내기", Modifier.testTag("rotom_talk_send"), onClick = ::send)
                }
                heard?.let { BodyText("나: $it", size = 15.sp, color = RotomColors.Muted) }
                answer?.let { BodyText(it, Modifier.testTag("short_chat_answer"), size = 17.sp, bold = true) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { BodyText("닫기", size = 16.sp, bold = true) } },
    )
}

/** 로토무를 누르면 열리는 메뉴. 어른이 쓰는 기능은 접어 둔다. */
@Composable
private fun RotomMenu(
    autoNarration: Boolean,
    onAutoNarration: (Boolean) -> Unit,
    cheering: Boolean,
    onCheering: (Boolean) -> Unit,
    modelState: RotomModelState,
    onDownloadModel: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteModel: () -> Unit,
    wanted: List<FieldGapTarget>,
    onShareCard: () -> Unit,
    onExportPhotos: () -> Unit,
    onClose: () -> Unit,
) {
    var adult by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { TitleText("로토무 메뉴", 22.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                SwitchRow("등록하면 바로 읽어 주기", autoNarration, "auto_narration_switch", onAutoNarration)
                SwitchRow("로토무가 신나서 한마디 하기", cheering, "rotom_cheer_switch", onCheering)
                OutlineButton("자랑 카드 만들기", Modifier.fillMaxWidth().testTag("share_card_button"), onClick = onShareCard)
                // 아이가 실수로 모델 받기·지우기·사진 보내기를 누르지 않게, 어른 메뉴는 3초 동안 눌러야 열린다.
                if (adult) {
                    OutlineButton("어른 메뉴 닫기", Modifier.fillMaxWidth().testTag("adult_menu_close")) { adult = false }
                } else {
                    HoldButton("어른 메뉴", Modifier.fillMaxWidth().testTag("adult_menu_hold")) { adult = true }
                    BodyText("어른만: 3초 동안 꾹 누르면 열립니다.", size = 13.sp, color = RotomColors.Muted)
                }
                if (adult) {
                    ModelRow(modelState, onDownloadModel, onCancelDownload, onDeleteModel)
                    BodyText("사진은 이 휴대폰에만 저장됩니다. 앱을 삭제하면 사진도 함께 지워집니다.")
                    BodyText("인식 개선용 사진 묶음을 만들어 직접 고른 앱으로 보냅니다.")
                    OutlineButton("사진 묶음 내보내기", Modifier.fillMaxWidth().testTag("field_export_button"), onClick = onExportPhotos)
                    if (wanted.isNotEmpty()) {
                        BodyText("인식용 사진이 더 필요한 포켓몬", bold = true)
                        BodyText(wanted.joinToString(", ") { it.nameKo })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { BodyText("닫기", size = 16.sp, bold = true) } },
    )
}

/** 로토무 대화 모델의 상태를 알려 주고 내려받기, 멈추기, 지우기 버튼을 보여 준다. */
@Composable
private fun ModelRow(
    state: RotomModelState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val button = Modifier.fillMaxWidth().testTag("rotom_model_button")
    BodyText("로토무 대화 모델 (Powered by Kanana)", bold = true)
    when (state) {
        RotomModelState.Unsupported -> BodyText("이 휴대폰에서는 자유 대화를 쓸 수 없습니다.")
        RotomModelState.Missing -> {
            BodyText("약 950MB를 내려받습니다. Wi-Fi를 사용해 주세요. 받은 뒤에는 인터넷 없이 대화합니다.")
            OutlineButton("대화 모델 받기", button, onClick = onDownload)
        }
        is RotomModelState.Downloading -> {
            BodyText("받는 중입니다. ${state.percent}% 앱을 켜 두세요.")
            OutlineButton("멈추기", button, onClick = onCancel)
        }
        is RotomModelState.Failed -> {
            BodyText("받지 못했습니다. ${state.message}")
            OutlineButton("다시 받기", button, onClick = onDownload)
        }
        RotomModelState.Ready -> {
            BodyText("준비되었습니다. 포켓몬 화면에서 로토무와 이야기할 수 있습니다.")
            OutlineButton("대화 모델 지우기", button, onClick = onDelete)
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BodyText(label, Modifier.weight(1f), size = 15.sp, bold = true)
        Switch(checked, onChange, Modifier.testTag(tag))
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        title = { TitleText(title, 21.sp) },
        text = { BodyText(text, size = 16.sp) },
        confirmButton = {
            TextButton(onClick = onYes, modifier = Modifier.testTag("confirm_yes")) {
                BodyText("지울래", size = 16.sp, bold = true, color = RotomColors.Shell)
            }
        },
        dismissButton = { TextButton(onClick = onNo) { BodyText("그냥 둘래", size = 16.sp, bold = true) } },
    )
}

/** 사진 한 장을 임시 파일로 찍는다. 실패하면 임시 파일을 지우고 이유를 알려 준다. */
private fun takePhoto(
    activity: ComponentActivity,
    controller: LifecycleCameraController,
    onSaved: (File) -> Unit,
    onError: (String) -> Unit,
) {
    val temporaryImage = newTemporaryImage(activity)
    if (temporaryImage == null) {
        onError("사진을 넣을 자리가 모자라! 어른에게 저장 공간을 봐 달라고 해 줘-로!")
        return
    }
    val output = ImageCapture.OutputFileOptions.Builder(temporaryImage).build()
    try {
        controller.takePicture(
            output,
            ContextCompat.getMainExecutor(activity),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) = onSaved(temporaryImage)

                override fun onError(exception: ImageCaptureException) {
                    temporaryImage.delete()
                    onError("앗, 내가 찰칵을 놓쳤어! 다시 한번 눌러 줘-로!")
                }
            },
        )
    } catch (_: Exception) {
        temporaryImage.delete()
        onError("카메라가 아직 준비 중이야! 조금 있다가 다시 눌러 줘-로!")
    }
}

private fun newTemporaryImage(activity: ComponentActivity): File? =
    runCatching { File.createTempFile(CAPTURE_PREFIX, ".jpg", activity.cacheDir) }.getOrNull()

/**
 * 사진 한 장에서 글자와 생김새를 함께 살펴 후보를 찾는다.
 * 후보만 돌려주며, 여기서는 도감에 저장하지 않는다.
 */
private fun recognizePhoto(
    activity: ComponentActivity,
    temporaryImage: File,
    repository: DexRepository,
    visualMatcher: VisualMatcher,
    onCandidates: (List<DexCandidate>, File?, Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    val recognizer = runCatching {
        TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
    }.getOrElse {
        temporaryImage.delete()
        onError("글자를 읽을 준비가 아직 안 됐어! 앱을 껐다가 다시 켜 줘-로!")
        return
    }
    val executor = runCatching { Executors.newSingleThreadExecutor() }.getOrElse {
        recognizer.close()
        temporaryImage.delete()
        onError("사진을 살펴볼 준비가 아직 안 됐어! 조금 있다가 다시 찍어 줘-로!")
        return
    }
    val completed = AtomicBoolean(false)
    val recognizerClosed = AtomicBoolean(false)
    val timeoutHandler = Handler(Looper.getMainLooper())
    var ocrCandidates: List<DexCandidate>? = null
    var visualResult: VisualResult? = null

    fun closeRecognizer() {
        if (recognizerClosed.compareAndSet(false, true)) {
            recognizer.close()
        }
    }

    fun finishIfReady() {
        val ocr = ocrCandidates ?: return
        val visual = visualResult ?: return
        if (!completed.compareAndSet(false, true)) return
        timeoutHandler.removeCallbacksAndMessages(null)
        executor.shutdown()
        // 등록할 때 도감 사진으로 쓰도록 촬영본을 남긴다.
        val keep = if (temporaryImage.isFile && temporaryImage.length() > 0L) {
            temporaryImage
        } else {
            temporaryImage.delete()
            null
        }
        // 이름을 읽은 카드는 사진 판단과 상관없이 포켓몬으로 본다.
        val notPokemon = ocr.isEmpty() && !visual.looksLikePokemon
        onCandidates(repository.fuse(ocr, visual.candidates, limit = 3), keep, notPokemon)
    }

    timeoutHandler.postDelayed(
        {
            if (completed.compareAndSet(false, true)) {
                temporaryImage.delete()
                executor.shutdownNow()
                closeRecognizer()
                onError("찌릿… 내가 너무 오래 생각했어! 다시 찍어 줘-로!")
            }
        },
        SCAN_TIMEOUT_MS,
    )

    runCatching {
        executor.execute {
            val visual = runCatching { visualMatcher.match(temporaryImage, limit = 5) }
                .getOrDefault(VisualResult(emptyList(), looksLikePokemon = true))
            ContextCompat.getMainExecutor(activity).execute {
                visualResult = visual
                finishIfReady()
            }
        }
    }.onFailure {
        visualResult = VisualResult(emptyList(), looksLikePokemon = true)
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
                ocrCandidates = repository.matchCard(result.text, limit = 5)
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
