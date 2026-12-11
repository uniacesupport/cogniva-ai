package com.example

import com.example.ui.components.MathSegment
import com.example.ui.components.formatAcademicMathText
import com.example.ui.components.splitMathSegments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathSegmentParserTest {

    @Test
    fun splitsDisplayMathAndProseSegments() {
        val raw = "Using superposition:\n\$\$R = \\sqrt{F_1^2 + F_2^2 + 2 F_1 F_2 \\cos\\theta}\$\$\nCheck if \$\\theta = 150^\\circ\$."
        val segments = splitMathSegments(raw)

        assertEquals(3, segments.size)
        assertEquals(MathSegment.Prose("Using superposition:"), segments[0])
        assertEquals(
            MathSegment.DisplayMath("""R = \sqrt{F_1^2 + F_2^2 + 2 F_1 F_2 \cos\theta}"""),
            segments[1]
        )
        assertEquals(MathSegment.Prose("""Check if $\theta = 150^\circ$."""), segments[2])
    }

    @Test
    fun keepsInlineMathInlineAndPromotesStandaloneStructuralEquation() {
        val inlineVectors = "The forces are (weight, \$\\vec{W} = m\\vec{g}\$) and the normal force (\$\\vec{N}\$)."
        val inlineSegments = splitMathSegments(inlineVectors)
        assertEquals(1, inlineSegments.size)
        assertTrue(inlineSegments[0] is MathSegment.Prose)

        val raw = "Budget is \$50 and force ratio is:\n\$\\frac{F_1}{\\sin 30^\\circ} = \\frac{F_2}{\\sin 150^\\circ}\$"
        val segments = splitMathSegments(raw)

        assertTrue(segments.any { it is MathSegment.Prose && it.text.contains("\$50") })
        assertTrue(
            segments.any {
                it is MathSegment.DisplayMath &&
                    it.latex == """\frac{F_1}{\sin 30^\circ} = \frac{F_2}{\sin 150^\circ}"""
            }
        )
    }

    @Test
    fun normalizesGreekWordsAndSubscriptsInInlineText() {
        val formatted = formatAcademicMathText("R = F_1 + F_2 = (F_1 + F_2 cos(theta)) i + (F_2 sin(theta)) j")
        val plain = formatted.text

        assertTrue(plain.contains("cos(θ)"))
        assertTrue(plain.contains("sin(θ)"))
        assertTrue(plain.contains("F1"))
        assertTrue(plain.contains("F2"))
        // Subscript spans should be present with subtle baseline shift (no huge gap)
        assertTrue(formatted.spanStyles.any { it.item.baselineShift != null && it.item.baselineShift!!.multiplier > -0.25f })
    }

    @Test
    fun formatsUnifiedStixMathRunsAndKeepsUnitsUpright() {
        val formatted = formatAcademicMathText(
            "Thus, \$mg \\sin(\\theta) = m a_x\$ with \$g = 9.8\\text{ m/s}^2\$, \$a = 9.8 \\times \\frac{\\sqrt{2}}{2} \\approx 6.93 m/s^2\$, and an 8 kg crate."
        )
        val plain = formatted.text

        assertTrue(plain.contains("mg sin(θ) = m ax"))
        assertTrue(plain.contains("g = 9.8 m/s2"))
        assertTrue(plain.contains("√2⁄2"))
        assertTrue(plain.contains("6.93 m/s2"))
        assertTrue(plain.contains("8 kg"))

        val mgStart = plain.indexOf("mg")
        assertTrue(
            formatted.spanStyles.any {
                it.start <= mgStart && it.end >= mgStart + 2 &&
                    it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic &&
                    it.item.fontFamily == com.example.ui.theme.StixTwoMathFontFamily
            }
        )

        val sinStart = plain.indexOf("sin")
        assertEquals(
            false,
            formatted.spanStyles.any {
                it.start < sinStart + 3 && it.end > sinStart &&
                    it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic
            }
        )

        val unitsChecks = listOf("9.8 m/s2", "6.93 m/s2", "8 kg")
        for (phrase in unitsChecks) {
            val idx = plain.indexOf(phrase)
            assertTrue("Expected '$phrase' in '$plain'", idx >= 0)
            val unitStart = idx + phrase.indexOfAny(charArrayOf('m', 'k'))
            val unitEnd = idx + phrase.length
            assertEquals(
                "Units in '$phrase' should stay upright",
                false,
                formatted.spanStyles.any {
                    it.start < unitEnd && it.end > unitStart &&
                        it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic
                }
            )
        }
    }

    @Test
    fun keepsPlainProseAccelerationUnitsUpright() {
        val formatted = formatAcademicMathText(
            "Assuming g = 9.8 m/s² for an 8 kg crate, we get a = 6.93 m/s²."
        )
        val plain = formatted.text
        for (phrase in listOf("9.8 m/s²", "8 kg", "6.93 m/s²")) {
            val idx = plain.indexOf(phrase)
            val unitStart = idx + phrase.indexOfAny(charArrayOf('m', 'k'))
            val unitEnd = idx + phrase.length
            assertEquals(
                "Prose units in '$phrase' must not be italicized",
                false,
                formatted.spanStyles.any {
                    it.start < unitEnd && it.end > unitStart &&
                        it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic
                }
            )
        }
    }

    @Test
    fun formatsDifferentialsCompositionDegreesAndChemistryInline() {
        val diff = formatAcademicMathText("dy/dx = (dy/du) \\times (du/dx) | (f \\circ g)'(x) = f'(g(x)) \\cdot g'(x) | 120^\\circ")
        assertTrue(diff.text.contains("×"))
        assertTrue(diff.text.contains("∘"))
        assertTrue(diff.text.contains("120°"))
        assertTrue(diff.spanStyles.any { it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic })

        val chem = formatAcademicMathText("\\ce{H2O + CO2 -> H2CO3}")
        assertTrue(chem.text.contains("H2O + CO2 → H2CO3"))
        assertTrue(chem.spanStyles.any { it.item.baselineShift != null })
    }

    @Test
    fun detectsDisplayMathForStructuralFormulas() {
        assertTrue(com.example.ui.components.hasDisplayMath("\$\\oint V_k = 0\$"))
        assertTrue(com.example.ui.components.hasDisplayMath("\$\$\\frac{dy}{dx} = 2x\$\$"))
        assertEquals(false, com.example.ui.components.hasDisplayMath("Ohm: V = I R"))
    }

    @Test
    fun formatsCourseFluidMechanicsFormulasWithoutRawLatexBraces() {
        val capillary = formatAcademicMathText("\$h = \\frac{2\\sigma \\cos{\\theta}}{\\rho g r}\$")
        assertTrue(capillary.text.contains("σ"))
        assertTrue(capillary.text.contains("cos(θ)"))
        assertTrue(capillary.text.contains("ρ"))
        assertEquals(false, capillary.text.contains("{"))
        assertEquals(false, capillary.text.contains("$"))

        val vapor = formatAcademicMathText("\$P_v = \\text{constant at given } T\$")
        assertTrue(vapor.text.contains("Pv = constant at given"))
        assertEquals(false, vapor.text.contains("\\text"))
        assertEquals(false, vapor.text.contains("$"))

        assertTrue(com.example.ui.components.hasDisplayMath("\$h = \\frac{2\\sigma \\cos{\\theta}}{\\rho g r}\$"))
    }

    @Test
    fun splitsLeadingLabelWithDollarWrappedStructuralMathWithoutLeakingDollars() {
        val raw = "Incorporate heat transfer.\n\nFormula/Principle: \$\\dot{Q} - \\dot{W} = \\int_{CV} e \\rho dV + \\int_{CS} \\left(h + \\frac{V^2}{2} + gz\\right) \\rho (\\vec{V} \\cdot \\vec{dA})\$"
        val segments = splitMathSegments(raw)

        assertEquals(2, segments.size)
        assertEquals(
            MathSegment.Prose("Incorporate heat transfer.\n\nFormula/Principle:"),
            segments[0]
        )
        assertEquals(
            MathSegment.DisplayMath("""\dot{Q} - \dot{W} = \int_{CV} e \rho dV + \int_{CS} \left(h + \frac{V^2}{2} + gz\right) \rho (\vec{V} \cdot \vec{dA})"""),
            segments[1]
        )
        assertEquals(false, (segments[1] as MathSegment.DisplayMath).latex.contains("$"))
    }

    @Test
    fun recoversCorruptedRhoAndNuControlCharsFromSavedSessionText() {
        val simulatedSavedDbText = "What are the primary fundamental properties used to characterize a fluid in mechanics, " +
            "and how would you distinguish between mass density (\$\u000Dho\$) and specific weight (\$\u000Au\$)?"
        // Verify exact CR+ho and LF+u inputs recover cleanly to ρ and ν without leaked $ or italicized "and"
        val formatted = formatAcademicMathText(simulatedSavedDbText)
        val plain = formatted.text
        assertTrue("Expected ρ in '$plain'", plain.contains("(ρ)"))
        assertTrue("Expected ν in '$plain'", plain.contains("(ν)"))
        assertEquals("Expected no raw '$' in '$plain'", false, plain.contains("$"))

        val andIndex = plain.indexOf("and specific")
        assertTrue(andIndex >= 0)
        assertEquals(
            "Prose word 'and' must not be italicized",
            false,
            formatted.spanStyles.any {
                it.start < andIndex + 3 && it.end > andIndex &&
                    it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic
            }
        )
    }

    @Test
    fun insertsMissingSpaceBetweenInlineMathAndAdjacentProseWordsWhileKeepingSuffixes() {
        val glued = formatAcademicMathText("How does the formula \$\\gamma = \\rho g\$connect mass density to specific weight?")
        assertEquals("How does the formula γ = ρ g connect mass density to specific weight?", glued.text)

        val ordinal = formatAcademicMathText("Find the \$n\$th term in \$F_1\$s.")
        assertEquals("Find the nth term in F1s.", ordinal.text)
    }

    @Test
    fun repairsUnescapedLatexBackslashesInRawAiJsonBeforeJsonObjectParsing() {
        val rawAiJson = """{"promptQuestion":"Distinguish between ($\rho$) and ($\nu$), plus \theta, \frac{a}{b}, \gamma, and \beta.\nUse SI units."}"""
        val repaired = com.example.domain.ai.repairAiLatexJsonEscapes(rawAiJson)

        assertEquals(
            """{"promptQuestion":"Distinguish between ($\\rho$) and ($\\nu$), plus \\theta, \\frac{a}{b}, \\gamma, and \\beta.\nUse SI units."}""",
            repaired
        )

        // Properly double-escaped JSON remains untouched (not triple/quadruple escaped)
        val alreadyValidJson = """{"promptQuestion":"($\\rho$) and ($\\nu$)"}"""
        assertEquals(
            alreadyValidJson,
            com.example.domain.ai.repairAiLatexJsonEscapes(alreadyValidJson)
        )
    }
}
