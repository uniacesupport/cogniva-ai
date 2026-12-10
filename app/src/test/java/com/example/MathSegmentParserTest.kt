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
    fun promotesInlineStructuralLatexToDisplayBlockWhileKeepingCurrency() {
        val raw = "Budget is \$50 and force ratio is \$\\frac{F_1}{\\sin 30^\\circ} = \\frac{F_2}{\\sin 150^\\circ}\$."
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
}
