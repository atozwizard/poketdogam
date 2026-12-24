package com.twentyflags.poketdogam

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RotomModelStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val content = ByteArray(600_000) { (it % 251).toByte() }
    private val spec = RotomModelSpec(
        "m.gguf", "https://example.test/m.gguf", content.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) },
    )
    private var range: String? = null

    /** Range 요청을 처리하는 가짜 서버. [resumable]이 false면 항상 처음부터 보낸다. */
    private fun store(served: ByteArray = content, resumable: Boolean = true) =
        RotomModelStore(folder.root, spec) { url ->
            object : HttpURLConnection(url) {
                override fun setRequestProperty(key: String, value: String) { if (key == "Range") range = value }
                private val from get() = if (resumable) range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0 else 0
                override fun getResponseCode() = if (from > 0) 206 else 200
                override fun getInputStream() = ByteArrayInputStream(served, from, served.size - from)
                override fun connect() = Unit
                override fun disconnect() = Unit
                override fun usingProxy() = false
            }
        }

    @Test
    fun downloadsAndVerifies() {
        val progress = mutableListOf<Int>()
        assertArrayEquals(content, store().download(onProgress = progress::add)!!.readBytes())
        assertEquals(100, progress.last())
    }

    @Test
    fun resumesPartialFile() {
        File(folder.root, "m.gguf.part").writeBytes(content.copyOf(100_000))
        assertArrayEquals(content, store().download()!!.readBytes())
        assertEquals("bytes=100000-", range)
    }

    @Test
    fun restartsWhenServerCannotResume() {
        File(folder.root, "m.gguf.part").writeBytes(ByteArray(100_000))
        assertArrayEquals(content, store(resumable = false).download()!!.readBytes())
    }

    @Test
    fun rejectsDamagedFile() {
        val store = store(served = content.copyOf().also { it[5] = 99 })
        assertThrows(IOException::class.java) { store.download() }
        assertNull(store.readyFile())
        assertFalse(File(folder.root, "m.gguf.part").exists())
    }

    @Test
    fun cancelKeepsPartialFileForNextTime() {
        var calls = 0
        assertNull(store().download(isCancelled = { ++calls > 2 }))
        assertNull(store().readyFile())
        assertArrayEquals(content, store().download()!!.readBytes())
    }
}
