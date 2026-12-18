package com.example

import com.example.domain.engine.SyllabusBulletMode
import com.example.domain.engine.SyllabusOutlineParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyllabusOutlineParserTest {

    @Test
    fun `parses structured syllabus with wrapped lines nested bullets and multiple units`() {
        val sample = """
            1. Forces

            1.1 Definition of force and applied mechanics
            1.2 Classification of engineering mechanics
            1.3 Statics and dynamics
            1.4 Kinematics and kinetics
            1.5 Newton's laws of motion (introduction)
            1.6 Characteristics of a force
            1.7 Types of forces
            1.8 Force systems:
            • Collinear forces
            • Coplanar forces
            • Concurrent forces
            • Non-concurrent forces
            • Parallel forces
            • Non-parallel forces

            1.9 Resolution of forces into horizontal and vertical
            components
            1.10 Resultant of two forces

            2. Moments
            2.1 Definition of moment of a force
            2.2 Principle of moments (Varignon's theorem)
        """.trimIndent()

        val result = SyllabusOutlineParser.parse(sample, SyllabusBulletMode.NEST_IN_DESCRIPTION)

        assertTrue(result.isStructured)
        assertEquals(2, result.units.size)
        assertEquals(12, result.totalSubtopics)
        assertEquals(6, result.nestedBulletCount)

        val unit1 = result.units[0]
        assertEquals(1, unit1.unitNumber)
        assertEquals("Forces", unit1.title)
        assertEquals(10, unit1.skills.size)
        assertEquals("1.1 Definition of force and applied mechanics", unit1.skills[0].name)
        assertEquals("1.8 Force systems", unit1.skills[7].name)
        assertTrue(unit1.skills[7].description.contains("Collinear forces"))
        assertTrue(unit1.skills[7].description.contains("Non-parallel forces"))
        assertEquals("1.9 Resolution of forces into horizontal and vertical components", unit1.skills[8].name)
        assertEquals("1.10 Resultant of two forces", unit1.skills[9].name)

        val unit2 = result.units[1]
        assertEquals(2, unit2.unitNumber)
        assertEquals("Moments", unit2.title)
        assertEquals(2, unit2.skills.size)
        assertEquals("2.1 Definition of moment of a force", unit2.skills[0].name)
        assertEquals("2.2 Principle of moments (Varignon's theorem)", unit2.skills[1].name)
    }

    @Test
    fun `split bullet mode promotes bullets into separate numbered subtopics`() {
        val sample = """
            1. Forces
            1.1 Force systems:
            • Collinear forces
            • Coplanar forces
            • Parallel forces
        """.trimIndent()

        val result = SyllabusOutlineParser.parse(sample, SyllabusBulletMode.SEPARATE_SUBTOPICS)

        assertEquals(1, result.units.size)
        assertEquals(4, result.units[0].skills.size)
        assertEquals("1.1 Force systems", result.units[0].skills[0].name)
        assertEquals("1.2 Collinear forces", result.units[0].skills[1].name)
        assertEquals("1.3 Coplanar forces", result.units[0].skills[2].name)
        assertEquals("1.4 Parallel forces", result.units[0].skills[3].name)
        assertEquals(0, result.nestedBulletCount)
    }

    @Test
    fun `recovers jammed inline subtopics without newlines`() {
        val jammed = "1.1 Definition of force and applied mechanics1.2 Classification of engineering mechanics1.3 Statics and dynamics"
        val result = SyllabusOutlineParser.parse(jammed)

        assertTrue(result.isStructured)
        assertEquals(1, result.units.size)
        assertEquals(3, result.units[0].skills.size)
        assertEquals("1.1 Definition of force and applied mechanics", result.units[0].skills[0].name)
        assertEquals("1.2 Classification of engineering mechanics", result.units[0].skills[1].name)
        assertEquals("1.3 Statics and dynamics", result.units[0].skills[2].name)
    }

    @Test
    fun `supports append startingUnitNumber markdown headers and flags unstructured text`() {
        val markdown = """
            ## **Unit 1: Equilibrium**
            1.1 Free body diagrams
            1.2 Lami's theorem
        """.trimIndent()

        val appended = SyllabusOutlineParser.parse(markdown, startingUnitNumber = 3)
        assertEquals(1, appended.units.size)
        assertEquals(3, appended.units[0].unitNumber)
        assertEquals("Equilibrium", appended.units[0].title)
        assertEquals("3.1 Free body diagrams", appended.units[0].skills[0].name)
        assertEquals("3.2 Lami's theorem", appended.units[0].skills[1].name)

        val unstructured = SyllabusOutlineParser.parse("Forces\nMoments\nFriction")
        assertFalse(unstructured.isStructured)
        assertTrue(unstructured.warnings.isNotEmpty())
    }
}
