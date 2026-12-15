package com.spzgroup.spz.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spzgroup.spz.data.AppRepository
import com.spzgroup.spz.data.AppSettings
import com.spzgroup.spz.data.Book
import com.spzgroup.spz.data.DayStat
import com.spzgroup.spz.data.Milestone
import com.spzgroup.spz.data.ProgressStats
import com.spzgroup.spz.data.Reminder
import com.spzgroup.spz.reminders.ReminderScheduler
import com.spzgroup.spz.timer.FocusMode
import com.spzgroup.spz.timer.FocusTimer
import com.spzgroup.spz.timer.FocusTimerState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val ebookCount: Int = 0,
    val audiobookCount: Int = 0,
    val readingMinutes: Int = 0,
    val listeningMinutes: Int = 0,
    val readingGoal: Int = 0, // 0 = no goal set
    val listeningGoal: Int = 0,
    // Statistics
    val week: List<DayStat> = emptyList(),
    val weekReadingMinutes: Int = 0,
    val weekListeningMinutes: Int = 0,
    val streakDays: Int = 0,
    val titlesStarted: Int = 0
)

// What the reminders card on Home shows
data class ReminderSummary(
    val total: Int = 0,
    val enabledCount: Int = 0,
    val next: Reminder? = null, // the reminder that rings first, null if all are off
    val nextAt: Long = 0
)

class HomeViewModel(
    private val repository: AppRepository,
    private val focusTimer: FocusTimer,
    private val settings: AppSettings
) : ViewModel() {

    // Books and audiobooks are counted apart: "1 book · 1 audiobook"
    private val libraryCounts =
        combine(repository.ebookCount, repository.audiobookCount) { ebooks, audiobooks ->
            ebooks to audiobooks
        }

    // Merges everything about today and this week into one state
    val uiState: StateFlow<HomeUiState> =
        combine(
            libraryCounts,
            repository.todayProgress(),
            repository.milestones,
            repository.progressHistory,
            repository.openedBookCount
        ) { counts, today, milestones, history, opened ->
            val readingGoal = milestones.find { it.type == Milestone.READING }?.dailyGoalMinutes ?: 0
            val listeningGoal = milestones.find { it.type == Milestone.LISTENING }?.dailyGoalMinutes ?: 0
            val week = ProgressStats.lastSevenDays(history)

            HomeUiState(
                ebookCount = counts.first,
                audiobookCount = counts.second,
                readingMinutes = today?.readingMinutes ?: 0,
                listeningMinutes = today?.listeningMinutes ?: 0,
                readingGoal = readingGoal,
                listeningGoal = listeningGoal,
                week = week,
                weekReadingMinutes = week.sumOf { it.readingMinutes },
                weekListeningMinutes = week.sumOf { it.listeningMinutes },
                streakDays = ProgressStats.streak(history, readingGoal, listeningGoal),
                titlesStarted = opened
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    // The "Now reading" card
    val lastBook: StateFlow<Book?> =
        repository.lastOpenedBook.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val reminderSummary: StateFlow<ReminderSummary> =
        repository.reminders
            .map { summarize(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReminderSummary())

    // --- Night filter ---

    val nightFilter: StateFlow<Boolean> = settings.nightFilter
    val nightIntensity: StateFlow<Float> = settings.nightIntensity
    val nightPreview: StateFlow<Boolean> = settings.nightPreview

    fun setNightFilter(on: Boolean) = settings.setNightFilter(on)

    fun setNightIntensity(value: Float) = settings.setNightIntensity(value)

    fun setNightPreview(on: Boolean) = settings.setNightPreview(on)

    // --- Focus mode ---

    val timerState: StateFlow<FocusTimerState> = focusTimer.state

    // The choices on the card are kept here, so they survive switching tabs and rotating
    val focusMode: StateFlow<FocusMode> =
        settings.focusMode
            .map { if (it == FocusMode.LISTENING.name) FocusMode.LISTENING else FocusMode.READING }
            .stateIn(viewModelScope, SharingStarted.Eagerly, FocusMode.READING)

    val focusMinutes: StateFlow<Int> = settings.focusMinutes

    fun setFocusMode(mode: FocusMode) = settings.setFocusMode(mode.name)

    fun setFocusMinutes(minutes: Int) = settings.setFocusMinutes(minutes)

    fun startTimer() = focusTimer.start(focusMode.value, focusMinutes.value)

    fun stopTimer() = focusTimer.stop()

    fun dismissTimerPopup() = focusTimer.dismissFinished()

    // --- Daily goals ---

    fun setGoals(readingMinutes: Int, listeningMinutes: Int) {
        viewModelScope.launch {
            repository.setDailyGoal(Milestone.READING, readingMinutes)
            repository.setDailyGoal(Milestone.LISTENING, listeningMinutes)
        }
    }

    // Finds the enabled reminder that will ring first
    private fun summarize(reminders: List<Reminder>): ReminderSummary {
        val now = System.currentTimeMillis()
        var next: Reminder? = null
        var nextAt = Long.MAX_VALUE

        for (reminder in reminders) {
            if (!reminder.enabled) continue
            val time = ReminderScheduler.nextTriggerTime(reminder, now) ?: continue
            if (time < nextAt) {
                next = reminder
                nextAt = time
            }
        }

        return ReminderSummary(
            total = reminders.size,
            enabledCount = reminders.count { it.enabled },
            next = next,
            nextAt = if (next == null) 0 else nextAt
        )
    }
}