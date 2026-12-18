package com.example.domain.model

import com.example.data.local.entity.LearningAttemptEntity
import com.example.domain.ai.ExampleGenerationIntent
import java.util.Locale

enum class ErrorCategory(
    val label: String,
    val shortLabel: String
) {
    CONCEPTUAL_MISUNDERSTANDING("Conceptual Misunderstanding", "Conceptual"),
    CALCULATION_ERROR("Calculation / Algebra Error", "Calculation"),
    KNOWLEDGE_GAP("Knowledge / Definition Gap", "Knowledge Gap"),
    CARELESS_MISTAKE("Careless / Unit / Sign Slip", "Careless Slip"),
    NONE("Verified Understanding", "None");

    companion object {
        fun fromNameOrNull(raw: String?): ErrorCategory? {
            if (raw.isNullOrBlank()) return null
            val norm = raw.trim().uppercase(Locale.ROOT)
            return entries.firstOrNull { it.name == norm }
        }

        fun classify(
            rawCategory: String? = null,
            misconception: String? = null,
            methodCorrect: Boolean? = null,
            calculationCorrect: Boolean? = null,
            unitCorrect: Boolean? = null,
            missingInformation: String? = null,
            usedHintOrClarification: Boolean = false
        ): ErrorCategory {
            fromNameOrNull(rawCategory)?.let { if (it != NONE) return it }
            val joined = listOfNotNull(misconception, missingInformation)
                .joinToString(" ")
                .lowercase(Locale.ROOT)

            if (methodCorrect == false) return CONCEPTUAL_MISUNDERSTANDING
            if (calculationCorrect == false && (methodCorrect == true || methodCorrect == null)) {
                return CALCULATION_ERROR
            }
            if (unitCorrect == false && methodCorrect == true && calculationCorrect != false) {
                return CARELESS_MISTAKE
            }
            if (listOf("concept", "law", "principle", "confused", "wrong formula", "direction", "theorem").any { it in joined }) {
                return CONCEPTUAL_MISUNDERSTANDING
            }
            if (listOf("arithmetic", "algebra", "comput", "evaluat", "simplif", "derivative", "integral", "solve for").any { it in joined }) {
                return CALCULATION_ERROR
            }
            if (listOf("sign", "unit", "round", "decimal", "typo", "forgot unit", "missing unit", "negative sign").any { it in joined }) {
                return CARELESS_MISTAKE
            }
            if (usedHintOrClarification || listOf("definition", "recall", "missing", "forgot", "unknown", "blank").any { it in joined }) {
                return KNOWLEDGE_GAP
            }
            return KNOWLEDGE_GAP
        }
    }
}

enum class StruggleSource(val label: String) {
    COURSE_CHECKPOINT("Lesson Checkpoint"),
    SOCRATIC_TUTORING("Socratic Tutor"),
    PRACTICE_DRILL("Active Recall Drill"),
    PRACTICE_QUIZ("Adaptive Quiz"),
    EXAM_MODE("Exam Mode"),
    FLASHCARD_RECALL("Flashcard Recall");

    companion object {
        fun fromName(raw: String?): StruggleSource =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: COURSE_CHECKPOINT
    }
}

enum class StruggleTrend(val label: String) {
    REPEATED_STRUGGLE("Repeated Struggle"),
    STAGNATING("Stagnating"),
    IMPROVING("Improving"),
    MASTERED("Mastered")
}

data class StruggleEvent(
    val id: String,
    val userId: String = "",
    val courseId: String? = null,
    val skillId: String? = null,
    val conceptKey: String,
    val conceptName: String,
    val discipline: String,
    val topic: String,
    val source: StruggleSource,
    val isCorrect: Boolean,
    val wasIndependent: Boolean,
    val errorCategory: ErrorCategory,
    val misconceptionDetail: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class ConceptStruggleProfile(
    val conceptKey: String,
    val conceptName: String,
    val discipline: String,
    val topic: String,
    val totalAttempts: Int,
    val independentAttempts: Int,
    val errorCount: Int,
    val recentSuccessRate: Double,
    val errorBreakdown: Map<ErrorCategory, Int>,
    val dominantErrorCategory: ErrorCategory,
    val trend: StruggleTrend,
    val masteryScore: Double,
    val topMisconceptions: List<String>,
    val sourcesObserved: Set<StruggleSource>,
    val lastAttemptAtMillis: Long
) {
    val needsAttention: Boolean
        get() = errorCount > 0 && trend != StruggleTrend.MASTERED

    val recommendedExampleIntent: ExampleGenerationIntent
        get() = when (dominantErrorCategory) {
            ErrorCategory.CONCEPTUAL_MISUNDERSTANDING -> ExampleGenerationIntent.SIMPLER
            ErrorCategory.CALCULATION_ERROR -> ExampleGenerationIntent.DIFFERENT_VARIATION
            ErrorCategory.KNOWLEDGE_GAP -> ExampleGenerationIntent.REAL_WORLD_APPLICATION
            ErrorCategory.CARELESS_MISTAKE -> ExampleGenerationIntent.DIFFERENT_VARIATION
            ErrorCategory.NONE -> ExampleGenerationIntent.MORE_CHALLENGING
        }
}

object StruggleProfileEngine {

    fun canonicalConceptKey(conceptName: String, discipline: String): String {
        val cleanConcept = conceptName.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "general" }
        val cleanDisc = discipline.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "general" }
        return "${cleanDisc}__$cleanConcept"
    }

    fun buildProfiles(
        events: List<StruggleEvent>,
        legacyAttempts: List<LearningAttemptEntity> = emptyList()
    ): List<ConceptStruggleProfile> {
        val mergedEvents = buildList {
            addAll(events)
            val existingKeysAndTimes = events.map { "${it.conceptKey}:${it.timestamp / 1000L}" }.toSet()
            legacyAttempts.forEach { attempt ->
                val cKey = canonicalConceptKey(attempt.conceptName, attempt.discipline)
                val bucketKey = "$cKey:${attempt.timestamp / 1000L}"
                if (bucketKey !in existingKeysAndTimes) {
                    val errCat = if (attempt.isCorrect && attempt.isEligibleIndependent) {
                        ErrorCategory.NONE
                    } else {
                        ErrorCategory.classify(
                            misconception = attempt.misconceptionTag,
                            usedHintOrClarification = attempt.usedHint || attempt.clarificationRequested
                        )
                    }
                    add(
                        StruggleEvent(
                            id = "att_${attempt.id}",
                            courseId = null,
                            skillId = null,
                            conceptKey = cKey,
                            conceptName = attempt.conceptName,
                            discipline = attempt.discipline,
                            topic = attempt.topic,
                            source = StruggleSource.SOCRATIC_TUTORING,
                            isCorrect = attempt.isCorrect,
                            wasIndependent = attempt.isEligibleIndependent,
                            errorCategory = errCat,
                            misconceptionDetail = attempt.misconceptionTag,
                            timestamp = attempt.timestamp
                        )
                    )
                }
            }
        }

        if (mergedEvents.isEmpty()) return emptyList()

        return mergedEvents
            .groupBy { it.conceptKey }
            .map { (key, group) ->
                val sorted = group.sortedBy { it.timestamp }
                val latest = sorted.last()
                val total = sorted.size
                val independentOnly = sorted.filter { it.wasIndependent }
                val errorEvents = sorted.filter { !it.isCorrect || !it.wasIndependent && it.errorCategory != ErrorCategory.NONE }
                val breakdown = errorEvents
                    .filter { it.errorCategory != ErrorCategory.NONE }
                    .groupingBy { it.errorCategory }
                    .eachCount()

                val dominantError = breakdown.maxByOrNull { it.value }?.key
                    ?: if (errorEvents.isNotEmpty()) ErrorCategory.KNOWLEDGE_GAP else ErrorCategory.NONE

                val recentWindow = sorted.takeLast(5)
                val recentIndepSuccess = recentWindow.count { it.isCorrect && it.wasIndependent }.toDouble() /
                    recentWindow.size.coerceAtLeast(1)

                val allIndepSuccess = if (independentOnly.isNotEmpty()) {
                    independentOnly.count { it.isCorrect }.toDouble() / independentOnly.size
                } else {
                    0.0
                }
                val masteryScore = ((recentIndepSuccess * 0.65) + (allIndepSuccess * 0.35)).coerceIn(0.0, 1.0)
                val trend = computeTrend(
                    chronologicalOutcomes = sorted.map { it.isCorrect && it.wasIndependent },
                    recentErrorCount = sorted.takeLast(4).count { !it.isCorrect }
                )

                val misconceptions = sorted
                    .mapNotNull { it.misconceptionDetail?.trim()?.takeIf { msg -> msg.isNotBlank() } }
                    .distinct()
                    .takeLast(4)
                    .reversed()

                ConceptStruggleProfile(
                    conceptKey = key,
                    conceptName = latest.conceptName,
                    discipline = latest.discipline,
                    topic = latest.topic,
                    totalAttempts = total,
                    independentAttempts = independentOnly.size,
                    errorCount = sorted.count { !it.isCorrect },
                    recentSuccessRate = recentIndepSuccess,
                    errorBreakdown = breakdown,
                    dominantErrorCategory = dominantError,
                    trend = trend,
                    masteryScore = masteryScore,
                    topMisconceptions = misconceptions,
                    sourcesObserved = sorted.map { it.source }.toSet(),
                    lastAttemptAtMillis = latest.timestamp
                )
            }
            .sortedWith(
                compareBy<ConceptStruggleProfile> {
                    when (it.trend) {
                        StruggleTrend.REPEATED_STRUGGLE -> 0
                        StruggleTrend.STAGNATING -> 1
                        StruggleTrend.IMPROVING -> 2
                        StruggleTrend.MASTERED -> 3
                    }
                }.thenByDescending { it.errorCount }
                    .thenBy { it.masteryScore }
            )
    }

    internal fun computeTrend(
        chronologicalOutcomes: List<Boolean>,
        recentErrorCount: Int
    ): StruggleTrend {
        if (chronologicalOutcomes.isEmpty()) return StruggleTrend.STAGNATING
        val recent = chronologicalOutcomes.takeLast(3)
        val recentCorrect = recent.count { it }
        if (chronologicalOutcomes.size >= 2 && recentCorrect == recent.size) {
            return StruggleTrend.MASTERED
        }
        if (chronologicalOutcomes.size >= 4) {
            val mid = chronologicalOutcomes.size / 2
            val earlyRate = chronologicalOutcomes.take(mid).count { it }.toDouble() / mid
            val lateRate = chronologicalOutcomes.drop(mid).count { it }.toDouble() /
                (chronologicalOutcomes.size - mid)
            if (lateRate - earlyRate >= 0.25) return StruggleTrend.IMPROVING
        } else if (chronologicalOutcomes.lastOrNull() == true && recentErrorCount <= 1 && chronologicalOutcomes.any { !it }) {
            return StruggleTrend.IMPROVING
        }
        return if (recentErrorCount >= 2 || (chronologicalOutcomes.size == 1 && !chronologicalOutcomes.first())) {
            StruggleTrend.REPEATED_STRUGGLE
        } else {
            StruggleTrend.STAGNATING
        }
    }

    fun buildTargetedMisconceptionContext(
        profiles: List<ConceptStruggleProfile>,
        topicOrSkill: String
    ): List<String> {
        val needle = topicOrSkill.trim().lowercase(Locale.ROOT)
        val relevant = profiles.filter { p ->
            needle.isBlank() ||
                p.conceptName.lowercase(Locale.ROOT).contains(needle) ||
                needle.contains(p.conceptName.lowercase(Locale.ROOT)) ||
                p.topic.lowercase(Locale.ROOT).contains(needle)
        }.ifEmpty { profiles.filter { it.trend == StruggleTrend.REPEATED_STRUGGLE }.take(3) }

        return relevant.take(4).flatMap { profile ->
            val tag = "${profile.conceptName} [${profile.dominantErrorCategory.shortLabel} · ${profile.trend.label}]"
            if (profile.topMisconceptions.isNotEmpty()) {
                profile.topMisconceptions.take(2).map { "$tag: $it" }
            } else if (profile.errorCount > 0) {
                listOf(tag)
            } else {
                emptyList()
            }
        }
    }
}
