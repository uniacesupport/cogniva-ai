package com.example

import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.LearningAttemptEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.domain.ai.DrillType
import com.example.domain.ai.FirebaseDeclinedAiGateway
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.Discipline
import com.example.domain.model.ResponseClassification
import com.example.domain.model.VerificationStatus
import com.example.ui.components.PhotoCropMath
import com.example.ui.components.formatAcademicMathText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CognivaEngineTest {

    private val gateway = FirebaseDeclinedAiGateway()

    private fun sampleVectorKc(): KnowledgeComponentEntity = KnowledgeComponentEntity(
        id = "kc_phys_vector_resultant",
        university = null,
        faculty = "Physical Sciences",
        department = "Physics",
        academicLevel = "University Year 1",
        course = "Classical Mechanics",
        discipline = Discipline.PHYSICS.label,
        topic = "Statics & Vectors",
        subtopic = "Vector Addition & Resultant Geometry",
        conceptName = "Resultant Vector & Perpendicularity",
        definition = "When the resultant R of two forces P and Q is perpendicular to the smaller force P, P + Q cos(theta) = 0 and R = Q sin(theta).",
        conceptualExplanation = "Resolve forces along and perpendicular to the smaller force P.",
        prerequisites = "Right-triangle trigonometry and vector components",
        scientificPrinciples = "Vector superposition and orthogonality",
        formula = "P + Q cos(theta) = 0; R^2 = Q^2 - P^2",
        symbolDefinitions = "P: smaller force; Q: larger force; R: resultant; theta: angle between P and Q",
        applicableConditions = "Resultant R is perpendicular to P",
        derivation = "Project onto P: P + Q cos(theta) = 0.",
        problemSolvingTechniques = "Draw vector triangle; identify the right angle between P and R.",
        workedExample = "If Q = 20 N and theta = 120 deg, P = -20 cos(120) = 10 N.",
        commonMisconceptions = "Assuming P^2 + Q^2 = R^2 by treating R as the hypotenuse instead of recognizing the angle between P and R is 90 degrees.",
        typicalErrors = "Treating Q as perpendicular to P instead of R perpendicular to P.",
        socraticQuestions = "Which two vectors form the 90-degree angle?",
        comprehensionCheckQuestion = "In the vector triangle with R perpendicular to P, which force is the hypotenuse?",
        comprehensionCheckKeyConcept = "Q is the hypotenuse when R is perpendicular to P.",
        relatedComponentIds = "",
        sourceReference = "Test Fixture",
        provenanceType = "SESSION_DISTILLED",
        verificationStatus = VerificationStatus.VERIFIED.name,
        version = "1.0",
        keywords = "force,resultant,perpendicular,vector,angle"
    )

    private fun sampleChainRuleKc(): KnowledgeComponentEntity = KnowledgeComponentEntity(
        id = "kc_math_chain_rule",
        university = null,
        faculty = "Mathematical Sciences",
        department = "Mathematics",
        academicLevel = "University Year 1",
        course = "Calculus I",
        discipline = Discipline.MATHEMATICS.label,
        topic = "Differential Calculus",
        subtopic = "Composite Derivatives",
        conceptName = "Chain Rule Differentiation",
        definition = "The derivative of a composite function f(g(x)) equals f'(g(x)) * g'(x).",
        conceptualExplanation = "Differentiate the outer function evaluated at the inner function, then multiply by the derivative of the inner function.",
        prerequisites = "Basic power rule and function composition",
        scientificPrinciples = "Composition rate of change",
        formula = "d/dx [f(g(x))] = f'(g(x)) * g'(x)",
        symbolDefinitions = "u = g(x); y = f(u)",
        applicableConditions = "f differentiable at g(x) and g differentiable at x",
        derivation = "dy/dx = (dy/du)(du/dx)",
        problemSolvingTechniques = "Identify inner u = g(x) first, then apply dy/du * du/dx.",
        workedExample = "d/dx (3x^2 + 1)^5 = 5(3x^2 + 1)^4 * 6x.",
        commonMisconceptions = "Differentiating only the outer function while forgetting to multiply by the inner derivative g'(x).",
        typicalErrors = "Leaving out du/dx factor.",
        socraticQuestions = "What is the inner function u?",
        comprehensionCheckQuestion = "Why must we multiply by du/dx in the chain rule?",
        comprehensionCheckKeyConcept = "Rate of change scales by the inner function's derivative.",
        relatedComponentIds = "",
        sourceReference = "Test Fixture",
        provenanceType = "SESSION_DISTILLED",
        verificationStatus = VerificationStatus.VERIFIED.name,
        version = "1.0",
        keywords = "chain rule,derivative,composite,differentiate"
    )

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
    fun `zero mock knowledge extraction reports unavailable without fabricating entries`() = runBlocking {
        val noteResult = gateway.extractKnowledgeFromNotes(
            context = null,
            noteText = "Newton's second law states net force equals mass times acceleration.",
            imageUriString = null,
            selectedDiscipline = Discipline.PHYSICS,
            sourceLabel = "Physics Notes"
        )
        assertFalse(noteResult.success)
        assertEquals(VerificationStatus.UNAVAILABLE, noteResult.status)
        assertTrue(noteResult.errorMessage?.isNotBlank() == true)

        val sessionResult = gateway.extractKnowledgeFromSession(
            problemText = "Differentiate y = (3x^2 + 1)^5",
            discipline = Discipline.MATHEMATICS,
            topic = "Differential Calculus",
            steps = emptyList()
        )
        assertFalse(sessionResult.success)
        assertEquals(VerificationStatus.UNAVAILABLE, sessionResult.status)
    }

    @Test
    fun `vector perpendicularity misconception is diagnosed rather than accepted`() = runBlocking {
        val kc = sampleVectorKc()
        val plan = gateway.buildGuidedProblemPlan(
            problemText = "Two forces act at an angle. Larger force is 20 N, resultant perpendicular to smaller force.",
            selectedDiscipline = Discipline.PHYSICS,
            matchedKnowledge = kc
        )
        val step2 = ProblemStepEntity(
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
    fun `stage 6 verification answers clarification questions without passing`() = runBlocking {
        val kc = sampleChainRuleKc()
        val plan = gateway.buildGuidedProblemPlan(
            problemText = "Differentiate y = (3x^2 + 1)^5 with respect to x",
            selectedDiscipline = Discipline.MATHEMATICS,
            matchedKnowledge = kc
        )
        val stepEntities = plan.steps.map { bp ->
            ProblemStepEntity(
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

        val clarification = gateway.evaluateIndependentExplanation(
            problemText = "Differentiate y = (3x^2 + 1)^5 with respect to x",
            verificationQuestion = prompt.promptText,
            studentExplanation = "Explain clearly",
            steps = stepEntities,
            matchedKnowledge = kc
        )
        assertFalse(clarification.passed)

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
        val formatted = formatAcademicMathText(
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
        val kc = sampleVectorKc()
        val plan = gateway.buildGuidedProblemPlan(
            problemText = "Two forces act at an angle of 120 degrees with larger force 20 N.",
            selectedDiscipline = Discipline.PHYSICS,
            matchedKnowledge = kc
        )
        val step0 = ProblemStepEntity(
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

    @Test
    fun `photo crop math enforces bounds and scales visible rectangle cleanly`() {
        val moved = PhotoCropMath.adjustNormalizedCrop(
            left = 0.2f,
            top = 0.2f,
            right = 0.8f,
            bottom = 0.7f,
            dxFrac = 0.5f,
            dyFrac = -0.5f,
            modeIndex = 1
        )
        assertEquals(0.4f, moved[0], 0.001f)
        assertEquals(1.0f, moved[2], 0.001f)
        assertEquals(0.0f, moved[1], 0.001f)
        assertEquals(0.5f, moved[3], 0.001f)

        val shrunk = PhotoCropMath.adjustNormalizedCrop(
            left = 0.2f,
            top = 0.2f,
            right = 0.5f,
            bottom = 0.5f,
            dxFrac = 0.9f,
            dyFrac = 0.9f,
            modeIndex = 2
        )
        assertTrue(shrunk[2] - shrunk[0] >= PhotoCropMath.MIN_CROP_FRACTION - 0.0001f)
        assertTrue(shrunk[3] - shrunk[1] >= PhotoCropMath.MIN_CROP_FRACTION - 0.0001f)

        val unzoomed = PhotoCropMath.computeVisibleCropRect(
            imageWidth = 1000,
            imageHeight = 1000,
            normLeft = 0.1f,
            normTop = 0.2f,
            normRight = 0.9f,
            normBottom = 0.8f,
            zoomScale = 1.0f
        )
        val zoomed = PhotoCropMath.computeVisibleCropRect(
            imageWidth = 1000,
            imageHeight = 1000,
            normLeft = 0.1f,
            normTop = 0.2f,
            normRight = 0.9f,
            normBottom = 0.8f,
            zoomScale = 2.0f
        )
        assertEquals(800, unzoomed.width())
        assertEquals(600, unzoomed.height())
        assertEquals(400, zoomed.width())
        assertEquals(300, zoomed.height())
    }

    @Test
    fun `check my work detects known misconceptions locally without fabricating ai grading`() = runBlocking {
        val vectorKc = sampleVectorKc()
        val vectorCheck = gateway.buildCheckWorkPlan(
            problemText = "Two forces act at an angle. Larger force is 20 N, resultant perpendicular to smaller force.",
            studentAttemptText = "I used P^2 + Q^2 = R^2 because R is the resultant",
            selectedDiscipline = Discipline.PHYSICS,
            matchedKnowledge = vectorKc
        )
        assertTrue(vectorCheck.isCheckWorkMode)
        assertEquals(0, vectorCheck.preCompletedStepCount)
        assertTrue(vectorCheck.diagnosedMisconception?.isNotBlank() == true)
        assertTrue(vectorCheck.workDiagnosticSummary?.contains("hypotenuse") == true)

        val chainKc = sampleChainRuleKc()
        val neutralCheck = gateway.buildCheckWorkPlan(
            problemText = "Differentiate y = (3x^2 + 1)^5",
            studentAttemptText = "u = 3x^2 + 1",
            selectedDiscipline = Discipline.MATHEMATICS,
            matchedKnowledge = chainKc
        )
        assertTrue(neutralCheck.isCheckWorkMode)
        assertEquals(0, neutralCheck.preCompletedStepCount)
        assertNull(neutralCheck.diagnosedMisconception)
        assertTrue(neutralCheck.workDiagnosticSummary?.contains("requires live Gemini AI") == true)
    }

    @Test
    fun `zero mock similar problem generation reports unavailable without fabricating problems`() = runBlocking {
        val result = gateway.generateSimilarPracticeProblem(
            previousProblemText = "Differentiate y = (3x^2 + 1)^5",
            discipline = Discipline.MATHEMATICS,
            conceptName = "Chain Rule Differentiation",
            steps = emptyList(),
            increaseChallenge = true
        )
        assertFalse(result.success)
        assertEquals(VerificationStatus.UNAVAILABLE, result.status)
        assertTrue(result.problemText.isBlank())
        assertTrue(result.errorMessage?.isNotBlank() == true)
    }

    @Test
    fun `zero mock active recall drills report unavailable without fabricating fake questions`() = runBlocking {
        val result = gateway.generateDrillQuestion(
            drillType = DrillType.SPOT_THE_ERROR,
            targetMisconception = "Treating resultant as hypotenuse",
            matchedKnowledge = sampleVectorKc(),
            discipline = Discipline.PHYSICS
        )
        assertFalse(result.success)
        assertEquals(VerificationStatus.UNAVAILABLE, result.verificationStatus)
        assertTrue(result.errorMessage?.contains("prohibited") == true || result.errorMessage?.contains("requires live Gemini AI") == true)
        assertTrue(result.options.isEmpty())

        val eval = gateway.evaluateDrillAnswer(
            drill = result,
            studentResponse = "Line 2 is wrong",
            selectedOptionId = null,
            matchedKnowledge = sampleVectorKc()
        )
        assertFalse(eval.isCorrect)
        assertEquals(VerificationStatus.UNAVAILABLE, eval.verificationStatus)
        assertTrue(eval.feedbackText.contains("never simulated or fabricated"))
    }
}
