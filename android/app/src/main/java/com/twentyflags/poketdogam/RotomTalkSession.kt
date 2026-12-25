package com.twentyflags.poketdogam

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** 대화 모델의 현재 상태. 화면은 이 값만 보고 안내 문구와 버튼을 고른다. */
sealed interface RotomModelState {
    /** 이 휴대폰에서는 모델을 실행할 수 없다. */
    data object Unsupported : RotomModelState
    data object Missing : RotomModelState
    data class Downloading(val percent: Int) : RotomModelState
    data object Ready : RotomModelState
    data class Failed(val message: String) : RotomModelState
}

/**
 * 대화 화면과 모델을 이어 준다. 화면 함수는 모두 메인 스레드에서 호출하고 결과도 메인 스레드로 받는다.
 *
 * 모델은 대화 화면이 열려 있을 때만 켠다. 닫으면 바로 꺼서 메모리와 배터리를 아낀다.
 */
class RotomTalkSession(
    context: Context,
    /** 이름이 정확히 같은 포켓몬의 도감 자료를 찾는다. */
    private val detailsByName: (List<String>) -> List<DexDetail>,
    /** 도감에 있는 모든 이름. 잘못 들은 이름을 고칠 때 한 번만 읽는다. */
    private val speciesNames: () -> List<String>,
) : AutoCloseable {
    private val store = RotomModelStore(File(context.filesDir, "local_models"))
    /** 미리 읽은 지시문을 두는 곳. 공간이 부족하면 안드로이드가 지워도 되는 폴더다. */
    private val memoryDir = File(context.cacheDir, "rotom_memory")
    private val nativeDir = File(context.applicationInfo.nativeLibraryDir)
    private val main = Handler(Looper.getMainLooper())
    private val talkExecutor = Executors.newSingleThreadExecutor()
    private val downloadExecutor = Executors.newSingleThreadExecutor()
    private val history = mutableListOf<RotomMessage>()
    @Volatile private var server: RotomLlmServer? = null
    @Volatile private var downloadCancelled = false
    private var download: Future<*>? = null

    /** 바로 앞에서 이야기한 포켓몬. "몸무게는?"처럼 이름 없이 이어 묻는 말에 쓴다. */
    private var lastSubject: DexDetail? = null

    private val hearing by lazy { RotomHearing(speciesNames()) }

    /** "혹시 ○○ 말한 거야?"라고 되물은 뒤 아이의 대답을 기다리는 문장. */
    private var unsure: RotomHearing.Heard? = null

    /** 도감에 없는 내용을 물었을 때의 답과, 이어지는 아이의 짐작을 맡는다. */
    private val gaps = RotomGaps()

    /** 질문이나 화면이 바뀌면 커진다. 늦게 도착한 예전 답을 버리는 데 쓴다. */
    @Volatile private var turn = 0

    var state: RotomModelState by mutableStateOf(initialState())
        private set

    private fun initialState(): RotomModelState = when {
        !File(nativeDir, RotomLlmServer.EXECUTABLE).canExecute() -> RotomModelState.Unsupported
        store.readyFile() != null -> RotomModelState.Ready
        else -> RotomModelState.Missing
    }

    /** 대화 화면을 열 때 부른다. 모델을 켜고 고정 지시문을 미리 읽혀 첫 답을 앞당긴다. */
    fun open(detail: DexDetail) {
        stop()
        val model = store.readyFile() ?: return
        val opened = RotomLlmServer(nativeDir, model, memoryDir)
        server = opened
        talkExecutor.execute {
            // 미리 읽기에 실패해도 질문할 때 다시 켜므로 여기서는 알리지 않는다.
            runCatching {
                opened.start()
                opened.warmUp(RotomTalk.commonWarmUp(), RotomTalk.prefix(detail))
            }
        }
    }

    /**
     * 질문에 답한다.
     * @param candidates 음성 인식이 준 후보. 글로 쓴 질문이면 하나만 넘긴다.
     * @return 화면에 보여 줄, 알아들은 질문. 이름을 고쳤으면 고친 문장이다.
     * @param onAnswer (문장, 끝났는지). 모델이 답을 만드는 동안 여러 번, 끝나면 한 번 더 부른다.
     */
    fun ask(detail: DexDetail, candidates: List<String>, onAnswer: (String, Boolean) -> Unit): String {
        val raw = candidates.firstOrNull().orEmpty().trim()
        val waiting = unsure
        unsure = null
        val heard = hearing.understand(candidates, setOfNotNull(detail.nameKo, lastSubject?.nameKo))
        val agreed = if (waiting == null) null else RotomHearing.agreed(heard.text)
        val again = when {
            agreed == false -> RotomHearing.SAY_AGAIN
            heard.maybe != null -> RotomHearing.askBack(heard.maybe).also { unsure = heard }
            heard.unclear -> RotomHearing.UNCLEAR
            else -> null
        }
        if (again != null) {
            turn++
            server?.cancel()
            gaps.nextTurn()
            onAnswer(again, true)
            return raw
        }
        val question = if (agreed == true && waiting != null) waiting.text else heard.text
        answer(detail, question, onAnswer)
        return question
    }

    private fun answer(detail: DexDetail, question: String, onAnswer: (String, Boolean) -> Unit) {
        val current = ++turn
        server?.cancel()
        val subjects = RotomTalk.subjects(lastSubject ?: detail, detailsByName(RotomTalk.nameCandidates(question)), detail)
        gaps.nextTurn()
        val direct = RotomTalk.directAnswer(subjects, question, gaps)
        if (direct == null) {
            // "잉어킹을 먹을 것 같아"처럼 짐작에 다른 이름이 나와도 이야기하던 포켓몬을 바꾸지 않는다.
            gaps.replyToGuess(question.trim())?.let { return onAnswer(it, true) }
        }
        lastSubject = subjects.first()
        if (direct != null) return onAnswer(direct, true)
        val running = server
        if (running == null) {
            onAnswer(
                if (state is RotomModelState.Unsupported) RotomShortChat.answer(subjects.first(), question)
                else "그 이야기는 아직 준비 중이야! 어른에게 어른 메뉴에서 대화 모델을 받아 달라고 해 줘. 진화, 약점, 타입, 키, 몸무게는 지금도 알려 줄 수 있어-로!",
                true,
            )
            return
        }
        onAnswer("음… 생각하는 중이야-로.", false)
        val messages = RotomTalk.messages(detail, history.toList(), question, subjects)
        talkExecutor.execute {
            if (current != turn) return@execute
            val answer = runCatching {
                running.start()
                RotomTalk.clean(running.chat(messages) { partial -> post(current) { onAnswer(partial, false) } })
            }.getOrNull()
            post(current) {
                if (answer != null) {
                    history += RotomMessage("user", question.trim())
                    history += RotomMessage("assistant", answer)
                    RotomTalk.trimHistory(history)
                }
                onAnswer(answer ?: "찌릿… 생각하다가 말이 꼬였어! 다시 한번 물어봐 줘-로!", true)
            }
        }
    }

    /** 대화 화면을 닫을 때 부른다. 답변을 멈추고 모델을 끈다. */
    fun stop() {
        turn++
        history.clear()
        lastSubject = null
        unsure = null
        gaps.forget()
        val closing = server ?: return
        server = null
        closing.cancel()
        // 서버가 꺼질 때까지 최대 2초 기다릴 수 있어 화면 스레드에서 하지 않는다.
        Thread({ closing.close() }, "rotom-llm-stop").start()
    }

    /** 모델 내려받기를 시작한다. 받다 만 파일이 있으면 이어서 받는다. */
    fun startDownload() {
        if (state is RotomModelState.Downloading || state is RotomModelState.Unsupported) return
        downloadCancelled = false
        state = RotomModelState.Downloading(0)
        download = downloadExecutor.submit {
            val next = try {
                val file = store.download({ downloadCancelled }) { percent ->
                    main.post { if (state is RotomModelState.Downloading) state = RotomModelState.Downloading(percent) }
                }
                if (file == null) RotomModelState.Missing else RotomModelState.Ready
            } catch (error: java.io.IOException) {
                RotomModelState.Failed(error.message ?: "연결이 끊겼습니다.")
            }
            main.post { state = next }
        }
    }

    /** 내려받기를 멈춘다. 받은 부분은 남겨 두어 다음에 이어 받는다. */
    fun cancelDownload() {
        downloadCancelled = true
    }

    /** 모델을 지워 저장 공간을 돌려준다. */
    fun deleteModel() {
        stop()
        store.delete()
        memoryDir.deleteRecursively()
        state = initialState()
    }

    override fun close() {
        stop()
        cancelDownload()
        talkExecutor.shutdown()
        downloadExecutor.shutdown()
    }

    private fun post(current: Int, action: () -> Unit) {
        main.post { if (current == turn) action() }
    }
}
