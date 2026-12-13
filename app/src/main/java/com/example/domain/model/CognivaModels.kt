package com.example.domain.model

enum class VerificationStatus(val label: String) {
    VERIFIED("VERIFIED"),
    PARTIALLY_VERIFIED("PARTIALLY VERIFIED"),
    UNVERIFIED("UNVERIFIED"),
    PENDING_REVIEW("PENDING REVIEW"),
    FAILED("FAILED"),
    UNAVAILABLE("UNAVAILABLE")
}

enum class SessionState(val displayName: String) {
    INPUT_RECEIVED("Input Received"),
    INPUT_VALIDATION("Input Validation"),
    PROBLEM_CONFIRMED("Problem Confirmed"),
    INITIAL_ASSESSMENT("Initial Assessment"),
    GUIDED_STEP("Guided Step"),
    WAITING_FOR_STUDENT("Waiting for Student"),
    CLARIFICATION_REQUESTED("Clarification Requested"),
    KNOWLEDGE_RETRIEVAL("Knowledge Retrieval"),
    HINT_PROVIDED("Hint Provided"),
    ERROR_DIAGNOSIS("Error Diagnosis"),
    STEP_COMPLETED("Step Completed"),
    SOLUTION_REVIEW("Solution Review"),
    INDEPENDENT_CHECK("Independent Check"),
    SESSION_COMPLETED("Session Completed")
}

enum class ResponseClassification(val displayName: String) {
    CORRECT("Correct"),
    PARTIALLY_CORRECT("Partially Correct"),
    INCORRECT("Incorrect"),
    UNCLEAR("Unclear"),
    NO_MEANINGFUL_ATTEMPT("No Meaningful Attempt")
}

enum class HintLevel(val level: Int, val label: String) {
    LEVEL_1_CONCEPT(1, "Hint 1 · Concept Pointer"),
    LEVEL_2_PRINCIPLE(2, "Hint 2 · Principle / Formula"),
    LEVEL_3_APPLICATION(3, "Hint 3 · Apply to Problem"),
    LEVEL_4_OPERATION(4, "Hint 4 · Immediate Operation"),
    FULL_EXPLANATION(5, "Full Explanation (Assisted)")
}

enum class AssistanceType(val label: String, val severity: Int) {
    NONE("Independent", 0),
    CLARIFICATION("Explanation-assisted", 1),
    CHOICE_SCAFFOLD("Choice-assisted", 2),
    HINT("Hint-assisted", 3),
    REVEALED("Fully assisted", 4);

    companion object {
        fun fromStored(value: String?): AssistanceType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: NONE

        fun highest(a: AssistanceType, b: AssistanceType): AssistanceType =
            if (a.severity >= b.severity) a else b
    }
}

enum class TutoringMode(val label: String, val shortDescription: String) {
    GUIDED_SOCRATIC("Guided Socratic", "Reason step by step with evaluation and hints"),
    WORKED_SOLUTION("Worked Solution", "Reveal connected steps one at a time (assisted)");

    companion object {
        fun fromStored(value: String?): TutoringMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: GUIDED_SOCRATIC
    }
}

enum class StepInstructionalRole(val label: String) {
    IDENTIFY("Concept"),
    CONVERT("Conversion"),
    SETUP("Setup"),
    SUBSTITUTE("Substitution"),
    CALCULATE("Calculation"),
    DERIVE("Derivation"),
    ANALYZE("Analysis"),
    VERIFY("Verification");

    companion object {
        fun fromStored(value: String?): StepInstructionalRole? =
            if (value.isNullOrBlank()) null
            else entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
    }
}

enum class SocraticQuestionCategory(val label: String) {
    PRIOR_KNOWLEDGE("A. Prior Knowledge"),
    PROBLEM_DECOMPOSITION("B. Problem Decomposition"),
    CONCEPTUAL_REASONING("C. Conceptual Reasoning"),
    CRITICAL_THINKING("D. Critical Thinking"),
    ERROR_DISCOVERY("E. Error Discovery"),
    REFLECTION("F. Reflection")
}

enum class Discipline(val label: String) {
    MATHEMATICS("Mathematics"),
    PHYSICS("Physics"),
    CHEMISTRY("Chemistry"),
    ENGINEERING("Engineering"),
    COMPUTER_SCIENCE("Computer Science"),
    BIOLOGY("Biology"),
    ECONOMICS("Economics & Management"),
    HUMANITIES("Social Sciences & Humanities")
}

enum class DialogueRole {
    STUDENT,
    TUTOR,
    SYSTEM_NOTICE
}

enum class DialogueMessageType {
    PROBLEM_SUBMISSION,
    SOCRATIC_PROMPT,
    STUDENT_ATTEMPT,
    EVALUATION_FEEDBACK,
    CLARIFICATION_QUESTION,
    CLARIFICATION_EXPLANATION,
    HINT,
    INDEPENDENT_VERIFICATION,
    SYSTEM_CAPABILITY_NOTICE
}

data class AttachmentInfo(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isPdf: Boolean,
    val pageCount: Int = 1
)

data class ConceptMasterySummary(
    val knowledgeComponentId: String,
    val conceptName: String,
    val discipline: String,
    val topic: String,
    val eligibleIndependentAttempts: Int,
    val independentlyCorrect: Int,
    val assistedAttempts: Int,
    val assistedCorrect: Int,
    val clarificationRequests: Int,
    val hintsRequested: Int
) {
    val independentSuccessRate: Double?
        get() = if (eligibleIndependentAttempts > 0) {
            (independentlyCorrect.toDouble() / eligibleIndependentAttempts) * 100.0
        } else null

    val assistedSuccessRate: Double?
        get() = if (assistedAttempts > 0) {
            (assistedCorrect.toDouble() / assistedAttempts) * 100.0
        } else null
}

data class AdaptiveRecommendation(
    val title: String,
    val rationale: String,
    val knowledgeComponentId: String?,
    val recommendedPrompt: String,
    val priorityLabel: String,
    val verificationStatus: VerificationStatus
)

data class SocraticQuestionTemplate(
    val category: SocraticQuestionCategory,
    val question: String,
    val instructionalPurpose: String
)
