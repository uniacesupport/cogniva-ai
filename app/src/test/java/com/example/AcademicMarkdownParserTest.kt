package com.example

import com.example.ui.components.AcademicMarkdownBlock
import com.example.ui.components.hasMarkdownBlockSyntax
import com.example.ui.components.parseAcademicMarkdownBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
