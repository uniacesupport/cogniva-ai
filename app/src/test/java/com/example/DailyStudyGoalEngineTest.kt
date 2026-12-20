package com.example

import com.example.domain.engine.DailyStudyGoalEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DailyStudyGoalEngineTest {

    private val zone = ZoneId.of("UTC")

    private fun epochAt(date: LocalDate, hour: Int = 12): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun emptyActivityProducesZeroStreakAndZeroProgress() {
        val state = DailyStudyGoalEngine.compute(
            eventTimestampsMillis = emptyList(),
            dailyGoal = 5,
            nowMillis = epochAt(LocalDate.of(2026, 12, 18)),
            zoneId = zone
        )
        assertEquals(0, state.completedToday)
        assertEquals(0, state.currentStreakDays)
        assertEquals(0, state.longestStreakDays)
        assertEquals(0f, state.progressFraction, 0.001f)
        assertFalse(state.goalMetToday)
        assertTrue(state.activeDaysLast7.none { it })
        assertEquals(7, state.dailyActivityLast7.size)
        assertEquals(0, state.totalLast7Days)
        assertTrue(state.dailyActivityLast7.last().isToday)
        assertTrue(state.dailyActivityLast7.all { it.count == 0 && !it.goalMet })
    }

    @Test
    fun consecutiveDaysEndingTodayComputeRealStreakAndGoalMet() {
        val today = LocalDate.of(2026, 12, 18)
        val timestamps = listOf(
            epochAt(today.minusDays(2), 9),
            epochAt(today.minusDays(1), 14),
            epochAt(today, 8),
            epochAt(today, 10),
            epochAt(today, 12)
        )
        val state = DailyStudyGoalEngine.compute(
            eventTimestampsMillis = timestamps,
            dailyGoal = 3,
            nowMillis = epochAt(today, 18),
            zoneId = zone
        )
        assertEquals(3, state.completedToday)
        assertEquals(3, state.currentStreakDays)
        assertEquals(3, state.longestStreakDays)
        assertEquals(1f, state.progressFraction, 0.001f)
        assertTrue(state.goalMetToday)
        assertEquals(listOf(false, false, false, false, true, true, true), state.activeDaysLast7)
        assertEquals(5, state.totalLast7Days)
        assertEquals(listOf(0, 0, 0, 0, 1, 1, 3), state.dailyActivityLast7.map { it.count })
        assertTrue(state.dailyActivityLast7.last().isToday)
        assertTrue(state.dailyActivityLast7.last().goalMet)
        assertFalse(state.dailyActivityLast7[4].goalMet)
    }

    @Test
    fun activeYesterdayWithoutTodayPreservesStreakUntilEndOfDay() {
        val today = LocalDate.of(2026, 12, 18)
        val timestamps = listOf(
            epochAt(today.minusDays(2), 9),
            epochAt(today.minusDays(1), 15)
        )
        val state = DailyStudyGoalEngine.compute(
            eventTimestampsMillis = timestamps,
            dailyGoal = 5,
            nowMillis = epochAt(today, 7),
            zoneId = zone
        )
        assertEquals(0, state.completedToday)
        assertEquals(2, state.currentStreakDays)
        assertEquals(2, state.longestStreakDays)
        assertFalse(state.goalMetToday)
    }

    @Test
    fun missedDayResetsCurrentStreakWhileKeepingHistoricalLongest() {
        val today = LocalDate.of(2026, 12, 18)
        val timestamps = listOf(
            epochAt(today.minusDays(10)),
            epochAt(today.minusDays(9)),
            epochAt(today.minusDays(8)),
            epochAt(today.minusDays(7)),
            epochAt(today.minusDays(3))
        )
        val state = DailyStudyGoalEngine.compute(
            eventTimestampsMillis = timestamps,
            dailyGoal = 5,
            nowMillis = epochAt(today),
            zoneId = zone
        )
        assertEquals(0, state.currentStreakDays)
        assertEquals(4, state.longestStreakDays)
    }

    @Test
    fun goalIsClampedAndProgressDoesNotExceedOne() {
        val today = LocalDate.of(2026, 12, 18)
        val timestamps = List(10) { idx -> epochAt(today, 8 + idx) }
        val low = DailyStudyGoalEngine.compute(timestamps, dailyGoal = 1, nowMillis = epochAt(today, 22), zoneId = zone)
        assertEquals(DailyStudyGoalEngine.MIN_DAILY_GOAL, low.dailyGoal)
        assertEquals(1f, low.progressFraction, 0.001f)
        assertEquals(0, low.remainingToday)
    }
}
