package com.beats.app.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class GeneratedAudio(val bytes: ByteArray, val details: ParsedResponse)

class AceClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        // A song can take a few minutes to compose, so wait a long time for the answer.
        .readTimeout(12, TimeUnit.MINUTES)
        .build()

    suspend fun generate(request: SongRequest, apiKey: String, baseUrl: String): GeneratedAudio {
        val body = AceProtocol.buildBody(request).toRequestBody("application/json".toMediaType())

        val text = try {
            val httpRequest = Request.Builder()
                .url("$baseUrl/v1/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .post(body)
                .build()
            http.newCall(httpRequest).await().use { response ->
                val answer = withContext(Dispatchers.IO) { response.body?.string().orEmpty() }
                if (!response.isSuccessful) throw AceProtocol.errorForStatus(response.code, answer)
                answer
            }
        } catch (e: AceException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw AceException(AceException.Kind.TIMEOUT, "ACE Music took too long. Try a shorter song, or try again.")
        } catch (e: IOException) {
            throw AceException(AceException.Kind.NETWORK, "Could not reach ACE Music. Check your internet connection and try again.")
        } catch (e: IllegalArgumentException) {
            throw AceException(AceException.Kind.BAD_REQUEST, "The service address in Settings is not valid.")
        }

        return withContext(Dispatchers.Default) {
            val parsed = AceProtocol.parseResponse(text)
            val bytes = AceProtocol.decodeDataUrl(parsed.audioUrl) ?: download(parsed.audioUrl)
            GeneratedAudio(bytes, parsed)
        }
    }

    private suspend fun download(url: String): ByteArray {
        if (!url.startsWith("https://")) {
            throw AceException(AceException.Kind.BAD_RESPONSE, "ACE Music sent an audio address Beats cannot use.")
        }
        val bytes = try {
            http.newCall(Request.Builder().url(url).get().build()).await().use { response ->
                if (!response.isSuccessful) {
                    throw AceException(AceException.Kind.SERVER, "Could not download the finished song (error ${response.code}).")
                }
                withContext(Dispatchers.IO) { response.body?.bytes() ?: ByteArray(0) }
            }
        } catch (e: AceException) {
            throw e
        } catch (e: IOException) {
            throw AceException(AceException.Kind.NETWORK, "Could not download the finished song. Check your connection and try again.")
        } catch (e: IllegalArgumentException) {
            throw AceException(AceException.Kind.BAD_RESPONSE, "ACE Music sent an audio address Beats cannot use.")
        }
        return bytes
    }

    /** Checks the key. Returns true/false and a short message for the Settings screen. */
    suspend fun testKey(baseUrl: String, apiKey: String): Pair<Boolean, String> {
        val request = try {
            Request.Builder().url("$baseUrl/v1/models").header("Authorization", "Bearer $apiKey").get().build()
        } catch (e: IllegalArgumentException) {
            return false to "The service address is not valid."
        }
        return try {
            http.newCall(request).await().use { response ->
                when {
                    response.isSuccessful -> true to "Connected. ACE Music accepted your key."
                    response.code == 401 || response.code == 403 -> false to "ACE Music did not accept this key."
                    else -> false to "Could not confirm the key (error ${response.code}). It may still work. Try creating a song."
                }
            }
        } catch (e: IOException) {
            false to "Could not reach ACE Music. Check your internet connection."
        }
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response)
        }
    })
}
