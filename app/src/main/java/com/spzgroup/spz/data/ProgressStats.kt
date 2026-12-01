package com.spzgroup.spz.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// One bar in the weekly chart
data class DayStat(
    val dayLabel: String, // "Mon", "Tue", ...
    val readingMinutes: Int,
    val listeningMinutes: Int
)

// Turns the daily_progress rows into numbers for the statistics card.
// Plain Kotlin with no Android code, so it is easy to test.
object ProgressStats {

    // The last 7 days, oldest first. Days without a row count as 0 minutes.
    fun lastSevenDays(history: List<DailyProgress>, today: Calendar = Calendar.getInstance()): List<DayStat> {
        val byDate = history.associateBy { it.date }
        val day = today.clone() as Calendar
        day.add(Calendar.DAY_OF_YEAR, -6)

        val week = mutableListOf<DayStat>()
        repeat(7) {
            val progress = byDate[dateKey(day)]
            week.add(
                DayStat(
                    dayLabel = SimpleDateFormat("EEE", Locale.US).format(day.time),
                    readingMinutes = progress?.readingMinutes ?: 0,
                    listeningMinutes = progress?.listeningMinutes ?: 0
                )
            )
            day.add(Calendar.DAY_OF_YEAR, 1)
        }
        return week
    }

    // How many days in a row a daily goal was reached, counting back from today
    fun streak(
        history: List<DailyProgress>,
        readingGoal: Int,
        listeningGoal: Int,
        today: Calendar = Calendar.getInstance()
    ): Int {
        val byDate = history.associateBy { it.date }
        val day = today.clone() as Calendar

        // Today isn't over yet, so not reaching the goal today doesn't break the streak
        if (!goalReached(byDate[dateKey(day)], readingGoal, listeningGoal)) {
            day.add(Calendar.DAY_OF_YEAR, -1)
        }

        var count = 0
        while (goalReached(byDate[dateKey(day)], readingGoal, listeningGoal)) {
            count++
            day.add(Calendar.DAY_OF_YEAR, -1)
        }
        return count
    }

    // A day counts if the reading or the listening goal was reached.
    // With no goals set, any reading or listening counts.
    fun goalReached(day: DailyProgress?, readingGoal: Int, listeningGoal: Int): Boolean {
        if (day == null) return false
        if (readingGoal == 0 && listeningGoal == 0) {
            return day.readingMinutes > 0 || day.listeningMinutes > 0
        }
        val readingDone = readingGoal > 0 && day.readingMinutes >= readingGoal
        val listeningDone = listeningGoal > 0 && day.listeningMinutes >= listeningGoal
        return readingDone || listeningDone
    }

    // Same format as the date column in daily_progress
    fun dateKey(day: Calendar): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(day.time)
}