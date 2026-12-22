package com.beats.app.net

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.content
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AceProtocolTest {

    private fun request(
        vocals: Vocals = Vocals.FEMALE,
        lyrics: String = "",
        bpm: Int? = null,
    ) = SongRequest(
        title = "",
        genre = "Amapiano",
        description = "a song about sunrise",
        vocals = vocals,
        mood = "Happy",
        instruments = listOf("Log drum", "Piano"),
        bpm = bpm,
        durationSec = 60,
        lyrics = lyrics,
        language = "en",
    )

    private fun parse(body: String): JsonObject = Json.parseToJsonElement(body).jsonObject

    @Test
    fun captionMentionsGenreMoodInstrumentsAndVoice() {
        val caption = AceProtocol.buildCaption(request(Vocals.MALE))
        assertTrue(caption.contains("Amapiano"))
        assertTrue(caption.contains("happy mood"))
        assertTrue(caption.contains("Log drum, Piano"))
        assertTrue(caption.contains("male lead vocals"))
        assertTrue(caption.contains("a song about sunrise"))
    }

    @Test
    fun vocalsWithoutLyricsAskTheServiceToWriteThem() {
        val body = parse(AceProtocol.buildBody(request()))
        assertTrue(body["sample_mode"]!!.jsonPrimitive.boolean)
        assertFalse(body.containsKey("lyrics"))
        val config = body["audio_config"]!!.jsonObject
        assertFalse(config["instrumental"]!!.jsonPrimitive.boolean)
        assertEquals(60, config["duration"]!!.jsonPrimitive.int)
        assertFalse(config.containsKey("bpm"))
    }

    @Test
    fun ownLyricsAreSentAndSampleModeIsOff() {
        val body = parse(AceProtocol.buildBody(request(lyrics = "[Verse 1]\nHello", bpm = 112)))
        assertEquals("[Verse 1]\nHello", body["lyrics"]!!.jsonPrimitive.content)
        assertFalse(body.containsKey("sample_mode"))
        assertEquals(112, body["audio_config"]!!.jsonObject["bpm"]!!.jsonPrimitive.int)
    }

    @Test
    fun instrumentalIgnoresLyricsAndSampleMode() {
        val body = parse(AceProtocol.buildBody(request(Vocals.INSTRUMENTAL, lyrics = "ignored")))
        assertFalse(body.containsKey("lyrics"))
        assertFalse(body.containsKey("sample_mode"))
        assertTrue(body["audio_config"]!!.jsonObject["instrumental"]!!.jsonPrimitive.boolean)
        assertEquals(1, body["messages"]!!.jsonArray.size)
    }

    @Test
    fun parsesAudioMetadataAndLyricsFromAnswer() {
        val answer = """
            {"id":"x","choices":[{"finish_reason":"stop","message":{
              "content":"## Metadata\n**Caption:** Upbeat amapiano\n**BPM:** 112\n**Duration:** 60s\n\n## Lyrics\n[Verse 1]\nHello world",
              "audio":[{"type":"audio_url","audio_url":{"url":"data:audio/mpeg;base64,SGVsbG8="}}]}}]}
        """.trimIndent()
        val parsed = AceProtocol.parseResponse(answer)
        assertEquals("data:audio/mpeg;base64,SGVsbG8=", parsed.audioUrl)
        assertEquals("Upbeat amapiano", parsed.caption)
        assertEquals(112, parsed.bpm)
        assertEquals(60, parsed.durationSec)
        assertEquals("[Verse 1]\nHello world", parsed.lyrics)
    }

    @Test
    fun answerWithoutAudioIsAnError() {
        val answer = """{"choices":[{"message":{"content":"Music generated successfully."}}]}"""
        try {
            AceProtocol.parseResponse(answer)
            fail("expected an error")
        } catch (e: AceException) {
            assertEquals(AceException.Kind.BAD_RESPONSE, e.kind)
        }
    }

    @Test
    fun unreadableAnswerIsAnError() {
        try {
            AceProtocol.parseResponse("<html>oops</html>")
            fail("expected an error")
        } catch (e: AceException) {
            assertEquals(AceException.Kind.BAD_RESPONSE, e.kind)
        }
    }

    @Test
    fun decodesDataUrlAndIgnoresWebAddresses() {
        val bytes = AceProtocol.decodeDataUrl("data:audio/mpeg;base64,SGVsbG8=")
        assertEquals("Hello", String(bytes!!))
        assertNull(AceProtocol.decodeDataUrl("https://example.com/song.mp3"))
    }

    @Test
    fun statusCodesBecomeFriendlyErrors() {
        assertEquals(AceException.Kind.BAD_KEY, AceProtocol.errorForStatus(401, "{}").kind)
        assertEquals(AceException.Kind.BUSY, AceProtocol.errorForStatus(429, "").kind)
        assertEquals(AceException.Kind.TIMEOUT, AceProtocol.errorForStatus(504, "").kind)
        assertEquals(AceException.Kind.SERVER, AceProtocol.errorForStatus(500, "").kind)
        val bad = AceProtocol.errorForStatus(400, """{"detail":"missing lyrics"}""")
        assertEquals(AceException.Kind.BAD_REQUEST, bad.kind)
        assertTrue(bad.message!!.contains("missing lyrics"))
    }

    @Test
    fun defaultTitleUsesFirstWordsOfDescription() {
        assertEquals("A song about sunrise", AceProtocol.defaultTitle(request()))
        val blank = request().copy(description = "")
        assertEquals("Amapiano Happy", AceProtocol.defaultTitle(blank))
    }
}
