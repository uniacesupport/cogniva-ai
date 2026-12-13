package com.example

import com.example.data.local.entity.LearningAttemptEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.data.local.entity.TutoringSessionEntity
import com.example.domain.ai.ReasoningEvaluation
import com.example.domain.ai.buildEvaluationPrompt
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.AssistanceType
import com.example.domain.model.ResponseClassification
import com.example.domain.model.SessionState
import com.example.domain.model.VerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorEvaluationRegressionTest {

    private fun sampleStep(
        index: Int = 0,
        title: String = "Convert Kilohms to Megohms",
        promptQuestion: String = "How do you convert 680 kΩ to MΩ?",
        expectedKeywords: String = "10^3, 10^6, divide, 0.68",
        expectedPrinciple: String = "Metric prefix scaling between kilo (10^3) and mega (10^6)",
        operationSummary: String = "Convert kΩ to base Ω and then to MΩ, or divide directly by 10^3",
        hintsUsedForStep: Int = 0,
        assistanceType: String = "NONE"
    ) = ProblemStepEntity(
        id = "step_$index",
        sessionId = "sess_eval",
        stepIndex = index,
        title = title,
        promptQuestion = promptQuestion,
        expectedKeywords = expectedKeywords,
        expectedPrinciple = expectedPrinciple,
        operationSummary = operationSummary,
        hintLevel1 = "Compare kilo and mega.",
        hintLevel2 = "kilo is 10^3, mega is 10^6.",
        hintLevel3 = "Ratio is 10^3.",
        hintLevel4 = "Divide 680 by 1000.",
        fullExplanation = "680 kΩ = 680 / 10^3 MΩ = 0.68 MΩ.",
        knowledgeComponentId = "kc_units",
        verificationStatus = VerificationStatus.VERIFIED.name,
        completed = false,
        completedIndependently = false,
        hintsUsedForStep = hintsUsedForStep,
        assistanceType = assistanceType
    )

    private fun sampleSession(
        hintsUsedCount: Int = 0,
        clarificationCount: Int = 0,
        state: String = SessionState.INDEPENDENT_CHECK.name
    ) = TutoringSessionEntity(
        id = "sess_eval",
        title = "Prefix Conversion",
        rawInputText = "Convert 680 kΩ to MΩ",
        confirmedProblemText = "Convert 680 kΩ to MΩ",
        givenSummary = "680 kΩ",
        requiredSummary = "Value in MΩ",
        missingInfoNotes = "",
        attachmentUri = null,
        attachmentFileName = null,
        attachmentMimeType = null,
        attachmentPageCount = 0,
        discipline = "Engineering",
        university = null,
        faculty = null,
        course = null,
        topic = "SI Prefixes",
        subtopic = "Resistance",
        activeKnowledgeComponentId = "kc_units",
        sessionState = state,
        pausedFromState = null,
        pausedStepIndex = null,
        currentStepIndex = 0,
        totalSteps = 1,
        extractionStatus = VerificationStatus.VERIFIED.name,
        aiCapabilityStatus = VerificationStatus.VERIFIED.name,
        independentCompleted = false,
        hintsUsedCount = hintsUsedCount,
        clarificationCount = clarificationCount
    )

    @Test
    fun evaluationPromptIncludesKeywordsOperationSummaryEquivalenceAndLatexRules() {
        val step = sampleStep()
        val prompt = buildEvaluationPrompt(
            step = step,
            studentResponse = "Divide 680 by 10^3 to get 0.68 MΩ.",
            problemText = "Convert 680 kΩ to MΩ.",
            matchedKnowledge = null,
            recentDialogue = listOf("STUDENT: Divide 680 by 10^3 because kilo is 10^3 below mega.")
        )

        assertTrue("Prompt must pass expectedKeywords", prompt.contains(step.expectedKeywords))
        assertTrue("Prompt must pass operationSummary", prompt.contains(step.operationSummary))
        assertTrue("Prompt must accept mathematically equivalent shortcuts", prompt.contains("EQUIVALENT METHODS & SHORTCUTS"))
        assertTrue("Prompt must include the 680 kΩ shortcut equivalence rule", prompt.contains("680"))
        assertTrue("Prompt must include separate diagnostic flags", prompt.contains("methodCorrect"))
        assertTrue("Prompt must include calculationCorrect diagnostic", prompt.contains("calculationCorrect"))
        assertTrue("Prompt must include unitCorrect diagnostic", prompt.contains("unitCorrect"))
        assertTrue("Prompt must include missingInformation diagnostic", prompt.contains("missingInformation"))
        assertTrue("Prompt must instruct not to repeat answered challenges", prompt.contains("DO NOT REPEAT CHALLENGES"))
        assertTrue("Prompt must restrict follow-up to one question", prompt.contains("ONE targeted Socratic follow-up question"))
        assertTrue("Prompt must include clean LaTeX delimiter guidance", prompt.contains("CLEAN LATEX DELIMITERS"))
    }

    @Test
    fun reconcileAllowsValidEquivalentShortcutWhenDiagnosticsAreClean() {
        val eval = ReasoningEvaluation(
            classification = ResponseClassification.CORRECT,
            feedbackText = "Valid shortcut! Dividing 680 by 10^3 directly yields 0.68 MΩ.",
            diagnosedMisconception = null,
            shouldAdvanceStep = true,
            verificationStatus = VerificationStatus.VERIFIED,
            isSampleGuidance = false,
            methodCorrect = true,
            calculationCorrect = true,
            unitCorrect = true,
            missingInformation = null
        )

        val decision = TutoringFlowSupport.reconcileEvaluationProgression(eval)
        assertEquals(ResponseClassification.CORRECT, decision.classification)
        assertTrue(decision.shouldAdvanceStep)
        assertNull(decision.reconciliationNote)
    }

    @Test
    fun reconcileHoldsStepOpenWhenMethodValidButFinalCalculationMissing() {
        val eval = ReasoningEvaluation(
            classification = ResponseClassification.CORRECT,
            feedbackText = "Your method of dividing by 10^3 is right. Now compute the value.",
            diagnosedMisconception = null,
            shouldAdvanceStep = true,
            verificationStatus = VerificationStatus.VERIFIED,
            isSampleGuidance = false,
            methodCorrect = true,
            calculationCorrect = null,
            unitCorrect = null,
            missingInformation = "final numerical result and unit"
        )

        val decision = TutoringFlowSupport.reconcileEvaluationProgression(eval)
        assertEquals(ResponseClassification.PARTIALLY_CORRECT, decision.classification)
        assertFalse(decision.shouldAdvanceStep)
        assertNotNull(decision.reconciliationNote)
    }

    @Test
    fun reconcileBlocksPrematureAdvanceForIncorrectPartialUnclearAndNoAttempt() {
        val blockedCases = listOf(
            ResponseClassification.INCORRECT,
            ResponseClassification.PARTIALLY_CORRECT,
            ResponseClassification.UNCLEAR,
            ResponseClassification.NO_MEANINGFUL_ATTEMPT
        )

        for (classification in blockedCases) {
            val eval = ReasoningEvaluation(
                classification = classification,
                feedbackText = "Review this step.",
                diagnosedMisconception = null,
                shouldAdvanceStep = true,
                verificationStatus = VerificationStatus.VERIFIED,
                isSampleGuidance = false
            )
            val decision = TutoringFlowSupport.reconcileEvaluationProgression(eval)
            assertFalse("Advance must be blocked for $classification", decision.shouldAdvanceStep)
            assertEquals(classification, decision.classification)
            assertNotNull("Expected reconciliation note for $classification", decision.reconciliationNote)
        }
    }

    @Test
    fun reconcileDowngradesCorrectWhenUnitOrCalculationFlagIsFalse() {
        val wrongUnit = ReasoningEvaluation(
            classification = ResponseClassification.CORRECT,
            feedbackText = "Great!",
            diagnosedMisconception = "Wrong unit prefix",
            shouldAdvanceStep = true,
            verificationStatus = VerificationStatus.VERIFIED,
            isSampleGuidance = false,
            methodCorrect = true,
            calculationCorrect = true,
            unitCorrect = false,
            missingInformation = null
        )
        val unitDecision = TutoringFlowSupport.reconcileEvaluationProgression(wrongUnit)
        assertEquals(ResponseClassification.PARTIALLY_CORRECT, unitDecision.classification)
        assertFalse(unitDecision.shouldAdvanceStep)
        assertTrue(unitDecision.reconciliationNote.orEmpty().contains("unit incorrect"))

        val wrongCalc = wrongUnit.copy(calculationCorrect = false, unitCorrect = true)
        val calcDecision = TutoringFlowSupport.reconcileEvaluationProgression(wrongCalc)
        assertEquals(ResponseClassification.PARTIALLY_CORRECT, calcDecision.classification)
        assertFalse(calcDecision.shouldAdvanceStep)
        assertTrue(calcDecision.reconciliationNote.orEmpty().contains("calculation incorrect"))
    }

    @Test
    fun stripsTrailingQuestionWhenAdvancingButPreservesAffirmation() {
        val raw = "Excellent! Dividing 680 by 10^3 directly yields 0.68 MΩ. Ready to try converting picofarads next?"
        val cleaned = TutoringFlowSupport.stripTrailingQuestionWhenAdvancing(raw)
        assertEquals("Excellent! Dividing 680 by 10^3 directly yields 0.68 MΩ.", cleaned)
        assertFalse(cleaned.contains("?"))
    }

    @Test
    fun assistanceTypeTrackingRejectsIndependenceForAnyScaffoldChannel() {
        // Pure independent
        val noneStep = sampleStep(hintsUsedForStep = 0, assistanceType = "NONE")
        assertTrue(TutoringFlowSupport.isSessionFullyIndependent(listOf(noneStep), sampleSession()))
        assertEquals(
            AssistanceType.NONE,
            TutoringFlowSupport.dominantSessionAssistanceType(listOf(noneStep), sampleSession())
        )

        // Multiple-choice scaffold must NOT count as independent
        val choiceStep = sampleStep(hintsUsedForStep = 0, assistanceType = AssistanceType.CHOICE_SCAFFOLD.name)
        assertFalse(TutoringFlowSupport.isSessionFullyIndependent(listOf(choiceStep), sampleSession()))
        assertEquals(
            AssistanceType.CHOICE_SCAFFOLD,
            TutoringFlowSupport.dominantSessionAssistanceType(listOf(choiceStep), sampleSession())
        )

        // Clarification requested must NOT count as independent even with 0 hints
        assertFalse(
            TutoringFlowSupport.isSessionFullyIndependent(
                listOf(noneStep),
                sampleSession(hintsUsedCount = 0, clarificationCount = 1)
            )
        )
        assertEquals(
            AssistanceType.CLARIFICATION,
            TutoringFlowSupport.dominantSessionAssistanceType(
                listOf(noneStep),
                sampleSession(hintsUsedCount = 0, clarificationCount = 1)
            )
        )

        // Hint used must NOT count as independent
        val hintStep = sampleStep(hintsUsedForStep = 2, assistanceType = AssistanceType.HINT.name)
        assertFalse(TutoringFlowSupport.isSessionFullyIndependent(listOf(hintStep), sampleSession(hintsUsedCount = 1)))
        assertEquals(
            AssistanceType.HINT,
            TutoringFlowSupport.dominantSessionAssistanceType(listOf(hintStep), sampleSession(hintsUsedCount = 1))
        )

        // Revealed step dominates lower assistance types
        val revealedStep = sampleStep(hintsUsedForStep = 5, assistanceType = AssistanceType.REVEALED.name)
        assertEquals(
            AssistanceType.REVEALED,
            TutoringFlowSupport.dominantSessionAssistanceType(
                listOf(choiceStep, hintStep, revealedStep),
                sampleSession(hintsUsedCount = 2, clarificationCount = 1)
            )
        )
    }

    @Test
    fun resolveAttemptAssistanceTypeCombinesSignalsMonotonically() {
        assertEquals(
            AssistanceType.CHOICE_SCAFFOLD,
            TutoringFlowSupport.resolveAttemptAssistanceType(
                hintsUsedForStep = 0,
                existingStepAssistance = AssistanceType.CLARIFICATION,
                usedChoiceScaffold = true
            )
        )
        assertEquals(
            AssistanceType.HINT,
            TutoringFlowSupport.resolveAttemptAssistanceType(
                hintsUsedForStep = 1,
                existingStepAssistance = AssistanceType.CHOICE_SCAFFOLD,
                usedChoiceScaffold = true
            )
        )
        assertEquals(
            AssistanceType.REVEALED,
            TutoringFlowSupport.resolveAttemptAssistanceType(
                hintsUsedForStep = 2,
                existingStepAssistance = AssistanceType.HINT,
                stepRevealed = true
            )
        )
        assertEquals(AssistanceType.NONE, AssistanceType.fromStored("UNKNOWN_VALUE"))
    }
}
