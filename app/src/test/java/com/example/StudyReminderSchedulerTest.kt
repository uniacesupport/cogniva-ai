package com.example

import com.example.domain.reminders.StudyReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class StudyReminderSchedulerTest {

    @Test
    fun formatTimeLabel_formats12HourClockAccurately() {
        assertEquals("12:00 AM", StudyReminderScheduler.formatTimeLabel(0, 0))
        assertEquals("8:00 AM", StudyReminderScheduler.formatTimeLabel(8, 0))
        assertEquals("12:30 PM", StudyReminderScheduler.formatTimeLabel(12, 30))
        assertEquals("7:05 PM", StudyReminderScheduler.formatTimeLabel(19, 5))
        assertEquals("9:00 PM", StudyReminderScheduler.formatTimeLabel(21, 0))
    }

    @Test
    fun computeNextTriggerMillis_schedulesTodayWhenFutureAndTomorrowWhenPast() {
        val morning = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val eveningSameDay = StudyReminderScheduler.computeNextTriggerMillis(19, 0, nowMillis = morning)
        val eveningCal = Calendar.getInstance().apply { timeInMillis = eveningSameDay }
        assertEquals(10, eveningCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(19, eveningCal.get(Calendar.HOUR_OF_DAY))
        assertTrue(eveningSameDay > morning)

        val pastMorning = StudyReminderScheduler.computeNextTriggerMillis(8, 0, nowMillis = morning)
        val nextDayCal = Calendar.getInstance().apply { timeInMillis = pastMorning }
        assertEquals(11, nextDayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, nextDayCal.get(Calendar.HOUR_OF_DAY))
        assertTrue(pastMorning > morning)
    }
}
