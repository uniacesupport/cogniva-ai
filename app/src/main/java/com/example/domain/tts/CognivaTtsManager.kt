package com.example.domain.tts

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class TtsTrackItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val rawContent: String,
    val spokenText: String = MathSpeechNormalizer.normalizeForSpeech(rawContent)
)

data class TtsPlaybackState(
    val isInitialized: Boolean = false,
    val isSupported: Boolean = true,
    val errorMessage: String? = null,
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val currentTrack: TtsTrackItem? = null,
    val currentIndex: Int = 0,
    val totalTracks: Int = 0,
    val speed: Float = 1.0f,
    val activeHighlightId: String? = null,
    val isVisible: Boolean = false
)

/**
 * Lifecycle-aware, on-device Text-To-Speech manager for lesson audio walkthroughs
 * and step-by-step solution narration.
 *
 * Enforces Strict ZeroMock & Dynamic Resolution:
 * - Checks real TextToSpeech engine status on device.
 * - Handles missing voice data transparently with a direct route to Android TTS settings.
 * - Manages playlist queues, utterance progress callbacks, and audio state transitions.
 */
class CognivaTtsManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var playlist: List<TtsTrackItem> = emptyList()
    private var activeIndex: Int = 0

    private val _state = MutableStateFlow(TtsPlaybackState())
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    init {
        initializeTts()
    }

    private fun initializeTts() {
        tts = TextToSpeech(appContext) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    val currentTts = tts
                    if (currentTts != null) {
                        val langResult = currentTts.setLanguage(Locale.getDefault())
                        val isLangOk = langResult != TextToSpeech.LANG_MISSING_DATA &&
                            langResult != TextToSpeech.LANG_NOT_SUPPORTED

                        if (isLangOk) {
                            currentTts.setSpeechRate(_state.value.speed)
                            setupUtteranceListener(currentTts)
                            _state.value = _state.value.copy(
                                isInitialized = true,
                                isSupported = true,
                                errorMessage = null
                            )
                        } else {
                            // Try US English fallback before failing
                            val fallbackResult = currentTts.setLanguage(Locale.US)
                            if (fallbackResult != TextToSpeech.LANG_MISSING_DATA &&
                                fallbackResult != TextToSpeech.LANG_NOT_SUPPORTED
                            ) {
                                currentTts.setSpeechRate(_state.value.speed)
                                setupUtteranceListener(currentTts)
                                _state.value = _state.value.copy(
                                    isInitialized = true,
                                    isSupported = true,
                                    errorMessage = null
                                )
                            } else {
                                _state.value = _state.value.copy(
                                    isInitialized = true,
                                    isSupported = false,
                                    errorMessage = "Voice data for this language is not installed on your device."
                                )
                            }
                        }
                    }
                } else {
                    _state.value = _state.value.copy(
                        isInitialized = true,
                        isSupported = false,
                        errorMessage = "Text-to-speech engine failed to initialize."
                    )
                }
            }
        }
    }

    private fun setupUtteranceListener(engine: TextToSpeech) {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    val track = playlist.getOrNull(activeIndex)
                    _state.value = _state.value.copy(
                        isPlaying = true,
                        isPaused = false,
                        currentTrack = track,
                        currentIndex = activeIndex,
                        totalTracks = playlist.size,
                        activeHighlightId = track?.id
                    )
                }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    if (activeIndex + 1 < playlist.size) {
                        activeIndex++
                        speakCurrentTrack()
                    } else {
                        // Finished entire playlist
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            isPaused = false,
                            activeHighlightId = null
                        )
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        isPaused = false,
                        errorMessage = "Audio playback error occurred."
                    )
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    Log.w("CognivaTTS", "Utterance error: code $errorCode")
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        isPaused = false,
                        errorMessage = "Audio playback error: code $errorCode"
                    )
                }
            }
        })
    }

    /**
     * Plays a single track immediately.
     */
    fun playSingle(track: TtsTrackItem) {
        playPlaylist(listOf(track), startIndex = 0)
    }

    /**
     * Starts or replaces the active playlist and begins playback at [startIndex].
     */
    fun playPlaylist(tracks: List<TtsTrackItem>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        playlist = tracks
        activeIndex = startIndex.coerceIn(0, tracks.lastIndex)

        _state.value = _state.value.copy(
            isVisible = true,
            totalTracks = tracks.size,
            currentIndex = activeIndex,
            currentTrack = tracks[activeIndex],
            activeHighlightId = tracks[activeIndex].id,
            isPaused = false
        )

        speakCurrentTrack()
    }

    private fun speakCurrentTrack() {
        val engine = tts
        val track = playlist.getOrNull(activeIndex)
        if (engine == null || track == null) return

        val textToSpeak = track.spokenText.ifBlank {
            MathSpeechNormalizer.normalizeForSpeech(track.rawContent)
        }

        if (textToSpeak.isBlank()) {
            // Skip empty section automatically
            if (activeIndex + 1 < playlist.size) {
                activeIndex++
                speakCurrentTrack()
            } else {
                stop()
            }
            return
        }

        engine.setSpeechRate(_state.value.speed)
        val utteranceId = "cogniva_${track.id}_$activeIndex"
        engine.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, utteranceId)

        _state.value = _state.value.copy(
            isPlaying = true,
            isPaused = false,
            currentTrack = track,
            currentIndex = activeIndex,
            totalTracks = playlist.size,
            activeHighlightId = track.id
        )
    }

    /**
     * Pauses speech playback while keeping the current track position.
     */
    fun pause() {
        tts?.stop()
        _state.value = _state.value.copy(
            isPlaying = false,
            isPaused = true
        )
    }

    /**
     * Resumes playback of the current track in the playlist.
     */
    fun resume() {
        if (_state.value.isPaused && playlist.isNotEmpty()) {
            speakCurrentTrack()
        }
    }

    /**
     * Toggles between play and pause.
     */
    fun togglePlayPause() {
        if (_state.value.isPlaying) {
            pause()
        } else if (_state.value.isPaused) {
            resume()
        } else if (playlist.isNotEmpty()) {
            speakCurrentTrack()
        }
    }

    /**
     * Skips to the next track in the playlist if available.
     */
    fun skipNext() {
        if (activeIndex + 1 < playlist.size) {
            activeIndex++
            speakCurrentTrack()
        }
    }

    /**
     * Skips to the previous track in the playlist if available.
     */
    fun skipPrevious() {
        if (activeIndex > 0) {
            activeIndex--
            speakCurrentTrack()
        }
    }

    /**
     * Changes speech rate (e.g. 0.75x, 1.0x, 1.25x, 1.5x) and applies immediately.
     */
    fun setSpeed(newSpeed: Float) {
        val clamped = newSpeed.coerceIn(0.5f, 2.0f)
        _state.value = _state.value.copy(speed = clamped)
        tts?.setSpeechRate(clamped)
        if (_state.value.isPlaying) {
            // Restart current track with new speed
            speakCurrentTrack()
        }
    }

    /**
     * Stops playback and clears active highlights.
     */
    fun stop(hideBar: Boolean = false) {
        tts?.stop()
        _state.value = _state.value.copy(
            isPlaying = false,
            isPaused = false,
            activeHighlightId = null,
            isVisible = if (hideBar) false else _state.value.isVisible
        )
    }

    /**
     * Hides the mini-player completely and stops audio.
     */
    fun close() {
        stop(hideBar = true)
        playlist = emptyList()
        activeIndex = 0
        _state.value = _state.value.copy(
            currentTrack = null,
            totalTracks = 0,
            currentIndex = 0
        )
    }

    /**
     * Opens Android System TTS settings so user can install voice data or configure speech engines.
     */
    fun openTtsSettings(context: Context) {
        try {
            val intent = Intent("com.android.settings.TTS_SETTINGS")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent = Intent(Settings.ACTION_SETTINGS)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } catch (_: Exception) {
                // Ignore if device settings intent not supported
            }
        }
    }

    /**
     * Releases the native TextToSpeech engine.
     */
    fun shutdown() {
        stop(hideBar = true)
        tts?.shutdown()
        tts = null
    }
}
