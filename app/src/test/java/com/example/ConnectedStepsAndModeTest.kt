package com.example

import com.example.data.local.entity.ProblemStepEntity
import com.example.data.local.entity.TutoringSessionEntity
import com.example.domain.ai.buildEvaluationPrompt
import com.example.domain.ai.buildGuidedPlanPrompt
import com.example.domain.ai.sanitizePrerequisiteIndices
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.AssistanceType
import com.example.domain.model.Discipline
import com.example.domain.model.SessionState
import com.example.domain.model.StepInstructionalRole
import com.example.domain.model.TutoringMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectedStepsAndModeTest {

    private fun makeStep(
        index: Int,
        title: String = "Step ${index + 1}",
        role: String = "",
        objective: String = "",
        validityRationale: String = "",
        prereqs: String = "",
        requiredOutputSummary: String = "",
        keyFormulaLatex: String = "",
        fullExplanation: String = "Detailed step explanation.",
        completed: Boolean = false,
        assistanceType: String = AssistanceType.NONE.name,
        hintsUsed: Int = 0
    ): ProblemStepEntity = ProblemStepEntity(
        id = "s_$index",
        sessionId = "sess_1",
        stepIndex = index,
        title = title,
        promptQuestion = "Question for step ${index + 1}?",
        expectedKeywords = "force,coulomb",
        expectedPrinciple = "Coulomb's Law",
        operationSummary = "Apply step ${index + 1}",
        hintLevel1 = "h1",
        hintLevel2 = "h2",
        hintLevel3 = "h3",
        hintLevel4 = "h4",
        fullExplanation = fullExplanation,
        knowledgeComponentId = null,
        verificationStatus = "VERIFIED",
        completed = completed,
        completedIndependently = completed && assistanceType == AssistanceType.NONE.name && hintsUsed == 0,
        hintsUsedForStep = hintsUsed,
        assistanceType = assistanceType,
        stepRole = role,
        objective = objective,
        validityRationale = validityRationale,
        prerequisiteStepIndices = prereqs,
        requiredOutputSummary = requiredOutputSummary,
        keyFormulaLatex = keyFormulaLatex
    )

    private fun makeSession(
        state: SessionState = SessionState.WAITING_FOR_STUDENT,
        tutoringMode: String = TutoringMode.GUIDED_SOCRATIC.name
    ): TutoringSessionEntity = TutoringSessionEntity(
        id = "sess_1",
        title = "Coulomb's Law",
        rawInputText = "Find the force between 2 uC and 3 uC at 0.3 m.",
        confirmedProblemText = "Find the force between 2 uC and 3 uC at 0.3 m.",
        givenSummary = "q1=2uC, q2=3uC, r=0.3m",
        requiredSummary = "Find electrostatic force F",
        missingInfoNotes = "",
        attachmentUri = null,
        attachmentFileName = null,
        attachmentMimeType = null,
        attachmentPageCount = 0,
        discipline = Discipline.PHYSICS.label,
        university = null,
        faculty = null,
        course = null,
        topic = "Electrostatics",
        subtopic = "Point Charges",
        activeKnowledgeComponentId = null,
        sessionState = state.name,
        pausedFromState = null,
        pausedStepIndex = null,
        currentStepIndex = 0,
        totalSteps = 4,
        extractionStatus = "VERIFIED",
        aiCapabilityStatus = "VERIFIED",
        independentCompleted = false,
        hintsUsedCount = 0,
        clarificationCount = 0,
        tutoringMode = tutoringMode
    )

    @Test
    fun sanitizePrerequisiteIndices_rejectsForwardSelfNegativeAndDuplicates() {
        assertEquals("", sanitizePrerequisiteIndices(listOf(0, 1, 2, -1), stepIndex = 0))
        assertEquals("0", sanitizePrerequisiteIndices(listOf(0, 0, 1, 5, -2), stepIndex = 1))
        assertEquals("0,1", sanitizePrerequisiteIndices(listOf(1, 0, 2, 1, 3), stepIndex = 2))
    }

    @Test
    fun buildGuidedPlanPrompt_includesDynamicRoleArchitectureWithoutHardcodedCap() {
        val prompt = buildGuidedPlanPrompt(
            problemText = "Find the force between 2 uC and 3 uC charges at 0.3 m in air.",
            selectedDiscipline = Discipline.PHYSICS,
            matchedKnowledge = null
        )
        assertTrue(prompt.contains("stepRole"))
        assertTrue(prompt.contains("objective"))
        assertTrue(prompt.contains("validityRationale"))
        assertTrue(prompt.contains("prerequisiteStepIndices"))
        assertTrue(prompt.contains("requiredOutputSummary"))
        assertTrue(prompt.contains("keyFormulaLatex"))
        assertTrue(prompt.contains("no artificial step cap"))
        assertTrue(prompt.contains("unit conversions happen BEFORE substitution"))
    }

    @Test
    fun buildEvaluationPrompt_warnsAboutUnsatisfiedPrerequisitesAndChecksUnits() {
        val step0 = makeStep(index = 0, title = "Convert Charges", role = "CONVERT", completed = false)
        val step2 = makeStep(
            index = 2,
            title = "Calculate Force",
            role = "CALCULATE",
            objective = "Evaluate the force magnitude with SI units.",
            validityRationale = "Consistent SI units ensure force is in Newtons.",
            prereqs = "0",
            requiredOutputSummary = "F = 0.599 N"
        )
        val prompt = buildEvaluationPrompt(
            step = step2,
            studentResponse = "F = 0.599",
            problemText = "Find the force between 2 uC and 3 uC at 0.3 m.",
            matchedKnowledge = null,
            recentDialogue = emptyList(),
            unsatisfiedPrerequisites = listOf(step0)
        )
        assertTrue(prompt.contains("CALCULATE"))
        assertTrue(prompt.contains("UNSATISFIED PREREQUISITE STEPS"))
        assertTrue(prompt.contains("Convert Charges"))
        assertTrue(prompt.contains("DO NOT spoil"))
        assertTrue(prompt.contains("units and physical meaning"))
    }

    @Test
    fun resolveUnsatisfiedPrerequisites_andDependencyBadge_reflectActualCompletion() {
        val step0 = makeStep(index = 0, completed = true)
        val step1 = makeStep(index = 1, completed = false)
        val step2 = makeStep(index = 2, prereqs = "0,1,2,9")
        val all = listOf(step0, step1, step2)

        val unsatisfied = TutoringFlowSupport.resolveUnsatisfiedPrerequisites(step2, all)
        assertEquals(listOf(1), unsatisfied.map { it.stepIndex })
        assertEquals("Uses Step 1 & 2", TutoringFlowSupport.buildStepDependencyBadge(step2, all))
        assertNull(TutoringFlowSupport.buildStepDependencyBadge(step0, all))
    }

    @Test
    fun formatRevealedStepContent_omitsBlankOptionalFieldsAndAvoidsDollarDuplication() {
        val sparse = makeStep(
            index = 0,
            title = "Identify Principle",
            fullExplanation = "Use Coulomb's Law for point charges."
        )
        val sparseFormatted = TutoringFlowSupport.formatRevealedStepContent(sparse)
        assertTrue(sparseFormatted.startsWith("Step 1 Revealed · Identify Principle"))
        assertFalse(sparseFormatted.contains("**Goal:**"))
        assertFalse(sparseFormatted.contains("**Why this is valid:**"))
        assertFalse(sparseFormatted.contains("**Result:**"))

        val rich = makeStep(
            index = 3,
            title = "Evaluate Force",
            objective = "Compute force magnitude.",
            validityRationale = "All quantities are in SI units.",
            keyFormulaLatex = "\$\$F = 0.599\\,\\text{N}\$\$",
            requiredOutputSummary = "F = 0.599 N (repulsive)",
            fullExplanation = "Substitute all SI values into the force equation."
        )
        val richFormatted = TutoringFlowSupport.formatRevealedStepContent(rich)
        assertTrue(richFormatted.contains("**Goal:** Compute force magnitude."))
        assertTrue(richFormatted.contains("**Why this is valid:** All quantities are in SI units."))
        assertTrue(richFormatted.contains("\$\$F = 0.599\\,\\text{N}\$\$"))
        assertFalse(richFormatted.contains("\$\$\$\$"))
        assertTrue(richFormatted.contains("**Result:** F = 0.599 N (repulsive)"))
    }

    @Test
    fun workedSolutionRevealedSteps_neverCountAsIndependentMastery() {
        val revealedStep = makeStep(
            index = 0,
            completed = true,
            assistanceType = AssistanceType.REVEALED.name,
            hintsUsed = 5
        )
        val session = makeSession(tutoringMode = TutoringMode.WORKED_SOLUTION.name)
        assertEquals(
            AssistanceType.REVEALED,
            TutoringFlowSupport.dominantSessionAssistanceType(listOf(revealedStep), session)
        )
        assertFalse(TutoringFlowSupport.isSessionFullyIndependent(listOf(revealedStep), session))
    }

    @Test
    fun tutoringMode_andStepRole_parseSafelyWithoutFabricatedDefaults() {
        assertEquals(TutoringMode.GUIDED_SOCRATIC, TutoringMode.fromStored("UNKNOWN"))
        assertEquals(TutoringMode.WORKED_SOLUTION, TutoringMode.fromStored("WORKED_SOLUTION"))
        assertEquals(StepInstructionalRole.CONVERT, StepInstructionalRole.fromStored("convert"))
        assertNull(StepInstructionalRole.fromStored(""))
        assertNull(StepInstructionalRole.fromStored("UNKNOWN_ROLE"))
        assertTrue(TutoringFlowSupport.canSwitchTutoringMode(makeSession(SessionState.WAITING_FOR_STUDENT)))
        assertFalse(TutoringFlowSupport.canSwitchTutoringMode(makeSession(SessionState.SESSION_COMPLETED)))
        assertFalse(TutoringFlowSupport.canSwitchTutoringMode(makeSession(SessionState.INPUT_VALIDATION)))
    }

    @Test
    fun parseRevealedStepContent_extractsStructuredSlotsAndDeduplicatesPrompt() {
        val raw = """
            Step 1 Revealed · Convert Given Quantities to SI Units
            **Goal:** Express the plate separation and dielectric strength in base SI units.

            Convert the plate separation from millimeters to meters: d = 3 mm = 3 × 10^-3 m. Similarly, convert the dielectric strength: E_max = 3 MV/m = 3 × 10^6 V/m.

            **Why this is valid:** Consistent SI units prevent factor-of-10 errors.

            $$
            d = 3 \times 10^{-3}\text{ m}, \quad E_{\max} = 3 \times 10^6\text{ V/m}
            $$

            **Result:** d = 3 × 10^-3 m and E_max = 3 × 10^6 V/m.
        """.trimIndent()

        val parsed = com.example.ui.components.parseRevealedStepContent(raw, stepPrompt = "How do you convert d and E_max?")
        assertEquals("Express the plate separation and dielectric strength in base SI units.", parsed.goal)
        assertTrue(parsed.explanation.contains("\n\nSimilarly,"))
        assertEquals("Consistent SI units prevent factor-of-10 errors.", parsed.whyValid)
        assertEquals(1, parsed.equationsLatex.size)
        assertTrue(parsed.equationsLatex.single().contains("10^{-3}"))
        assertEquals("d = 3 × 10^-3 m and E_max = 3 × 10^6 V/m.", parsed.result)

        val deduped = com.example.ui.components.parseRevealedStepContent(
            raw,
            stepPrompt = "Express the plate separation and dielectric strength in base SI units."
        )
        assertEquals("", deduped.goal)
    }
}
