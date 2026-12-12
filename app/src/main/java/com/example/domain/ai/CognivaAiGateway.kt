package com.example.domain.ai

import android.content.Context
import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.Discipline
import com.example.domain.model.ResponseClassification
import com.example.domain.model.VerificationStatus

data class AttachmentExtractionResult(
    val extractedText: String?,
    val status: VerificationStatus,
    val message: String,
    val detectedMissingOrAmbiguous: String,
    val detectedDiscipline: Discipline? = null,
    val detectedStudentAttempt: String? = null
)

data class PlannedStepBlueprint(
    val stepIndex: Int,
    val title: String,
    val promptQuestion: String,
    val expectedKeywords: String,
    val expectedPrinciple: String,
    val operationSummary: String,
    val hintLevel1: String,
    val hintLevel2: String,
    val hintLevel3: String,
    val hintLevel4: String,
    val fullExplanation: String,
    val knowledgeComponentId: String?,
    val verificationStatus: VerificationStatus
)

data class GuidedProblemPlan(
    val title: String,
    val detectedDiscipline: Discipline,
    val detectedTopic: String,
    val detectedSubtopic: String,
    val givenSummary: String,
    val requiredSummary: String,
    val missingInfoNotes: String,
    val primaryKnowledgeComponentId: String?,
    val steps: List<PlannedStepBlueprint>,
    val aiStatus: VerificationStatus,
    val isIllustrativeGuidance: Boolean,
    val capabilityNotice: String,
    val isCheckWorkMode: Boolean = false,
    val preCompletedStepCount: Int = 0,
    val workDiagnosticSummary: String? = null,
    val diagnosedMisconception: String? = null
)

data class SimilarProblemResult(
    val success: Boolean,
    val problemText: String = "",
    val discipline: Discipline = Discipline.MATHEMATICS,
    val targetConceptName: String = "",
    val focusNote: String = "",
    val status: VerificationStatus = VerificationStatus.UNAVAILABLE,
    val errorMessage: String? = null
)

data class ReasoningEvaluation(
    val classification: ResponseClassification,
    val feedbackText: String,
    val diagnosedMisconception: String?,
    val shouldAdvanceStep: Boolean,
    val verificationStatus: VerificationStatus,
    val isSampleGuidance: Boolean
)

data class ClarificationResponse(
    val explanationText: String,
    val comprehensionQuestion: String,
    val knowledgeComponentId: String?,
    val sourceReference: String?,
    val verificationStatus: VerificationStatus,
    val isSampleGuidance: Boolean
)

data class ClarificationEvaluation(
    val passed: Boolean,
    val feedbackText: String,
    val verificationStatus: VerificationStatus,
    val isSampleGuidance: Boolean
)

data class IndependentPromptResult(
    val promptText: String,
    val verificationStatus: VerificationStatus,
    val isSampleGuidance: Boolean
)

data class IndependentCheckEvaluation(
    val passed: Boolean,
    val feedbackText: String,
    val verificationStatus: VerificationStatus,
    val isSampleGuidance: Boolean
)

data class StepChoiceOption(
    val id: String,
    val label: String
)

data class StepChoicesResult(
    val stepIndex: Int,
    val promptCaption: String,
    val options: List<StepChoiceOption>,
    val verificationStatus: VerificationStatus,
    val isSampleGuidance: Boolean
)

data class SynthesizedKnowledgeResult(
    val success: Boolean,
    val status: VerificationStatus,
    val errorMessage: String? = null,
    val discipline: Discipline = Discipline.MATHEMATICS,
    val topic: String = "",
    val subtopic: String = "",
    val conceptName: String = "",
    val definition: String = "",
    val conceptualExplanation: String = "",
    val prerequisites: String = "",
    val formula: String = "",
    val symbolDefinitions: String = "",
    val applicableConditions: String = "",
    val problemSolvingTechniques: String = "",
    val workedExample: String = "",
    val commonMisconceptions: String = "",
    val keywords: String = "",
    val socraticQuestion: String = "",
    val comprehensionQuestion: String = "",
    val comprehensionKeyConcept: String = ""
)

enum class DrillType(val label: String) {
    SPOT_THE_ERROR("Spot the Error"),
    ACTIVE_RECALL("Active Recall"),
    CONCEPT_CONDITION("Conditions & Edge Cases")
}

data class DrillOption(
    val id: String,
    val label: String,
    val isCorrect: Boolean,
    val explanation: String = ""
)

data class DrillQuestion(
    val id: String = "",
    val success: Boolean = true,
    val drillType: DrillType = DrillType.ACTIVE_RECALL,
    val discipline: Discipline = Discipline.MATHEMATICS,
    val conceptName: String = "",
    val knowledgeComponentId: String? = null,
    val targetedMisconception: String? = null,
    val title: String = "",
    val scenarioSnippet: String = "",
    val questionPrompt: String = "",
    val options: List<DrillOption> = emptyList(),
    val correctOptionId: String? = null,
    val expectedExplanationKeywords: String = "",
    val underlyingPrinciple: String = "",
    val fullExplanation: String = "",
    val verificationStatus: VerificationStatus = VerificationStatus.UNAVAILABLE,
    val errorMessage: String? = null
)

data class DrillEvaluationResult(
    val isCorrect: Boolean,
    val feedbackText: String,
    val diagnosedMisconception: String?,
    val underlyingPrinciple: String,
    val verificationStatus: VerificationStatus,
    val isSampleGuidance: Boolean = false
)

/**
 * Governed gateway for all AI-backed capabilities in Cogniva AI.
 */
interface CognivaAiGateway {
    val liveAiAvailable: Boolean
    val capabilityStatus: VerificationStatus
    val capabilityNotice: String

    suspend fun extractAttachment(context: Context?, attachment: AttachmentInfo): AttachmentExtractionResult

    suspend fun buildGuidedProblemPlan(
        problemText: String,
        selectedDiscipline: Discipline?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): GuidedProblemPlan

    suspend fun buildCheckWorkPlan(
        problemText: String,
        studentAttemptText: String,
        selectedDiscipline: Discipline?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): GuidedProblemPlan

    suspend fun generateSimilarPracticeProblem(
        previousProblemText: String,
        discipline: Discipline,
        conceptName: String,
        steps: List<ProblemStepEntity>,
        increaseChallenge: Boolean = false
    ): SimilarProblemResult

    suspend fun generateDrillQuestion(
        drillType: DrillType,
        targetMisconception: String?,
        matchedKnowledge: KnowledgeComponentEntity?,
        discipline: Discipline,
        recentMistakes: List<String> = emptyList()
    ): DrillQuestion

    suspend fun evaluateDrillAnswer(
        drill: DrillQuestion,
        studentResponse: String,
        selectedOptionId: String?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): DrillEvaluationResult

    suspend fun evaluateStudentReasoning(
        step: ProblemStepEntity,
        studentResponse: String,
        problemText: String,
        matchedKnowledge: KnowledgeComponentEntity?,
        recentDialogue: List<String> = emptyList()
    ): ReasoningEvaluation

    suspend fun generateClarification(
        studentQuestion: String,
        currentStep: ProblemStepEntity,
        matchedKnowledge: KnowledgeComponentEntity?
    ): ClarificationResponse

    suspend fun evaluateClarificationCheck(
        studentQuestion: String,
        explanationGiven: String,
        comprehensionQuestion: String,
        studentAnswer: String,
        pausedStep: ProblemStepEntity?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): ClarificationEvaluation

    suspend fun generateIndependentVerificationPrompt(
        problemText: String,
        completedSteps: List<ProblemStepEntity>,
        matchedKnowledge: KnowledgeComponentEntity?
    ): IndependentPromptResult

    suspend fun evaluateIndependentExplanation(
        problemText: String,
        verificationQuestion: String,
        studentExplanation: String,
        steps: List<ProblemStepEntity>,
        matchedKnowledge: KnowledgeComponentEntity?
    ): IndependentCheckEvaluation

    suspend fun generateStepChoices(
        problemText: String,
        currentStep: ProblemStepEntity,
        matchedKnowledge: KnowledgeComponentEntity?,
        recentDialogue: List<String> = emptyList()
    ): StepChoicesResult

    suspend fun extractKnowledgeFromSession(
        problemText: String,
        discipline: Discipline,
        topic: String,
        steps: List<ProblemStepEntity>
    ): SynthesizedKnowledgeResult

    suspend fun extractKnowledgeFromNotes(
        context: Context?,
        noteText: String,
        imageUriString: String?,
        selectedDiscipline: Discipline?,
        sourceLabel: String
    ): SynthesizedKnowledgeResult

    suspend fun generateCourseCurriculum(
        sourceText: String,
        attachmentInfo: AttachmentInfo? = null,
        targetSizeLevel: Int = 1,
        refinementInstructions: String? = null,
        selectedDiscipline: Discipline? = null
    ): CourseOutlinePlan

    suspend fun generateCourseSkillLesson(
        courseTitle: String,
        unitTitle: String,
        skillName: String,
        skillDescription: String,
        formulaSnippet: String?,
        discipline: Discipline,
        sourceContext: String
    ): Result<CourseSkillLesson>

    suspend fun generateUnitFlashcards(
        courseTitle: String,
        unitNumber: Int,
        unitTitle: String,
        skills: List<CourseCurriculumSkill>,
        discipline: Discipline,
        sourceContext: String
    ): Result<List<CourseFlashcard>>
}

enum class FlashcardRecallStatus {
    UNREVIEWED,
    NEEDS_REVIEW,
    MASTERED
}

data class CourseFlashcard(
    val id: String,
    val skillName: String,
    val cardType: String,
    val frontPrompt: String,
    val hint: String = "",
    val backAnswer: String,
    val formulaNote: String? = null,
    val recallStatus: FlashcardRecallStatus = FlashcardRecallStatus.UNREVIEWED
)

data class WorkedSolutionStep(
    val stepNumber: Int,
    val title: String,
    val explanation: String = "",
    val equationsLatex: List<String> = emptyList()
)

data class CourseSkillLesson(
    val summaryOverview: String,
    val coreExplanation: String,
    val keyFormulasAndUnits: String,
    val applicableConditions: String,
    val workedExampleProblem: String,
    val workedExampleSolution: String,
    val commonPitfalls: String,
    val quickCheckQuestion: String,
    val quickCheckChoices: List<String>,
    val correctChoiceIndex: Int,
    val quickCheckExplanation: String,
    val estimatedReadMinutes: Int = 4,
    val generatedAt: Long = System.currentTimeMillis(),
    val workedExampleSteps: List<WorkedSolutionStep> = emptyList(),
    val workedExampleFinalAnswer: String? = null,
    val workedExampleConclusion: String? = null
)

data class CourseCurriculumSkill(
    val id: String,
    val name: String,
    val description: String = "",
    val formulaSnippet: String? = null,
    val isSelected: Boolean = true,
    val lesson: CourseSkillLesson? = null
)

data class CourseCurriculumUnit(
    val id: String,
    val unitNumber: Int,
    val title: String,
    val skills: List<CourseCurriculumSkill>,
    val flashcards: List<CourseFlashcard> = emptyList()
)

data class CourseOutlinePlan(
    val courseTitle: String,
    val detectedDiscipline: Discipline,
    val totalUnits: Int,
    val totalSkills: Int,
    val units: List<CourseCurriculumUnit>,
    val aiStatus: VerificationStatus,
    val isIllustrativeGuidance: Boolean = false,
    val errorMessage: String? = null
)

data class CognivaCourse(
    val id: String,
    val courseTitle: String,
    val discipline: Discipline,
    val sourceText: String,
    val units: List<CourseCurriculumUnit>,
    val masteredSkillIds: Set<String> = emptySet(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val catalogCourseId: String? = null,
    val enrolledCurriculumVersionId: String? = null
) {
    val totalSkills: Int get() = units.sumOf { unit -> unit.skills.count { it.isSelected } }
    val masteredSkillsCount: Int get() = units.sumOf { unit -> unit.skills.count { it.isSelected && it.id in masteredSkillIds } }
    val progressFraction: Float get() = if (totalSkills > 0) (masteredSkillsCount.toFloat() / totalSkills).coerceIn(0f, 1f) else 0f
}
