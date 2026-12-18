package com.example.domain.engine

import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.FlashcardRecallStatus
import com.example.domain.model.ConceptStruggleProfile
import com.example.domain.model.StruggleProfileEngine
import com.example.domain.model.StruggleTrend
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

enum class ReviewQuality(
    val sm2Score: Int,
    val label: String
) {
    AGAIN(1, "Missed"),
    HARD(3, "Hard"),
    GOOD(4, "Good"),
    EASY(5, "Mastered");

    companion object {
        fun fromGotIt(gotIt: Boolean): ReviewQuality = if (gotIt) GOOD else AGAIN
    }
}

data class SpacedRepetitionItem(
    val id: String,
    val userId: String = "",
    val courseId: String? = null,
    val unitId: String? = null,
    val skillId: String? = null,
    val cardId: String? = null,
    val conceptKey: String,
    val conceptName: String,
    val discipline: String,
    val frontPrompt: String,
    val backAnswer: String,
    val hint: String = "",
    val formulaNote: String? = null,
    val easeFactor: Double = 2.5,
    val intervalDays: Int = 0,
    val repetitions: Int = 0,
    val lastQuality: Int = 0,
    val nextReviewAtMillis: Long = System.currentTimeMillis(),
    val lastReviewedAtMillis: Long = 0L,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun isDue(nowMillis: Long = System.currentTimeMillis()): Boolean =
        nextReviewAtMillis <= nowMillis
}

object SpacedRepetitionEngine {

    private val ONE_DAY_MS = TimeUnit.DAYS.toMillis(1)
    private val FOUR_HOURS_MS = TimeUnit.HOURS.toMillis(4)

    fun itemIdForFlashcard(courseId: String, unitId: String, cardId: String): String =
        "fc_${sanitizeId(courseId)}_${sanitizeId(unitId)}_${sanitizeId(cardId)}"

    fun itemIdForConceptMistake(conceptKey: String): String =
        "err_${sanitizeId(conceptKey)}"

    fun scheduleNextReview(
        current: SpacedRepetitionItem,
        quality: ReviewQuality,
        struggleProfile: ConceptStruggleProfile? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): SpacedRepetitionItem {
        val q = quality.sm2Score.coerceIn(0, 5)
        val rawEase = current.easeFactor + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02))
        val newEase = max(1.3, rawEase)

        val (nextReps, baseDays) = if (q < 3) {
            0 to 0
        } else {
            val reps = current.repetitions + 1
            val days = when (reps) {
                1 -> 1
                2 -> if (quality == ReviewQuality.EASY) 6 else 4
                else -> max(1, (current.intervalDays * newEase).roundToInt())
            }
            reps to days
        }

        // Struggle-weighted interval adjustment: repeated struggles resurface sooner.
        val struggleMultiplier = when {
            q < 3 -> 1.0
            struggleProfile?.trend == StruggleTrend.REPEATED_STRUGGLE -> 0.65
            struggleProfile?.trend == StruggleTrend.STAGNATING -> 0.8
            quality == ReviewQuality.HARD -> 0.75
            quality == ReviewQuality.EASY -> 1.2
            else -> 1.0
        }

        val adjustedDays = if (q < 3) {
            0
        } else {
            max(1, (baseDays * struggleMultiplier).roundToInt())
        }

        val nextReviewMillis = if (adjustedDays == 0) {
            nowMillis + FOUR_HOURS_MS
        } else {
            nowMillis + adjustedDays * ONE_DAY_MS
        }

        return current.copy(
            easeFactor = newEase,
            intervalDays = adjustedDays,
            repetitions = nextReps,
            lastQuality = q,
            nextReviewAtMillis = nextReviewMillis,
            lastReviewedAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
    }

    fun previewNextIntervalLabel(
        current: SpacedRepetitionItem,
        quality: ReviewQuality,
        struggleProfile: ConceptStruggleProfile? = null
    ): String {
        val simulated = scheduleNextReview(current, quality, struggleProfile, nowMillis = 0L)
        return formatIntervalLabel(simulated.intervalDays)
    }

    fun formatIntervalLabel(intervalDays: Int): String = when {
        intervalDays <= 0 -> "4 hrs"
        intervalDays == 1 -> "1 day"
        else -> "$intervalDays days"
    }

    fun syncItemsFromCourses(
        courses: List<CognivaCourse>,
        existingById: Map<String, SpacedRepetitionItem>,
        userId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<SpacedRepetitionItem> {
        val generated = mutableMapOf<String, SpacedRepetitionItem>()
        existingById.values.forEach { generated[it.id] = it }

        courses.forEach { course ->
            course.units.forEach { unit ->
                unit.flashcards.forEach { card ->
                    val itemId = itemIdForFlashcard(course.id, unit.id, card.id)
                    if (!generated.containsKey(itemId)) {
                        val conceptKey = StruggleProfileEngine.canonicalConceptKey(
                            card.skillName.ifBlank { unit.title },
                            course.discipline.label
                        )
                        val initialInterval = when (card.recallStatus) {
                            FlashcardRecallStatus.MASTERED -> 3
                            FlashcardRecallStatus.NEEDS_REVIEW -> 0
                            FlashcardRecallStatus.UNREVIEWED -> 0
                        }
                        val nextAt = if (initialInterval > 0) {
                            nowMillis + initialInterval * ONE_DAY_MS
                        } else {
                            nowMillis
                        }
                        generated[itemId] = SpacedRepetitionItem(
                            id = itemId,
                            userId = userId,
                            courseId = course.id,
                            unitId = unit.id,
                            skillId = unit.skills.firstOrNull {
                                it.name.equals(card.skillName, ignoreCase = true)
                            }?.id,
                            cardId = card.id,
                            conceptKey = conceptKey,
                            conceptName = card.skillName.ifBlank { unit.title },
                            discipline = course.discipline.label,
                            frontPrompt = card.frontPrompt,
                            backAnswer = card.backAnswer,
                            hint = card.hint,
                            formulaNote = card.formulaNote,
                            intervalDays = initialInterval,
                            repetitions = if (card.recallStatus == FlashcardRecallStatus.MASTERED) 1 else 0,
                            nextReviewAtMillis = nextAt,
                            updatedAtMillis = nowMillis
                        )
                    }
                }
            }
        }
        return generated.values.toList()
    }

    fun buildDueQueue(
        items: List<SpacedRepetitionItem>,
        profiles: List<ConceptStruggleProfile>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<SpacedRepetitionItem> {
        val profileByKey = profiles.associateBy { it.conceptKey }
        return items
            .filter { it.isDue(nowMillis) }
            .sortedWith(
                compareByDescending<SpacedRepetitionItem> { item ->
                    val trend = profileByKey[item.conceptKey]?.trend
                    when (trend) {
                        StruggleTrend.REPEATED_STRUGGLE -> 3
                        StruggleTrend.STAGNATING -> 2
                        StruggleTrend.IMPROVING -> 1
                        else -> 0
                    }
                }.thenBy { it.nextReviewAtMillis }
            )
    }

    private fun sanitizeId(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36).ifBlank { "x" }
}
