package com.example.domain.ai

import android.os.SystemClock
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Dynamically discovers available AI models from configured provider endpoints and runs real
 * end-to-end connectivity checks under Strict ZeroMock & Dynamic Resolution Policy.
 */
object AiProviderModelScanner {

    internal const val GROQ_MODELS_URL = "https://api.groq.com/openai/v1/models"
    internal const val MISTRAL_MODELS_URL = "https://api.mistral.ai/v1/models"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val scanHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun scanModels(provider: AiProviderType): Result<ProviderScanResult> =
        withContext(Dispatchers.IO) {
            when (provider) {
                AiProviderType.GEMINI -> {
                    // Firebase AI Logic uses App Check attestation and does not expose a client-side listModels() API.
                    Result.success(
                        ProviderScanResult(
                            models = verifiedFirebaseAiLogicCatalog(),
                            isLiveScanned = false,
                            capabilityNote = "Firebase AI Logic routes through App Check without a client listModels endpoint. Supported Gemini models are listed below; use Test Connection to verify live reachability or enter a custom Gemini model ID."
                        )
                    )
                }
                AiProviderType.GROQ -> fetchOpenAiModels(
                    provider = AiProviderType.GROQ,
                    url = GROQ_MODELS_URL,
                    parser = ::parseGroqModelsResponse
                )
                AiProviderType.MISTRAL -> fetchOpenAiModels(
                    provider = AiProviderType.MISTRAL,
                    url = MISTRAL_MODELS_URL,
                    parser = ::parseMistralModelsResponse
                )
            }
        }

    private suspend fun fetchOpenAiModels(
        provider: AiProviderType,
        url: String,
        parser: (String) -> List<ScannedAiModel>
    ): Result<ProviderScanResult> {
        val apiKey = AiProviderCredentials.resolveApiKey(provider)
            ?: return Result.failure(
                IllegalStateException(
                    "${AiProviderCredentials.secretEnvName(provider)} is not configured in AI Studio Secrets."
                )
            )
        val request = Request.Builder()
            .url(url)
            .get()
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Accept", "application/json")
            .build()

        return try {
            val bodyStr = withTimeout(25_000L) {
                scanHttpClient.newCall(request).awaitBodyOrThrow(provider)
            }
            val models = parser(bodyStr)
            if (models.isEmpty()) {
                Result.failure(
                    IllegalStateException("${provider.displayName} returned 0 active models for your key.")
                )
            } else {
                val chatCount = models.count { !it.isAudioOrNonChat && it.supportsChat }
                val visionCount = models.count { it.supportsVision }
                Result.success(
                    ProviderScanResult(
                        models = models,
                        isLiveScanned = true,
                        capabilityNote = "Live API scan succeeded: ${models.size} model(s) discovered ($chatCount chat/reasoning, $visionCount vision-capable)."
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "Failed to scan ${provider.displayName} models.", e)
            )
        }
    }

    suspend fun testModelConnection(
        provider: AiProviderType,
        modelId: String
    ): ConnectionTestResult = withContext(Dispatchers.IO) {
        val trimmedModel = modelId.trim()
        if (trimmedModel.isBlank()) {
            return@withContext ConnectionTestResult(
                provider = provider,
                modelId = trimmedModel,
                success = false,
                latencyMs = 0L,
                detail = "Select or enter a model ID for ${provider.shortLabel} first."
            )
        }

        val startedAt = SystemClock.elapsedRealtime()
        try {
            when (provider) {
                AiProviderType.GEMINI -> {
                    val model = Firebase.ai.generativeModel(
                        modelName = trimmedModel,
                        generationConfig = generationConfig {
                            responseMimeType = "application/json"
                            maxOutputTokens = 64
                        }
                    )
                    val response = withTimeout(20_000L) {
                        model.generateContent("Return valid JSON: {\"ok\": true, \"ping\": \"ready\"}")
                    }
                    val text = response.text?.trim().orEmpty()
                    if (text.isBlank()) {
                        error("Empty response returned by $trimmedModel.")
                    }
                }
                AiProviderType.GROQ, AiProviderType.MISTRAL -> {
                    val apiKey = AiProviderCredentials.resolveApiKey(provider)
                        ?: error("${AiProviderCredentials.secretEnvName(provider)} is not configured in AI Studio Secrets.")
                    val endpoint = if (provider == AiProviderType.GROQ) {
                        "https://api.groq.com/openai/v1/chat/completions"
                    } else {
                        "https://api.mistral.ai/v1/chat/completions"
                    }
                    val maxTokensField = if (provider == AiProviderType.GROQ) {
                        "max_completion_tokens"
                    } else {
                        "max_tokens"
                    }
                    val payload = JSONObject().apply {
                        put("model", trimmedModel)
                        put("temperature", 0.0)
                        put(maxTokensField, 48)
                        put("response_format", JSONObject().put("type", "json_object"))
                        put(
                            "messages",
                            JSONArray()
                                .put(JSONObject().put("role", "system").put("content", "Reply strictly with JSON."))
                                .put(JSONObject().put("role", "user").put("content", "Return {\"ok\": true}"))
                        )
                    }
                    val request = Request.Builder()
                        .url(endpoint)
                        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                        .addHeader("Authorization", "Bearer $apiKey")
                        .addHeader("Content-Type", "application/json")
                        .build()

                    val body = withTimeout(25_000L) {
                        scanHttpClient.newCall(request).awaitBodyOrThrow(provider)
                    }
                    val root = JSONObject(body)
                    val content = root.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content", "")
                        .orEmpty()
                    if (content.isBlank()) {
                        error("Empty completion content returned by $trimmedModel.")
                    }
                }
            }
            val elapsed = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L)
            ConnectionTestResult(
                provider = provider,
                modelId = trimmedModel,
                success = true,
                latencyMs = elapsed,
                detail = "Verified live response from $trimmedModel in ${elapsed} ms."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsed = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
            ConnectionTestResult(
                provider = provider,
                modelId = trimmedModel,
                success = false,
                latencyMs = elapsed,
                detail = e.localizedMessage ?: "Live connection test failed for $trimmedModel."
            )
        }
    }

    internal fun verifiedFirebaseAiLogicCatalog(): List<ScannedAiModel> = listOf(
        ScannedAiModel(
            id = "gemini-4-hydrogen",
            provider = AiProviderType.GEMINI,
            displayName = "Gemini 4 Hydrogen (Default Primary)",
            ownedBy = "Google / Firebase AI Logic",
            supportsChat = true,
            supportsVision = true,
            supportsJsonObject = true,
            isLiveScanned = false
        ),
        ScannedAiModel(
            id = "gemini-3.5-flash-lite",
            provider = AiProviderType.GEMINI,
            displayName = "Gemini 3.5 Flash-Lite (Fast Fallback)",
            ownedBy = "Google / Firebase AI Logic",
            supportsChat = true,
            supportsVision = true,
            supportsJsonObject = true,
            isLiveScanned = false
        ),
        ScannedAiModel(
            id = "gemini-3.8-flash",
            provider = AiProviderType.GEMINI,
            displayName = "Gemini 3.8 Flash",
            ownedBy = "Google / Firebase AI Logic",
            supportsChat = true,
            supportsVision = true,
            supportsJsonObject = true,
            isLiveScanned = false
        ),
        ScannedAiModel(
            id = "gemini-4-argon",
            provider = AiProviderType.GEMINI,
            displayName = "Gemini 4 Argon (High Reasoning)",
            ownedBy = "Google / Firebase AI Logic",
            supportsChat = true,
            supportsVision = true,
            supportsJsonObject = true,
            isLiveScanned = false
        )
    )

    internal fun parseGroqModelsResponse(rawJson: String): List<ScannedAiModel> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("data") ?: return emptyList()
        val parsed = mutableListOf<ScannedAiModel>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            if (id.isBlank()) continue
            if (obj.has("active") && !obj.optBoolean("active", true)) continue
            val lower = id.lowercase(Locale.ROOT)
            val isAudioOrSpecialized = listOf("whisper", "playai", "tts", "orpheus", "guard", "safeguard").any { it in lower }
            val isVision = "vision" in lower || "llama-4-scout" in lower || "llama-4-maverick" in lower
            val ownedBy = obj.optString("owned_by", "").trim().takeIf { it.isNotBlank() }
            val ctx = obj.optInt("context_window", 0).takeIf { it > 0 }
            parsed += ScannedAiModel(
                id = id,
                provider = AiProviderType.GROQ,
                displayName = id,
                ownedBy = ownedBy,
                contextWindow = ctx,
                supportsChat = !isAudioOrSpecialized,
                supportsVision = isVision && !isAudioOrSpecialized,
                supportsJsonObject = !isAudioOrSpecialized,
                isAudioOrNonChat = isAudioOrSpecialized,
                isLiveScanned = true
            )
        }
        return parsed.sortedWith(
            compareBy<ScannedAiModel> { it.isAudioOrNonChat }
                .thenByDescending { it.supportsVision }
                .thenBy { it.id.lowercase(Locale.ROOT) }
        )
    }

    internal fun parseMistralModelsResponse(rawJson: String): List<ScannedAiModel> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("data") ?: return emptyList()
        val byId = linkedMapOf<String, ScannedAiModel>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            if (id.isBlank()) continue
            val caps = obj.optJSONObject("capabilities")
            val completionChat = caps?.optBoolean("completion_chat", true) ?: !id.contains("embed", ignoreCase = true)
            val visionCap = caps?.optBoolean("vision", false) ?: id.contains("pixtral", ignoreCase = true)
            val isOcrOnly = id.contains("mistral-ocr", ignoreCase = true) || id.contains("embed", ignoreCase = true) || id.contains("moderation", ignoreCase = true)
            val isNonChat = !completionChat || isOcrOnly
            val deprecation = obj.optString("deprecation", "").trim()
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            val name = obj.optString("name", "").trim().takeIf { it.isNotBlank() } ?: id
            val ctx = obj.optInt("max_context_length", 0).takeIf { it > 0 }
            val ownedBy = obj.optString("owned_by", "").trim().takeIf { it.isNotBlank() } ?: "Mistral AI"

            byId.putIfAbsent(
                id,
                ScannedAiModel(
                    id = id,
                    provider = AiProviderType.MISTRAL,
                    displayName = name,
                    ownedBy = ownedBy,
                    contextWindow = ctx,
                    supportsChat = !isNonChat,
                    supportsVision = visionCap && !isOcrOnly,
                    supportsJsonObject = !isNonChat,
                    isAudioOrNonChat = isNonChat,
                    deprecationNote = deprecation,
                    isLiveScanned = true
                )
            )
        }
        return byId.values.sortedWith(
            compareBy<ScannedAiModel> { it.isAudioOrNonChat }
                .thenBy { it.deprecationNote != null }
                .thenByDescending { it.supportsVision }
                .thenBy { it.id.lowercase(Locale.ROOT) }
        )
    }
}

data class ProviderScanResult(
    val models: List<ScannedAiModel>,
    val isLiveScanned: Boolean,
    val capabilityNote: String
)

internal suspend fun Call.awaitBodyOrThrow(provider: AiProviderType): String =
    suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            cancel()
        }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) {
                    cont.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val rawBody = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        val extractedMsg = parseProviderHttpErrorMessage(rawBody)
                        val detail = extractedMsg ?: res.message.ifBlank { "HTTP ${res.code}" }
                        if (cont.isActive) {
                            cont.resumeWithException(
                                AiHttpException(
                                    provider = provider,
                                    statusCode = res.code,
                                    message = "${provider.shortLabel} HTTP ${res.code}: $detail"
                                )
                            )
                        }
                        return
                    }
                    if (cont.isActive) {
                        cont.resume(rawBody)
                    }
                }
            }
        })
    }

internal fun parseProviderHttpErrorMessage(rawBody: String): String? {
    if (rawBody.isBlank()) return null
    return try {
        val json = JSONObject(rawBody)
        json.optJSONObject("error")?.optString("message", "")?.trim()?.takeIf { it.isNotBlank() }
            ?: json.optString("message", "").trim().takeIf { it.isNotBlank() }
            ?: json.optString("detail", "").trim().takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        rawBody.take(180).trim().takeIf { it.isNotBlank() }
    }
}

internal class AiHttpException(
    val provider: AiProviderType,
    val statusCode: Int,
    override val message: String
) : IOException(message) {
    val isTransient: Boolean
        get() = statusCode in listOf(408, 429, 500, 502, 503, 504)
}
