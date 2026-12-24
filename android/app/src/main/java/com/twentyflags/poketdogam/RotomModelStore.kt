package com.twentyflags.poketdogam

import android.annotation.SuppressLint
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 내려받을 모델 파일 하나의 정보다.
 * [sha256]은 배포처가 공개한 값이며, 내려받은 파일이 손상되지 않았는지 확인할 때 쓴다.
 */
data class RotomModelSpec(
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
)

/**
 * 로토무 대화 모델을 앱 전용 폴더에 내려받고 보관한다.
 *
 * 받는 중인 파일은 `.part`로 두고, 크기와 SHA-256이 모두 맞을 때만 정식 이름으로 바꾼다.
 * 그래서 [readyFile]이 돌려주는 파일은 항상 검증을 마친 파일이다.
 * 중간에 끊기면 다음에 이어서 받는다. 모든 함수는 백그라운드 스레드에서 호출해야 한다.
 */
class RotomModelStore(
    private val directory: File,
    private val spec: RotomModelSpec = KANANA,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    private val target get() = File(directory, spec.fileName)
    private val partial get() = File(directory, "${spec.fileName}.part")

    /** 검증을 마친 모델 파일. 아직 없으면 null이다. */
    fun readyFile(): File? = target.takeIf { it.length() == spec.sizeBytes }

    /**
     * 모델을 내려받는다. 이미 있으면 바로 돌려준다.
     *
     * @param isCancelled true를 돌려주면 받은 부분을 남기고 멈춘다.
     * @param onProgress 0~100 사이의 진행률.
     * @throws IOException 저장 공간 부족, 연결 실패, 파일 손상일 때
     */
    @SuppressLint("UsableSpace") // 다른 앱의 임시 파일을 지우지 않고 지금 비어 있는 공간만 쓰려는 의도다.
    fun download(isCancelled: () -> Boolean = { false }, onProgress: (Int) -> Unit = {}): File? {
        readyFile()?.let { return it }
        directory.mkdirs()
        if (partial.length() > spec.sizeBytes) partial.delete()
        val missing = spec.sizeBytes - partial.length()
        if (directory.usableSpace < missing + SPARE_BYTES) throw IOException("저장 공간이 부족합니다.")
        if (missing > 0 && !receive(isCancelled, onProgress)) return null
        if (partial.length() != spec.sizeBytes) throw IOException("파일을 끝까지 받지 못했습니다.")
        if (sha256(partial) != spec.sha256) {
            partial.delete()
            throw IOException("받은 파일이 손상되었습니다.")
        }
        if (!partial.renameTo(target)) throw IOException("파일을 저장하지 못했습니다.")
        return target
    }

    /** 모델과 받다 만 파일을 지워 저장 공간을 돌려준다. */
    fun delete() {
        target.delete()
        partial.delete()
    }

    /** 응답을 `.part`에 이어 쓴다. 취소되면 false를 돌려준다. */
    private fun receive(isCancelled: () -> Boolean, onProgress: (Int) -> Unit): Boolean {
        val connection = open(URL(spec.url)).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            if (partial.length() > 0) setRequestProperty("Range", "bytes=${partial.length()}-")
        }
        try {
            val code = connection.responseCode
            // 서버가 이어받기를 지원하지 않으면 206 대신 200으로 처음부터 보낸다.
            val append = code == HttpURLConnection.HTTP_PARTIAL
            if (!append && code != HttpURLConnection.HTTP_OK) throw IOException("서버 응답 오류: $code")
            var received = if (append) partial.length() else 0L
            var lastPercent = -1
            connection.inputStream.use { input ->
                FileOutputStream(partial, append).use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        if (isCancelled()) return false
                        val read = input.read(buffer)
                        if (read < 0) break
                        received += read
                        if (received > spec.sizeBytes) throw IOException("파일 크기가 예상보다 큽니다.")
                        output.write(buffer, 0, read)
                        val percent = (received * 100 / spec.sizeBytes).toInt()
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(percent)
                        }
                    }
                    output.fd.sync()
                }
            }
            return true
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val BUFFER_BYTES = 256 * 1024

        /** 내려받은 뒤에도 휴대폰에 남겨 둘 여유 공간. */
        private const val SPARE_BYTES = 500L * 1024 * 1024

        /** 2026-12-24 노트9에서 시험한 카카오 Kanana 모델. 배포처가 파일을 바꿔도 같은 판을 받도록 커밋을 고정했다. */
        val KANANA = RotomModelSpec(
            fileName = "kanana-2-o-1.3b-Q4_K_M.gguf",
            url = "https://huggingface.co/Xylolabs/kanana-2-o-1.3b-GGUF/resolve/" +
                "8ac27a7ece6ab3df8ad829fb3b76ef3376ca40ed/kanana-2-o-1.3b-Q4_K_M.gguf",
            sizeBytes = 946_011_552L,
            sha256 = "09c3fa869b01edb3942f301d57bdd02d011210ff89389ffcc87b40e63235539d",
        )
    }
}
