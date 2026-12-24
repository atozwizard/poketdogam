package com.twentyflags.poketdogam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * PokeAPI official-artwork 원격 URL. APK에 공식 일러스트 파일을 넣지 않는다.
 * 한 번 받은 그림은 휴대폰의 임시 보관함에만 두어, 다음에는 인터넷 없이도 보여 준다.
 * (2026-12-24 사용자 요청: 가족끼리만 쓰는 앱이며 검색 결과에서 공식 그림으로 구별한다.)
 */
object OfficialArtwork {
    const val LOAD_FAIL_MESSAGE: String =
        "도감 일러스트를 불러오지 못했어-로. 이름과 타입은 로컬에 있어-로."
    const val LOADING_MESSAGE: String = "도감 일러스트를 불러오는 중이야-로…"

    fun url(pokemonId: Int): String =
        "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/$pokemonId.png"

    /**
     * 고른 모습의 원격 그림 주소.
     * 기본 모습은 전국도감 번호 그림을 쓰고, 다른 모습은 그 모습 번호 그림을 쓴다.
     * 모습 그림이 없으면 기본 모습 그림으로 돌아간다.
     */
    fun urlFor(pokemonId: Int, formName: String): String {
        if (formName.isBlank() || formName == "base") return url(pokemonId)
        FormArtworkIds.officialId(pokemonId, formName)?.let { return url(it) }
        FormArtworkIds.homeUrl(pokemonId, formName)?.let { return it }
        return url(pokemonId)
    }

    /**
     * 원격 PNG를 디코드한다. 실패하면 null.
     * IO 스레드에서만 호출한다.
     */
    fun downloadBitmap(
        pokemonId: Int,
        formName: String = "base",
        connectTimeoutMs: Int = 8_000,
        readTimeoutMs: Int = 8_000,
    ): Bitmap? {
        if (pokemonId !in 1..1025) return null
        return runCatching {
            val connection = (URL(urlFor(pokemonId, formName)).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                requestMethod = "GET"
                doInput = true
            }
            try {
                if (connection.responseCode !in 200..299) return null
                connection.inputStream.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    /** 목록에서 같은 그림을 다시 읽지 않도록 작은 그림을 메모리에 잠시 둔다. */
    private val thumbnails = LruCache<Int, Bitmap>(80)

    /** 임시 보관함 안에서 이 포켓몬 그림이 놓이는 자리. */
    fun cacheFile(cacheDir: File, pokemonId: Int): File = File(File(cacheDir, "artwork"), "$pokemonId.png")

    /**
     * 목록에 쓸 작은 그림을 돌려준다. 보관해 둔 그림이 있으면 인터넷 없이 읽고,
     * 없으면 한 번 내려받아 보관한다. 실패하면 null이며 화면은 타입 그림을 대신 보여 준다.
     * IO 스레드에서만 호출한다.
     */
    fun thumbnail(cacheDir: File, pokemonId: Int, maxEdge: Int = 192): Bitmap? {
        if (pokemonId !in 1..1025) return null
        thumbnails.get(pokemonId)?.let { return it }
        val file = cacheFile(cacheDir, pokemonId)
        if (!file.isFile && !download(pokemonId, file)) return null
        val bitmap = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(maxOf(bounds.outWidth, bounds.outHeight), maxEdge)
            }
            BitmapFactory.decodeFile(file.path, options)
        }.getOrNull()
        if (bitmap == null) {
            // 깨진 파일은 지워서 다음에 다시 받게 한다.
            file.delete()
            return null
        }
        thumbnails.put(pokemonId, bitmap)
        return bitmap
    }

    /** 큰 그림을 [maxEdge]에 가깝게 줄일 때 쓸 배수(1, 2, 4…)를 구한다. */
    fun sampleSize(longEdge: Int, maxEdge: Int): Int {
        var sample = 1
        while (longEdge / (sample * 2) >= maxEdge) sample *= 2
        return sample
    }

    /** 그림을 임시 파일로 받은 뒤 이름을 바꿔, 받다 만 파일이 남지 않게 한다. */
    private fun download(pokemonId: Int, target: File): Boolean = runCatching {
        target.parentFile?.mkdirs()
        val partial = File(target.path + ".part")
        val connection = (URL(url(pokemonId)).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        try {
            if (connection.responseCode !in 200..299) return false
            connection.inputStream.use { input -> partial.outputStream().use { input.copyTo(it) } }
        } finally {
            connection.disconnect()
        }
        partial.renameTo(target)
    }.getOrDefault(false)
}
