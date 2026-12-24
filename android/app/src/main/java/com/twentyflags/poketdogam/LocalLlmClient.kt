package com.twentyflags.poketdogam

import android.content.SharedPreferences
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import org.json.JSONArray
import org.json.JSONObject

/**
 * 온디바이스(또는 동일 기기 Termux) LLM에 로토무 톤 낭독 문장을 요청하는 훅이다.
 *
 * GGUF 가중치는 저장소에 넣지 않는다. Note 9에서는 나중에 assets 옵트인 팩 또는
 * `filesDir/local_models/` 다운로드 후 Termux/`llama.cpp` HTTP 엔드포인트로 연결한다.
 * 모델이 없거나 호출이 실패하면 호출 측이 [buildNarration] 템플릿으로 폴백한다.
 */
interface LocalLlmClient {
    /** HTTP 엔드포인트가 설정됐거나 템플릿 전용 구현이면 true. */
    fun isAvailable(): Boolean

    /**
     * 도감 상세를 짧은 한국어 낭독 문장으로 만든다.
     * 실패·미사용 시 null을 반환한다.
     */
    fun narrate(detail: DexDetail): String?
}

/**
 * [buildNarration] 템플릿만 쓰는 기본 구현이다. 모델 파일이 없을 때 항상 동작한다.
 */
class TemplateLocalLlmClient : LocalLlmClient {
    override fun isAvailable(): Boolean = true

    override fun narrate(detail: DexDetail): String = buildNarration(detail)
}

/**
 * llama.cpp 스타일 HTTP 엔드포인트에 단문 생성을 요청한다.
 *
 * 기본은 `POST {endpoint}` 에 `prompt` JSON을 보내고 `content` 또는
 * OpenAI 호환 `choices[0].message.content` 를 읽는다.
 * 연결 실패·타임아웃·빈 응답이면 null을 반환한다.
 */
class HttpLocalLlmClient(
    private val endpoint: String,
    private val connectTimeoutMs: Int = 2_500,
    private val readTimeoutMs: Int = 12_000,
) : LocalLlmClient {
    override fun isAvailable(): Boolean = endpoint.isNotBlank()

    override fun narrate(detail: DexDetail): String? {
        if (!isAvailable()) return null
        val prompt = buildPrompt(detail)
        return runCatching { postCompletion(prompt) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun buildPrompt(detail: DexDetail): String {
        val grounded = buildNarration(detail)
        return """
            당신은 포켓몬 도감 기기 로토무다. 아래 근거 문장만 바탕으로 한두 문장으로 다듬어라.
            새 사실·약점·진화를 지어내지 마라. thinking을 출력하지 마라.
            근거:
            $grounded
        """.trimIndent()
    }

    private fun postCompletion(prompt: String): String? {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val body = JSONObject()
                .put("prompt", prompt)
                .put("n_predict", 128)
                .put("temperature", 0.4)
                .put("messages", JSONArray().put(
                    JSONObject().put("role", "user").put("content", prompt),
                ))
            OutputStreamWriter(connection.outputStream, StandardCharsets.UTF_8).use { writer ->
                writer.write(body.toString())
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream ?: return null
            }
            val raw = BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) return null
            return parseCompletionText(raw)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseCompletionText(raw: String): String? {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return raw.trim().ifBlank { null }
        json.optString("content").takeIf { it.isNotBlank() }?.let { return it }
        val choices = json.optJSONArray("choices") ?: return null
        if (choices.length() == 0) return null
        val first = choices.optJSONObject(0) ?: return null
        first.optString("text").takeIf { it.isNotBlank() }?.let { return it }
        val message = first.optJSONObject("message") ?: return null
        return message.optString("content").takeIf { it.isNotBlank() }
    }
}

/**
 * HTTP 클라이언트가 문장을 못 만들면 템플릿으로 이어간다.
 */
class CascadingLocalLlmClient(
    private val primary: LocalLlmClient,
    private val fallback: LocalLlmClient = TemplateLocalLlmClient(),
) : LocalLlmClient {
    override fun isAvailable(): Boolean = primary.isAvailable() || fallback.isAvailable()

    /**
     * primary가 null·예외를 내면 fallback(기본: [buildNarration] 템플릿)으로 이어간다.
     */
    override fun narrate(detail: DexDetail): String? {
        val primaryText = runCatching { primary.narrate(detail) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (primaryText != null) return primaryText
        return runCatching { fallback.narrate(detail) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: buildNarration(detail)
    }
}

/**
 * SharedPreferences / 환경변수 `ROTOM_LOCAL_LLM_URL` 로 [LocalLlmClient]를 고른다.
 */
object LocalLlmClients {
    const val PREF_ENABLED = "local_llm_enabled"
    const val PREF_ENDPOINT = "local_llm_endpoint"

    /** Note 9 Termux llama.cpp 기본 완료 엔드포인트. */
    const val DEFAULT_ENDPOINT = "http://127.0.0.1:8080/completion"

    /**
     * 설정 스위치가 켜져 있고 URL이 있으면 HTTP+템플릿 캐스케이드,
     * 아니면 템플릿만 반환한다.
     */
    fun fromPreferences(preferences: SharedPreferences): LocalLlmClient {
        val enabled = preferences.getBoolean(PREF_ENABLED, false)
        if (!enabled) return TemplateLocalLlmClient()
        val endpoint = preferences.getString(PREF_ENDPOINT, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: System.getenv("ROTOM_LOCAL_LLM_URL")?.trim()?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_ENDPOINT
        return CascadingLocalLlmClient(HttpLocalLlmClient(endpoint), TemplateLocalLlmClient())
    }
}
