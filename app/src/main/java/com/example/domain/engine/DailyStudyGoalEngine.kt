package com.example.domain.engine

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

data class DailyActivityPoint(
    val dayLabel: String,
    val count: Int,
    val isToday: Boolean,
    val goalMet: Boolean
)

/**
 * Real, timestamp-derived daily study progress and streak state.
 * Never fabricates or extrapolates streak days or completion counts.
 */
data class DailyStudyGoalState(
    val completedToday: Int = 0,
    val dailyGoal: Int = 5,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val activeDaysLast7: List<Boolean> = List(7) { false },
    val dailyActivityLast7: List<DailyActivityPoint> = emptyList(),
    val goalMetToday: Boolean = false
) {
    val progressFraction: Float
        get() = if (dailyGoal <= 0) 0f else (completedToday.toFloat() / dailyGoal.toFloat()).coerceIn(0f, 1f)

    val remainingToday: Int
        get() = (dailyGoal - completedToday).coerceAtLeast(0)

    val totalLast7Days: Int
        get() = dailyActivityLast7.sumOf { it.count }
}

object DailyStudyGoalEngine {

    const val MIN_DAILY_GOAL = 3
    const val MAX_DAILY_GOAL = 25
    val GOAL_PRESETS = listOf(3, 5, 10, 15)

    /**
     * Computes daily study goal progress and streak strictly from real activity epoch timestamps.
     *
     * Rules:
     * - Only positive epoch millisecond timestamps (`> 0L`) are counted.
     * - `completedToday` is the count of real activity events occurring on `today`.
     * - `currentStreakDays` counts consecutive calendar days with >= 1 activity ending today,
     *   or ending yesterday if the user hasn't studied yet today (so a streak isn't prematurely wiped
     *   at 00:01 AM before they open the app).
     * - If neither today nor yesterday has activity, `currentStreakDays` is strictly `0`.
     */
    fun compute(
        eventTimestampsMillis: List<Long>,
        dailyGoal: Int,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DailyStudyGoalState {
        val safeGoal = dailyGoal.coerceIn(MIN_DAILY_GOAL, MAX_DAILY_GOAL)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val validTimestamps = eventTimestampsMillis.filter { it > 0L }
        val countsByDay = HashMap<LocalDate, Int>()
        for (ts in validTimestamps) {
            val day = Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
            if (!day.isAfter(today)) {
                countsByDay[day] = (countsByDay[day] ?: 0) + 1
            }
        }

        val dailyActivityLast7 = (6 downTo 0).map { offset ->
            val day = today.minusDays(offset.toLong())
            val count = countsByDay[day] ?: 0
            DailyActivityPoint(
                dayLabel = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(1),
                count = count,
                isToday = offset == 0,
                goalMet = count >= safeGoal
            )
        }

        if (validTimestamps.isEmpty()) {
            return DailyStudyGoalState(
                dailyGoal = safeGoal,
                dailyActivityLast7 = dailyActivityLast7
            )
        }

        val completedToday = countsByDay[today] ?: 0
        val activeDays = countsByDay.keys.sorted()

        val currentStreak = computeCurrentStreak(countsByDay.keys, today)
        val longestStreak = computeLongestStreak(activeDays)
        val activeLast7 = dailyActivityLast7.map { it.count > 0 }

        return DailyStudyGoalState(
            completedToday = completedToday,
            dailyGoal = safeGoal,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            activeDaysLast7 = activeLast7,
            dailyActivityLast7 = dailyActivityLast7,
            goalMetToday = completedToday >= safeGoal
        )
    }

    private fun computeCurrentStreak(activeDays: Set<LocalDate>, today: LocalDate): Int {
        var anchor = when {
            activeDays.contains(today) -> today
            activeDays.contains(today.minusDays(1)) -> today.minusDays(1)
            else -> return 0
        }
        var streak = 0
        while (activeDays.contains(anchor)) {
            streak++
            anchor = anchor.minusDays(1)
        }
        return streak
    }

    private fun computeLongestStreak(sortedDays: List<LocalDate>): Int {
        if (sortedDays.isEmpty()) return 0
        var longest = 1
        var run = 1
        for (i in 1 until sortedDays.size) {
            if (sortedDays[i] == sortedDays[i - 1].plusDays(1)) {
                run++
                if (run > longest) longest = run
            } else {
                run = 1
            }
        }
        return longest
    }
}
