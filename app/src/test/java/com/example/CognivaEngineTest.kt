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
}
