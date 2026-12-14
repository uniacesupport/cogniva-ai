package com.example

import android.speech.SpeechRecognizer
import com.example.domain.speech.describeSpeechFailure
import com.example.domain.speech.mergeDictatedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TutoringSpeechHelpersTest {

    @Test
    fun mergesDictatedTextCleanlyWithExistingTypedInput() {
        assertEquals("x equals 5", mergeDictatedText("", "  x equals 5  "))
        assertEquals("R = x equals 5", mergeDictatedText("R =", "x equals 5"))
        assertEquals("existing text", mergeDictatedText("existing text", "   "))
        assertEquals("I = V / R because Ohm's law", mergeDictatedText("I = V / R ", "because Ohm's law"))
    }

    @Test
    fun mapsSpeechErrorCodesToClearMessages() {
        assertTrue(describeSpeechFailure(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS).contains("permission", ignoreCase = true))
        assertTrue(describeSpeechFailure(SpeechRecognizer.ERROR_NO_MATCH).contains("No speech", ignoreCase = true))
        assertTrue(describeSpeechFailure(SpeechRecognizer.ERROR_NETWORK).contains("Network", ignoreCase = true))
        assertTrue(describeSpeechFailure(SpeechRecognizer.ERROR_AUDIO).contains("microphone", ignoreCase = true))
        assertTrue(describeSpeechFailure(999).contains("999"))
    }
}
