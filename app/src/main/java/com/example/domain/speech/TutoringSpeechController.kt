package com.example.domain.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class SpeechInputState(
    val isAvailable: Boolean = false,
    val isListening: Boolean = false,
    val partialText: String = "",
    val level: Float = 0f,
    val errorText: String? = null
)

fun mergeDictatedText(existing: String, dictated: String): String {
    val cleanSpoken = dictated.trim()
    if (cleanSpoken.isEmpty()) return existing
    val base = existing.trimEnd()
    return if (base.isEmpty()) cleanSpoken else "$base $cleanSpoken"
}

fun describeSpeechFailure(code: Int): String = when (code) {
    SpeechRecognizer.ERROR_AUDIO -> "Audio capture failed. Check your microphone and try again."
    SpeechRecognizer.ERROR_CLIENT -> "Voice dictation could not start on this device."
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for dictation."
    SpeechRecognizer.ERROR_NETWORK,
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition. Check your connection."
    SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected. Please speak clearly and try again."
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech engine is busy. Wait a moment and try again."
    SpeechRecognizer.ERROR_SERVER -> "Speech recognition service returned an error."
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Timed out waiting for speech."
    else -> "Voice dictation error (code $code)."
}

class TutoringSpeechController(
    context: Context,
    private val onTranscriptReady: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(
        SpeechInputState(isAvailable = SpeechRecognizer.isRecognitionAvailable(appContext))
    )
    val state: StateFlow<SpeechInputState> = _state.asStateFlow()

    fun refreshAvailability(): Boolean {
        val ok = SpeechRecognizer.isRecognitionAvailable(appContext)
        _state.value = _state.value.copy(isAvailable = ok)
        return ok
    }

    fun startListening() {
        mainHandler.post {
            if (!refreshAvailability()) {
                _state.value = _state.value.copy(
                    isListening = false,
                    partialText = "",
                    level = 0f,
                    errorText = "No speech recognition service was found on this device."
                )
                return@post
            }
            val active = ensureRecognizer()
            if (active == null) {
                _state.value = _state.value.copy(
                    isListening = false,
                    partialText = "",
                    level = 0f,
                    errorText = "Could not initialize speech recognition."
                )
                return@post
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            }
            _state.value = _state.value.copy(
                isListening = true,
                partialText = "",
                level = 0f,
                errorText = null
            )
            runCatching { active.startListening(intent) }.onFailure { err ->
                _state.value = _state.value.copy(
                    isListening = false,
                    level = 0f,
                    errorText = err.localizedMessage ?: "Failed to start microphone listening."
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            recognizer?.stopListening()
            _state.value = _state.value.copy(isListening = false, level = 0f)
        }
    }

    fun cancelListening() {
        mainHandler.post {
            recognizer?.cancel()
            _state.value = _state.value.copy(
                isListening = false,
                partialText = "",
                level = 0f,
                errorText = null
            )
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(errorText = null)
    }

    fun release() {
        mainHandler.post {
            runCatching { recognizer?.destroy() }
            recognizer = null
            _state.value = _state.value.copy(isListening = false, partialText = "", level = 0f)
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        val created = runCatching { SpeechRecognizer.createSpeechRecognizer(appContext) }.getOrNull()
            ?: return null
        created.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = _state.value.copy(isListening = true, errorText = null)
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _state.value = _state.value.copy(level = normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                _state.value = _state.value.copy(isListening = false, level = 0f)
            }

            override fun onError(error: Int) {
                _state.value = _state.value.copy(
                    isListening = false,
                    partialText = "",
                    level = 0f,
                    errorText = describeSpeechFailure(error)
                )
            }

            override fun onResults(results: Bundle?) {
                val best = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                _state.value = _state.value.copy(
                    isListening = false,
                    partialText = "",
                    level = 0f,
                    errorText = if (best.isEmpty()) "No speech detected. Try again." else null
                )
                if (best.isNotEmpty()) {
                    onTranscriptReady(best)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                _state.value = _state.value.copy(partialText = partial)
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        recognizer = created
        return created
    }
}
