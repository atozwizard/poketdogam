package com.twentyflags.poketdogam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.net.HttpURLConnection
import java.net.URL

/**
 * PokeAPI official-artwork 원격 URL. APK에 공식 일러스트 파일을 넣지 않는다.
 */
object OfficialArtwork {
    const val LOAD_FAIL_MESSAGE: String =
        "도감 일러스트를 불러오지 못했어-로. 이름과 타입은 로컬에 있어-로."
    const val LOADING_MESSAGE: String = "도감 일러스트를 불러오는 중이야-로…"

    fun url(pokemonId: Int): String =
        "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/$pokemonId.png"

    /**
     * 원격 PNG를 디코드한다. 실패하면 null.
     * IO 스레드에서만 호출한다.
     */
    fun downloadBitmap(pokemonId: Int, connectTimeoutMs: Int = 8_000, readTimeoutMs: Int = 8_000): Bitmap? {
        if (pokemonId !in 1..1025) return null
        return runCatching {
            val connection = (URL(url(pokemonId)).openConnection() as HttpURLConnection).apply {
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
}
