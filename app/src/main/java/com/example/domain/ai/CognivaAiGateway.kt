package com.example.domain.ai

import android.content.Context
import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.Discipline
import com.example.domain.model.PracticeQuizQuestion
import com.example.domain.model.PracticeQuizQuestionResult
import com.example.domain.model.QuizConfiguration
import com.example.domain.model.QuizDifficultyLevel
import com.example.domain.model.QuizEvaluationResult
import com.example.domain.model.QuizQuestionAnswer
import com.example.domain.model.QuizQuestionFormat
import com.example.domain.model.QuizScopeContext
import com.example.domain.model.ResponseClassification
import com.example.domain.model.VerificationStatus
import kotlinx.coroutines.flow.Flow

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
    val verificationStatus: VerificationStatus,
    val stepRole: String = "",
    val objective: String = "",
    val validityRationale: String = "",
    val prerequisiteStepIndices: String = "",
    val requiredOutputSummary: String = "",
    val keyFormulaLatex: String = ""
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
    val isSampleGuidance: Boolean,
    val methodCorrect: Boolean? = null,
    val calculationCorrect: Boolean? = null,
    val unitCorrect: Boolean? = null,
    val missingInformation: String? = null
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

data class StepDisputeResult(
    val errorFound: Boolean,
    val verdictTitle: String,
    val explanationText: String,
    val correctedExplanation: String = "",
    val correctedFormulaLatex: String = "",
    val correctedOutputSummary: String = "",
    val verificationStatus: VerificationStatus,
    val errorMessage: String? = null
)

data class RegeneratedStepResult(
    val success: Boolean,
    val fullExplanation: String = "",
    val validityRationale: String = "",
    val keyFormulaLatex: String = "",
    val requiredOutputSummary: String = "",
    val verificationStatus: VerificationStatus,
    val errorMessage: String? = null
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

    suspend fun generatePracticeQuizQuestion(
        scope: QuizScopeContext,
        config: QuizConfiguration,
        questionIndex: Int,
        format: QuizQuestionFormat,
        difficulty: QuizDifficultyLevel,
        previousPrompts: List<String> = emptyList(),
        recentMistakes: List<String> = emptyList()
    ): PracticeQuizQuestionResult

    suspend fun evaluatePracticeQuizAnswer(
        question: PracticeQuizQuestion,
        answer: QuizQuestionAnswer,
        scope: QuizScopeContext
    ): QuizEvaluationResult

    suspend fun evaluateStudentReasoning(
        step: ProblemStepEntity,
        studentResponse: String,
        problemText: String,
        matchedKnowledge: KnowledgeComponentEntity?,
        recentDialogue: List<String> = emptyList(),
        unsatisfiedPrerequisites: List<ProblemStepEntity> = emptyList()
    ): ReasoningEvaluation

    suspend fun generateClarification(
        studentQuestion: String,
        currentStep: ProblemStepEntity,
        matchedKnowledge: KnowledgeComponentEntity?
    ): ClarificationResponse

    suspend fun disputeOrCheckStep(
        problemText: String,
        step: ProblemStepEntity,
        priorSteps: List<ProblemStepEntity>,
        studentConcern: String,
        matchedKnowledge: KnowledgeComponentEntity?
    ): StepDisputeResult

    suspend fun regenerateStep(
        problemText: String,
        step: ProblemStepEntity,
        priorSteps: List<ProblemStepEntity>,
        matchedKnowledge: KnowledgeComponentEntity?
    ): RegeneratedStepResult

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
        context: Context? = null,
        sourceText: String,
        attachmentInfo: AttachmentInfo? = null,
        depth: CurriculumDepth = CurriculumDepth.BALANCED,
        unitScope: CourseUnitScope = CourseUnitScope.AUTO,
        refinementInstructions: String? = null,
        selectedDiscipline: Discipline? = null,
        currentOutlineContext: String? = null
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

    fun streamLessonChatReply(
        courseTitle: String,
        unitTitle: String,
        skillName: String,
        discipline: Discipline,
        lesson: CourseSkillLesson,
        history: List<LessonChatMessage>,
        userMessage: String
    ): Flow<String>
}

data class LessonChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val role: String, // "user" or "model"
    val text: String,
    val isStreaming: Boolean = false,
    val isError: Boolean = false
)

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

enum class LessonSectionRole {
    CONCEPT,
    REFERENCE,
    CONDITIONS,
    COMPARISON,
    PROCESS,
    TRAPS,
    TAKEAWAYS;

    companion object {
        fun fromRaw(raw: String): LessonSectionRole =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: CONCEPT
    }
}

data class DynamicLessonSection(
    val title: String,
    val role: LessonSectionRole,
    val body: String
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
    val workedExampleConclusion: String? = null,
    val whyItMatters: String = "",
    val prerequisites: List<String> = emptyList(),
    val sections: List<DynamicLessonSection> = emptyList(),
    val exampleLabel: String = "",
    val quickTakeaways: List<String> = emptyList()
) {
    /**
     * Returns the AI-generated dynamic sections when present; for legacy cached lessons stored
     * before dynamic sections were introduced, maps only non-blank legacy fields without
     * fabricating missing sections.
     */
    fun resolvedSections(): List<DynamicLessonSection> {
        if (sections.isNotEmpty()) return sections
        return buildList {
            if (coreExplanation.isNotBlank()) {
                add(DynamicLessonSection("Concept & Intuition", LessonSectionRole.CONCEPT, coreExplanation))
            }
            if (keyFormulasAndUnits.isNotBlank()) {
                add(DynamicLessonSection("Key Equations & Units", LessonSectionRole.REFERENCE, keyFormulasAndUnits))
            }
            if (applicableConditions.isNotBlank()) {
                add(DynamicLessonSection("When It Applies & Assumptions", LessonSectionRole.CONDITIONS, applicableConditions))
            }
            if (commonPitfalls.isNotBlank()) {
                add(DynamicLessonSection("Common Mistakes & Exam Traps", LessonSectionRole.TRAPS, commonPitfalls))
            }
        }
    }
}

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

enum class CurriculumDepth(
    val label: String,
    val shortHint: String,
    val promptGuideline: String
) {
    OVERVIEW(
        label = "Overview",
        shortHint = "1–2 skills/unit",
        promptGuideline = "Depth: OVERVIEW — generate 1 to 2 crisp, high-yield actionable skills per unit (concise exam-prep focus). NEVER drop or shorten topics from an uploaded/pasted outline."
    ),
    BALANCED(
        label = "Balanced",
        shortHint = "2–3 skills/unit",
        promptGuideline = "Depth: BALANCED — generate 2 to 3 well-scoped actionable skills per unit (standard university mastery depth). NEVER drop or shorten topics from an uploaded/pasted outline."
    ),
    DEEP_DIVE(
        label = "Deep Dive",
        shortHint = "3–5 skills/unit",
        promptGuideline = "Depth: DEEP DIVE — generate 3 to 5 thorough actionable skills per unit covering derivations, proofs, edge cases, and applications. NEVER drop or shorten topics from an uploaded/pasted outline."
    );

    val stopIndex: Int get() = ordinal

    companion object {
        fun fromIndex(index: Int): CurriculumDepth =
            entries[index.coerceIn(0, entries.lastIndex)]
    }
}

enum class CourseUnitScope(
    val label: String,
    val shortHint: String,
    val promptGuideline: String
) {
    AUTO(
        label = "Auto",
        shortHint = "Natural fit",
        promptGuideline = "Scope: AUTO — derive the natural university-level sequence of units warranted by the subject (no arbitrary 3-unit or 4-unit cap)."
    ),
    COMPACT(
        label = "Compact",
        shortHint = "3–4 units",
        promptGuideline = "Scope: COMPACT — when NO explicit syllabus/outline is provided, organize the subject into 3 to 4 essential high-yield units. NEVER drop topics if an explicit syllabus/outline is supplied."
    ),
    STANDARD(
        label = "Standard",
        shortHint = "5–6 units",
        promptGuideline = "Scope: STANDARD — when NO explicit syllabus/outline is provided, organize the subject into 5 to 6 well-paced university units. NEVER drop topics if an explicit syllabus/outline is supplied."
    ),
    FULL_COURSE(
        label = "Full Course",
        shortHint = "7–9 units",
        promptGuideline = "Scope: FULL COURSE — when NO explicit syllabus/outline is provided, organize the subject into 7 to 9 comprehensive semester-length units. NEVER drop topics if an explicit syllabus/outline is supplied."
    );

    val stopIndex: Int get() = ordinal

    companion object {
        fun fromIndex(index: Int): CourseUnitScope =
            entries[index.coerceIn(0, entries.lastIndex)]
    }
}

enum class CurriculumCoverageMode(val label: String) {
    PRESERVED_OUTLINE("Full outline preserved"),
    AUTO_SCOPED("Auto-scoped syllabus")
}

data class CourseOutlinePlan(
    val courseTitle: String,
    val detectedDiscipline: Discipline,
    val totalUnits: Int,
    val totalSkills: Int,
    val units: List<CourseCurriculumUnit>,
    val aiStatus: VerificationStatus,
    val isIllustrativeGuidance: Boolean = false,
    val errorMessage: String? = null,
    val coverageMode: CurriculumCoverageMode = CurriculumCoverageMode.AUTO_SCOPED,
    val detectedTopicCount: Int = totalUnits,
    val depth: CurriculumDepth = CurriculumDepth.BALANCED,
    val unitScope: CourseUnitScope = CourseUnitScope.AUTO,
    val sourceNotes: List<String> = emptyList()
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
