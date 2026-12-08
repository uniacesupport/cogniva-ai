package com.example.domain.engine

import com.example.domain.model.ResponseClassification
import com.example.domain.model.SessionState
import com.example.domain.model.SocraticQuestionCategory
import com.example.domain.model.SocraticQuestionTemplate

object SocraticQuestionLibrary {

    val allTemplates: List<SocraticQuestionTemplate> = listOf(
        // A. Prior Knowledge
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.PRIOR_KNOWLEDGE,
            question = "What do you already know about this concept, and which principle from your previous lessons might apply here?",
            instructionalPurpose = "Activate prior schema before computing."
        ),
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.PRIOR_KNOWLEDGE,
            question = "Have you encountered a similar problem structure before? What made that method valid?",
            instructionalPurpose = "Surface structural analogies and applicability conditions."
        ),
        // B. Problem Decomposition
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.PROBLEM_DECOMPOSITION,
            question = "Before calculating anything, what quantities are given, what is unknown, and what are we trying to find?",
            instructionalPurpose = "Separate given values, units, and target unknowns."
        ),
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.PROBLEM_DECOMPOSITION,
            question = "Which part of the problem creates the main constraint, and what should we examine first?",
            instructionalPurpose = "Break a multi-part problem into an ordered first sub-problem."
        ),
        // C. Conceptual Reasoning
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.CONCEPTUAL_REASONING,
            question = "Why do you think this principle or formula applies under the conditions given?",
            instructionalPurpose = "Verify conceptual justification rather than rote formula matching."
        ),
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.CONCEPTUAL_REASONING,
            question = "How would the outcome change if one key variable doubled or reversed sign?",
            instructionalPurpose = "Probe causal and functional relationships between quantities."
        ),
        // D. Critical Thinking
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.CRITICAL_THINKING,
            question = "What assumptions are we making here, and does your result make physical or mathematical sense?",
            instructionalPurpose = "Test dimensional, boundary, and domain validity."
        ),
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.CRITICAL_THINKING,
            question = "How could you verify this result independently using a different method or limiting case?",
            instructionalPurpose = "Develop independent verification habits."
        ),
        // E. Error Discovery
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.ERROR_DISCOVERY,
            question = "At which point do you think your reasoning may have diverged from the underlying principle?",
            instructionalPurpose = "Guide the student to self-locate an algebraic or conceptual error."
        ),
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.ERROR_DISCOVERY,
            question = "What happens if you substitute your intermediate result back into the original condition?",
            instructionalPurpose = "Demonstrate inconsistency directly from the problem statement."
        ),
        // F. Reflection
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.REFLECTION,
            question = "In your own words, can you explain why the method worked without looking back at the steps?",
            instructionalPurpose = "Confirm conceptual transfer and independent mastery."
        ),
        SocraticQuestionTemplate(
            category = SocraticQuestionCategory.REFLECTION,
            question = "Which step was most challenging, and what cue will help you recognize this pattern next time?",
            instructionalPurpose = "Consolidate metacognitive recognition cues."
        )
    )

    fun selectForState(
        state: SessionState,
        classification: ResponseClassification? = null
    ): SocraticQuestionTemplate {
        return when {
            classification == ResponseClassification.INCORRECT ->
                allTemplates.first { it.category == SocraticQuestionCategory.ERROR_DISCOVERY }
            state == SessionState.INITIAL_ASSESSMENT ->
                allTemplates.first { it.category == SocraticQuestionCategory.PROBLEM_DECOMPOSITION }
            state == SessionState.GUIDED_STEP || state == SessionState.WAITING_FOR_STUDENT ->
                allTemplates.first { it.category == SocraticQuestionCategory.CONCEPTUAL_REASONING }
            state == SessionState.INDEPENDENT_CHECK || state == SessionState.SOLUTION_REVIEW ->
                allTemplates.first { it.category == SocraticQuestionCategory.REFLECTION }
            else ->
                allTemplates.first { it.category == SocraticQuestionCategory.PRIOR_KNOWLEDGE }
        }
    }
}
