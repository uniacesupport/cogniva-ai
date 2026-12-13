package com.example

import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.Discipline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TutoringFlowSupportTest {

    private fun makeKc(
        sourceReference: String = "",
        provenanceType: String = "STUDENT_UPLOADED"
    ) = KnowledgeComponentEntity(
        id = "kc_1",
        university = null,
        faculty = null,
        department = null,
        academicLevel = "",
        course = "Fundamentals of Fluid Mechanics",
        discipline = "Engineering",
        topic = "Fluids",
        subtopic = "States of Matter",
        conceptName = "Fluids vs Solids",
        definition = "",
        conceptualExplanation = "",
        prerequisites = "",
        scientificPrinciples = "",
        formula = "",
        symbolDefinitions = "",
        applicableConditions = "",
        derivation = "",
        problemSolvingTechniques = "",
        workedExample = "",
        commonMisconceptions = "",
        typicalErrors = "",
        socraticQuestions = "",
        comprehensionCheckQuestion = "",
        comprehensionCheckKeyConcept = "",
        relatedComponentIds = "",
        sourceReference = sourceReference,
        provenanceType = provenanceType,
        verificationStatus = "VERIFIED",
        version = "1",
        keywords = ""
    )

    @Test
    fun stripTrailingQuestion_removesLeakedStep2QuestionFromScreenshot() {
        val input = "Spot on! Both liquids and gases conform to the shape of their container, unlike solids which retain their own distinct shape. Now, building on this idea of how they respond to external forces and flow, what does this behavior tell us about how liquids and gases respond to shear stress compared to solids?"
        val expected = "Spot on! Both liquids and gases conform to the shape of their container, unlike solids which retain their own distinct shape."
        assertEquals(expected, TutoringFlowSupport.stripTrailingQuestionWhenAdvancing(input))
    }

    @Test
    fun stripTrailingQuestion_removesTrailingQuestionParagraph() {
        val input = "Great reasoning on $\\tau = \\mu \\frac{du}{dy}$. You correctly linked shear stress to the velocity gradient.\n\nNow, what happens if the fluid is completely at rest?"
        val expected = "Great reasoning on $\\tau = \\mu \\frac{du}{dy}$. You correctly linked shear stress to the velocity gradient."
        assertEquals(expected, TutoringFlowSupport.stripTrailingQuestionWhenAdvancing(input))
    }

    @Test
    fun stripTrailingQuestion_preservesSingleQuestionWithoutAffirmation() {
        val input = "What happens when shear stress is applied?"
        assertEquals(input, TutoringFlowSupport.stripTrailingQuestionWhenAdvancing(input))
    }

    @Test
    fun stripTrailingQuestion_preservesStatementWithDecimalAndAbbreviation() {
        val input = "Correct! For water (e.g. at 20.5 °C), viscosity stays nearly constant under low shear. Next, how does temperature change that?"
        val expected = "Correct! For water (e.g. at 20.5 °C), viscosity stays nearly constant under low shear."
        assertEquals(expected, TutoringFlowSupport.stripTrailingQuestionWhenAdvancing(input))
    }

    @Test
    fun resolveSourceBadge_distinguishesCourseSkillFromNotes() {
        assertEquals(
            "Course Skill",
            TutoringFlowSupport.resolveSourceBadgeLabel(
                course = "Fundamentals of Fluid Mechanics",
                knowledgeComponent = makeKc(
                    sourceReference = "Generated Course: Fundamentals of Fluid Mechanics",
                    provenanceType = "STUDENT_UPLOADED"
                )
            )
        )
        assertEquals(
            "From Session",
            TutoringFlowSupport.resolveSourceBadgeLabel(
                course = null,
                knowledgeComponent = makeKc(
                    sourceReference = "Distilled from session: Shear Stress",
                    provenanceType = "STUDENT_UPLOADED"
                )
            )
        )
        assertEquals(
            "From Notes",
            TutoringFlowSupport.resolveSourceBadgeLabel(
                course = null,
                knowledgeComponent = makeKc(
                    sourceReference = "Lecture 2 Notes",
                    provenanceType = "STUDENT_UPLOADED"
                )
            )
        )
        assertEquals(
            "Course Practice",
            TutoringFlowSupport.resolveSourceBadgeLabel(
                course = "Fluid Mechanics",
                knowledgeComponent = null
            )
        )
        assertNull(
            TutoringFlowSupport.resolveSourceBadgeLabel(
                course = null,
                knowledgeComponent = null
            )
        )
    }

    @Test
    fun findMatchingCourseSkill_matchesSkillFromPracticePrompt() {
        val course = CognivaCourse(
            id = "crs_1",
            courseTitle = "Fundamentals of Fluid Mechanics",
            discipline = Discipline.ENGINEERING,
            sourceText = "Syllabus",
            units = listOf(
                CourseCurriculumUnit(
                    id = "u1",
                    unitNumber = 1,
                    title = "Introduction and Basic Concepts",
                    skills = listOf(
                        CourseCurriculumSkill(
                            id = "s1",
                            name = "Distinguish between fluids and solids",
                            description = "Compare shear stress response",
                            isSelected = true
                        ),
                        CourseCurriculumSkill(
                            id = "s2",
                            name = "Identify commonalities between liquids and gases",
                            description = "Explain flow under shear",
                            isSelected = true
                        )
                    )
                )
            )
        )

        val prompt = "Guide me through understanding and applying: Distinguish between fluids and solids (Fundamentals of Fluid Mechanics)"
        val matched = TutoringFlowSupport.findMatchingCourseSkill(course, prompt)
        assertNotNull(matched)
        assertEquals("s1", matched?.id)
        assertEquals("Distinguish between fluids and solids", matched?.name)
    }
}
