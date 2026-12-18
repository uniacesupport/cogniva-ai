package com.example.domain.model

import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.ai.CourseSkillLesson
import java.util.Locale
import kotlin.math.roundToInt

enum class QuizMode(
    val label: String,
    val description: String
) {
    PRACTICE(
        label = "Practice Mode",
        description = "Immediate feedback, hints, and explanations."
    ),
    ADAPTIVE(
        label = "Adaptive Mode",
        description = "Difficulty adjusts based on your performance."
    ),
    EXAM(
        label = "Exam Mode",
        description = "Timed, no hints, submit at the end."
    )
}

enum class QuizQuestionTypePreference(val label: String) {
    MULTIPLE_CHOICE("Multiple Choice"),
    WRITTEN("Written"),
    MIXED("Mixed")
}

enum class QuizQuestionFormat {
    MULTIPLE_CHOICE,
    WRITTEN
}

enum class QuizDifficultyLevel(val level: Int, val label: String) {
    FOUNDATIONAL(1, "Foundational"),
    DEVELOPING(2, "Developing"),
    PROFICIENT(3, "Proficient"),
    TRANSFER(4, "Transfer & Edge Cases");

    fun stepUp(): QuizDifficultyLevel = when (this) {
        FOUNDATIONAL -> DEVELOPING
        DEVELOPING -> PROFICIENT
        PROFICIENT -> TRANSFER
        TRANSFER -> TRANSFER
    }

    fun stepDown(): QuizDifficultyLevel = when (this) {
        FOUNDATIONAL -> FOUNDATIONAL
        DEVELOPING -> FOUNDATIONAL
        PROFICIENT -> DEVELOPING
        TRANSFER -> PROFICIENT
    }
}

enum class QuizScopeType {
    LESSON,
    UNIT,
    MASTERY_FOCUS,
    MISTAKE_REVISION
}

data class QuizMasterySnapshot(
    val successRatePercent: Double?,
    val totalAttempts: Int,
    val independentAttempts: Int,
    val assistedAttempts: Int,
    val loggedMisconceptions: List<String> = emptyList(),
    val isCourseSkillMastered: Boolean = false
) {
    val hasHistory: Boolean get() = totalAttempts > 0

    fun formatStatusLine(): String {
        val rate = successRatePercent?.roundToInt()
        return when {
            rate != null && totalAttempts > 0 ->
                "Mastery: $rate% · $totalAttempts attempt${if (totalAttempts == 1) "" else "s"}"
            totalAttempts > 0 ->
                "$totalAttempts assisted attempt${if (totalAttempts == 1) "" else "s"} · Build independent mastery"
            isCourseSkillMastered ->
                "Marked mastered · Ready for transfer challenge"
            else ->
                "No attempts yet · Baseline diagnostic"
        }
    }
}

data class QuizScopeContext(
    val scopeType: QuizScopeType,
    val title: String,
    val subtitle: String,
    val discipline: Discipline,
    val courseId: String? = null,
    val unitId: String? = null,
    val skillId: String? = null,
    val knowledgeComponentIds: List<String> = emptyList(),
    val conceptNames: List<String> = emptyList(),
    val contentDigest: String,
    val masterySnapshot: QuizMasterySnapshot,
    val targetedErrorCategory: String? = null,
    val targetedMisconceptions: List<String> = emptyList()
)

data class QuizConfiguration(
    val mode: QuizMode,
    val questionCount: Int,
    val questionType: QuizQuestionTypePreference,
    val examTimerSeconds: Int
)

data class QuizOption(
    val id: String,
    val label: String,
    val isCorrect: Boolean,
    val explanation: String = ""
)

data class PracticeQuizQuestion(
    val id: String,
    val index: Int,
    val format: QuizQuestionFormat,
    val difficulty: QuizDifficultyLevel,
    val conceptName: String,
    val knowledgeComponentId: String? = null,
    val targetedMisconception: String? = null,
    val scenarioSnippet: String = "",
    val prompt: String,
    val options: List<QuizOption> = emptyList(),
    val hint: String = "",
    val rubricPrinciple: String = "",
    val explanation: String = ""
)

data class QuizQuestionAnswer(
    val questionId: String,
    val selectedOptionId: String? = null,
    val writtenAnswer: String = "",
    val hintUsed: Boolean = false,
    val submitted: Boolean = false
) {
    val hasResponse: Boolean
        get() = !selectedOptionId.isNullOrBlank() || writtenAnswer.isNotBlank()
}

data class QuizEvaluationResult(
    val questionId: String,
    val isCorrect: Boolean,
    val scoreFraction: Float,
    val feedbackText: String,
    val diagnosedMisconception: String? = null,
    val underlyingPrinciple: String = "",
    val verificationStatus: VerificationStatus = VerificationStatus.UNAVAILABLE,
    val errorMessage: String? = null
)

data class PracticeQuizQuestionResult(
    val success: Boolean,
    val question: PracticeQuizQuestion? = null,
    val verificationStatus: VerificationStatus = VerificationStatus.UNAVAILABLE,
    val errorMessage: String? = null
)

data class QuizConceptBreakdown(
    val conceptName: String,
    val knowledgeComponentId: String?,
    val answeredCount: Int,
    val correctCount: Int,
    val partialCount: Int
) {
    val accuracyPercent: Int
        get() = if (answeredCount == 0) 0 else ((correctCount + partialCount * 0.5f) / answeredCount * 100f).roundToInt()
}

data class QuizSessionSummary(
    val totalQuestions: Int,
    val answeredCount: Int,
    val correctCount: Int,
    val partialCount: Int,
    val scorePercent: Int,
    val hintsUsedCount: Int,
    val elapsedSeconds: Int,
    val earnedMasteryUpgrade: Boolean,
    val conceptBreakdowns: List<QuizConceptBreakdown>,
    val missedMisconceptions: List<String>
)

/**
 * Pure deterministic adaptive quiz engine. Zero fabricated data: every difficulty decision,
 * mode recommendation, timer estimate, and score breakdown is computed strictly from live
 * mastery summaries and actual student responses.
 */
object AdaptiveQuizEngine {
    val SUPPORTED_QUESTION_COUNTS = listOf(3, 5, 10, 15)

    fun computeRecommendedMode(snapshot: QuizMasterySnapshot): QuizMode {
        return when {
            snapshot.loggedMisconceptions.isNotEmpty() -> QuizMode.ADAPTIVE
            snapshot.totalAttempts > 0 -> QuizMode.ADAPTIVE
            snapshot.isCourseSkillMastered -> QuizMode.ADAPTIVE
            else -> QuizMode.PRACTICE
        }
    }

    fun computeDefaultQuestionCount(scopeType: QuizScopeType): Int = when (scopeType) {
        QuizScopeType.LESSON -> 3
        QuizScopeType.UNIT -> 5
        QuizScopeType.MASTERY_FOCUS -> 5
        QuizScopeType.MISTAKE_REVISION -> 3
    }

    fun computeInitialDifficulty(snapshot: QuizMasterySnapshot): QuizDifficultyLevel {
        val rate = snapshot.successRatePercent
        return when {
            rate != null && rate >= 85.0 && snapshot.independentAttempts >= 2 -> QuizDifficultyLevel.TRANSFER
            rate != null && rate >= 70.0 -> QuizDifficultyLevel.PROFICIENT
            rate != null && rate >= 45.0 -> QuizDifficultyLevel.DEVELOPING
            rate != null -> QuizDifficultyLevel.FOUNDATIONAL
            snapshot.isCourseSkillMastered -> QuizDifficultyLevel.PROFICIENT
            snapshot.loggedMisconceptions.isNotEmpty() -> QuizDifficultyLevel.FOUNDATIONAL
            snapshot.assistedAttempts > 0 -> QuizDifficultyLevel.FOUNDATIONAL
            else -> QuizDifficultyLevel.DEVELOPING
        }
    }

    fun computeNextDifficulty(
        current: QuizDifficultyLevel,
        evaluation: QuizEvaluationResult,
        hintUsed: Boolean
    ): QuizDifficultyLevel {
        return when {
            evaluation.isCorrect && !hintUsed -> current.stepUp()
            evaluation.isCorrect && hintUsed -> current
            evaluation.scoreFraction >= 0.5f -> current
            else -> current.stepDown()
        }
    }

    fun resolveQuestionFormat(
        preference: QuizQuestionTypePreference,
        questionIndex: Int,
        difficulty: QuizDifficultyLevel
    ): QuizQuestionFormat = when (preference) {
        QuizQuestionTypePreference.MULTIPLE_CHOICE -> QuizQuestionFormat.MULTIPLE_CHOICE
        QuizQuestionTypePreference.WRITTEN -> QuizQuestionFormat.WRITTEN
        QuizQuestionTypePreference.MIXED -> {
            // Balance recall MCQs with deeper written conceptual prompts as difficulty rises
            if (difficulty == QuizDifficultyLevel.TRANSFER && questionIndex > 0 && questionIndex % 2 == 1) {
                QuizQuestionFormat.WRITTEN
            } else if (questionIndex % 3 == 2) {
                QuizQuestionFormat.WRITTEN
            } else {
                QuizQuestionFormat.MULTIPLE_CHOICE
            }
        }
    }

    fun computeExamTimerSeconds(
        questionCount: Int,
        typePreference: QuizQuestionTypePreference,
        difficulty: QuizDifficultyLevel
    ): Int {
        val safeCount = questionCount.coerceAtLeast(1)
        val perQuestionBase = when (typePreference) {
            QuizQuestionTypePreference.MULTIPLE_CHOICE -> 45
            QuizQuestionTypePreference.MIXED -> 75
            QuizQuestionTypePreference.WRITTEN -> 110
        }
        val difficultyBonus = (difficulty.level - 1) * 10
        return safeCount * (perQuestionBase + difficultyBonus)
    }

    fun formatDurationMmSs(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun gradeMultipleChoice(
        question: PracticeQuizQuestion,
        selectedOptionId: String?
    ): QuizEvaluationResult {
        val chosen = question.options.firstOrNull { it.id == selectedOptionId }
        val correct = question.options.firstOrNull { it.isCorrect }
        val isRight = chosen?.isCorrect == true
        val feedback = when {
            chosen == null -> correct?.explanation?.takeIf { it.isNotBlank() }
                ?: question.explanation.ifBlank { "No answer selected." }
            isRight -> chosen.explanation.ifBlank {
                question.explanation.ifBlank { "Correct reasoning grounded in ${question.rubricPrinciple.ifBlank { question.conceptName }}." }
            }
            else -> buildString {
                if (chosen.explanation.isNotBlank()) {
                    append(chosen.explanation.trim())
                    append(" ")
                }
                if (correct != null) {
                    append("Correct answer: ${correct.label}.")
                    if (correct.explanation.isNotBlank()) {
                        append(" ")
                        append(correct.explanation.trim())
                    }
                } else if (question.explanation.isNotBlank()) {
                    append(question.explanation.trim())
                }
            }.trim()
        }
        return QuizEvaluationResult(
            questionId = question.id,
            isCorrect = isRight,
            scoreFraction = if (isRight) 1f else 0f,
            feedbackText = feedback,
            diagnosedMisconception = if (!isRight) question.targetedMisconception else null,
            underlyingPrinciple = question.rubricPrinciple.ifBlank { question.conceptName },
            verificationStatus = if (chosen != null) VerificationStatus.VERIFIED else VerificationStatus.UNVERIFIED
        )
    }

    fun computeSummary(
        scope: QuizScopeContext,
        questions: List<PracticeQuizQuestion>,
        answers: Map<String, QuizQuestionAnswer>,
        evaluations: Map<String, QuizEvaluationResult>,
        elapsedSeconds: Int
    ): QuizSessionSummary {
        val total = questions.size
        var correctCount = 0
        var partialCount = 0
        var hintsUsedCount = 0
        var totalScoreSum = 0f
        var answeredCount = 0
        val misconceptions = mutableListOf<String>()

        questions.forEach { q ->
            val ans = answers[q.id]
            val eval = evaluations[q.id]
            if (ans?.hintUsed == true) hintsUsedCount++
            if (ans?.hasResponse == true) answeredCount++
            if (eval != null) {
                totalScoreSum += eval.scoreFraction.coerceIn(0f, 1f)
                when {
                    eval.isCorrect -> correctCount++
                    eval.scoreFraction >= 0.4f -> partialCount++
                }
                if (!eval.isCorrect) {
                    val tag = eval.diagnosedMisconception?.takeIf { it.isNotBlank() }
                        ?: q.targetedMisconception?.takeIf { it.isNotBlank() }
                    if (tag != null) misconceptions.add(tag)
                }
            }
        }

        val scorePercent = if (total == 0) 0 else ((totalScoreSum / total) * 100f).roundToInt()
        val breakdowns = questions
            .groupBy { it.conceptName.ifBlank { scope.title } }
            .map { (concept, qList) ->
                var c = 0
                var p = 0
                qList.forEach { q ->
                    val ev = evaluations[q.id]
                    if (ev?.isCorrect == true) c++
                    else if ((ev?.scoreFraction ?: 0f) >= 0.4f) p++
                }
                QuizConceptBreakdown(
                    conceptName = concept,
                    knowledgeComponentId = qList.firstNotNullOfOrNull { it.knowledgeComponentId },
                    answeredCount = qList.count { evaluations.containsKey(it.id) },
                    correctCount = c,
                    partialCount = p
                )
            }

        val earnedMasteryUpgrade = scope.scopeType == QuizScopeType.LESSON &&
            !scope.masterySnapshot.isCourseSkillMastered &&
            total >= 3 &&
            scorePercent >= 80 &&
            hintsUsedCount == 0

        return QuizSessionSummary(
            totalQuestions = total,
            answeredCount = answeredCount,
            correctCount = correctCount,
            partialCount = partialCount,
            scorePercent = scorePercent,
            hintsUsedCount = hintsUsedCount,
            elapsedSeconds = elapsedSeconds,
            earnedMasteryUpgrade = earnedMasteryUpgrade,
            conceptBreakdowns = breakdowns,
            missedMisconceptions = misconceptions.distinct()
        )
    }

    fun buildMasterySnapshot(
        summaries: List<ConceptMasterySummary>,
        loggedMisconceptions: List<String>,
        isCourseSkillMastered: Boolean = false
    ): QuizMasterySnapshot {
        val totalIndependent = summaries.sumOf { it.eligibleIndependentAttempts }
        val totalCorrectIndependent = summaries.sumOf { it.independentlyCorrect }
        val totalAssisted = summaries.sumOf { it.assistedAttempts }
        val totalAttempts = totalIndependent + totalAssisted
        val rate = if (totalIndependent > 0) {
            (totalCorrectIndependent.toDouble() / totalIndependent.toDouble()) * 100.0
        } else null
        return QuizMasterySnapshot(
            successRatePercent = rate,
            totalAttempts = totalAttempts,
            independentAttempts = totalIndependent,
            assistedAttempts = totalAssisted,
            loggedMisconceptions = loggedMisconceptions.filter { it.isNotBlank() }.distinct(),
            isCourseSkillMastered = isCourseSkillMastered
        )
    }

    fun buildLessonContentDigest(
        skillName: String,
        skillDescription: String,
        lesson: CourseSkillLesson?
    ): String = buildString {
        appendLine("Lesson Topic: $skillName")
        if (skillDescription.isNotBlank()) appendLine("Overview: $skillDescription")
        if (lesson != null) {
            if (lesson.summaryOverview.isNotBlank()) appendLine("Summary: ${lesson.summaryOverview.take(500)}")
            lesson.resolvedSections().forEach { section ->
                val clipped = section.body.replace(Regex("""\s+"""), " ").trim().take(750)
                if (clipped.isNotBlank()) {
                    appendLine("[${section.title}]: $clipped")
                }
            }
            if (lesson.quickTakeaways.isNotEmpty()) {
                appendLine("Key Takeaways: ${lesson.quickTakeaways.joinToString("; ").take(400)}")
            }
            if (lesson.quickCheckQuestion.isNotBlank()) {
                appendLine("Avoid repeating this existing quick check verbatim: ${lesson.quickCheckQuestion.take(240)}")
            }
        }
    }.trim().take(3600)

    fun buildUnitContentDigest(unit: CourseCurriculumUnit): String = buildString {
        appendLine("Unit ${unit.unitNumber}: ${unit.title}")
        unit.skills.forEach { skill ->
            appendLine("- ${skill.name}: ${skill.description.ifBlank { skill.lesson?.summaryOverview.orEmpty() }.take(240)}")
            skill.formulaSnippet?.takeIf { it.isNotBlank() }?.let {
                appendLine("  Formula: $it")
            }
            skill.lesson?.quickTakeaways?.take(2)?.takeIf { it.isNotEmpty() }?.let {
                appendLine("  Takeaways: ${it.joinToString("; ").take(200)}")
            }
        }
    }.trim().take(3600)
}
