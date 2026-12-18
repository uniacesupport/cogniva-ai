package com.example

import com.example.domain.ai.ScratchWorkVerdict
import com.example.domain.ai.parseScratchWorkCheckJson
import com.example.domain.model.VerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScratchWorkCheckParsingTest {

    @Test
    fun parsesErrorFoundJsonAccurately() {
        val json = """
            {
              "verdict": "ERROR_FOUND",
              "transcribedWork": "F_x = 20 \\sin(30^\\circ)",
              "firstErrorStep": "Used sin instead of cos for the horizontal component",
              "diagnosis": "Good setup identifying the 20 N vector, but check which trig ratio corresponds to the adjacent horizontal axis.",
              "hintToFix": "Sketch the right triangle with the 30 degree angle adjacent to the x-axis.",
              "errorCategory": "CONCEPTUAL_ERROR"
            }
        """.trimIndent()
        val result = parseScratchWorkCheckJson(json)
        assertTrue(result.success)
        assertEquals(ScratchWorkVerdict.ERROR_FOUND, result.verdict)
        assertEquals(VerificationStatus.VERIFIED, result.verificationStatus)
        assertEquals("CONCEPTUAL_ERROR", result.errorCategory)
        assertTrue(result.firstErrorStep.contains("sin instead of cos"))
        assertTrue(result.hintToFix.contains("right triangle"))
    }

    @Test
    fun parsesIllegibleJsonHonestly() {
        val json = """
            {
              "verdict": "ILLEGIBLE",
              "transcribedWork": "",
              "diagnosis": "",
              "errorCategory": "ILLEGIBLE"
            }
        """.trimIndent()
        val result = parseScratchWorkCheckJson(json)
        assertTrue(result.success)
        assertEquals(ScratchWorkVerdict.ILLEGIBLE, result.verdict)
        assertEquals(VerificationStatus.PARTIALLY_VERIFIED, result.verificationStatus)
        assertTrue(result.diagnosis.isNotBlank())
    }

    @Test
    fun blankOrMalformedJsonFailsHonestly() {
        val empty = parseScratchWorkCheckJson("")
        assertFalse(empty.success)
        assertEquals(VerificationStatus.FAILED, empty.verificationStatus)

        val broken = parseScratchWorkCheckJson("{not json")
        assertFalse(broken.success)
        assertEquals(VerificationStatus.FAILED, broken.verificationStatus)
    }
}
