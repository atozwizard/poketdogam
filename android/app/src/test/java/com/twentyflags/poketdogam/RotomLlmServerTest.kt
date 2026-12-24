package com.twentyflags.poketdogam

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RotomLlmServerTest {
    @Test
    fun commandUsesOnlyLocalAddressAndBigCores() {
        val command = RotomLlmServer.command(File("/lib/exe.so"), File("/m.gguf"), 5000, listOf(4, 5, 6, 7))
        assertEquals("127.0.0.1", command[command.indexOf("--host") + 1])
        assertEquals("0xf0", command[command.indexOf("-C") + 1])
        assertEquals("4", command[command.indexOf("-t") + 1])
        assertFalse(RotomLlmServer.command(File("a"), File("b"), 1, emptyList()).contains("-C"))
    }

    @Test
    fun parsesStreamingLines() {
        assertEquals("안녕", RotomLlmServer.parseChunk("""data: {"choices":[{"delta":{"content":"안녕"}}]}"""))
        assertNull(RotomLlmServer.parseChunk("""data: {"choices":[{"delta":{"role":"assistant","content":null}}]}"""))
        assertNull(RotomLlmServer.parseChunk("""data: {"choices":[]}"""))
        assertNull(RotomLlmServer.parseChunk("data: [DONE]"))
        assertNull(RotomLlmServer.parseChunk(""))
    }

    @Test
    fun bodyTurnsThinkingOff() {
        val body = JSONObject(RotomLlmServer.body(listOf(RotomMessage("user", "안녕")), 60))
        assertFalse(body.getJSONObject("chat_template_kwargs").getBoolean("enable_thinking"))
        assertTrue(body.getBoolean("stream"))
    }
}
