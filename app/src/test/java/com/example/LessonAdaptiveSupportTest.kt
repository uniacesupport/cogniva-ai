package com.example

import com.example.data.local.entity.ProblemStepEntity
import com.example.domain.ai.CourseSkillLesson
import com.example.domain.ai.ExampleGenerationIntent
import com.example.domain.ai.LessonExample
import com.example.domain.ai.LessonExampleType
import com.example.domain.ai.LessonPracticeEvaluation
import com.example.domain.ai.LessonPracticeFormat
import com.example.domain.ai.LessonPracticeQuestion
import com.example.domain.ai.WorkedSolutionStep
import com.example.domain.engine.LessonAdaptiveSupport
import com.example.domain.engine.LessonCheckpointAttemptState
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.VerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonAdaptiveSupportTest {

    @Test
    fun `suggestedExampleIntent returns null when no real behavioral evidence exists`() {
        val intent = LessonAdaptiveSupport.suggestedExampleIntent(
            misconceptions = emptyList(),
            failedCheckpointsCount = 0,
            hintsUsedCount = 0,
            independentPassedCount = 0,
            totalCheckpointsCount = 3,
            existingExamples = listOf(LessonExample(id = "ex1", title = "Base example"))
        )
        assertNull(intent)
    }

    @Test
    fun `suggestedExampleIntent recommends SIMPLER when repeated struggles are observed`() {
        val intent = LessonAdaptiveSupport.suggestedExampleIntent(
            misconceptions = listOf("Confuses series vs parallel voltage drop", "Inverted current divider ratio"),
            failedCheckpointsCount = 2,
            hintsUsedCount = 1,
            independentPassedCount = 0,
            totalCheckpointsCount = 3,
            existingExamples = listOf(LessonExample(id = "ex1", title = "Circuit Analysis"))
        )
        assertEquals(ExampleGenerationIntent.SIMPLER, intent)
    }

    @Test
    fun `suggestedExampleIntent progresses to MORE_CHALLENGING then REAL_WORLD after independent mastery`() {
        val base = listOf(LessonExample(id = "ex1", title = "Base"))
        assertEquals(
            ExampleGenerationIntent.MORE_CHALLENGING,
            LessonAdaptiveSupport.suggestedExampleIntent(
                misconceptions = emptyList(),
                failedCheckpointsCount = 0,
                hintsUsedCount = 0,
                independentPassedCount = 2,
                totalCheckpointsCount = 2,
                existingExamples = base
            )
        )

        val withChallenge = base + LessonExample(
            id = "ex2",
            title = "Harder",
            intentTag = ExampleGenerationIntent.MORE_CHALLENGING
        )
        assertEquals(
            ExampleGenerationIntent.REAL_WORLD_APPLICATION,
            LessonAdaptiveSupport.suggestedExampleIntent(
                misconceptions = emptyList(),
                failedCheckpointsCount = 0,
                hintsUsedCount = 0,
                independentPassedCount = 2,
                totalCheckpointsCount = 2,
                existingExamples = withChallenge
            )
        )
    }

    @Test
    fun `suggestedExampleIntent returns null once MAX_EXAMPLES_PER_SKILL is reached`() {
        val maxed = (1..LessonAdaptiveSupport.MAX_EXAMPLES_PER_SKILL).map {
            LessonExample(id = "ex$it", title = "Example $it")
        }
        assertNull(
            LessonAdaptiveSupport.suggestedExampleIntent(
                misconceptions = listOf("Some struggle"),
                failedCheckpointsCount = 2,
                hintsUsedCount = 1,
                independentPassedCount = 0,
                totalCheckpointsCount = 2,
                existingExamples = maxed
            )
        )
    }

    @Test
    fun `areAllCheckpointsPassedIndependently enforces all questions and hint-free integrity`() {
        val q1 = LessonPracticeQuestion(id = "q1", format = LessonPracticeFormat.MULTIPLE_CHOICE, prompt = "Q1")
        val q2 = LessonPracticeQuestion(id = "q2", format = LessonPracticeFormat.NUMERIC_INPUT, prompt = "Q2")
        val questions = listOf(q1, q2)

        val passEval = LessonPracticeEvaluation(
            isCorrect = true,
            scoreFraction = 1f,
            feedbackText = "Correct",
            verificationStatus = VerificationStatus.VERIFIED
        )

        // Missing q2 -> false
        assertFalse(
            LessonAdaptiveSupport.areAllCheckpointsPassedIndependently(
                questions = questions,
                statesByQuestionId = mapOf("q1" to LessonCheckpointAttemptState(evaluation = passEval))
            )
        )

        // Used hint on q2 -> false
        assertFalse(
            LessonAdaptiveSupport.areAllCheckpointsPassedIndependently(
                questions = questions,
                statesByQuestionId = mapOf(
                    "q1" to LessonCheckpointAttemptState(evaluation = passEval, usedHint = false),
                    "q2" to LessonCheckpointAttemptState(evaluation = passEval, usedHint = true)
                )
            )
        )

        // Both passed hint-free -> true
        assertTrue(
            LessonAdaptiveSupport.areAllCheckpointsPassedIndependently(
                questions = questions,
                statesByQuestionId = mapOf(
                    "q1" to LessonCheckpointAttemptState(evaluation = passEval, usedHint = false),
                    "q2" to LessonCheckpointAttemptState(evaluation = passEval, usedHint = false)
                )
            )
        )
    }

    @Test
    fun `evaluateNumericPracticeAnswer handles scientific notation, fractions, tolerance, and units`() {
        val sciPass = LessonAdaptiveSupport.evaluateNumericPracticeAnswer(
            rawInput = "4.005 x 10^-5 C",
            acceptedValue = 4.005e-5,
            toleranceFraction = 0.03,
            expectedUnit = "C"
        )
        assertNotNull(sciPass)
        assertTrue(sciPass!!.isCorrect)

        val unitMissing = LessonAdaptiveSupport.evaluateNumericPracticeAnswer(
            rawInput = "4.005e-5",
            acceptedValue = 4.005e-5,
            toleranceFraction = 0.03,
            expectedUnit = "C"
        )
        assertNotNull(unitMissing)
        assertFalse(unitMissing!!.isCorrect)

        val fractionPass = LessonAdaptiveSupport.evaluateNumericPracticeAnswer(
            rawInput = "3/4 A",
            acceptedValue = 0.75,
            toleranceFraction = 0.01,
            expectedUnit = "A"
        )
        assertNotNull(fractionPass)
        assertTrue(fractionPass!!.isCorrect)
    }

    @Test
    fun `resolvedExamples supports zero, multi-type biology or law cases, and legacy fallback`() {
        val conceptualOnly = CourseSkillLesson(
            summaryOverview = "Intro",
            coreExplanation = "Concepts",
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
        assertTrue(conceptualOnly.resolvedExamples().isEmpty())
        assertTrue(conceptualOnly.resolvedPracticeQuestions().isEmpty())

        val bioExamples = listOf(
            LessonExample(
                id = "ex_bio_1",
                exampleType = LessonExampleType.CLINICAL_CASE,
                typeLabel = "Genetic Cross Case",
                title = "Autosomal Recessive Carrier Screening",
                contextOrPrompt = "Two unaffected parents have an affected child.",
                observations = listOf("Mother: carrier", "Father: carrier"),
                steps = listOf(WorkedSolutionStep(1, "Deduce parental genotypes", "Both must be heterozygous Aa.")),
                takeaway = "25% recurrence risk per pregnancy."
            )
        )
        val bioLesson = conceptualOnly.copy(examples = bioExamples)
        assertEquals(bioExamples, bioLesson.resolvedExamples())

        val legacy = conceptualOnly.copy(
            exampleLabel = "Current Divider",
            workedExampleProblem = "Find I1.",
            workedExampleSteps = listOf(WorkedSolutionStep(1, "Apply formula", "I1 = 4 A", listOf("I_1 = 4\\text{ A}")))
        )
        val resolvedLegacy = legacy.resolvedExamples()
        assertEquals(1, resolvedLegacy.size)
        assertEquals(LessonExampleType.QUANTITATIVE_WALKTHROUGH, resolvedLegacy.first().exampleType)
        assertEquals("Current Divider", resolvedLegacy.first().typeLabel)
    }

    @Test
    fun `TutoringFlowSupport resolves worked step content vs socratic question for Worked Solution mode`() {
        val step = ProblemStepEntity(
            id = "step_1",
            sessionId = "s1",
            stepIndex = 1,
            title = "State Current Divider Formula",
            promptQuestion = "How is the current splitting between two parallel branches expressed?",
            expectedKeywords = "current divider",
            expectedPrinciple = "Current Divider Rule",
            operationSummary = "Write I1 in terms of I_in, R1, and R2",
            hintLevel1 = "",
            hintLevel2 = "",
            hintLevel3 = "",
            hintLevel4 = "",
            fullExplanation = """For two parallel resistors, ${'$'}I_1 = I_{in} \frac{R_2}{R_1 + R_2}${'$'}.""",
            knowledgeComponentId = null,
            verificationStatus = "VERIFIED",
            objective = "State the two-resistor current divider equation.",
            keyFormulaLatex = """I_1 = I_{\text{in}} \frac{R_2}{R_1 + R_2}"""
        )

        assertTrue(TutoringFlowSupport.hasWorkedStepContent(step))
        assertEquals(
            "State the two-resistor current divider equation.",
            TutoringFlowSupport.resolveWorkedStepPreview(step)
        )

        val fallbackStep = step.copy(objective = "", fullExplanation = "", keyFormulaLatex = "")
        assertFalse(TutoringFlowSupport.hasWorkedStepContent(fallbackStep))
        assertEquals("Write I1 in terms of I_in, R1, and R2", TutoringFlowSupport.resolveWorkedStepPreview(fallbackStep))
    }
}
