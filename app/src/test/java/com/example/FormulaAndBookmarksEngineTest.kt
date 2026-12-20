package com.example

import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.ai.CourseSkillLesson
import com.example.domain.engine.FormulaAndBookmarksEngine
import com.example.domain.model.Discipline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaAndBookmarksEngineTest {

    private fun sampleLesson(formulas: String) = CourseSkillLesson(
        summaryOverview = "Overview",
        coreExplanation = "Explanation",
        keyFormulasAndUnits = formulas,
        applicableConditions = "Conditions",
        workedExampleProblem = "Problem",
        workedExampleSolution = "Solution",
        commonPitfalls = "Pitfalls",
        quickCheckQuestion = "Question?",
        quickCheckChoices = listOf("A", "B"),
        correctChoiceIndex = 0,
        quickCheckExplanation = "Why A"
    )

    private fun sampleCourse() = CognivaCourse(
        id = "c1",
        courseTitle = "Applied Mechanics",
        discipline = Discipline.ENGINEERING,
        sourceText = "syllabus",
        masteredSkillIds = setOf("s2"),
        units = listOf(
            CourseCurriculumUnit(
                id = "u1",
                unitNumber = 1,
                title = "Forces",
                skills = listOf(
                    CourseCurriculumSkill(
                        id = "s1",
                        name = "Newton's Second Law",
                        formulaSnippet = "\$F = ma\$",
                        lesson = sampleLesson("F = m a (Newtons)")
                    ),
                    CourseCurriculumSkill(
                        id = "s2",
                        name = "Free Body Diagrams",
                        formulaSnippet = "N/A",
                        lesson = null
                    )
                )
            )
        )
    )

    private fun testKc(
        id: String,
        discipline: String,
        conceptName: String,
        formula: String
    ) = KnowledgeComponentEntity(
        id = id,
        university = null,
        faculty = null,
        department = null,
        academicLevel = "Undergrad",
        course = "Core",
        discipline = discipline,
        topic = conceptName,
        subtopic = "",
        conceptName = conceptName,
        definition = "$conceptName definition",
        conceptualExplanation = "Explanation",
        prerequisites = "",
        scientificPrinciples = "",
        formula = formula,
        symbolDefinitions = "",
        applicableConditions = "Standard conditions",
        derivation = "",
        problemSolvingTechniques = "",
        workedExample = "",
        commonMisconceptions = "Common pitfall",
        typicalErrors = "",
        socraticQuestions = "",
        comprehensionCheckQuestion = "",
        comprehensionCheckKeyConcept = "",
        relatedComponentIds = "",
        sourceReference = "Unit Test",
        provenanceType = "VERIFIED_TEXTBOOK",
        verificationStatus = "VERIFIED",
        version = "1",
        keywords = ""
    )

    @Test
    fun buildFormulaEntries_filtersPlaceholdersAndDeduplicates() {
        val course = sampleCourse()
        val kcs = listOf(
            testKc("kc1", "Engineering", "Newton's 2nd Law", "F = ma"), // duplicate of s1 snippet
            testKc("kc2", "Physics", "Kinetic Energy", "KE = 1/2 m v^2"),
            testKc("kc3", "Biology", "Cell Membrane", "N/A")
        )

        val entries = FormulaAndBookmarksEngine.buildFormulaEntries(listOf(course), kcs)
        assertEquals(3, entries.size) // s1 snippet + s1 lesson notes + kc2 KE; skips N/A and duplicate kc1 F=ma
        assertTrue(entries.any { it.id == "course_c1_s1_snippet" })
        assertTrue(entries.any { it.id == "course_c1_s1_lesson" })
        assertTrue(entries.any { it.id == "kc_kc2" })
        assertFalse(entries.any { it.formula.equals("N/A", ignoreCase = true) })
    }

    @Test
    fun resolveBookmarkedLessons_matchesLiveCoursesOnly() {
        val course = sampleCourse()
        val validKey = FormulaAndBookmarksEngine.buildLessonKey("c1", "u1", "s2")
        val staleKey = FormulaAndBookmarksEngine.buildLessonKey("deleted_course", "u9", "s9")

        val resolved = FormulaAndBookmarksEngine.resolveBookmarkedLessons(
            courses = listOf(course),
            bookmarkedKeys = setOf(validKey, staleKey)
        )

        assertEquals(1, resolved.size)
        val entry = resolved.first()
        assertEquals("Free Body Diagrams", entry.skillTitle)
        assertEquals(0, entry.unitIndex)
        assertEquals(1, entry.skillIndex)
        assertTrue(entry.isMastered)
        assertFalse(entry.hasGeneratedLesson)
    }
}
