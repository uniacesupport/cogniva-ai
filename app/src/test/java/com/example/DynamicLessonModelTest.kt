package com.example

import com.example.domain.ai.CourseSkillLesson
import com.example.domain.ai.DynamicLessonSection
import com.example.domain.ai.LessonSectionRole
import com.example.ui.components.compactJumpLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicLessonModelTest {

    @Test
    fun `LessonSectionRole fromRaw handles casing whitespace and unknown roles`() {
        assertEquals(LessonSectionRole.CONCEPT, LessonSectionRole.fromRaw("concept"))
        assertEquals(LessonSectionRole.COMPARISON, LessonSectionRole.fromRaw("  Comparison  "))
        assertEquals(LessonSectionRole.PROCESS, LessonSectionRole.fromRaw("PROCESS"))
        assertEquals(LessonSectionRole.TRAPS, LessonSectionRole.fromRaw("traps"))
        assertEquals(LessonSectionRole.TAKEAWAYS, LessonSectionRole.fromRaw("Takeaways"))
        assertEquals(LessonSectionRole.CONCEPT, LessonSectionRole.fromRaw("unknown_role"))
    }

    @Test
    fun `resolvedSections returns AI dynamic sections verbatim in order`() {
        val dynamic = listOf(
            DynamicLessonSection("Cellular Context", LessonSectionRole.CONCEPT, "Where it happens."),
            DynamicLessonSection("ATP Production Stages", LessonSectionRole.PROCESS, "Step by step."),
            DynamicLessonSection("Aerobic vs Anaerobic", LessonSectionRole.COMPARISON, "Key differences.")
        )
        val lesson = CourseSkillLesson(
            summaryOverview = "Energy harvesting overview",
            coreExplanation = "legacy unused",
            keyFormulasAndUnits = "legacy unused",
            applicableConditions = "",
            workedExampleProblem = "",
            workedExampleSolution = "",
            commonPitfalls = "",
            quickCheckQuestion = "Q?",
            quickCheckChoices = listOf("A", "B", "C", "D"),
            correctChoiceIndex = 0,
            quickCheckExplanation = "Exp",
            sections = dynamic
        )

        assertEquals(dynamic, lesson.resolvedSections())
    }

    @Test
    fun `resolvedSections maps only non blank legacy fields without fabricating missing sections`() {
        val legacy = CourseSkillLesson(
            summaryOverview = "Legacy summary",
            coreExplanation = "Legacy explanation",
            keyFormulasAndUnits = "",
            applicableConditions = "Legacy conditions",
            workedExampleProblem = "",
            workedExampleSolution = "",
            commonPitfalls = "",
            quickCheckQuestion = "Q?",
            quickCheckChoices = listOf("A", "B"),
            correctChoiceIndex = 1,
            quickCheckExplanation = "Exp"
        )

        val resolved = legacy.resolvedSections()
        assertEquals(2, resolved.size)
        assertEquals(LessonSectionRole.CONCEPT, resolved[0].role)
        assertEquals("Legacy explanation", resolved[0].body)
        assertEquals(LessonSectionRole.CONDITIONS, resolved[1].role)
        assertEquals("Legacy conditions", resolved[1].body)
    }

    @Test
    fun `resolvedSections returns empty list when neither dynamic nor legacy fields have text`() {
        val emptyLesson = CourseSkillLesson(
            summaryOverview = "",
            coreExplanation = "",
            keyFormulasAndUnits = "",
            applicableConditions = "",
            workedExampleProblem = "",
            workedExampleSolution = "",
            commonPitfalls = "",
            quickCheckQuestion = "",
            quickCheckChoices = emptyList(),
            correctChoiceIndex = 0,
            quickCheckExplanation = ""
        )

        assertTrue(emptyLesson.resolvedSections().isEmpty())
    }

    @Test
    fun `compactJumpLabel strips leading numbering and respects length`() {
        assertEquals("Supply & Demand", compactJumpLabel("1. Supply & Demand"))
        assertEquals("Key Trade-Offs", compactJumpLabel("Key Trade-Offs"))
        val shortened = compactJumpLabel("Comparing Keynesian and Classical Monetary Policy")
        assertTrue(shortened.length <= 22)
        assertEquals("Comparing Keynesian", shortened)
    }
}
