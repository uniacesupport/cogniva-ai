package com.example

import com.example.domain.model.Discipline
import com.example.domain.ai.LessonSectionRole
import com.example.ui.components.AcademicMarkdownBlock
import com.example.ui.components.compactJumpLabel
import com.example.ui.components.computeDynamicColumnMetrics
import com.example.ui.components.computeTableColumnWeights
import com.example.ui.components.extractFormulaLatex
import com.example.ui.components.extractStructuralMathForCell
import com.example.ui.components.hasMarkdownBlockSyntax
import com.example.ui.components.isMathColumn
import com.example.ui.components.parseAcademicMarkdownBlocks
import com.example.ui.components.sectionEyebrow
import com.example.ui.components.shouldStackTableRows
import com.example.ui.components.splitMarkdownTableRow
import com.example.ui.components.splitParagraphForReadability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AcademicMarkdownParserTest {

    @Test
    fun parsesLessonHeadingsWithoutRawHashes() {
        val sample = """
            ### Academic Definition
            Dynamic viscosity (${'$'}\mu${'$'}) measures internal fluid friction.

            ### In Simple Terms
            It tells you how thick a fluid feels.

            ### Relatable Real-World Analogy
            Honey versus water.
        """.trimIndent()

        assertTrue(hasMarkdownBlockSyntax(sample))
        val blocks = parseAcademicMarkdownBlocks(sample)
        assertEquals(6, blocks.size)
        assertEquals(AcademicMarkdownBlock.Heading(3, "Academic Definition"), blocks[0])
        assertEquals(AcademicMarkdownBlock.Heading(3, "In Simple Terms"), blocks[2])
        assertEquals(AcademicMarkdownBlock.Heading(3, "Relatable Real-World Analogy"), blocks[4])
        blocks.filterIsInstance<AcademicMarkdownBlock.Heading>().forEach {
            assertFalse("Heading text must not contain raw #", it.text.contains("#"))
        }
    }

    @Test
    fun parsesBulletsNumberedListsBlockquotesAndDisplayMath() {
        val sample = """
            ## Viscosity Relations
            - Dynamic viscosity: $\mu$
            - Kinematic viscosity: $\nu$
            1. Check units
            2. Substitute values
            > Always confirm temperature before reading tables.
            $$
            \nu = \frac{\mu}{\rho}
            $$
            ---
            Plain closing note.
        """.trimIndent()

        val blocks = parseAcademicMarkdownBlocks(sample)
        assertTrue(blocks.any { it == AcademicMarkdownBlock.Heading(2, "Viscosity Relations") })
        assertTrue(blocks.any { it == AcademicMarkdownBlock.BulletItem("Dynamic viscosity: $\\mu$") })
        assertTrue(blocks.any { it == AcademicMarkdownBlock.NumberedItem("1.", "Check units") })
        assertTrue(blocks.any { it == AcademicMarkdownBlock.Blockquote("Always confirm temperature before reading tables.") })
        assertTrue(blocks.any { it == AcademicMarkdownBlock.DisplayMath("\\nu = \\frac{\\mu}{\\rho}") })
        assertTrue(blocks.any { it is AcademicMarkdownBlock.Divider })
        assertEquals(AcademicMarkdownBlock.Paragraph("Plain closing note."), blocks.last())
    }

    @Test
    fun plainProseDoesNotTriggerMarkdownMode() {
        assertFalse(hasMarkdownBlockSyntax("Density is mass per unit volume, $\\rho = m/V$."))
    }

    @Test
    fun parsesMarkdownTablesWithEscapedPipesAndPadsRows() {
        val d = '$'
        val table = """
            | Law | Expression | Condition |
            | --- | --- | --- |
            | Absolute Value | $\|x\| \ge 0$ | All real ${d}x${d} |
            | Quotient Rule | $\frac{f(x)}{g(x)}$ |
        """.trimIndent()

        assertTrue(hasMarkdownBlockSyntax(table))
        val blocks = parseAcademicMarkdownBlocks(table)
        assertEquals(1, blocks.size)
        val parsed = blocks.single() as AcademicMarkdownBlock.Table
        assertEquals(listOf("Law", "Expression", "Condition"), parsed.headers)
        assertEquals(2, parsed.rows.size)
        assertEquals(listOf("Absolute Value", "${d}|x| \\ge 0${d}", "All real ${d}x${d}"), parsed.rows[0])
        assertEquals(listOf("Quotient Rule", "${d}\\frac{f(x)}{g(x)}${d}", ""), parsed.rows[1])
        assertEquals(listOf("a|b", "c"), splitMarkdownTableRow("""| a\|b | c |"""))
    }

    @Test
    fun extractsStructuralMathOnlyForPureFormulaCells() {
        assertEquals(
            """\lim_{x\to a} f(x)""",
            extractStructuralMathForCell("""$\lim_{x\to a} f(x)$""")
        )
        assertEquals(
            """\frac{a}{b}""",
            extractStructuralMathForCell("""$$\frac{a}{b}$$""")
        )
        assertNull(extractStructuralMathForCell("Sum Law"))
        assertNull(extractStructuralMathForCell("""Compare $\frac{a}{b}$ and ${'$'}c${'$'}"""))
    }

    @Test
    fun splitsDenseParagraphsWhilePreservingMathAndDecimals() {
        val d = '$'
        val shortProse = "Limits describe local behavior near a point. Values at the point itself are not required."
        assertEquals(listOf(shortProse), splitParagraphForReadability(shortProse))

        val denseProse =
            "A rational function often evaluates to 0/0 when ${d}x = 2.0${d} is substituted directly into the denominator. " +
            "This indeterminate form tells us algebraic cancellation is needed before drawing conclusions about the limit. " +
            "Factoring the numerator reveals a common factor ${d}(x - 2)${d} that disappears everywhere except at the hole. " +
            "Once simplified, substituting ${d}x = 2.5${d} or ${d}x = 2.0${d} yields the exact limiting value cleanly."
        val chunks = splitParagraphForReadability(denseProse)
        assertEquals(2, chunks.size)
        assertTrue(chunks[0].contains("2.0"))
        assertTrue(chunks[1].contains("${d}(x - 2)${d}"))
        assertTrue(chunks[1].contains("2.5"))
    }

    @Test
    fun compactJumpLabelNeverEndsOnStopWordAndEyebrowsAdaptByDiscipline() {
        assertEquals("The Intuition", compactJumpLabel("The Intuition of Approaching Values"))
        assertFalse(compactJumpLabel("1. Fundamental Laws of Motion and Forces").endsWith(" of"))

        assertEquals("CORE THEORETICAL FOUNDATION", sectionEyebrow(LessonSectionRole.CONCEPT, Discipline.MATHEMATICS))
        assertEquals("COMPUTATIONAL TOOLKIT", sectionEyebrow(LessonSectionRole.REFERENCE, Discipline.PHYSICS))
        assertEquals("METHODOLOGICAL DERIVATION", sectionEyebrow(LessonSectionRole.PROCESS, Discipline.ENGINEERING))

        assertEquals("CORE CONCEPT & FRAMING", sectionEyebrow(LessonSectionRole.CONCEPT, Discipline.HUMANITIES))
        assertEquals("KEY REFERENCE", sectionEyebrow(LessonSectionRole.REFERENCE, Discipline.ECONOMICS))
        assertEquals("MECHANISM & PROCESS", sectionEyebrow(LessonSectionRole.PROCESS, Discipline.BIOLOGY))
    }

    @Test
    fun tablesAdaptToWidthAndDetectUniformMathColumns() {
        val d = '$'
        val headers = listOf("Identity Name", "Algebraic Form", "Primary Use")
        val rows = listOf(
            listOf("Difference of Squares", "${d}a^2 - b^2 = (a-b)(a+b)${d}", "Factoring quadratics"),
            listOf("Difference of Cubes", "${d}a^3 - b^3 = (a-b)(a^2+ab+b^2)${d}", "Factoring cubics"),
            listOf("Radical Conjugate", "${d}(\\sqrt{u}-v)(\\sqrt{u}+v) = u - v^2${d}", "Rationalizing numerators")
        )

        assertTrue(shouldStackTableRows(headers, rows, availableWidthDp = 372f))
        assertFalse(shouldStackTableRows(headers, rows, availableWidthDp = 720f))
        assertFalse(shouldStackTableRows(listOf("Symbol", "Meaning"), listOf(listOf("m", "Mass")), availableWidthDp = 372f))

        assertFalse(isMathColumn(rows, 0))
        assertTrue(isMathColumn(rows, 1))
        assertFalse(isMathColumn(rows, 2))
        assertEquals("a^2 - b^2 = (a-b)(a+b)", extractFormulaLatex(rows[0][1]))
        assertNull(extractFormulaLatex("Factoring quadratics"))

        val weights = computeTableColumnWeights(headers, rows)
        assertEquals(3, weights.size)
        assertTrue("Formula column should get more weight than short name", weights[1] >= weights[0])
    }

    @Test
    fun referenceTablesWithShortSymbolsAndUnitsDoNotStackOnMobile() {
        val d = '$'
        val headers = listOf("Quantity", "Symbol", "SI Unit", "Unit Name")
        val rows = listOf(
            listOf("Electric Charge", "${d}q, Q${d}", "C", "Coulomb"),
            listOf("Current", "${d}i, I${d}", "A", "Ampere"),
            listOf("Voltage (Potential)", "${d}v, V${d}", "V", "Volt"),
            listOf("Power", "${d}p, P${d}", "W", "Watt"),
            listOf("Energy", "${d}w, W${d}", "J", "Joule")
        )

        // Concise reference tables must remain 2D tables on mobile (not flattened into unlabelled lists)
        assertFalse(shouldStackTableRows(headers, rows, availableWidthDp = 360f))
        assertFalse(shouldStackTableRows(headers, rows, availableWidthDp = 400f))

        val metrics = computeDynamicColumnMetrics(headers, rows)
        assertEquals(4, metrics.size)
        // Short symbol and unit columns get compact minimum widths
        assertTrue("Symbol column should be compact", metrics[1].minWidthDp <= 80f)
        assertTrue("SI Unit column should be compact", metrics[2].minWidthDp <= 80f)

        // Math detection works on delimited symbols
        assertTrue(isMathColumn(rows, 1))
        assertFalse(isMathColumn(rows, 0))
    }

    @Test
    fun repairsMalformedSingleDollarCloseAndPipeWithoutSwallowingFollowingTable() {
        val d = '$'
        val sample = """
            Power is defined as the instantaneous rate of energy transfer.

            ${d}${d}p(t) = v(t)i(t)${d}|

            | Quantity | Symbol | Standard Unit |
            | --- | --- | --- |
            | Power | ${d}p${d} | Watts (W) |
            | Voltage | ${d}v${d} | Volts (V) |
            | Current | ${d}i${d} | Amperes (A) |
        """.trimIndent()

        val blocks = parseAcademicMarkdownBlocks(sample)
        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is AcademicMarkdownBlock.Paragraph)
        assertEquals(AcademicMarkdownBlock.DisplayMath("p(t) = v(t)i(t)"), blocks[1])
        val table = blocks[2] as AcademicMarkdownBlock.Table
        assertEquals(listOf("Quantity", "Symbol", "Standard Unit"), table.headers)
        assertEquals(3, table.rows.size)
        assertEquals(listOf("Power", "${d}p${d}", "Watts (W)"), table.rows[0])
    }

    @Test
    fun unclosedDisplayMathStopsBeforeMarkdownTableAndHeadingAndPreservesAbsoluteValueBars() {
        val d = '$'
        val sample = """
            ${d}${d}E = \frac{1}{2}CV^2
            | Quantity | Meaning |
            | --- | --- |
            | E | Stored Energy |

            ### Next Concept
            Closing note.
        """.trimIndent()

        val blocks = parseAcademicMarkdownBlocks(sample)
        assertEquals(AcademicMarkdownBlock.DisplayMath("""E = \frac{1}{2}CV^2"""), blocks[0])
        assertTrue(blocks[1] is AcademicMarkdownBlock.Table)
        assertEquals(AcademicMarkdownBlock.Heading(3, "Next Concept"), blocks[2])
        assertEquals(AcademicMarkdownBlock.Paragraph("Closing note."), blocks[3])

        // Matched absolute-value bars must remain intact
        val absSanitized = com.example.domain.math.MathDelimiterSanitizer.sanitizeDisplayLatex("""$$|v(t)| = 5$$""")
        assertEquals("|v(t)| = 5", absSanitized)

        // Trailing unmatched pipe after single-$ close must be stripped
        val pipeSanitized = com.example.domain.math.MathDelimiterSanitizer.sanitizeDisplayLatex("""p(t) = v(t)i(t)$|""")
        assertEquals("p(t) = v(t)i(t)", pipeSanitized)
    }

    @Test
    fun repairsGluedTableOnSameLineAndFeedsCleanOutputToMathSegmentParserAndTts() {
        val d = '$'
        val glued = """${d}${d}p(t) = v(t)i(t)${d}| Quantity | Symbol |"""
        val normalized = com.example.domain.math.MathDelimiterSanitizer.normalizeDisplayMathDelimiters(glued)
        assertEquals("${d}${d}p(t) = v(t)i(t)${d}${d}\n\n| Quantity | Symbol |", normalized)

        val brokenWithTable = """
            ${d}${d}p(t) = v(t)i(t)${d}|

            | Quantity | Symbol | Standard Unit |
            | --- | --- | --- |
            | Power | ${d}p${d} | Watts (W) |
        """.trimIndent()

        val segments = com.example.ui.components.splitMathSegments(brokenWithTable)
        assertEquals(
            com.example.ui.components.MathSegment.DisplayMath("p(t) = v(t)i(t)"),
            segments.first()
        )
        assertTrue(segments.any { it is com.example.ui.components.MathSegment.Prose && it.text.contains("Quantity") })

        val spoken = com.example.domain.tts.MathSpeechNormalizer.normalizeForSpeech(brokenWithTable)
        assertTrue("Expected Table narration in '$spoken'", spoken.contains("Table:"))
        assertFalse("Pipes must not leak into TTS '$spoken'", spoken.contains("|"))
        assertFalse("Stray dollar must not leak into TTS '$spoken'", spoken.contains("$"))
    }

    @Test
    fun parsesMarkdownTablesWithDoubleTrailingPipesAndFeedsCleanTts() {
        val d = '$'
        val table = """
            Power is calculated using voltage, current, and resistance. Energy accumulates power over a designated period of time.

            | Quantity | Symbol | Defining Equation | SI Unit ||
            | --- | --- | --- | --- ||
            | Power | ${d}P${d} | ${d}P = V \times I${d} | Watt (W) ||
            | Energy | ${d}W${d} or ${d}E${d} | ${d}W = P \times t${d} | Joule (J) or kWh ||
            | Voltage | ${d}V${d} | ${d}V = I \times R${d} | Volt (V) |
        """.trimIndent()

        assertTrue(hasMarkdownBlockSyntax(table))
        val blocks = parseAcademicMarkdownBlocks(table)
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is AcademicMarkdownBlock.Paragraph)
        val parsed = blocks[1] as AcademicMarkdownBlock.Table
        assertEquals(listOf("Quantity", "Symbol", "Defining Equation", "SI Unit"), parsed.headers)
        assertEquals(3, parsed.rows.size)
        assertEquals(listOf("Power", "${d}P${d}", "${d}P = V \\times I${d}", "Watt (W)"), parsed.rows[0])
        assertEquals(listOf("Energy", "${d}W${d} or ${d}E${d}", "${d}W = P \\times t${d}", "Joule (J) or kWh"), parsed.rows[1])
        assertEquals(listOf("Voltage", "${d}V${d}", "${d}V = I \\times R${d}", "Volt (V)"), parsed.rows[2])

        val spoken = com.example.domain.tts.MathSpeechNormalizer.normalizeForSpeech(table)
        assertTrue("Expected Table narration in '$spoken'", spoken.contains("Table:"))
        assertFalse("Pipes must not leak into TTS '$spoken'", spoken.contains("|"))
        assertFalse("Separator dashes must not leak into TTS '$spoken'", spoken.contains("---"))
    }
}
