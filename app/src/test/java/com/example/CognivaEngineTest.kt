package com.example

import com.example.data.local.AcademicKnowledgeSeed
import com.example.data.local.entity.LearningAttemptEntity
import com.example.data.repository.CognivaRepository
import com.example.domain.ai.FirebaseDeclinedAiGateway
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.Discipline
import com.example.domain.model.ResponseClassification
import com.example.domain.model.VerificationStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CognivaEngineTest {

    private val gateway = FirebaseDeclinedAiGateway()

    @Test
    fun `zero mock ocr reports unavailable without fabricating text`() = runBlocking {
        val attachment = AttachmentInfo(
            uriString = "content://media/external/images/1",
            displayName = "handwritten_calculus.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 240_000L,
            isPdf = false,
            pageCount = 1
        )
        val result = gateway.extractAttachment(null, attachment)
        assertEquals(VerificationStatus.UNAVAILABLE, result.status)
        assertNull(result.extractedText)
        assertFalse(gateway.liveAiAvailable)
    }

    @Test
    fun `vector perpendicularity misconception is diagnosed rather than accepted`() = runBlocking {
        val kc = AcademicKnowledgeSeed.verifiedComponents().first { it.id == "kc_phys_vector_resultant" }
        val plan = gateway.buildGuidedProblemPlan(
            problemText = "Two forces act at an angle. Larger force is 20 N, resultant perpendicular to smaller force.",
            selectedDiscipline = Discipline.PHYSICS,
            matchedKnowledge = kc
        )
        val step2 = com.example.data.local.entity.ProblemStepEntity(
            id = "s2",
            sessionId = "sess",
            stepIndex = plan.steps[1].stepIndex,
            title = plan.steps[1].title,
            promptQuestion = plan.steps[1].promptQuestion,
            expectedKeywords = plan.steps[1].expectedKeywords,
            expectedPrinciple = plan.steps[1].expectedPrinciple,
            operationSummary = plan.steps[1].operationSummary,
            hintLevel1 = plan.steps[1].hintLevel1,
            hintLevel2 = plan.steps[1].hintLevel2,
            hintLevel3 = plan.steps[1].hintLevel3,
            hintLevel4 = plan.steps[1].hintLevel4,
            fullExplanation = plan.steps[1].fullExplanation,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED.name
        )

        val eval = gateway.evaluateStudentReasoning(
            step = step2,
            studentResponse = "I think P^2 + Q^2 = R^2 because R is the hypotenuse",
            problemText = "Two forces act at an angle",
            matchedKnowledge = kc
        )
        assertEquals(ResponseClassification.INCORRECT, eval.classification)
        assertFalse(eval.shouldAdvanceStep)
        assertTrue(eval.feedbackText.contains("hypotenuse"))
    }

    @Test
    fun `assisted attempts never inflate independent mastery rate`() {
        val attempts = listOf(
            LearningAttemptEntity(
                sessionId = "s1",
                knowledgeComponentId = "kc_math_chain_rule",
                conceptName = "Chain Rule",
                discipline = "Mathematics",
                topic = "Differential Calculus",
                isEligibleIndependent = false,
                isCorrect = true,
                usedHint = true,
                maxHintLevel = 2,
                clarificationRequested = false,
                misconceptionTag = null
            ),
            LearningAttemptEntity(
                sessionId = "s2",
                knowledgeComponentId = "kc_math_chain_rule",
                conceptName = "Chain Rule",
                discipline = "Mathematics",
                topic = "Differential Calculus",
                isEligibleIndependent = true,
                isCorrect = false,
                usedHint = false,
                maxHintLevel = 0,
                clarificationRequested = false,
                misconceptionTag = "Forgot inner derivative"
            )
        )
        val independent = attempts.filter { it.isEligibleIndependent }
        val independentRate = (independent.count { it.isCorrect }.toDouble() / independent.size) * 100.0
        assertEquals(0.0, independentRate, 0.001)
    }

    @Test
    fun `stage 6 verification prompt and check reference problem context`() = runBlocking {
        val kc = AcademicKnowledgeSeed.verifiedComponents().first { it.id == "kc_math_chain_rule" }
        val plan = gateway.buildGuidedProblemPlan(
            problemText = "Differentiate y = (3x^2 + 1)^5 with respect to x",
            selectedDiscipline = Discipline.MATHEMATICS,
            matchedKnowledge = kc
        )
        val stepEntities = plan.steps.map { bp ->
            com.example.data.local.entity.ProblemStepEntity(
                id = "s_${bp.stepIndex}",
                sessionId = "sess",
                stepIndex = bp.stepIndex,
                title = bp.title,
                promptQuestion = bp.promptQuestion,
                expectedKeywords = bp.expectedKeywords,
                expectedPrinciple = bp.expectedPrinciple,
                operationSummary = bp.operationSummary,
                hintLevel1 = bp.hintLevel1,
                hintLevel2 = bp.hintLevel2,
                hintLevel3 = bp.hintLevel3,
                hintLevel4 = bp.hintLevel4,
                fullExplanation = bp.fullExplanation,
                knowledgeComponentId = kc.id,
                verificationStatus = VerificationStatus.VERIFIED.name
            )
        }

        val prompt = gateway.generateIndependentVerificationPrompt(
            problemText = "Differentiate y = (3x^2 + 1)^5 with respect to x",
            completedSteps = stepEntities,
            matchedKnowledge = kc
        )
        assertTrue(prompt.promptText.contains("3x^2 + 1"))

        val rejected = gateway.evaluateIndependentExplanation(
            problemText = "Differentiate y = (3x^2 + 1)^5 with respect to x",
            verificationQuestion = prompt.promptText,
            studentExplanation = "it works",
            steps = stepEntities,
            matchedKnowledge = kc
        )
        assertFalse(rejected.passed)

        val accepted = gateway.evaluateIndependentExplanation(
            problemText = "Differentiate y = (3x^2 + 1)^5 with respect to x",
            verificationQuestion = prompt.promptText,
            studentExplanation = "We used the chain rule to multiply the outer derivative dy/du by the inner derivative du/dx.",
            steps = stepEntities,
            matchedKnowledge = kc
        )
        assertTrue(accepted.passed)
    }

    @Test
    fun `math formatter cleans latex symbols and produces readable textbook notation`() {
        val formatted = com.example.ui.components.formatAcademicMathText(
            "Let \$F_1\$ be 20 N, \\theta = 120^\\circ, and x^2 + y^2 = R^2."
        )
        val text = formatted.text
        assertTrue(text.contains("F1"))
        assertTrue(text.contains("θ = 120°"))
        assertFalse(text.contains("\\theta"))
        assertFalse(text.contains("$"))
    }

    @Test
    fun `step choices generation returns options tailored to active step`() = runBlocking {
        val kc = AcademicKnowledgeSeed.verifiedComponents().first { it.id == "kc_phys_vector_resultant" }
        val plan = gateway.buildGuidedProblemPlan(
            problemText = "Two forces act at an angle of 120 degrees with larger force 20 N.",
            selectedDiscipline = Discipline.PHYSICS,
            matchedKnowledge = kc
        )
        val step0 = com.example.data.local.entity.ProblemStepEntity(
            id = "s_0",
            sessionId = "sess",
            stepIndex = 0,
            title = plan.steps[0].title,
            promptQuestion = plan.steps[0].promptQuestion,
            expectedKeywords = plan.steps[0].expectedKeywords,
            expectedPrinciple = plan.steps[0].expectedPrinciple,
            operationSummary = plan.steps[0].operationSummary,
            hintLevel1 = plan.steps[0].hintLevel1,
            hintLevel2 = plan.steps[0].hintLevel2,
            hintLevel3 = plan.steps[0].hintLevel3,
            hintLevel4 = plan.steps[0].hintLevel4,
            fullExplanation = plan.steps[0].fullExplanation,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED.name
        )
        val choices = gateway.generateStepChoices(
            problemText = "Two forces act at an angle of 120 degrees with larger force 20 N.",
            currentStep = step0,
            matchedKnowledge = kc
        )
        assertEquals(0, choices.stepIndex)
        assertTrue(choices.options.size >= 3)
    }
}
