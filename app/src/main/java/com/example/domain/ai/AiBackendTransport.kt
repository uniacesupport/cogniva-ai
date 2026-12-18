package com.example.domain.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TRANSPORT_TAG = "AiBackendTransport"
private const val GROQ_CHAT_URL = "https://api.groq.com/openai/v1/chat/completions"
private const val MISTRAL_CHAT_URL = "https://api.mistral.ai/v1/chat/completions"
private const val PRIMARY_TIMEOUT_MS = 38_000L
private const val FALLBACK_TIMEOUT_MS = 30_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(429|500|502|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(400|401|403|404)\\b")
private val TRANSIENT_PHRASES = listOf("rate limit", "quota", "resource exhausted", "temporarily unavailable", "overloaded", "deadline", "timeout")

/**
 * Dynamically routes structured JSON, multimodal OCR, and streaming chat requests across
 * `GEMINI`, `GROQ`, and `MISTRAL` using admin-configured task routing rules, enforces daily
 * budget caps when enabled, records real measured token telemetry, and supports automatic
 * cross-provider failover without fabricating any output or token estimates.
 */
class AiBackendTransport(
    private val configFlow: StateFlow<AiEngineConfig>,
    private val usageChecker: (() -> AiQuotaCheckResult)? = null,
    private val usageRecorder: (suspend (
        provider: AiProviderType,
        modelId: String,
        taskType: AiTaskType,
        usage: AiTokenUsage,
        latencyMs: Long,
        success: Boolean
    ) -> Unit)? = null
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private fun enforceQuotaOrThrow() {
        val quota = usageChecker?.invoke() ?: return
        if (!quota.allowed) {
            throw IllegalStateException(
                quota.reason ?: "Cogniva AI daily study budget has been reached for today. Your saved lessons and offline materials remain available."
            )
        }
    }

    suspend fun generateStructuredJson(
        schema: AiSchemaField.ObjectField,
        promptText: String,
        bitmaps: List<Bitmap> = emptyList(),
        maxOutputTokens: Int = 4096,
        thinkingLevel: ThinkingLevel = ThinkingLevel.LOW,
        taskType: AiTaskType = AiTaskType.SOCRATIC_TUTORING
    ): String {
        enforceQuotaOrThrow()
        val config = configFlow.value
        val candidates = config.resolveCandidateProviders(
            taskType = if (bitmaps.isNotEmpty()) AiTaskType.VISION_OCR else taskType,
            requiresVision = bitmaps.isNotEmpty()
        ) { provider -> AiProviderCredentials.isConfigured(provider) }

        var lastError: Exception? = null
        for ((index, provider) in candidates.withIndex()) {
            try {
                return executeProviderStructured(
                    provider = provider,
                    selection = config.selectionFor(provider),
                    schema = schema,
                    promptText = promptText,
                    bitmaps = bitmaps,
                    maxOutputTokens = maxOutputTokens,
                    thinkingLevel = thinkingLevel,
                    taskType = taskType
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                val hasNext = index < candidates.lastIndex
                if (!hasNext) throw e
                Log.w(
                    TRANSPORT_TAG,
                    "Provider ${provider.shortLabel} failed for ${taskType.id} (${e.message}); trying next candidate ${candidates[index + 1].shortLabel}"
                )
            }
        }
        throw (lastError ?: IllegalStateException("No eligible Cogniva AI provider is configured."))
    }

    fun streamChatReply(
        systemPrompt: String,
        history: List<LessonChatMessage>,
        userMessage: String,
        maxOutputTokens: Int = 2048,
        thinkingLevel: ThinkingLevel = ThinkingLevel.LOW,
        taskType: AiTaskType = AiTaskType.FAST_CHAT
    ): Flow<String> = flow {
        enforceQuotaOrThrow()
        val config = configFlow.value
        val candidates = config.resolveCandidateProviders(
            taskType = taskType,
            requiresVision = false
        ) { provider -> AiProviderCredentials.isConfigured(provider) }

        var emittedAny = false
        var lastError: Exception? = null

        for ((index, provider) in candidates.withIndex()) {
            try {
                streamFromProvider(
                    provider = provider,
                    selection = config.selectionFor(provider),
                    systemPrompt = systemPrompt,
                    history = history,
                    userMessage = userMessage,
                    maxOutputTokens = maxOutputTokens,
                    thinkingLevel = thinkingLevel,
                    taskType = taskType
                ).collect { chunk ->
                    if (chunk.isNotEmpty()) {
                        emittedAny = true
                        emit(chunk)
                    }
                }
                if (emittedAny) {
                    return@flow
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                val hasNext = index < candidates.lastIndex
                if (emittedAny || !hasNext) throw e
                Log.w(
                    TRANSPORT_TAG,
                    "Streaming on ${provider.shortLabel} failed before emission for ${taskType.id}; failing over to ${candidates[index + 1].shortLabel}",
                    e
                )
            }
        }

        if (!emittedAny) {
            throw (lastError ?: IllegalStateException("Cogniva AI returned an empty reply. Please try again."))
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun executeProviderStructured(
        provider: AiProviderType,
        selection: ProviderModelSelection,
        schema: AiSchemaField.ObjectField,
        promptText: String,
        bitmaps: List<Bitmap>,
        maxOutputTokens: Int,
        thinkingLevel: ThinkingLevel,
        taskType: AiTaskType
    ): String {
        val preferredModel = if (bitmaps.isNotEmpty()) {
            selection.visionModel.ifBlank { selection.primaryModel }
        } else {
            selection.primaryModel
        }.trim()

        if (preferredModel.isBlank()) {
            throw IllegalStateException(
                "No model is assigned for ${provider.shortLabel} in Admin Studio -> AI Engine."
            )
        }

        val fallbackModel = selection.fallbackModel.trim()
            .takeIf { it.isNotBlank() && it != preferredModel }

        return try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                invokeSingleStructuredCall(
                    provider = provider,
                    modelId = preferredModel,
                    schema = schema,
                    promptText = promptText,
                    bitmaps = bitmaps,
                    maxOutputTokens = maxOutputTokens,
                    thinkingLevel = thinkingLevel,
                    taskType = taskType
                )
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (fallbackModel == null) throw e
            Log.w(TRANSPORT_TAG, "${provider.shortLabel} primary model $preferredModel timed out; falling back to $fallbackModel")
            withTimeout(FALLBACK_TIMEOUT_MS) {
                invokeSingleStructuredCall(
                    provider = provider,
                    modelId = fallbackModel,
                    schema = schema,
                    promptText = promptText,
                    bitmaps = bitmaps,
                    maxOutputTokens = maxOutputTokens,
                    thinkingLevel = thinkingLevel.fallbackStep(),
                    taskType = taskType
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (fallbackModel == null || !isTransientFailure(e)) throw e
            Log.w(TRANSPORT_TAG, "${provider.shortLabel} primary model $preferredModel failed transiently; falling back to $fallbackModel", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                invokeSingleStructuredCall(
                    provider = provider,
                    modelId = fallbackModel,
                    schema = schema,
                    promptText = promptText,
                    bitmaps = bitmaps,
                    maxOutputTokens = maxOutputTokens,
                    thinkingLevel = thinkingLevel.fallbackStep(),
                    taskType = taskType
                )
            }
        }
    }

    private suspend fun invokeSingleStructuredCall(
        provider: AiProviderType,
        modelId: String,
        schema: AiSchemaField.ObjectField,
        promptText: String,
        bitmaps: List<Bitmap>,
        maxOutputTokens: Int,
        thinkingLevel: ThinkingLevel,
        taskType: AiTaskType
    ): String {
        val startMs = System.currentTimeMillis()
        var measuredUsage = AiTokenUsage()
        var callSuccess = false

        try {
            if (provider == AiProviderType.GEMINI) {
                val model = Firebase.ai.generativeModel(
                    modelName = modelId,
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = schema.toFirebaseSchema()
                        this.maxOutputTokens = maxOutputTokens
                        thinkingConfig = thinkingConfig {
                            this.thinkingLevel = thinkingLevel
                        }
                    }
                )
                val contentInput = content {
                    bitmaps.forEach { image(it) }
                    text(promptText)
                }
                val buffer = StringBuilder()
                model.generateContentStream(contentInput).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                    chunk.usageMetadata?.let { meta ->
                        val p = meta.promptTokenCount.coerceAtLeast(0)
                        val c = (meta.candidatesTokenCount ?: 0).coerceAtLeast(0)
                        val t = meta.totalTokenCount.coerceAtLeast(p + c)
                        if (t > 0 || p > 0 || c > 0) {
                            measuredUsage = AiTokenUsage(
                                promptTokens = p,
                                completionTokens = c,
                                totalTokens = t
                            )
                        }
                    }
                }
                callSuccess = true
                return buffer.toString()
            }

            // OpenAI-compatible structured JSON call for Groq or Mistral
            val apiKey = AiProviderCredentials.resolveApiKey(provider)
                ?: throw IllegalStateException(
                    "${AiProviderCredentials.secretEnvName(provider)} is not configured in AI Studio Secrets."
                )
            val endpoint = if (provider == AiProviderType.GROQ) GROQ_CHAT_URL else MISTRAL_CHAT_URL
            val systemMsg = JSONObject()
                .put("role", "system")
                .put("content", schema.toPromptJsonContract())

            val userContent: Any = if (bitmaps.isNotEmpty()) {
                JSONArray().apply {
                    put(JSONObject().put("type", "text").put("text", promptText))
                    bitmaps.forEach { bmp ->
                        val dataUrl = encodeBitmapDataUrl(bmp)
                        put(
                            JSONObject()
                                .put("type", "image_url")
                                .put("image_url", JSONObject().put("url", dataUrl))
                        )
                    }
                }
            } else {
                promptText
            }

            val userMsg = JSONObject()
                .put("role", "user")
                .put("content", userContent)

            val tokenKey = if (provider == AiProviderType.GROQ) "max_completion_tokens" else "max_tokens"
            val body = JSONObject().apply {
                put("model", modelId)
                put("temperature", 0.2)
                put(tokenKey, maxOutputTokens)
                put("response_format", JSONObject().put("type", "json_object"))
                put("messages", JSONArray().put(systemMsg).put(userMsg))
            }

            val request = Request.Builder()
                .url(endpoint)
                .post(body.toString().toRequestBody(jsonMediaType))
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .build()

            val rawResponse = httpClient.newCall(request).awaitBodyOrThrow(provider)
            val root = JSONObject(rawResponse)
            root.optJSONObject("usage")?.let { u ->
                val p = u.optInt("prompt_tokens", 0).coerceAtLeast(0)
                val c = u.optInt("completion_tokens", 0).coerceAtLeast(0)
                val t = u.optInt("total_tokens", p + c).coerceAtLeast(p + c)
                measuredUsage = AiTokenUsage(promptTokens = p, completionTokens = c, totalTokens = t)
            }
            val content = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content", "")
                ?.trim()
                .orEmpty()
            if (content.isBlank()) {
                throw IllegalStateException("${provider.shortLabel} model $modelId returned an empty JSON response.")
            }
            callSuccess = true
            return content
        } finally {
            val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            usageRecorder?.let { recorder ->
                withContext(NonCancellable) {
                    recorder(provider, modelId, taskType, measuredUsage, latencyMs, callSuccess)
                }
            }
        }
    }

    private fun streamFromProvider(
        provider: AiProviderType,
        selection: ProviderModelSelection,
        systemPrompt: String,
        history: List<LessonChatMessage>,
        userMessage: String,
        maxOutputTokens: Int,
        thinkingLevel: ThinkingLevel,
        taskType: AiTaskType
    ): Flow<String> = flow {
        val primaryModel = selection.primaryModel.trim()
        if (primaryModel.isBlank()) {
            throw IllegalStateException("No primary model configured for ${provider.shortLabel}.")
        }
        val fallbackModel = selection.fallbackModel.trim()
            .takeIf { it.isNotBlank() && it != primaryModel }

        var emittedAny = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                streamSingleModel(
                    provider = provider,
                    modelId = primaryModel,
                    systemPrompt = systemPrompt,
                    history = history,
                    userMessage = userMessage,
                    maxOutputTokens = maxOutputTokens,
                    thinkingLevel = thinkingLevel,
                    taskType = taskType
                ).collect { delta ->
                    if (delta.isNotEmpty()) {
                        emittedAny = true
                        emit(delta)
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (emittedAny || fallbackModel == null) throw e
            Log.w(TRANSPORT_TAG, "${provider.shortLabel} streaming timed out; falling back to $fallbackModel")
            withTimeout(FALLBACK_TIMEOUT_MS) {
                streamSingleModel(
                    provider = provider,
                    modelId = fallbackModel,
                    systemPrompt = systemPrompt,
                    history = history,
                    userMessage = userMessage,
                    maxOutputTokens = maxOutputTokens,
                    thinkingLevel = thinkingLevel.fallbackStep(),
                    taskType = taskType
                ).collect { delta ->
                    if (delta.isNotEmpty()) {
                        emittedAny = true
                        emit(delta)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAny || fallbackModel == null || !isTransientFailure(e)) throw e
            Log.w(TRANSPORT_TAG, "${provider.shortLabel} streaming failed transiently; falling back to $fallbackModel", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                streamSingleModel(
                    provider = provider,
                    modelId = fallbackModel,
                    systemPrompt = systemPrompt,
                    history = history,
                    userMessage = userMessage,
                    maxOutputTokens = maxOutputTokens,
                    thinkingLevel = thinkingLevel.fallbackStep(),
                    taskType = taskType
                ).collect { delta ->
                    if (delta.isNotEmpty()) {
                        emittedAny = true
                        emit(delta)
                    }
                }
            }
        }
    }

    private fun streamSingleModel(
        provider: AiProviderType,
        modelId: String,
        systemPrompt: String,
        history: List<LessonChatMessage>,
        userMessage: String,
        maxOutputTokens: Int,
        thinkingLevel: ThinkingLevel,
        taskType: AiTaskType
    ): Flow<String> = flow {
        val startMs = System.currentTimeMillis()
        var measuredUsage = AiTokenUsage()
        var streamSuccess = false

        try {
            if (provider == AiProviderType.GEMINI) {
                val model: GenerativeModel = Firebase.ai.generativeModel(
                    modelName = modelId,
                    systemInstruction = content { text(systemPrompt) },
                    generationConfig = generationConfig {
                        this.maxOutputTokens = maxOutputTokens
                        thinkingConfig = thinkingConfig {
                            this.thinkingLevel = thinkingLevel
                        }
                    }
                )
                val sanitizedHistory = history
                    .filter { !it.isError && !it.isStreaming && it.text.isNotBlank() && (it.role == "user" || it.role == "model") }
                    .dropWhile { it.role != "user" }
                    .map { msg -> content(msg.role) { text(msg.text) } }
                val chat = model.startChat(history = sanitizedHistory)
                chat.sendMessageStream(userMessage).collect { chunk ->
                    chunk.usageMetadata?.let { meta ->
                        val p = meta.promptTokenCount.coerceAtLeast(0)
                        val c = (meta.candidatesTokenCount ?: 0).coerceAtLeast(0)
                        val t = meta.totalTokenCount.coerceAtLeast(p + c)
                        if (t > 0 || p > 0 || c > 0) {
                            measuredUsage = AiTokenUsage(
                                promptTokens = p,
                                completionTokens = c,
                                totalTokens = t
                            )
                        }
                    }
                    val text = chunk.text
                    if (!text.isNullOrEmpty()) emit(text)
                }
                streamSuccess = true
                return@flow
            }

            val apiKey = AiProviderCredentials.resolveApiKey(provider)
                ?: throw IllegalStateException(
                    "${AiProviderCredentials.secretEnvName(provider)} is not configured in AI Studio Secrets."
                )
            val endpoint = if (provider == AiProviderType.GROQ) GROQ_CHAT_URL else MISTRAL_CHAT_URL
            val messages = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                history
                    .filter { !it.isError && !it.isStreaming && it.text.isNotBlank() && (it.role == "user" || it.role == "model") }
                    .dropWhile { it.role != "user" }
                    .forEach { msg ->
                        val openAiRole = if (msg.role == "model") "assistant" else "user"
                        put(JSONObject().put("role", openAiRole).put("content", msg.text))
                    }
                put(JSONObject().put("role", "user").put("content", userMessage))
            }

            val tokenKey = if (provider == AiProviderType.GROQ) "max_completion_tokens" else "max_tokens"
            val body = JSONObject().apply {
                put("model", modelId)
                put("stream", true)
                if (provider == AiProviderType.GROQ) {
                    put("stream_options", JSONObject().put("include_usage", true))
                }
                put("temperature", 0.35)
                put(tokenKey, maxOutputTokens)
                put("messages", messages)
            }

            val request = Request.Builder()
                .url(endpoint)
                .post(body.toString().toRequestBody(jsonMediaType))
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "text/event-stream")
                .build()

            val call = httpClient.newCall(request)
            val completionHandle = currentCoroutineContext()[kotlinx.coroutines.Job]?.invokeOnCompletion { cause ->
                if (cause != null) call.cancel()
            }
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string().orEmpty()
                        val detail = parseProviderHttpErrorMessage(errBody) ?: response.message
                        throw AiHttpException(provider, response.code, "${provider.shortLabel} HTTP ${response.code}: $detail")
                    }
                    val source = response.body?.source()
                        ?: throw IOException("${provider.shortLabel} stream closed without body.")
                    while (!source.exhausted()) {
                        currentCoroutineContext().ensureActive()
                        val line = source.readUtf8Line() ?: break
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val dataPayload = trimmed.removePrefix("data:").trim()
                        if (dataPayload == "[DONE]") break
                        parseSseUsage(dataPayload)?.let { measuredUsage = it }
                        val delta = parseSseDeltaContent(dataPayload)
                        if (!delta.isNullOrEmpty()) {
                            emit(delta)
                        }
                    }
                }
                streamSuccess = true
            } finally {
                completionHandle?.dispose()
                call.cancel()
            }
        } finally {
            val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            usageRecorder?.let { recorder ->
                withContext(NonCancellable) {
                    recorder(provider, modelId, taskType, measuredUsage, latencyMs, streamSuccess)
                }
            }
        }
    }

    private fun encodeBitmapDataUrl(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        return "data:image/jpeg;base64,$encoded"
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is AiHttpException) return e.isTransient
        if (e is RequestTimeoutException || e is QuotaExceededException || e is SocketTimeoutException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.ROOT)
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        val msg = e.message.orEmpty().lowercase(Locale.ROOT)
        return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
    }

    private fun ThinkingLevel.fallbackStep(): ThinkingLevel =
        if (this == ThinkingLevel.MINIMAL) ThinkingLevel.MINIMAL else ThinkingLevel.MINIMAL
}

internal fun parseSseDeltaContent(jsonLine: String): String? {
    return try {
        val obj = JSONObject(jsonLine)
        val choices = obj.optJSONArray("choices") ?: return null
        val first = choices.optJSONObject(0) ?: return null
        val delta = first.optJSONObject("delta") ?: return null
        if (delta.isNull("content")) return null
        delta.optString("content", "").takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    }
}

private val USAGE_BLOCK_REGEX = Regex(""""usage"\s*:\s*\{([^}]*)\}""")
private val PROMPT_TOKENS_REGEX = Regex(""""prompt_tokens"\s*:\s*(\d+)""")
private val COMPLETION_TOKENS_REGEX = Regex(""""completion_tokens"\s*:\s*(\d+)""")
private val TOTAL_TOKENS_REGEX = Regex(""""total_tokens"\s*:\s*(\d+)""")

internal fun parseSseUsage(jsonLine: String): AiTokenUsage? {
    val usageMatch = USAGE_BLOCK_REGEX.find(jsonLine) ?: return null
    val block = usageMatch.groupValues[1]
    val prompt = PROMPT_TOKENS_REGEX.find(block)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val completion = COMPLETION_TOKENS_REGEX.find(block)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val total = (TOTAL_TOKENS_REGEX.find(block)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: (prompt + completion))
        .coerceAtLeast(prompt + completion)
    return if (prompt == 0 && completion == 0 && total == 0) {
        null
    } else {
        AiTokenUsage(promptTokens = prompt, completionTokens = completion, totalTokens = total)
    }
}
