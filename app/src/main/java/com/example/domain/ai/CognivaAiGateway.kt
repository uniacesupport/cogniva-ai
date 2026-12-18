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

enum class ScratchWorkVerdict(val label: String) {
    CORRECT("Looks Correct"),
    PARTIAL("Partially Correct"),
    ERROR_FOUND("Error Found"),
    ILLEGIBLE("Could Not Read Photo")
}

data class ScratchWorkCheckResult(
    val success: Boolean,
    val verdict: ScratchWorkVerdict = ScratchWorkVerdict.ILLEGIBLE,
    val transcribedWork: String = "",
    val firstErrorStep: String = "",
    val diagnosis: String = "",
    val hintToFix: String = "",
    val errorCategory: String = "",
    val verificationStatus: VerificationStatus = VerificationStatus.UNAVAILABLE,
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

    suspend fun generateLessonExample(
        courseTitle: String,
        unitTitle: String,
        skillName: String,
        skillDescription: String,
        discipline: Discipline,
        lessonSummary: String,
        intent: ExampleGenerationIntent,
        existingExamples: List<LessonExample> = emptyList(),
        recentMisconceptions: List<String> = emptyList(),
        failedCheckpointPrompts: List<String> = emptyList()
    ): Result<LessonExample>

    suspend fun evaluateLessonPracticeAnswer(
        courseTitle: String,
        skillName: String,
        discipline: Discipline,
        question: LessonPracticeQuestion,
        studentAnswer: String
    ): LessonPracticeEvaluation

    fun streamLessonChatReply(
        courseTitle: String,
        unitTitle: String,
        skillName: String,
        discipline: Discipline,
        lesson: CourseSkillLesson,
        history: List<LessonChatMessage>,
        userMessage: String,
        activeMisconceptions: List<String> = emptyList()
    ): Flow<String>

    suspend fun gradeScratchWorkPhoto(
        context: Context?,
        imageUriString: String,
        problemText: String,
        currentStepText: String,
        discipline: Discipline
    ): ScratchWorkCheckResult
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

enum class LessonExampleType(val defaultLabel: String) {
    QUANTITATIVE_WALKTHROUGH("Worked Problem"),
    PROOF_DERIVATION("Proof & Derivation"),
    CODE_TRACE("Code Trace"),
    MECHANISM_TRACE("Mechanism Trace"),
    CASE_ANALYSIS("Case Analysis"),
    EXPERIMENTAL_DESIGN("Lab Investigation"),
    CLINICAL_CASE("Clinical Reasoning");

    companion object {
        fun fromRaw(raw: String): LessonExampleType =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: QUANTITATIVE_WALKTHROUGH
    }
}

enum class ExampleGenerationIntent(
    val label: String,
    val subtitle: String,
    val promptInstruction: String
) {
    SIMPLER(
        label = "Simpler example",
        subtitle = "Reinforce the fundamentals.",
        promptInstruction = "SIMPLER FUNDAMENTAL EXAMPLE: Strip away multi-step algebraic/conceptual distractions and illustrate the core mechanism cleanly at an intuitive level."
    ),
    DIFFERENT_VARIATION(
        label = "Different variation",
        subtitle = "Explore another application.",
        promptInstruction = "DIFFERENT VARIATION: Test the exact same underlying principle under a fresh configuration, reverse unknown, boundary case, or contrasting context."
    ),
    MORE_CHALLENGING(
        label = "More challenging",
        subtitle = "Increase problem complexity.",
        promptInstruction = "MORE CHALLENGING UNIVERSITY EXAM LEVEL: Combine subtle constraints, multi-stage reasoning, or edge-case traps requiring careful justification."
    ),
    REAL_WORLD_APPLICATION(
        label = "Real-world application",
        subtitle = "Connect theory to practice.",
        promptInstruction = "REAL-WORLD ENGINEERING / RESEARCH / CLINICAL / PRACTICAL APPLICATION: Ground the concept in an authentic professional or everyday scenario with realistic parameters or observations."
    )
}

data class LessonExample(
    val id: String = java.util.UUID.randomUUID().toString(),
    val exampleType: LessonExampleType = LessonExampleType.QUANTITATIVE_WALKTHROUGH,
    val typeLabel: String = "",
    val title: String = "",
    val contextOrPrompt: String = "",
    val observations: List<String> = emptyList(),
    val steps: List<WorkedSolutionStep> = emptyList(),
    val finalAnswer: String? = null,
    val takeaway: String? = null,
    val solutionSummary: String = "",
    val intentTag: ExampleGenerationIntent? = null
)

enum class LessonPracticeFormat(val label: String) {
    MULTIPLE_CHOICE("Multiple Choice"),
    NUMERIC_INPUT("Numerical Calculation"),
    SHORT_ANSWER("Short Explanation"),
    PREDICT_OUTCOME("Predict the Outcome"),
    SCENARIO_REASONING("Case & Mechanism");

    companion object {
        fun fromRaw(raw: String): LessonPracticeFormat =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: MULTIPLE_CHOICE
    }
}

data class LessonPracticeQuestion(
    val id: String = java.util.UUID.randomUUID().toString(),
    val format: LessonPracticeFormat = LessonPracticeFormat.MULTIPLE_CHOICE,
    val difficultyLabel: String = "",
    val prompt: String = "",
    val choices: List<String> = emptyList(),
    val correctChoiceIndex: Int = 0,
    val acceptedNumericValue: Double? = null,
    val numericToleranceFraction: Double = 0.03,
    val expectedUnit: String? = null,
    val rubricAnswer: String = "",
    val hint: String = "",
    val explanation: String = "",
    val targetedMisconception: String? = null
)

data class LessonPracticeEvaluation(
    val isCorrect: Boolean,
    val scoreFraction: Float,
    val feedbackText: String,
    val diagnosedMisconception: String? = null,
    val verificationStatus: VerificationStatus = VerificationStatus.VERIFIED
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
    val quickTakeaways: List<String> = emptyList(),
    val examples: List<LessonExample> = emptyList(),
    val practiceQuestions: List<LessonPracticeQuestion> = emptyList()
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

    /**
     * Returns the dynamic `0..N` typed examples when present, or cleanly adapts legacy single-example
     * fields for backwards compatibility with cached lessons without inventing absent content.
     */
    fun resolvedExamples(): List<LessonExample> {
        if (examples.isNotEmpty()) return examples
        val hasLegacy = workedExampleProblem.isNotBlank() ||
            workedExampleSteps.isNotEmpty() ||
            workedExampleSolution.isNotBlank()
        if (!hasLegacy) return emptyList()
        return listOf(
            LessonExample(
                id = "legacy_primary_example",
                exampleType = LessonExampleType.QUANTITATIVE_WALKTHROUGH,
                typeLabel = exampleLabel.ifBlank { LessonExampleType.QUANTITATIVE_WALKTHROUGH.defaultLabel },
                title = exampleLabel.ifBlank { "Applied Example" },
                contextOrPrompt = workedExampleProblem,
                steps = workedExampleSteps,
                finalAnswer = workedExampleFinalAnswer,
                takeaway = workedExampleConclusion,
                solutionSummary = workedExampleSolution
            )
        )
    }

    /**
     * Returns progressive in-lesson practice questions when present, or adapts a legacy single
     * quick-check item without fabricating additional questions.
     */
    fun resolvedPracticeQuestions(): List<LessonPracticeQuestion> {
        if (practiceQuestions.isNotEmpty()) return practiceQuestions
        if (quickCheckQuestion.isBlank() || quickCheckChoices.isEmpty()) return emptyList()
        return listOf(
            LessonPracticeQuestion(
                id = "legacy_quick_check",
                format = LessonPracticeFormat.MULTIPLE_CHOICE,
                difficultyLabel = "Checkpoint",
                prompt = quickCheckQuestion,
                choices = quickCheckChoices,
                correctChoiceIndex = correctChoiceIndex.coerceIn(0, quickCheckChoices.lastIndex),
                explanation = quickCheckExplanation
            )
        )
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
        shortHint = "1–2 subtopics/unit",
        promptGuideline = "Depth: OVERVIEW — generate 1 to 2 crisp, specific numbered syllabus subtopics per unit (concise exam-prep focus). NEVER drop topics from an uploaded/pasted outline, and NEVER output standalone verbs."
    ),
    BALANCED(
        label = "Balanced",
        shortHint = "2–4 subtopics/unit",
        promptGuideline = "Depth: BALANCED — generate 2 to 4 concrete numbered syllabus subtopics per unit (standard university lecture breakdown, e.g., 1.1 Definition of force and applied mechanics, 1.2 Classification of engineering mechanics). NEVER drop topics from an uploaded/pasted outline, and NEVER output standalone verbs."
    ),
    DEEP_DIVE(
        label = "Deep Dive",
        shortHint = "4–7 subtopics/unit",
        promptGuideline = "Depth: DEEP DIVE — generate 4 to 7 thorough numbered textbook subtopics per unit (e.g., 1.1 through 1.7 covering definitions, classifications, governing laws, derivations, edge cases, and applications). NEVER drop topics from an uploaded/pasted outline, and NEVER output standalone verbs."
    );

    val stopIndex: Int get() = ordinal

    companion object {
        fun fromIndex(index: Int): CurriculumDepth =
            entries[index.coerceIn(0, entries.lastIndex)]
    }
}

/**
 * Deterministic helper for formatting and validating syllabus subtopic titles returned by live AI
 * providers or edited manually by admins. Never fabricates topic content.
 */
object CurriculumSubtopicFormatting {
    private val LEADING_NUMBER_PREFIX = Regex("""^\d+\.\d+\.?\s*""")
    private val BARE_VERB_OR_GENERIC_TOKENS = setOf(
        "define", "distinguish", "compare", "classify", "calculate", "compute",
        "derive", "apply", "analyze", "analyse", "evaluate", "explain", "identify",
        "describe", "list", "state", "solve", "sketch", "model", "verify",
        "synthesize", "synthesise", "design", "illustrate", "interpret", "formulate",
        "prove", "demonstrate", "outline", "summarize", "summarise", "discuss",
        "contrast", "recall", "understand", "assess", "determine", "measure",
        "convert", "transform", "simplify", "construct", "draw", "plot", "check",
        "overview", "introduction", "concept", "skill", "topic", "summary", "review"
    )

    fun isBareVerbOrGenericLabel(rawName: String): Boolean {
        val stripped = LEADING_NUMBER_PREFIX.replace(rawName.trim(), "").trim()
        if (stripped.isBlank()) return true
        val tokens = stripped.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (tokens.size == 1) {
            val cleaned = tokens[0].lowercase().trim(':', '.', ',', ';', '-', '(', ')')
            return cleaned in BARE_VERB_OR_GENERIC_TOKENS || cleaned.length <= 2
        }
        return false
    }

    fun normalizeSubtopicTitle(rawName: String, unitNumber: Int, subtopicIndex: Int): String {
        val stripped = LEADING_NUMBER_PREFIX.replace(rawName.trim(), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        if (stripped.isBlank()) return ""
        return "$unitNumber.$subtopicIndex $stripped"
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
