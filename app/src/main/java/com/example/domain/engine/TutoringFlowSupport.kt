package com.example.domain.engine

import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.data.local.entity.TutoringSessionEntity
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.ReasoningEvaluation
import com.example.domain.model.AssistanceType
import com.example.domain.model.ResponseClassification
import com.example.domain.model.SessionState
import com.example.domain.model.TutoringMode

data class ProgressionDecision(
    val classification: ResponseClassification,
    val shouldAdvanceStep: Boolean,
    val reconciliationNote: String? = null
)

enum class TutorSessionLifecycleStatus {
    IN_PROGRESS,
    COMPLETED
}

data class TutorHubSections(
    val inProgress: List<TutoringSessionEntity>,
    val recentlyCompleted: List<TutoringSessionEntity>
)

object TutoringFlowSupport {

    /**
     * When a tutoring step is advancing to the next step (or Final Verification),
     * remove any trailing follow-up question sentence(s) that the AI appended after
     * affirming the student's work. Preserves inline/display LaTeX blocks and leaves
     * the text unchanged if no non-question affirmation precedes the question.
     */
    fun stripTrailingQuestionWhenAdvancing(feedback: String): String {
        val trimmed = feedback.trim()
        if (trimmed.isEmpty() || !trimmed.contains('?')) return trimmed

        // First drop trailing question-only paragraphs (separated by blank lines)
        val paragraphs = trimmed.split(Regex("""\n\s*\n+""")).map { it.trim() }.filter { it.isNotEmpty() }
        val keptParagraphs = paragraphs.toMutableList()
        while (keptParagraphs.size > 1 && endsWithQuestionOutsideMath(keptParagraphs.last())) {
            val sentencesInLast = splitIntoSentencesPreservingMath(keptParagraphs.last())
            val nonQuestionPrefix = sentencesInLast.dropLastWhile { endsWithQuestionOutsideMath(it) }
            if (nonQuestionPrefix.isNotEmpty()) {
                keptParagraphs[keptParagraphs.lastIndex] = nonQuestionPrefix.joinToString(" ").trim()
                break
            } else {
                keptParagraphs.removeAt(keptParagraphs.lastIndex)
            }
        }

        val lastIdx = keptParagraphs.lastIndex
        if (lastIdx >= 0 && endsWithQuestionOutsideMath(keptParagraphs[lastIdx])) {
            val sentences = splitIntoSentencesPreservingMath(keptParagraphs[lastIdx])
            val nonQuestionPrefix = sentences.dropLastWhile { endsWithQuestionOutsideMath(it) }
            if (nonQuestionPrefix.isNotEmpty()) {
                keptParagraphs[lastIdx] = nonQuestionPrefix.joinToString(" ").trim()
            } else if (keptParagraphs.size > 1) {
                keptParagraphs.removeAt(lastIdx)
            } else {
                // Entire feedback was only a question — do not manufacture fake text.
                return trimmed
            }
        }

        val result = keptParagraphs.joinToString("\n\n").trim()
        return result.ifEmpty { trimmed }
    }

    /**
     * Dynamically resolves the session header source badge from real runtime metadata
     * instead of hardcoding "From Notes".
     */
    fun resolveSourceBadgeLabel(
        course: String?,
        knowledgeComponent: KnowledgeComponentEntity?
    ): String? {
        if (knowledgeComponent == null) {
            return if (!course.isNullOrBlank()) "Course Practice" else null
        }

        val sourceRef = knowledgeComponent.sourceReference.trim()
        return when {
            sourceRef.startsWith("Generated Course:", ignoreCase = true) -> "Course Skill"
            sourceRef.startsWith("Distilled from session:", ignoreCase = true) ||
                sourceRef.contains("Synthesized from study session", ignoreCase = true) -> "From Session"
            knowledgeComponent.provenanceType.equals("VERIFIED_TEXTBOOK", ignoreCase = true) -> "Textbook"
            knowledgeComponent.provenanceType.equals("LECTURER_MATERIAL", ignoreCase = true) -> "Course Material"
            knowledgeComponent.provenanceType.equals("STUDENT_UPLOADED", ignoreCase = true) ||
                sourceRef.contains("Note", ignoreCase = true) -> "From Notes"
            else -> "Saved Concept"
        }
    }

    /**
     * Explicit session lifecycle state derived from persisted sessionState so navigation
     * state remains strictly decoupled from saved learning history.
     */
    fun classifySessionLifecycle(sessionState: String): TutorSessionLifecycleStatus {
        return if (sessionState == SessionState.SESSION_COMPLETED.name) {
            TutorSessionLifecycleStatus.COMPLETED
        } else {
            TutorSessionLifecycleStatus.IN_PROGRESS
        }
    }

    /**
     * Determines whether a session is completed and therefore strictly read-only to
     * prevent any accidental state modification or restart of historical progress.
     */
    fun isSessionReadOnly(sessionState: String?): Boolean {
        return sessionState == SessionState.SESSION_COMPLETED.name
    }

    /**
     * Determines whether a session entity is strictly read-only.
     */
    fun isSessionReadOnly(session: TutoringSessionEntity?): Boolean {
        if (session == null) return false
        return isSessionReadOnly(session.sessionState)
    }

    /**
     * Enforces deterministic application-layer progression safeguards so an inconsistent AI payload
     * (e.g., classification = INCORRECT with shouldAdvanceStep = true, or CORRECT with unit/calc error)
     * can never prematurely advance a step.
     */
    fun reconcileEvaluationProgression(eval: ReasoningEvaluation): ProgressionDecision {
        val hasMissingInfo = !eval.missingInformation.isNullOrBlank() &&
            !eval.missingInformation.equals("none", ignoreCase = true) &&
            !eval.missingInformation.equals("null", ignoreCase = true)

        return when (eval.classification) {
            ResponseClassification.INCORRECT,
            ResponseClassification.UNCLEAR,
            ResponseClassification.NO_MEANINGFUL_ATTEMPT -> {
                val note = if (eval.shouldAdvanceStep) {
                    "Blocked premature step advance: classification=${eval.classification.name}."
                } else null
                ProgressionDecision(
                    classification = eval.classification,
                    shouldAdvanceStep = false,
                    reconciliationNote = note
                )
            }
            ResponseClassification.PARTIALLY_CORRECT -> {
                val note = if (eval.shouldAdvanceStep) {
                    "Blocked premature step advance: reasoning is PARTIALLY_CORRECT."
                } else null
                ProgressionDecision(
                    classification = ResponseClassification.PARTIALLY_CORRECT,
                    shouldAdvanceStep = false,
                    reconciliationNote = note
                )
            }
            ResponseClassification.CORRECT -> {
                val hasErrorFlag = eval.methodCorrect == false ||
                    eval.calculationCorrect == false ||
                    eval.unitCorrect == false
                when {
                    hasErrorFlag -> {
                        val reasons = buildList {
                            if (eval.methodCorrect == false) add("method incorrect")
                            if (eval.calculationCorrect == false) add("calculation incorrect")
                            if (eval.unitCorrect == false) add("unit incorrect")
                        }.joinToString(", ")
                        ProgressionDecision(
                            classification = ResponseClassification.PARTIALLY_CORRECT,
                            shouldAdvanceStep = false,
                            reconciliationNote = "Downgraded CORRECT due to diagnostic mismatch ($reasons)."
                        )
                    }
                    hasMissingInfo -> ProgressionDecision(
                        classification = ResponseClassification.PARTIALLY_CORRECT,
                        shouldAdvanceStep = false,
                        reconciliationNote = "Held step open because required work is missing: ${eval.missingInformation}."
                    )
                    else -> ProgressionDecision(
                        classification = ResponseClassification.CORRECT,
                        shouldAdvanceStep = eval.shouldAdvanceStep,
                        reconciliationNote = null
                    )
                }
            }
        }
    }

    /**
     * Resolves the highest level of assistance used on a step attempt across all scaffolding channels:
     * hints, multiple-choice scaffolds, concept clarifications, and revealed solutions.
     */
    fun resolveAttemptAssistanceType(
        hintsUsedForStep: Int,
        existingStepAssistance: AssistanceType = AssistanceType.NONE,
        usedChoiceScaffold: Boolean = false,
        clarificationRequested: Boolean = false,
        stepRevealed: Boolean = false
    ): AssistanceType {
        var resolved = existingStepAssistance
        if (stepRevealed || hintsUsedForStep >= 5) {
            resolved = AssistanceType.highest(resolved, AssistanceType.REVEALED)
        } else if (hintsUsedForStep > 0) {
            resolved = AssistanceType.highest(resolved, AssistanceType.HINT)
        }
        if (usedChoiceScaffold) {
            resolved = AssistanceType.highest(resolved, AssistanceType.CHOICE_SCAFFOLD)
        }
        if (clarificationRequested) {
            resolved = AssistanceType.highest(resolved, AssistanceType.CLARIFICATION)
        }
        return resolved
    }

    /**
     * Computes the highest assistance level used across the entire session for final completion tracking.
     */
    fun dominantSessionAssistanceType(
        steps: List<ProblemStepEntity>,
        session: TutoringSessionEntity
    ): AssistanceType {
        var highest = AssistanceType.NONE
        for (step in steps) {
            val stepType = resolveAttemptAssistanceType(
                hintsUsedForStep = step.hintsUsedForStep,
                existingStepAssistance = AssistanceType.fromStored(step.assistanceType)
            )
            highest = AssistanceType.highest(highest, stepType)
        }
        if (session.hintsUsedCount > 0) {
            highest = AssistanceType.highest(highest, AssistanceType.HINT)
        }
        if (session.clarificationCount > 0) {
            highest = AssistanceType.highest(highest, AssistanceType.CLARIFICATION)
        }
        return highest
    }

    /**
     * Returns true ONLY when the student completed every step and the final check with zero hints,
     * zero multiple-choice scaffolds, zero concept clarifications, and zero revealed steps.
     */
    fun isSessionFullyIndependent(
        steps: List<ProblemStepEntity>,
        session: TutoringSessionEntity
    ): Boolean = dominantSessionAssistanceType(steps, session) == AssistanceType.NONE

    /**
     * Parses validated 0-based prerequisite step indices strictly less than [currentStepIndex]
     * so cycles or forward dependencies are never permitted.
     */
    fun parsePrerequisiteIndices(raw: String, currentStepIndex: Int): List<Int> {
        if (raw.isBlank() || currentStepIndex <= 0) return emptyList()
        return raw.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 0 until currentStepIndex }
            .distinct()
            .sorted()
    }

    /**
     * Returns any prerequisite steps referenced by [step] that are not yet marked completed.
     */
    fun resolveUnsatisfiedPrerequisites(
        step: ProblemStepEntity,
        allSteps: List<ProblemStepEntity>
    ): List<ProblemStepEntity> {
        val indices = parsePrerequisiteIndices(step.prerequisiteStepIndices, step.stepIndex)
        if (indices.isEmpty()) return emptyList()
        val byIndex = allSteps.associateBy { it.stepIndex }
        return indices.mapNotNull { idx -> byIndex[idx] }.filter { !it.completed }
    }

    /**
     * Builds a concise dynamic dependency badge (e.g., "Uses Step 1 & 2"), or null if independent.
     */
    fun buildStepDependencyBadge(
        step: ProblemStepEntity,
        allSteps: List<ProblemStepEntity>
    ): String? {
        val validIndices = parsePrerequisiteIndices(step.prerequisiteStepIndices, step.stepIndex)
            .filter { idx -> allSteps.any { it.stepIndex == idx } }
        return when (validIndices.size) {
            0 -> null
            1 -> "Uses Step ${validIndices[0] + 1}"
            2 -> "Uses Step ${validIndices[0] + 1} & ${validIndices[1] + 1}"
            else -> "Uses Steps ${validIndices.dropLast(1).joinToString(", ") { (it + 1).toString() }} & ${validIndices.last() + 1}"
        }
    }

    /**
     * Formats a revealed/worked step cleanly from its actual dynamic metadata without inventing
     * placeholders for optional fields that are blank.
     */
    fun formatRevealedStepContent(step: ProblemStepEntity): String {
        val cleanFormula = step.keyFormulaLatex.trim()
            .removePrefix("$$").removeSuffix("$$")
            .removePrefix("$").removeSuffix("$")
            .trim()
        return buildString {
            append("Step ${step.stepIndex + 1} Revealed · ${step.title}\n")
            if (step.objective.isNotBlank()) {
                append("**Goal:** ${step.objective.trim()}\n\n")
            }
            append(step.fullExplanation.trim())
            if (step.validityRationale.isNotBlank() &&
                !step.fullExplanation.contains(step.validityRationale.trim(), ignoreCase = true)
            ) {
                append("\n\n**Why this is valid:** ${step.validityRationale.trim()}")
            }
            if (cleanFormula.isNotBlank() &&
                !step.fullExplanation.contains(cleanFormula)
            ) {
                append("\n\n$$$cleanFormula$$")
            }
            if (step.requiredOutputSummary.isNotBlank()) {
                append("\n\n**Result:** ${step.requiredOutputSummary.trim()}")
            }
        }.trim()
    }

    /**
     * Returns true when the step has real worked-solution material (explanation, rationale,
     * formula, or expected output) suitable for Worked Solution display.
     */
    fun hasWorkedStepContent(step: ProblemStepEntity): Boolean =
        step.fullExplanation.isNotBlank() ||
            step.validityRationale.isNotBlank() ||
            step.keyFormulaLatex.isNotBlank() ||
            step.requiredOutputSummary.isNotBlank()

    /**
     * Declarative goal summary for unrevealed/upcoming steps when browsing in Worked Solution mode
     * so students are never shown Socratic questions in Worked Solution mode.
     */
    fun resolveWorkedStepPreview(step: ProblemStepEntity): String =
        step.objective.trim()
            .ifBlank { step.operationSummary.trim() }
            .ifBlank { step.title.trim() }

    /**
     * Returns whether the student may switch between Guided Socratic and Worked Solution modes.
     */
    fun canSwitchTutoringMode(session: TutoringSessionEntity?): Boolean {
        if (session == null) return false
        return session.sessionState != SessionState.SESSION_COMPLETED.name &&
            session.sessionState != SessionState.INPUT_VALIDATION.name
    }

    /**
     * Splits persisted sessions into multiple resumable in-progress sessions and
     * read-only recently completed sessions, both ordered newest-first.
     */
    fun partitionTutorHubSessions(sessions: List<TutoringSessionEntity>): TutorHubSections {
        val sorted = sessions.sortedByDescending { it.updatedAt }
        val inProgress = mutableListOf<TutoringSessionEntity>()
        val completed = mutableListOf<TutoringSessionEntity>()
        for (session in sorted) {
            if (classifySessionLifecycle(session.sessionState) == TutorSessionLifecycleStatus.COMPLETED) {
                completed.add(session)
            } else {
                inProgress.add(session)
            }
        }
        return TutorHubSections(
            inProgress = inProgress,
            recentlyCompleted = completed
        )
    }

    /**
     * Finds an existing persisted in-progress session matching the exact problem text
     * and course context so repeated taps on Practice resume instead of duplicating.
     */
    fun findMatchingInProgressSession(
        sessions: List<TutoringSessionEntity>,
        problemText: String,
        course: String?
    ): TutoringSessionEntity? {
        val targetProblem = normalizeMatchKey(problemText)
        if (targetProblem.isEmpty()) return null
        val targetCourse = normalizeMatchKey(course.orEmpty())

        return sessions
            .filter { classifySessionLifecycle(it.sessionState) == TutorSessionLifecycleStatus.IN_PROGRESS }
            .filter { session ->
                val sessionCourse = normalizeMatchKey(session.course.orEmpty())
                val matchesCourse = sessionCourse == targetCourse
                val matchesProblem = normalizeMatchKey(session.confirmedProblemText) == targetProblem ||
                    normalizeMatchKey(session.rawInputText) == targetProblem
                matchesCourse && matchesProblem
            }
            .maxByOrNull { it.updatedAt }
    }

    /**
     * Matches a course skill from an enrolled course by comparing skill name,
     * description, or ID against a session title, problem prompt, or concept name.
     */
    fun findMatchingCourseSkill(
        course: CognivaCourse,
        candidateText: String
    ): CourseCurriculumSkill? {
        val cleanCandidate = normalizeMatchKey(candidateText)
        if (cleanCandidate.isEmpty()) return null

        val allSkills = course.units.flatMap { it.skills }.filter { it.isSelected }
        allSkills.firstOrNull { skill ->
            val sName = normalizeMatchKey(skill.name)
            sName.isNotEmpty() && cleanCandidate.contains(sName)
        }?.let { return it }

        allSkills.firstOrNull { skill ->
            val sName = normalizeMatchKey(skill.name)
            cleanCandidate.isNotEmpty() && sName.contains(cleanCandidate)
        }?.let { return it }

        val candidateTokens = cleanCandidate.split(' ').filter { it.length > 3 }
        return allSkills.maxByOrNull { skill ->
            val skillTokens = normalizeMatchKey(skill.name).split(' ').filter { it.length > 3 }.toSet()
            if (skillTokens.isEmpty()) 0 else candidateTokens.count { it in skillTokens }
        }?.takeIf { skill ->
            val skillTokens = normalizeMatchKey(skill.name).split(' ').filter { it.length > 3 }.toSet()
            skillTokens.isNotEmpty() && candidateTokens.count { it in skillTokens } >= 2
        }
    }

    /**
     * Monotonic progress fraction treating Final Verification as a distinct stage after
     * all guided steps, so Step 3/3, Final Verification, and Completed never look equal.
     */
    fun computeSessionProgressFraction(session: TutoringSessionEntity): Float {
        if (classifySessionLifecycle(session.sessionState) == TutorSessionLifecycleStatus.COMPLETED) {
            return 1f
        }
        val totalSteps = session.totalSteps
        if (totalSteps <= 0) return 0f
        val totalStages = (totalSteps + 1).toFloat()
        return when (session.sessionState) {
            SessionState.INPUT_VALIDATION.name -> 0f
            SessionState.INDEPENDENT_CHECK.name -> totalSteps.toFloat() / totalStages
            else -> session.currentStepIndex.coerceIn(0, totalSteps - 1).toFloat() / totalStages
        }
    }

    fun buildSessionProgressLabel(session: TutoringSessionEntity): String {
        val status = classifySessionLifecycle(session.sessionState)
        if (status == TutorSessionLifecycleStatus.COMPLETED) {
            return if (session.totalSteps > 0) {
                if (session.independentCompleted) {
                    "${session.totalSteps}/${session.totalSteps} steps · Verified"
                } else {
                    "${session.totalSteps}/${session.totalSteps} steps completed"
                }
            } else {
                "Completed"
            }
        }

        val stageText = when (session.sessionState) {
            SessionState.INPUT_VALIDATION.name -> "Needs confirmation"
            SessionState.INDEPENDENT_CHECK.name -> if (session.totalSteps > 0) {
                "${session.totalSteps}/${session.totalSteps} steps done · Verification pending"
            } else {
                "Final Verification pending"
            }
            else -> if (session.totalSteps > 0) {
                val stepNum = (session.currentStepIndex + 1).coerceIn(1, session.totalSteps)
                if (stepNum == session.totalSteps) {
                    "Step $stepNum of ${session.totalSteps} · Verification next"
                } else {
                    "Step $stepNum of ${session.totalSteps}"
                }
            } else {
                "In Progress"
            }
        }

        val detail = session.topic.trim().takeIf {
            it.isNotEmpty() &&
                !it.equals(session.discipline, ignoreCase = true) &&
                !it.equals(session.title, ignoreCase = true) &&
                !it.equals(session.course.orEmpty(), ignoreCase = true) &&
                !it.equals("General", ignoreCase = true)
        }
        return if (detail != null) "$stageText · $detail" else stageText
    }

    private fun normalizeMatchKey(value: String): String {
        return value.trim().lowercase().replace(Regex("""\s+"""), " ")
    }

    private fun endsWithQuestionOutsideMath(text: String): Boolean {
        val clean = text.trimEnd().trimEnd('"', '\'', ')', ']', '*', '_')
        if (!clean.endsWith('?')) return false
        return !isIndexInsideMath(clean, clean.lastIndex)
    }

    private fun splitIntoSentencesPreservingMath(text: String): List<String> {
        val sentences = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        var inInlineMath = false
        var inDisplayMath = false

        while (i < text.length) {
            val ch = text[i]
            val prev = if (i > 0) text[i - 1] else '\u0000'
            val next = if (i + 1 < text.length) text[i + 1] else '\u0000'

            if (ch == '$' && prev != '\\') {
                if (next == '$' && !inInlineMath) {
                    inDisplayMath = !inDisplayMath
                    current.append("$$")
                    i += 2
                    continue
                } else if (!inDisplayMath) {
                    inInlineMath = !inInlineMath
                    current.append(ch)
                    i += 1
                    continue
                }
            }

            current.append(ch)

            val isBoundaryPunct = !inInlineMath && !inDisplayMath && (ch == '.' || ch == '!' || ch == '?')
            if (isBoundaryPunct) {
                val atEnd = i == text.lastIndex
                val followedByWhitespace = !atEnd && text[i + 1].isWhitespace()
                val looksLikeDecimal = ch == '.' && prev.isDigit() && !atEnd && text[i + 1].isDigit()
                val looksLikeAbbrev = ch == '.' && isCommonAbbreviation(current.toString())

                if ((atEnd || followedByWhitespace) && !looksLikeDecimal && !looksLikeAbbrev) {
                    val segment = current.toString().trim()
                    if (segment.isNotEmpty()) {
                        sentences.add(segment)
                    }
                    current.setLength(0)
                }
            }
            i += 1
        }

        val remainder = current.toString().trim()
        if (remainder.isNotEmpty()) {
            sentences.add(remainder)
        }
        return sentences
    }

    private fun isIndexInsideMath(text: String, targetIndex: Int): Boolean {
        var inInlineMath = false
        var inDisplayMath = false
        var i = 0
        while (i <= targetIndex && i < text.length) {
            val ch = text[i]
            val prev = if (i > 0) text[i - 1] else '\u0000'
            val next = if (i + 1 < text.length) text[i + 1] else '\u0000'
            if (ch == '$' && prev != '\\') {
                if (next == '$' && !inInlineMath) {
                    inDisplayMath = !inDisplayMath
                    i += 2
                    continue
                } else if (!inDisplayMath) {
                    inInlineMath = !inInlineMath
                }
            }
            i += 1
        }
        return inInlineMath || inDisplayMath
    }

    private fun isCommonAbbreviation(buffer: String): Boolean {
        val lastToken = buffer.trimEnd().substringAfterLast(' ').lowercase()
        return lastToken in COMMON_ABBREVIATIONS
    }

    private val COMMON_ABBREVIATIONS = setOf(
        "e.g.", "i.e.", "vs.", "etc.", "eq.", "fig.", "mr.", "mrs.", "dr.", "prof.", "approx."
    )
}
