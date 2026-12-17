package com.example.domain.engine

import com.example.domain.ai.ExampleGenerationIntent
import com.example.domain.ai.LessonExample
import com.example.domain.ai.LessonPracticeEvaluation
import com.example.domain.ai.LessonPracticeQuestion
import com.example.domain.model.VerificationStatus
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

data class LessonCheckpointAttemptState(
    val selectedChoiceIndex: Int? = null,
    val textAnswer: String = "",
    val isHintVisible: Boolean = false,
    val usedHint: Boolean = false,
    val isEvaluating: Boolean = false,
    val evaluation: LessonPracticeEvaluation? = null
)

object LessonAdaptiveSupport {
    const val MAX_EXAMPLES_PER_SKILL = 8

    /**
     * Recommends the most helpful next example intent strictly from verified student evidence
     * (recent failed attempts/misconceptions, checkpoint struggles, or independent mastery progression).
     * Returns null under ZeroMock Policy when no real evidence is available.
     */
    fun suggestedExampleIntent(
        misconceptions: List<String>,
        failedCheckpointsCount: Int,
        hintsUsedCount: Int,
        independentPassedCount: Int,
        totalCheckpointsCount: Int,
        existingExamples: List<LessonExample>
    ): ExampleGenerationIntent? {
        if (existingExamples.size >= MAX_EXAMPLES_PER_SKILL) return null

        val hasRealStruggle = misconceptions.isNotEmpty() || failedCheckpointsCount > 0 || hintsUsedCount > 0
        if (hasRealStruggle) {
            val alreadyGeneratedSimpler = existingExamples.any { it.intentTag == ExampleGenerationIntent.SIMPLER }
            return if (!alreadyGeneratedSimpler && (misconceptions.size >= 2 || failedCheckpointsCount >= 2 || hintsUsedCount >= 2)) {
                ExampleGenerationIntent.SIMPLER
            } else if (existingExamples.none { it.intentTag == ExampleGenerationIntent.DIFFERENT_VARIATION }) {
                ExampleGenerationIntent.DIFFERENT_VARIATION
            } else {
                ExampleGenerationIntent.SIMPLER
            }
        }

        if (totalCheckpointsCount > 0 && independentPassedCount >= totalCheckpointsCount) {
            return if (existingExamples.none { it.intentTag == ExampleGenerationIntent.MORE_CHALLENGING }) {
                ExampleGenerationIntent.MORE_CHALLENGING
            } else if (existingExamples.none { it.intentTag == ExampleGenerationIntent.REAL_WORLD_APPLICATION }) {
                ExampleGenerationIntent.REAL_WORLD_APPLICATION
            } else {
                null
            }
        }

        return null
    }

    /**
     * Strict mastery integrity gate: returns true ONLY when every checkpoint in the lesson
     * has been answered correctly WITHOUT revealing a hint.
     */
    fun areAllCheckpointsPassedIndependently(
        questions: List<LessonPracticeQuestion>,
        statesByQuestionId: Map<String, LessonCheckpointAttemptState>
    ): Boolean {
        if (questions.isEmpty()) return false
        return questions.all { question ->
            val state = statesByQuestionId[question.id] ?: return@all false
            val eval = state.evaluation ?: return@all false
            eval.isCorrect && !state.usedHint
        }
    }

    /**
     * Evaluates deterministic numeric responses (integers, decimals, scientific notation like
     * `4.005e-5` or `4.005 x 10^-5`, simple fractions `3/4`) against an accepted value & tolerance.
     * Returns null only when input cannot be parsed cleanly (or needs AI interpretation).
     */
    fun evaluateNumericPracticeAnswer(
        rawInput: String,
        acceptedValue: Double,
        toleranceFraction: Double = 0.03,
        expectedUnit: String? = null,
        explanation: String = ""
    ): LessonPracticeEvaluation? {
        val cleaned = rawInput.trim()
        if (cleaned.isEmpty()) return null

        val parsedResult = parseFlexibleNumericWithSuffix(cleaned) ?: return null
        val parsed = parsedResult.first
        val trailingSuffix = parsedResult.second
        val allowedDelta = max(abs(acceptedValue) * toleranceFraction.coerceAtLeast(0.005), 1e-12)
        val numericMatch = abs(parsed - acceptedValue) <= allowedDelta

        val unitNormExpected = normalizeUnitToken(expectedUnit)
        if (numericMatch && unitNormExpected != null) {
            val normalizedSuffixLower = trailingSuffix.lowercase(Locale.ROOT)
                .replace("ω", "ohm")
                .replace("Ω", "ohm")
                .replace("µ", "u")
                .replace("μ", "u")
            val unitMatched = normalizedSuffixLower.contains(unitNormExpected)
            if (!unitMatched) {
                return LessonPracticeEvaluation(
                    isCorrect = false,
                    scoreFraction = 0.6f,
                    feedbackText = "Your numerical value (${formatCompactNumber(parsed)}) is within tolerance, but include or check the required unit ($expectedUnit).",
                    diagnosedMisconception = "Missing or mismatched physical unit ($expectedUnit)",
                    verificationStatus = VerificationStatus.VERIFIED
                )
            }
        }

        return if (numericMatch) {
            LessonPracticeEvaluation(
                isCorrect = true,
                scoreFraction = 1.0f,
                feedbackText = if (explanation.isNotBlank()) {
                    explanation
                } else {
                    "Correct calculation (${formatCompactNumber(acceptedValue)}${expectedUnit?.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()})."
                },
                diagnosedMisconception = null,
                verificationStatus = VerificationStatus.VERIFIED
            )
        } else {
            LessonPracticeEvaluation(
                isCorrect = false,
                scoreFraction = 0f,
                feedbackText = buildString {
                    append("Your value (${formatCompactNumber(parsed)}) differs from the expected result (${formatCompactNumber(acceptedValue)}")
                    expectedUnit?.takeIf { it.isNotBlank() }?.let { append(" $it") }
                    append(").")
                    if (explanation.isNotBlank()) {
                        append("\n\n")
                        append(explanation)
                    }
                },
                diagnosedMisconception = "Numerical calculation or order-of-magnitude discrepancy",
                verificationStatus = VerificationStatus.VERIFIED
            )
        }
    }

    internal fun parseFlexibleNumeric(rawInput: String): Double? =
        parseFlexibleNumericWithSuffix(rawInput)?.first

    private fun parseFlexibleNumericWithSuffix(rawInput: String): Pair<Double, String>? {
        val s = rawInput.trim()
            .replace(",", "")
            .replace("−", "-")
            .replace("–", "-")
            .replace("×", "*")
            .replace("·", "*")
            .replace("^{", "^")
            .replace("}", "")
            .replace(Regex("""\s+"""), " ")

        val sciRegex = Regex("""^([+-]?\d+(?:\.\d+)?)\s*(?:[xX*]\s*10\^|[eE])\s*\(?([+-]?\d+)\)?""")
        sciRegex.find(s)?.let { m ->
            val mantissa = m.groupValues[1].toDoubleOrNull() ?: return@let
            val exp = m.groupValues[2].toIntOrNull() ?: return@let
            val value = mantissa * 10.0.pow(exp)
            val suffix = s.substring(m.range.last + 1).trim()
            return value to suffix
        }

        val fractionRegex = Regex("""^([+-]?\d+(?:\.\d+)?)\s*/\s*([+-]?\d+(?:\.\d+)?)""")
        fractionRegex.find(s)?.let { m ->
            val num = m.groupValues[1].toDoubleOrNull() ?: return@let
            val den = m.groupValues[2].toDoubleOrNull() ?: return@let
            if (abs(den) > 1e-15) {
                val suffix = s.substring(m.range.last + 1).trim()
                return (num / den) to suffix
            }
        }

        val plainRegex = Regex("""^([+-]?(?:\d+\.?\d*|\.\d+))""")
        plainRegex.find(s)?.let { m ->
            val value = m.groupValues[1].toDoubleOrNull() ?: return@let
            val suffix = s.substring(m.range.last + 1).trim()
            return value to suffix
        }
        return null
    }

    private fun normalizeUnitToken(rawUnit: String?): String? {
        val u = rawUnit?.trim()?.lowercase(Locale.ROOT)
            ?.replace("ω", "ohm")
            ?.replace("Ω", "ohm")
            ?.replace("µ", "u")
            ?.replace("μ", "u")
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return u
    }

    private fun formatCompactNumber(value: Double): String {
        if (abs(value) >= 1e5 || (abs(value) > 0.0 && abs(value) < 1e-3)) {
            return String.format(Locale.ROOT, "%.4e", value)
        }
        val rounded = String.format(Locale.ROOT, "%.4f", value)
        return rounded.trimEnd('0').trimEnd('.')
    }
}
