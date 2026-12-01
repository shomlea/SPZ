package com.spzgroup.spz

import com.spzgroup.spz.data.DailyProgress
import com.spzgroup.spz.data.ProgressStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ProgressStatsTest {

    // A fixed "today", so the tests give the same result on any day: Wednesday, 10 December 2025
    private fun today(): Calendar = Calendar.getInstance().apply {
        set(2025, Calendar.DECEMBER, 10, 12, 0, 0)
    }

    // A daily_progress row for "n days before today"
    private fun daysAgo(n: Int, reading: Int, listening: Int = 0): DailyProgress {
        val day = today().apply { add(Calendar.DAY_OF_YEAR, -n) }
        return DailyProgress(ProgressStats.dateKey(day), reading, listening)
    }

    @Test
    fun lastSevenDays_fillsMissingDaysWithZero() {
        val history = listOf(daysAgo(0, reading = 15), daysAgo(3, reading = 5, listening = 10))

        val week = ProgressStats.lastSevenDays(history, today())

        assertEquals(7, week.size)
        assertEquals("Thu", week.first().dayLabel) // 4 December
        assertEquals("Wed", week.last().dayLabel) // today
        assertEquals(15, week[6].readingMinutes)
        assertEquals(5, week[3].readingMinutes)
        assertEquals(10, week[3].listeningMinutes)
        assertEquals(0, week[0].readingMinutes)
    }

    @Test
    fun streak_countsDaysInARow() {
        val history = listOf(daysAgo(0, 20), daysAgo(1, 25), daysAgo(2, 30))

        assertEquals(3, ProgressStats.streak(history, readingGoal = 20, listeningGoal = 20, today = today()))
    }

    @Test
    fun streak_unfinishedTodayDoesNotBreakIt() {
        val history = listOf(daysAgo(0, 5), daysAgo(1, 20), daysAgo(2, 20))

        assertEquals(2, ProgressStats.streak(history, readingGoal = 20, listeningGoal = 20, today = today()))
    }

    @Test
    fun streak_stopsAtAMissedDay() {
        val history = listOf(daysAgo(0, 20), daysAgo(2, 20)) // nothing yesterday

        assertEquals(1, ProgressStats.streak(history, readingGoal = 20, listeningGoal = 20, today = today()))
    }

    @Test
    fun goalReached_eitherGoalIsEnough() {
        val onlyListening = DailyProgress("2025-12-10", readingMinutes = 0, listeningMinutes = 30)

        assertTrue(ProgressStats.goalReached(onlyListening, readingGoal = 20, listeningGoal = 30))
        assertFalse(ProgressStats.goalReached(onlyListening, readingGoal = 20, listeningGoal = 40))
    }

    @Test
    fun goalReached_withoutGoalsAnyActivityCounts() {
        val someReading = DailyProgress("2025-12-10", readingMinutes = 1, listeningMinutes = 0)
        val nothing = DailyProgress("2025-12-10", readingMinutes = 0, listeningMinutes = 0)

        assertTrue(ProgressStats.goalReached(someReading, readingGoal = 0, listeningGoal = 0))
        assertFalse(ProgressStats.goalReached(nothing, readingGoal = 0, listeningGoal = 0))
    }
}