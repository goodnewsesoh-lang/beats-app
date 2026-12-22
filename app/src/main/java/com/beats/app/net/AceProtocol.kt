package com.beats.app.net

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

enum class Vocals(val label: String) {
    MALE("Male"),
    FEMALE("Female"),
    INSTRUMENTAL("Instrumental"),
}

/** Everything the person chose on the Create screen. */
data class SongRequest(
    val title: String,
    val genre: String,
    val description: String,
    val vocals: Vocals,
    val mood: String,
    val instruments: List<String>,
    val bpm: Int?,
    val durationSec: Int,
    val lyrics: String,
    val language: String,
)

data class ParsedResponse(
    val audioUrl: String,
    val content: String,
    val lyrics: String,
    val caption: String?,
    val bpm: Int?,
    val durationSec: Int?,
)

class AceException(val kind: Kind, message: String) : Exception(message) {
    enum class Kind { BAD_KEY, BUSY, TIMEOUT, NETWORK, SERVER, BAD_RESPONSE, BAD_REQUEST }
}

/**
 * Builds requests for, and reads answers from, the ACE Music API
 * (an OpenAI-style POST /v1/chat/completions that returns audio as a base64 data URL).
 * Kept free of Android classes so it can be unit-tested on a normal computer.
 */
object AceProtocol {

    fun buildCaption(r: SongRequest): String {
        val parts = mutableListOf<String>()
        parts += r.genre
        if (r.mood.isNotBlank()) parts += "${r.mood.lowercase()} mood"
        if (r.instruments.isNotEmpty()) parts += r.instruments.joinToString(", ")
        when (r.vocals) {
            Vocals.MALE -> parts += "male lead vocals"
            Vocals.FEMALE -> parts += "female lead vocals"
            Vocals.INSTRUMENTAL -> parts += "instrumental, no vocals"
        }
        if (r.description.isNotBlank()) parts += r.description.trim()
        return parts.joinToString(", ")
    }

    fun defaultTitle(r: SongRequest): String {
        val words = r.description.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(5)
        if (words.isNotEmpty()) {
            return words.joinToString(" ").replaceFirstChar { it.uppercase() }
        }
        return "${r.genre} ${r.mood}".trim()
    }

    fun buildBody(r: SongRequest): String {
        val caption = buildCaption(r)
        val instrumental = r.vocals == Vocals.INSTRUMENTAL
        val ownLyrics = r.lyrics.trim()
        val aiLyrics = !instrumental && ownLyrics.isEmpty()
        val body = buildJsonObject {
            put("stream", false)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    put("content", caption)
                }
            }
            if (!instrumental && ownLyrics.isNotEmpty()) put("lyrics", ownLyrics)
            if (aiLyrics) put("sample_mode", true)
            putJsonObject("audio_config") {
                put("duration", r.durationSec)
                r.bpm?.let { put("bpm", it) }
                put("vocal_language", r.language)
                put("instrumental", instrumental)
                put("format", "mp3")
            }
        }
        return body.toString()
    }

    fun parseResponse(body: String): ParsedResponse {
        val root = try {
            Json.parseToJsonElement(body).jsonObject
        } catch (e: Exception) {
            throw AceException(AceException.Kind.BAD_RESPONSE, "ACE Music sent back something Beats could not read. Try again.")
        }
        val message = (root["choices"] as? JsonArray)
            ?.firstOrNull()
            ?.let { it as? JsonObject }
            ?.get("message")
            ?.let { it as? JsonObject }
            ?: throw AceException(AceException.Kind.BAD_RESPONSE, "ACE Music sent back an empty answer. Try again.")

        val content = (message["content"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val audioElement = message["audio"]
        val firstAudio: JsonObject? = when (audioElement) {
            is JsonArray -> audioElement.firstOrNull() as? JsonObject
            is JsonObject -> audioElement
            else -> null
        }
        val urlElement = firstAudio?.get("audio_url")
        val url: String? = when (urlElement) {
            is JsonObject -> (urlElement["url"] as? JsonPrimitive)?.contentOrNull
            is JsonPrimitive -> urlElement.contentOrNull
            else -> null
        }
        if (url.isNullOrBlank()) {
            throw AceException(AceException.Kind.BAD_RESPONSE, "ACE Music did not send any audio. Try again.")
        }
        return ParsedResponse(
            audioUrl = url,
            content = content,
            lyrics = extractLyrics(content),
            caption = field(content, "Caption"),
            bpm = field(content, "BPM")?.let { firstNumber(it) },
            durationSec = field(content, "Duration")?.let { firstNumber(it) },
        )
    }

    fun extractLyrics(content: String): String {
        val marker = "## Lyrics"
        val index = content.indexOf(marker)
        if (index < 0) return ""
        return content.substring(index + marker.length).trim()
    }

    private fun field(content: String, name: String): String? =
        Regex("\\*\\*$name:\\*\\*\\s*(.+)").find(content)?.groupValues?.get(1)?.trim()

    private fun firstNumber(text: String): Int? = Regex("\\d+").find(text)?.value?.toIntOrNull()

    /** Returns the audio bytes of a data:audio/...;base64,... address, or null for a normal web address. */
    @OptIn(ExperimentalEncodingApi::class)
    fun decodeDataUrl(url: String): ByteArray? {
        if (!url.startsWith("data:")) return null
        val comma = url.indexOf(',')
        if (comma < 0) throw AceException(AceException.Kind.BAD_RESPONSE, "The audio from ACE Music was damaged. Try again.")
        return try {
            Base64.Mime.decode(url.substring(comma + 1))
        } catch (e: IllegalArgumentException) {
            throw AceException(AceException.Kind.BAD_RESPONSE, "The audio from ACE Music was damaged. Try again.")
        }
    }

    fun errorForStatus(code: Int, body: String): AceException {
        val rawDetail: String? = try {
            val element = Json.parseToJsonElement(body).jsonObject["detail"]
            (element as? JsonPrimitive)?.contentOrNull ?: element?.toString()
        } catch (e: Exception) {
            null
        }
        val detail = rawDetail?.take(200)
        return when {
            code == 401 || code == 403 ->
                AceException(AceException.Kind.BAD_KEY, "ACE Music did not accept your key. Check it in Settings.")
            code == 402 ->
                AceException(AceException.Kind.BAD_REQUEST, "Your ACE Music account has no credits left.")
            code == 429 ->
                AceException(AceException.Kind.BUSY, "ACE Music is busy right now. Wait a minute, then try again.")
            code == 408 || code == 504 ->
                AceException(AceException.Kind.TIMEOUT, "ACE Music took too long. Try a shorter song, or try again.")
            code in 400..499 ->
                AceException(AceException.Kind.BAD_REQUEST, "ACE Music could not use this request" + (detail?.let { ": $it" } ?: "."))
            else ->
                AceException(AceException.Kind.SERVER, "ACE Music had a problem (error $code). Try again later.")
        }
    }
}
