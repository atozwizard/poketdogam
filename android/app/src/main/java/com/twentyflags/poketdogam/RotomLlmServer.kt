package com.twentyflags.poketdogam

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

/**
 * 앱에 들어 있는 llama.cpp 서버를 별도 프로세스로 켜고 끈다.
 *
 * 서버는 휴대폰 안(127.0.0.1)에서만 접속을 받는다. 다른 앱이 쓰지 못하도록 켤 때마다 새 비밀 값을 만든다.
 * 별도 프로세스이므로 모델 때문에 메모리가 부족해져도 앱 화면과 기록은 유지되고, 끄면 메모리가 바로 돌아온다.
 * 모든 함수는 백그라운드 스레드에서 호출해야 한다.
 *
 * @param nativeDir `applicationInfo.nativeLibraryDir`. 안드로이드 10부터 앱은 이 폴더의 파일만 실행할 수 있다.
 * @param memoryDir 미리 읽은 지시문을 저장할 폴더. 아이가 한 말은 저장하지 않는다. null이면 저장하지 않는다.
 */
class RotomLlmServer(
    private val nativeDir: File,
    private val model: File,
    private val memoryDir: File? = null,
) : Closeable {
    private val secret = UUID.randomUUID().toString()
    private var port = 0
    @Volatile private var process: Process? = null
    @Volatile private var active: HttpURLConnection? = null
    @Volatile private var closed = false

    /** 이 휴대폰용 실행 파일이 앱에 들어 있는지 확인한다. */
    fun isSupported(): Boolean = File(nativeDir, EXECUTABLE).canExecute()

    /**
     * 서버를 켜고 준비될 때까지 기다린다. 이미 켜져 있으면 바로 끝난다.
     * @throws IOException 실행 파일이 없거나 [timeoutMs] 안에 준비되지 않을 때
     */
    fun start(timeoutMs: Long = 60_000) {
        if (process?.isAlive == true) return
        if (!isSupported()) throw IOException("이 휴대폰에서는 대화 모델을 실행할 수 없습니다.")
        port = ServerSocket(0, 1, InetAddress.getByName(HOST)).use { it.localPort }
        val builder = ProcessBuilder(command(File(nativeDir, EXECUTABLE), model, port, bigCores(), memoryDir?.takeIf { it.isDirectory || it.mkdirs() }))
            .directory(nativeDir)
            .redirectErrorStream(true)
        builder.environment()["LD_LIBRARY_PATH"] = nativeDir.path
        builder.environment()["LLAMA_API_KEY"] = secret
        val started = builder.start()
        process = started
        // 출력을 읽지 않으면 버퍼가 가득 차 서버가 멈추므로 버리면서 계속 읽는다.
        Thread({ runCatching { started.inputStream.use { s -> val b = ByteArray(4096); while (s.read(b) >= 0) Unit } } }, "rotom-llm-log")
            .apply { isDaemon = true }
            .start()
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (System.nanoTime() < deadline) {
            if (closed || !started.isAlive) break
            if (healthy()) return
            Thread.sleep(200)
        }
        stopProcess()
        throw IOException("대화 모델을 켜지 못했습니다.")
    }

    /**
     * 고정 지시문을 미리 읽혀 첫 질문의 대기 시간을 줄인다.
     *
     * 노트9에서는 지시문을 읽는 데 20초 넘게 걸린다. 그래서 읽은 결과를 파일로 남기고 다음에는 불러온다.
     * 파일은 공통 부분 하나와 최근에 대화한 포켓몬 [MAX_MEMORIES]마리 것을 두며, 하나가 약 40~50MB다.
     */
    fun warmUp(common: List<RotomMessage>, messages: List<RotomMessage>) {
        fun file(of: List<RotomMessage>) = memoryDir?.let { File(it, memoryName(of, model, File(nativeDir, "libllama.so"))) }
        val saved = file(messages)
        if (saved != null && restore(saved)) return
        // 처음 대화하는 포켓몬이면 모든 포켓몬에 공통인 부분을 불러오고, 포켓몬 자료만 새로 읽힌다.
        val shared = file(common)
        if (shared != null && !restore(shared)) {
            chat(common, maxTokens = 1, cancellable = false) {}
            save(shared, shared)
        }
        // 질문이 먼저 들어와도 읽던 지시문을 버리지 않도록 cancel 대상에서 뺀다.
        chat(messages, maxTokens = 1, cancellable = false) {}
        if (saved != null) save(saved, shared)
    }

    /** 최근에 쓴 것부터 정렬한 저장 파일 목록. */
    private fun savedMemories(target: File): List<File> =
        target.parentFile?.listFiles { file -> file.name.endsWith(MEMORY_SUFFIX) }.orEmpty().sortedByDescending { it.lastModified() }

    /** 저장해 둔 결과를 불러온다. 파일이 깨졌으면 지워서 다음에 다시 만들게 한다. */
    private fun restore(file: File): Boolean {
        if (!file.isFile) return false
        val restored = runCatching { slot("restore", file.name) }.getOrDefault(false)
        if (restored) file.setLastModified(System.currentTimeMillis()) else if (!closed) file.delete()
        return restored
    }

    /** 쓰다가 앱이 꺼져도 깨진 파일이 남지 않도록 임시 이름으로 저장한 뒤 이름을 바꾼다. */
    private fun save(file: File, shared: File?) {
        val temporary = File(file.parentFile, "saving.tmp")
        // 저장은 다음번을 빠르게 하는 일일 뿐이라 실패해도 대화는 계속한다.
        val stored = runCatching { slot("save", temporary.name) }.getOrDefault(false)
        if (!stored || !temporary.renameTo(file)) temporary.delete()
        savedMemories(file).filter { it != shared }.drop(MAX_MEMORIES).forEach { it.delete() }
    }

    /** 서버의 0번 대화 칸을 파일로 저장하거나 파일에서 불러온다. 서버가 거절하면 false다. */
    private fun slot(action: String, name: String): Boolean {
        val connection = request("/slots/0?action=$action", readTimeoutMs = 30_000).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.use { it.write(JSONObject().put("filename", name).toString().toByteArray()) }
            return connection.responseCode == 200
        } finally {
            connection.disconnect()
        }
    }

    /**
     * 대화를 보내고 글자가 만들어질 때마다 [onText]로 지금까지의 답을 넘긴다.
     * @return 완성된 답. [cancel]로 멈추면 [IOException]이 난다.
     */
    fun chat(messages: List<RotomMessage>, maxTokens: Int = 60, cancellable: Boolean = true, onText: (String) -> Unit): String {
        val connection = request("/v1/chat/completions", readTimeoutMs = 90_000).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        if (cancellable) active = connection
        try {
            connection.outputStream.use { it.write(body(messages, maxTokens).toByteArray()) }
            if (connection.responseCode != 200) throw IOException("모델 응답 오류: ${connection.responseCode}")
            val answer = StringBuilder()
            connection.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val piece = parseChunk(line) ?: continue
                    answer.append(piece)
                    onText(answer.toString())
                }
            }
            return answer.toString()
        } finally {
            active = null
            connection.disconnect()
        }
    }

    /** 진행 중인 답변을 멈춘다. 연결이 끊기면 서버도 글자 만들기를 멈춘다. */
    fun cancel() {
        active?.disconnect()
    }

    /** 서버를 끄고 모델이 쓰던 메모리를 돌려준다. 닫은 뒤에는 새 객체를 만들어야 한다. */
    override fun close() {
        closed = true
        cancel()
        stopProcess()
    }

    private fun stopProcess() {
        val running = process ?: return
        process = null
        running.destroy()
        if (!running.waitFor(2, TimeUnit.SECONDS)) running.destroyForcibly()
    }

    private fun healthy(): Boolean = runCatching {
        val connection = request("/health", readTimeoutMs = 1_000)
        try { connection.responseCode == 200 } finally { connection.disconnect() }
    }.getOrDefault(false)

    private fun request(path: String, readTimeoutMs: Int): HttpURLConnection =
        (URL("http://$HOST:$port$path").openConnection() as HttpURLConnection).apply {
            connectTimeout = 2_000
            readTimeout = readTimeoutMs
            setRequestProperty("Authorization", "Bearer $secret")
        }

    companion object {
        /** 안드로이드가 설치할 때 풀어 주도록 실행 파일에 라이브러리 형식의 이름을 붙였다. */
        const val EXECUTABLE = "libllama_server_exe.so"
        private const val HOST = "127.0.0.1"
        private const val MEMORY_SUFFIX = ".slot"

        /**
         * 이 모델은 최근 토큰만 기억에 남기는 방식(SWA)이라, 기본 설정에서는 앞부분만 같은 대화를 처음부터 다시 읽는다.
         * `--swa-full`은 전부 남겨 같은 앞부분을 다시 쓰게 한다. 그러면 중간 저장(checkpoint)이 필요 없어 끄고,
         * 저장 파일도 약 160MB에서 약 50MB로 준다. 근거: https://github.com/ggml-org/llama.cpp/pull/13194
         */
        private val MEMORY_FLAGS = listOf("--swa-full", "--ctx-checkpoints", "0")

        /** 저장 공간을 아끼려고 최근에 대화한 포켓몬 두 마리의 결과만 남긴다. */
        private const val MAX_MEMORIES = 2

        /** 지시문, 모델, 실행 프로그램 가운데 하나라도 바뀌면 이름이 달라져 예전 파일을 쓰지 않는다. */
        internal fun memoryName(messages: List<RotomMessage>, model: File, library: File): String {
            val source = "$MEMORY_FLAGS|${model.length()}|${model.lastModified()}|${library.length()}|${body(messages, 1)}"
            val hash = MessageDigest.getInstance("SHA-256").digest(source.toByteArray())
            return hash.take(12).joinToString("") { "%02x".format(it) } + MEMORY_SUFFIX
        }

        /** 노트9 시험에서 가장 빨랐던 조건(빠른 코어 4개)을 기준으로 실행 명령을 만든다. */
        internal fun command(executable: File, model: File, port: Int, cores: List<Int>, memoryDir: File? = null): List<String> = buildList {
            addAll(listOf(executable.path, "-m", model.path, "--host", HOST, "--port", "$port"))
            addAll(listOf("-c", "2048", "-np", "1", "-t", "${cores.size.coerceIn(2, 4)}"))
            memoryDir?.let { addAll(listOf("--slot-save-path", it.path + File.separator)) }
            addAll(MEMORY_FLAGS)
            if (cores.size >= 2) {
                addAll(listOf("-C", "0x" + cores.fold(0L) { mask, core -> mask or (1L shl core) }.toString(16)))
                addAll(listOf("--cpu-strict", "1"))
            }
        }

        internal fun body(messages: List<RotomMessage>, maxTokens: Int): String {
            val list = JSONArray()
            messages.forEach { list.put(JSONObject().put("role", it.role).put("content", it.content)) }
            return JSONObject()
                .put("messages", list)
                .put("max_tokens", maxTokens)
                .put("temperature", 0.2)
                // 반복을 억제하면 포켓몬 이름을 다른 글자로 바꿔 쓰는 일이 생겨 끈다.
                .put("repeat_penalty", 1.0)
                .put("stop", JSONArray().put("\n"))
                .put("stream", true)
                .put("cache_prompt", true)
                .put("chat_template_kwargs", JSONObject().put("enable_thinking", false))
                .toString()
        }

        /** 스트리밍 응답 한 줄에서 새로 만들어진 글자를 꺼낸다. 글자가 없는 줄이면 null이다. */
        internal fun parseChunk(line: String): String? {
            if (!line.startsWith("data: ") || line.endsWith("[DONE]")) return null
            val delta = JSONObject(line.removePrefix("data: ")).optJSONArray("choices")
                ?.optJSONObject(0)?.optJSONObject("delta") ?: return null
            return if (delta.isNull("content")) null else delta.optString("content").ifEmpty { null }
        }

        /** 최고 속도가 가장 높은 코어를 최대 4개 고른다. 읽지 못하면 빈 목록을 돌려준다. */
        private fun bigCores(): List<Int> {
            val speeds = (0 until Runtime.getRuntime().availableProcessors()).mapNotNull { core ->
                runCatching {
                    core to File("/sys/devices/system/cpu/cpu$core/cpufreq/cpuinfo_max_freq").readText().trim().toLong()
                }.getOrNull()
            }
            val fastest = speeds.maxOfOrNull { it.second } ?: return emptyList()
            return speeds.filter { it.second == fastest }.map { it.first }.takeLast(4)
        }
    }
}
