package com.example

import com.example.domain.tts.MathSpeechNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MathSpeechNormalizerTest {

    @Test
    fun normalizesResistanceEquationFromScreenshot() {
        val raw = """R = \frac{230^2}{1500} \approx 35.27\text{ \Omega}"""
        val spoken = MathSpeechNormalizer.normalizeLatexMath(raw)

        assertTrue("Expected 230 squared in '$spoken'", spoken.contains("230 squared"))
        assertTrue("Expected over 1500 in '$spoken'", spoken.contains("over 1500"))
        assertTrue("Expected approximately equals in '$spoken'", spoken.contains("approximately equals"))
        assertTrue("Expected 35.27 ohms in '$spoken'", spoken.contains("35.27 ohms"))
        assertFalse("Raw backslash must not appear in '$spoken'", spoken.contains("\\"))
    }

    @Test
    fun normalizesLimitWithSquareRootAndFraction() {
        val raw = """\lim_{x \to 4} \frac{\sqrt{x} - 2}{x^2 - 16}"""
        val spoken = MathSpeechNormalizer.normalizeLatexMath(raw)

        assertTrue("Expected limit in '$spoken'", spoken.contains("the limit as x approaches 4 of"))
        assertTrue("Expected square root of x in '$spoken'", spoken.contains("square root of x"))
        assertTrue("Expected over x squared minus 16 in '$spoken'", spoken.contains("over x squared minus 16"))
        assertFalse("Raw LaTeX braces or backslashes must not leak in '$spoken'", spoken.contains("{") || spoken.contains("\\"))
    }

    @Test
    fun normalizesSignedAndNegativeScientificExponents() {
        val electron = """n = \frac{3600}{1.602 \times 10^{-19}} \approx 2.247 \times 10^{22}\text{ electrons}"""
        val spoken = MathSpeechNormalizer.normalizeLatexMath(electron)

        assertTrue("Expected 10 to the minus 19 in '$spoken'", spoken.contains("10 to the minus 19"))
        assertTrue("Expected 10 to the power of 22 in '$spoken'", spoken.contains("10 to the power of 22"))
        assertTrue("Expected electrons in '$spoken'", spoken.contains("electrons"))

        val unbraced = """d = 3 \times 10^-3 m"""
        val spokenUnbraced = MathSpeechNormalizer.normalizeLatexMath(unbraced)
        assertTrue("Expected 10 to the minus 3 in '$spokenUnbraced'", spokenUnbraced.contains("10 to the minus 3"))
        assertTrue("Expected meters in '$spokenUnbraced'", spokenUnbraced.contains("meters"))
    }

    @Test
    fun normalizesNairaCurrencyAndRateUnits() {
        val raw = "Find its energy and cost per 30 days at ₦70/kWh."
        val spoken = MathSpeechNormalizer.normalizeForSpeech(raw)

        assertTrue("Expected 70 Naira in '$spoken'", spoken.contains("70 Naira"))
        assertTrue("Expected per kilowatt-hour in '$spoken'", spoken.contains("per kilowatt-hour"))
        assertFalse("Raw symbol ₦ must not leak in '$spoken'", spoken.contains("₦"))
    }

    @Test
    fun normalizesMarkdownTableToNaturalSpokenEnglish() {
        val table = """
            | Property | Symbol | SI Unit |
            | --- | --- | --- |
            | Voltage | V | Volts |
            | Resistance | R | $\Omega$ |
        """.trimIndent()

        val spoken = MathSpeechNormalizer.normalizeForSpeech(table)

        assertTrue("Expected Table label in '$spoken'", spoken.contains("Table:"))
        assertTrue("Expected Property: Voltage in '$spoken'", spoken.contains("Property: Voltage"))
        assertTrue("Expected ohms in '$spoken'", spoken.contains("ohms"))
        assertFalse("Markdown pipes must not leak in '$spoken'", spoken.contains("|"))
    }

    @Test
    fun stripsMarkdownMarkupAndCleansProse() {
        val d = '$'
        val raw = """
            ### Step 1: Calculate Total Charge
            Using **Ohm's law**, we know that ${d}Q = I \times t${d}.
            - Substitute ${d}I = 15\text{ A}${d}
            - Multiply by ${d}t = 240\text{ s}${d}
        """.trimIndent()

        val spoken = MathSpeechNormalizer.normalizeForSpeech(raw)

        assertTrue("Expected heading clean in '$spoken'", spoken.contains("Step 1: Calculate Total Charge"))
        assertTrue("Expected Q equals I times t in '$spoken'", spoken.contains("Q equals I times t"))
        assertTrue("Expected 15 amperes in '$spoken'", spoken.contains("15 amperes"))
        assertTrue("Expected 240 seconds in '$spoken'", spoken.contains("240 seconds"))
        assertFalse("No asterisks or markdown bullets in '$spoken'", spoken.contains("**") || spoken.contains("- "))
    }
}
