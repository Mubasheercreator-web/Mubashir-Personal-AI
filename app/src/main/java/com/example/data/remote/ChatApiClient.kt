package com.example.data.remote

import android.util.Log
import com.example.model.MessageRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

private const val TAG = "ChatApiClient"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

data class ApiChatMessage(
    val role: MessageRole,
    val content: String,
    val imageDataUrl: String? = null
)

data class HealthCheckResult(
    val ok: Boolean,
    val message: String,
    val webSearchConfigured: Boolean = false
)

sealed interface StreamEvent {
    data class Token(val text: String) : StreamEvent
    data object Done : StreamEvent
}

class ChatApiException(message: String, cause: Throwable? = null) : IOException(message, cause)

class ChatApiClient {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    fun validateHttpsBaseUrl(rawUrl: String): String? {
        val cleaned = rawUrl.trim().trimEnd('/')
        if (cleaned.isEmpty()) return null
        return try {
            val uri = URI(cleaned)
            val scheme = uri.scheme?.lowercase()
            if (scheme != "https") return null
            if (uri.host.isNullOrBlank()) return null
            if (!uri.userInfo.isNullOrBlank()) return null
            cleaned
        } catch (_: Exception) {
            null
        }
    }

    suspend fun checkHealth(rawBaseUrl: String): HealthCheckResult = withContext(Dispatchers.IO) {
        val baseUrl = validateHttpsBaseUrl(rawBaseUrl)
            ?: return@withContext HealthCheckResult(
                ok = false,
                message = "Please enter a valid HTTPS backend URL (e.g. https://your-server.onrender.com)."
            )

        val request = Request.Builder()
            .url("$baseUrl/health")
            .get()
            .header("Accept", "application/json")
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext HealthCheckResult(
                        ok = false,
                        message = "Server returned HTTP ${response.code}. Confirm server.js is deployed and running."
                    )
                }
                val json = try {
                    JSONObject(body)
                } catch (_: Exception) {
                    return@withContext HealthCheckResult(
                        ok = false,
                        message = "Server responded, but /health did not return valid JSON."
                    )
                }
                val ok = json.optBoolean("ok", false)
                val webSearch = json.optBoolean("webSearchConfigured", false)
                val model = json.optString("model", "openrouter/free")
                if (ok) {
                    val searchLabel = if (webSearch) "Tavily search ready" else "Tavily key not set"
                    HealthCheckResult(
                        ok = true,
                        message = "Connected to Mubasheer AI backend ($model, $searchLabel).",
                        webSearchConfigured = webSearch
                    )
                } else {
                    HealthCheckResult(ok = false, message = "Backend reported an unhealthy status.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Health check failed", e)
            HealthCheckResult(
                ok = false,
                message = friendlyNetworkError(e)
            )
        }
    }

    fun streamChat(
        rawBaseUrl: String,
        messages: List<ApiChatMessage>,
        enableWebSearch: Boolean
    ): Flow<StreamEvent> = flow {
        val baseUrl = validateHttpsBaseUrl(rawBaseUrl)
            ?: throw ChatApiException(
                "No valid HTTPS backend URL configured. Open Settings to enter your hosted server.js URL."
            )

        val jsonMessages = JSONArray()
        messages.forEachIndexed { index, msg ->
            val obj = JSONObject().apply {
                put("role", msg.role.apiValue)
                put("content", msg.content)
                if (index == messages.lastIndex && !msg.imageDataUrl.isNullOrBlank()) {
                    put("imageData", msg.imageDataUrl)
                }
            }
            jsonMessages.put(obj)
        }

        val payload = JSONObject().apply {
            put("messages", jsonMessages)
            put("enableWebSearch", enableWebSearch)
        }.toString()

        val request = Request.Builder()
            .url("$baseUrl/api/chat")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json")
            .build()

        val call = httpClient.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val rawError = response.body?.string().orEmpty()
                    val serverMessage = extractErrorMessage(rawError, response.code)
                    throw ChatApiException(serverMessage)
                }

                val body = response.body
                    ?: throw ChatApiException("Backend returned an empty streaming response.")

                val reader = body.byteStream().bufferedReader(Charsets.UTF_8)
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    currentCoroutineContext().ensureActive()
                    val trimmed = line.orEmpty().trim()
                    if (!trimmed.startsWith("data:")) continue

                    val data = trimmed.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue

                    val packet = try {
                        JSONObject(data)
                    } catch (_: Exception) {
                        continue
                    }

                    if (packet.has("error") && !packet.isNull("error")) {
                        throw ChatApiException(packet.optString("error", "Streaming failed."))
                    }

                    if (packet.optBoolean("done", false)) {
                        emit(StreamEvent.Done)
                        return@flow
                    }

                    if (packet.has("token") && !packet.isNull("token")) {
                        val token = packet.optString("token", "")
                        if (token.isNotEmpty()) {
                            emit(StreamEvent.Token(token))
                        }
                    }
                }
                emit(StreamEvent.Done)
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        } catch (e: ChatApiException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chat streaming failed", e)
            throw ChatApiException(friendlyNetworkError(e), e)
        }
    }.flowOn(Dispatchers.IO)

    private fun extractErrorMessage(rawBody: String, statusCode: Int): String {
        if (rawBody.isNotBlank()) {
            try {
                val json = JSONObject(rawBody)
                val msg = json.optString("error", "")
                if (msg.isNotBlank()) return msg
            } catch (_: Exception) {
                // Non-JSON upstream error (e.g., proxy HTML page).
            }
        }
        return when (statusCode) {
            429 -> "Rate limit reached. Please wait a moment and try again."
            502, 503, 504 -> "Backend or OpenRouter is temporarily unavailable (HTTP $statusCode). If using Render Free, wait a few seconds and retry."
            else -> "Request failed with HTTP $statusCode. Check your backend URL and server logs."
        }
    }

    private fun friendlyNetworkError(e: Exception): String {
        val msg = e.localizedMessage.orEmpty()
        return when {
            msg.contains("Unable to resolve host", ignoreCase = true) ->
                "Cannot reach that host. Check the HTTPS URL and your internet connection."
            msg.contains("timeout", ignoreCase = true) ->
                "Connection timed out. Free hosting servers may take 30–50 seconds to wake up — please retry."
            msg.contains("SSL", ignoreCase = true) || msg.contains("Cert", ignoreCase = true) ->
                "Secure HTTPS connection could not be verified."
            else -> "Could not connect to backend: ${msg.ifBlank { "Network error." }}"
        }
    }
}
