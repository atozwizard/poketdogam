package com.twentyflags.poketdogam

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.MediaPlayer
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 로컬 오디오 팩을 MediaPlayer로 재생한다.
 *
 * 우선순위:
 * - 울음소리: assets/filesDir `local_audio/cries/{id}.*` 만 재생한다.
 *   게임 기계음(PokeAPI latest)은 쓰지 않는다. 일본·한국 애니 울음소리는
 *   개인용 로컬 팩에 파일이 있을 때만 들린다.
 * - 낭독: assets/filesDir `local_audio/narration/{id}.*` (없으면 호출 측 TTS)
 * - 로토무 한마디: assets/filesDir `local_audio/lines/{이름}.*` (없으면 호출 측 TTS)
 */
class LocalAudioPlayer(private val context: Context) : AutoCloseable {
    private var player: MediaPlayer? = null
    private var openAssetFd: AssetFileDescriptor? = null

    /**
     * 전국도감 번호에 해당하는 로컬 울음소리를 재생한다.
     * 파일이 없거나 재생에 실패하면 [onFinished]에 false를 전달한다.
     */
    fun playCry(pokemonId: Int, onFinished: (Boolean) -> Unit = {}) {
        val local = resolveLocalAudio(pokemonId, KIND_CRIES)
        if (local == null) {
            onFinished(false)
            return
        }
        playSource(local, onFinished)
    }

    /**
     * 사전 렌더링 낭독 오디오가 있으면 재생하고 true 경로로 끝낸다.
     * 파일이 없으면 재생하지 않고 [onFinished](false)를 호출한다.
     */
    fun playLocalNarration(pokemonId: Int, onFinished: (Boolean) -> Unit = {}) {
        val local = resolveLocalAudio(pokemonId, KIND_NARRATION)
        if (local == null) {
            onFinished(false)
            return
        }
        playSource(local, onFinished)
    }

    /** 로컬 낭독 오디오 파일이 assets 또는 filesDir에 있는지 확인한다. */
    fun hasLocalNarration(pokemonId: Int): Boolean =
        resolveLocalAudio(pokemonId, KIND_NARRATION) != null

    /** 로컬 울음소리 파일이 assets 또는 filesDir에 있는지 확인한다. */
    fun hasLocalCry(pokemonId: Int): Boolean =
        resolveLocalAudio(pokemonId, KIND_CRIES) != null

    /** 로토무 한마디 소리 파일이 있는지 확인한다. [name]은 [CheerMoment.clip]이다. */
    fun hasLine(name: String): Boolean = findAudio("$KIND_LINES/$name") != null

    /** 로토무 한마디를 재생한다. 파일이 없거나 재생에 실패하면 [onFinished]에 false를 전달한다. */
    fun playLine(name: String, onFinished: (Boolean) -> Unit = {}) {
        val local = findAudio("$KIND_LINES/$name")
        if (local == null) {
            onFinished(false)
            return
        }
        playSource(local, onFinished)
    }

    fun stop() {
        runCatching { player?.stop() }
        releasePlayer()
    }

    override fun close() {
        stop()
    }

    private fun playSource(source: AudioSource, onFinished: (Boolean) -> Unit) {
        stop()
        val finished = AtomicBoolean(false)
        fun finish(ok: Boolean) {
            if (finished.compareAndSet(false, true)) {
                releasePlayer()
                onFinished(ok)
            }
        }
        val next = MediaPlayer()
        player = next
        try {
            when (source) {
                is AudioSource.Asset -> {
                    val fd = context.assets.openFd(source.assetPath)
                    openAssetFd = fd
                    next.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                }
                is AudioSource.FilePath -> next.setDataSource(source.path)
            }
            next.setOnCompletionListener { finish(true) }
            next.setOnErrorListener { _, _, _ ->
                finish(false)
                true
            }
            next.setOnPreparedListener { prepared ->
                runCatching { prepared.start() }.onFailure { finish(false) }
            }
            next.prepareAsync()
        } catch (_: Exception) {
            finish(false)
        }
    }

    private fun releasePlayer() {
        runCatching { player?.reset() }
        runCatching { player?.release() }
        player = null
        runCatching { openAssetFd?.close() }
        openAssetFd = null
    }

    private fun resolveLocalAudio(pokemonId: Int, kind: String): AudioSource? {
        if (pokemonId < 1 || pokemonId > MAX_NATIONAL_DEX_ID) return null
        return findAudio("$kind/$pokemonId")
    }

    /** 확장자를 뺀 [path]로 앱에 든 파일을 먼저 찾고, 없으면 기기 저장소에서 찾는다. */
    private fun findAudio(path: String): AudioSource? {
        for (ext in AUDIO_EXTENSIONS) {
            val relative = "local_audio/$path$ext"
            if (assetExists(relative)) {
                return AudioSource.Asset(relative)
            }
            val file = File(context.filesDir, relative)
            if (file.isFile) {
                return AudioSource.FilePath(file.absolutePath)
            }
        }
        return null
    }

    private fun assetExists(path: String): Boolean =
        runCatching {
            context.assets.open(path).use { true }
        }.getOrDefault(false)

    private sealed class AudioSource {
        data class Asset(val assetPath: String) : AudioSource()
        data class FilePath(val path: String) : AudioSource()
    }

    companion object {
        const val MAX_NATIONAL_DEX_ID = 1025
        private const val KIND_CRIES = "cries"
        private const val KIND_NARRATION = "narration"
        private const val KIND_LINES = "lines"
        private val AUDIO_EXTENSIONS = listOf(".mp3", ".wav", ".ogg", ".m4a")
    }
}
