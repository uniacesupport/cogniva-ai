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
        assertTrue(plain.contains("√2 / 2"))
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

    @Test
    fun insertsMissingSpaceAcrossMarkdownBoldMarkersAdjacentToInlineMath() {
        val boldWrappedMath = formatAcademicMathText("Using **\$\\gamma = \\rho g\$**with \$g = 9.81\\text{ m/s}^2\$.")
        assertEquals("Using γ = ρ g with g = 9.81 m/s2.", boldWrappedMath.text)
    }

    @Test
    fun parsesClusteredLegacyStepSolutionIntoCleanStepsAndDisplayEquations() {
        val clustered = "Step 1: Calculate the volume of the cylindrical tank. " +
            "Substituting the diameter \$D = 2.0\\text{ m}\$ and height \$h = 4.0\\text{ m}\$: " +
            "\$V = (\\pi (2.0\\text{ m})^2)/4 (4.0\\text{ m}) = \\pi \\times 4.0 = 12.566\\text{ m}^3\$. " +
            "Step 2: Calculate the fluid density \$\\rho\$. " +
            "Using the mass \$m = 11,310\\text{ kg}\$ and volume \$V = 12.566\\text{ m}^3\$: " +
            "\$\\rho = m/V = (11,310\\text{ kg})/(12.566\\text{ m}^3) = 900.05\\text{ kg/m}^3\$. " +
            "Step 3: Calculate the specific gravity \$SG\$. " +
            "Comparing \$\\rho\$ to water: \$SG = 900.05/1000 = 0.90\$.\n" +
            "Therefore, the specific gravity of the unknown liquid is 0.90."

        assertTrue(com.example.ui.components.SolutionStepParser.hasMultiStepStructure(clustered))
        val parsed = com.example.ui.components.SolutionStepParser.parseRaw(clustered)

        assertEquals(3, parsed.steps.size)
        assertEquals("Calculate the volume of the cylindrical tank", parsed.steps[0].title)
        assertTrue(
            parsed.steps[0].blocks.any {
                it is com.example.ui.components.SolutionContentBlock.Equation && it.latex.contains("12.566")
            }
        )

        val step2Equations = parsed.steps[1].blocks.filterIsInstance<com.example.ui.components.SolutionContentBlock.Equation>()
        assertEquals(1, step2Equations.size)
        assertTrue(step2Equations[0].latex.contains("""\frac{m}{V}"""))
        assertTrue(step2Equations[0].latex.contains("""\frac{11,310\text{ kg}}{12.566\text{ m}^3}"""))
        assertTrue("SI unit \\text{ kg/m}^3 must remain untouched", step2Equations[0].latex.contains("""\text{ kg/m}^3"""))

        val bareUnitEq = com.example.ui.components.SolutionStepParser.upgradeDisplayEquations("""\rho = m/V = 900.05 kg/m^3, P = 12\text{kN/m}^2""")
        assertTrue("Bare SI unit kg/m^3 must remain untouched: $bareUnitEq", bareUnitEq.contains("kg/m^3"))
        assertTrue("Text-mode unit \\text{kN/m}^2 must remain untouched: $bareUnitEq", bareUnitEq.contains("""\text{kN/m}^2"""))

        assertEquals("SG = 0.90", parsed.finalAnswerLatex)
        assertEquals("Therefore, the specific gravity of the unknown liquid is 0.90.", parsed.conclusion)
    }

    @Test
    fun buildsParsedSolutionFromStructuredWorkedSolutionSteps() {
        val steps = listOf(
            com.example.domain.ai.WorkedSolutionStep(
                stepNumber = 1,
                title = "Write the formula",
                explanation = "Density relates mass to volume.",
                equationsLatex = listOf("""\rho = \frac{m}{V}""")
            ),
            com.example.domain.ai.WorkedSolutionStep(
                stepNumber = 2,
                title = "Substitute the values",
                explanation = "Plug in m = 2 kg and V = 0.5 m³.",
                equationsLatex = listOf("""m = 2\text{ kg}""", """\rho = \frac{2}{0.5}""")
            )
        )
        val parsed = com.example.ui.components.SolutionStepParser.fromStructured(
            steps = steps,
            finalAnswer = """\rho = 4\text{ kg/m}^3""",
            conclusion = "Therefore, the density is 4 kg/m³."
        )

        assertTrue(parsed.isStructured)
        assertEquals(2, parsed.steps.size)
        assertEquals("""\rho = 4\text{ kg/m}^3""", parsed.finalAnswerLatex)
        assertEquals("Therefore, the density is 4 kg/m³.", parsed.conclusion)
    }

    @Test
    fun rendersScreenshotRevealedExplanationWithoutLeakingDollarsOrItalicizingBy() {
        val raw = "Expressing 680 k\\Omega in base ohms gives \$680 \\times 10^3\\Omega\$. Dividing by \$10^6\$ to convert to Megohms yields 0.68 M\\Omega."
        val formatted = formatAcademicMathText(raw)
        val plain = formatted.text

        assertEquals("No literal '$' should leak in '$plain'", false, plain.contains("$"))
        assertTrue("Expected multiplication sign in '$plain'", plain.contains("×"))
        assertTrue("Expected omega symbol in '$plain'", plain.contains("Ω"))
        assertTrue("Expected 0.68 MΩ in '$plain'", plain.contains("0.68 MΩ"))

        val byStart = plain.indexOf("Dividing by")
        assertTrue("Expected 'Dividing by' in '$plain'", byStart >= 0)
        val byWordStart = byStart + "Dividing ".length
        assertEquals(
            "Prose word 'by' must not be italicized",
            false,
            formatted.spanStyles.any {
                it.start < byWordStart + 2 && it.end > byWordStart &&
                    it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic
            }
        )
    }

    @Test
    fun rendersScreenshotTutorPromptWithoutInvertedMathSpan() {
        val raw = "If 680 k\\Omega is \$680 \\times 10^3\\Omega\$, how do you convert that amount into Megohms where \$1\\text{ M}\\Omega = 10^6\\Omega\$?"
        val formatted = formatAcademicMathText(raw)
        val plain = formatted.text

        assertEquals("No literal '$' should leak in '$plain'", false, plain.contains("$"))
        assertTrue("Expected '680 × 103Ω' in '$plain'", plain.contains("680 × 103Ω"))
        assertTrue("Expected '1 MΩ = 106Ω' in '$plain'", plain.contains("1 MΩ = 106Ω"))

        val phrase = "how do you"
        val start = plain.indexOf(phrase)
        assertTrue("Expected '$phrase' in '$plain'", start >= 0)
        assertEquals(
            "Prose phrase '$phrase' must stay upright",
            false,
            formatted.spanStyles.any {
                it.start < start + phrase.length && it.end > start &&
                    it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic
            }
        )
    }

    @Test
    fun preservesCurrencyAmountsAndEscapedDollarLiterals() {
        val currency = formatAcademicMathText("A circuit kit costs \$50 and a spare probe is \$30.")
        assertTrue("Expected literal \$50 in '${currency.text}'", currency.text.contains("\$50"))
        assertTrue("Expected literal \$30 in '${currency.text}'", currency.text.contains("\$30"))
        val andIdx = currency.text.indexOf("and")
        assertTrue(andIdx >= 0)
        assertEquals(
            "Prose word 'and' between currency amounts must stay upright",
            false,
            currency.spanStyles.any {
                it.start < andIdx + 3 && it.end > andIdx &&
                    it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic
            }
        )

        val escaped = formatAcademicMathText("Price is \\\$15 total.")
        assertTrue("Expected unescaped '\$15' in '${escaped.text}'", escaped.text.contains("\$15"))
        assertEquals(false, escaped.text.contains("\\\$"))
    }

    @Test
    fun formatsUnbracedNegativeExponentsAndBindsNumericUnits() {
        val result = formatAcademicMathText("d = 3 × 10^-3 m and E = 1.5 × 10^5 V/m")
        assertEquals("Raw caret must not leak", false, result.text.contains("^-3"))
        assertTrue("Negative exponent should use typographic minus", result.text.contains("10−3"))
        assertTrue("Positive exponent should be formatted", result.text.contains("105"))

        val bound = com.example.ui.components.bindNumericUnitsForDisplay("d = 3 × 10^-3 m and V = 450 V, Emax = 3 MV/m.")
        assertTrue(bound.contains("3 × 10^-3\u00A0m"))
        assertTrue(bound.contains("450\u00A0V"))
        assertTrue(bound.contains("3\u00A0MV/m"))
    }

    @Test
    fun elevatesEmbeddedStructuralMathInsideQuickCheckQuestionsOnlyWhenRequested() {
        val d = '$'
        val question =
            "When evaluating ${d}\\lim_{x \\to 9} \\frac{\\sqrt{x} - 3}{x - 9}${d} by rationalization, what is the simplified expression?"

        val defaultSegments = com.example.ui.components.splitMathSegments(question)
        assertEquals(1, defaultSegments.size)
        assertTrue(defaultSegments.single() is com.example.ui.components.MathSegment.Prose)

        val elevated = com.example.ui.components.splitMathSegments(question, elevateInlineStructuralMath = true)
        assertEquals(3, elevated.size)
        assertEquals(
            com.example.ui.components.MathSegment.Prose("When evaluating"),
            elevated[0]
        )
        assertEquals(
            com.example.ui.components.MathSegment.DisplayMath("""\lim_{x \to 9} \frac{\sqrt{x} - 3}{x - 9}"""),
            elevated[1]
        )
        assertEquals(
            com.example.ui.components.MathSegment.Prose("by rationalization, what is the simplified expression?"),
            elevated[2]
        )

        val trailingPunct = "Is the answer ${d}\\frac{1}{2}${d}?"
        val keptInline = com.example.ui.components.splitMathSegments(trailingPunct, elevateInlineStructuralMath = true)
        assertEquals(1, keptInline.size)
    }

    @Test
    fun sanitizesTextModeMathCommandsForKatex() {
        val omegaFix = com.example.ui.components.sanitizeKatexLatex("""R = \frac{230^2}{1500} \approx 35.27\text{ \Omega}""")
        assertEquals("""R = \frac{230^2}{1500} \approx 35.27\text{ Ω}""", omegaFix)

        val multiFix = com.example.ui.components.sanitizeKatexLatex("""L = 12\text{ \mu m}, \quad \Delta T = 5\text{ \Delta C}""")
        assertEquals("""L = 12\text{ μ m}, \quad \Delta T = 5\text{ Δ C}""", multiFix)

        val nestedAndPreserve = com.example.ui.components.sanitizeKatexLatex("""\Omega_0 = 3\text{ k\Omega} + \mathrm{\Omega}""")
        assertEquals("""\Omega_0 = 3\text{ kΩ} + \mathrm{\Omega}""", nestedAndPreserve)

        val mboxFix = com.example.ui.components.sanitizeKatexLatex("""\theta = 30\mbox{\circ}""")
        assertEquals("""\theta = 30\mbox{°}""", mboxFix)
    }

    @Test
    fun stripsControlBackslashSpaceInInlineProse() {
        val raw = "A parallel circuit consisting of \$R_1 = 6\\ \\Omega\$ and \$R_2 = 3\\ \\Omega\$."
        val formatted = formatAcademicMathText(raw).text
        assertTrue("Expected cleaned spacing '6 Ω' in '$formatted'", formatted.contains("6 Ω"))
        assertTrue("Expected cleaned spacing '3 Ω' in '$formatted'", formatted.contains("3 Ω"))
        assertTrue("Should not leak literal backslash in '$formatted'", !formatted.contains("\\"))
    }

    @Test
    fun handlesDynamicLatexSpacingEscapesWithoutHardcodingUnits() {
        val varied = formatAcademicMathText(
            "Circuit uses \$5\\text{ mA}\$, \$12\\,\\text{V}\$, \$4~\\text{k}\\Omega\$, " +
                "\$8\\hspace{0.5em}\\text{Hz}\$, \$9\\thinspace\\mu\\text{F}\$, and approx ~50 trials (\$\\negthinspace\$)."
        ).text
        assertEquals(false, varied.contains("\\"))
        assertTrue(varied.contains("5 mA"))
        assertTrue(varied.contains("12 V"))
        assertTrue(varied.contains("4\u00A0kΩ"))
        assertTrue(varied.contains("8 Hz"))
        assertTrue(varied.contains("9 μF"))
        assertTrue("Standalone approx '~50' should stay intact", varied.contains("~50"))

        val withNbspAfterBackslash = formatAcademicMathText("Load is \$R_L = 10\\\u00A0\\Omega\$ in unwrapped 6\\\u00A0\\Omega form.").text
        assertEquals(false, withNbspAfterBackslash.contains("\\"))
        assertTrue(withNbspAfterBackslash.contains("10 Ω"))
        assertTrue(withNbspAfterBackslash.contains("6 Ω"))
    }
}
