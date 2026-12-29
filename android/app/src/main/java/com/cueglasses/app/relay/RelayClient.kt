package com.cueglasses.app.relay

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class HealthResult(
    val ok: Boolean,
    val authenticated: Boolean,
    val store: String?,
    val message: String,
)

data class AskResult(
    val requestId: String,
    val replyText: String,
)

class RelayClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    suspend fun health(baseUrl: String, apiToken: String): HealthResult = withContext(Dispatchers.IO) {
        val url = join(baseUrl, "/api/health")
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiToken")
            .get()
            .build()
        try {
            http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext HealthResult(false, false, null, "HTTP ${response.code}")
                }
                val json = JSONObject(body.ifBlank { "{}" })
                HealthResult(
                    ok = json.optBoolean("ok", false),
                    authenticated = json.optBoolean("authenticated", apiToken.isBlank().not()),
                    store = json.optString("store").ifBlank { null },
                    message = if (json.optBoolean("ok", false)) "Connected" else "Health check failed",
                )
            }
        } catch (error: Exception) {
            HealthResult(false, false, null, error.message ?: "unreachable")
        }
    }

    suspend fun uploadImage(baseUrl: String, apiToken: String, image: ByteArray): String = withContext(Dispatchers.IO) {
        val contentType = detectImageContentType(image)
        val request = Request.Builder()
            .url(join(baseUrl, "/api/image"))
            .header("Authorization", "Bearer $apiToken")
            .header("Content-Type", contentType)
            .post(image.toRequestBody(contentType.toMediaType()))
            .build()
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (response.code !in 200..299) {
                throw RelayException(parseError(body, "Photo upload failed with HTTP ${response.code}"))
            }
            val imageUrl = JSONObject(body.ifBlank { "{}" }).optString("imageUrl").trim()
            if (imageUrl.isBlank()) throw RelayException("Relay did not return an image URL")
            imageUrl
        }
    }

    suspend fun askAndWait(
        baseUrl: String,
        apiToken: String,
        text: String,
        source: String,
        imageUrl: String? = null,
        timeoutMs: Long = 60_000L,
        pollMs: Long = 250L,
    ): AskResult = withContext(Dispatchers.IO) {
        val requestId = "req_" + UUID.randomUUID().toString().replace("-", "").take(20)
        val payload = JSONObject()
            .put("requestId", requestId)
            .put("text", text)
            .put("source", source)
        if (!imageUrl.isNullOrBlank()) payload.put("imageUrl", imageUrl)

        val askRequest = Request.Builder()
            .url(join(baseUrl, "/api/ask"))
            .header("Authorization", "Bearer $apiToken")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON))
            .build()

        http.newCall(askRequest).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (response.code !in 200..299) {
                throw RelayException(parseError(body, "Ask failed with HTTP ${response.code}"))
            }
        }

        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val poll = Request.Builder()
                .url(join(baseUrl, "/api/reply") + "?requestId=$requestId")
                .header("Authorization", "Bearer $apiToken")
                .get()
                .build()
            http.newCall(poll).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 404) {
                    delay(pollMs)
                    return@use
                }
                if (!response.isSuccessful) {
                    throw RelayException(parseError(body, "Reply poll failed with HTTP ${response.code}"))
                }
                val json = JSONObject(body.ifBlank { "{}" })
                if (json.optString("status") == "ready") {
                    val reply = json.optString("replyText").trim()
                    if (reply.isBlank()) throw RelayException("Cue returned an empty reply")
                    return@withContext AskResult(requestId, reply)
                }
            }
            delay(pollMs)
        }
        throw RelayException("Timed out waiting for Cue's reply")
    }

    private fun join(baseUrl: String, path: String): String = baseUrl.trimEnd('/') + path

    private fun parseError(body: String, fallback: String): String {
        return try {
            JSONObject(body).optString("error").ifBlank { fallback }
        } catch (_: Exception) {
            fallback
        }
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        fun detectImageContentType(bytes: ByteArray): String {
            if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
                return "image/jpeg"
            }
            if (bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()
            ) {
                return "image/png"
            }
            if (bytes.size >= 12 &&
                bytes[4] == 'f'.code.toByte() &&
                bytes[5] == 't'.code.toByte() &&
                bytes[6] == 'y'.code.toByte() &&
                bytes[7] == 'p'.code.toByte()
            ) {
                return "image/heic"
            }
            return "image/jpeg"
        }
    }
}

class RelayException(message: String) : Exception(message)
