package com.spzgroup.spz

import com.spzgroup.spz.data.Reminder
import com.spzgroup.spz.reminders.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class ReminderSchedulerTest {

    // A moment in December 2025. 10 December 2025 is a Wednesday.
    private fun at(day: Int, hour: Int, minute: Int): Long = Calendar.getInstance().apply {
        set(2025, Calendar.DECEMBER, day, hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun reminder(days: Int) = Reminder(
        label = "Read before bed",
        type = "READING",
        hour = 21,
        minute = 0,
        days = days
    )

    @Test
    fun laterToday_ringsToday() {
        val next = ReminderScheduler.nextTriggerTime(reminder(Reminder.EVERY_DAY), now = at(10, 20, 0))

        assertEquals(at(10, 21, 0), next)
    }

    @Test
    fun alreadyPassedToday_ringsTomorrow() {
        val next = ReminderScheduler.nextTriggerTime(reminder(Reminder.EVERY_DAY), now = at(10, 22, 0))

        assertEquals(at(11, 21, 0), next)
    }

    @Test
    fun onlyMonday_waitsForNextMonday() {
        val mondayOnly = 0b0000001 // bit 0 = Monday

        val next = ReminderScheduler.nextTriggerTime(reminder(mondayOnly), now = at(10, 20, 0))

        assertEquals(at(15, 21, 0), next) // Monday, 15 December
    }

    @Test
    fun noDaysChosen_neverRings() {
        assertNull(ReminderScheduler.nextTriggerTime(reminder(0), now = at(10, 20, 0)))
    }
}