package com.spzgroup.spz.timer

import android.content.SharedPreferences
import android.os.SystemClock
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FocusMode { READING, LISTENING }

data class FocusTimerState(
    val mode: FocusMode = FocusMode.READING,
    val totalMs: Long = 0,
    val remainingMs: Long = 0,
    val isActive: Boolean = false, // started and not stopped or finished yet
    val isTicking: Boolean = false, // counting down right now
    val finished: Boolean = false // the "time's up" pop-up should be shown
)

// Focus sessions can be from 1 minute to 3 hours
const val MIN_FOCUS_MINUTES = 1
const val MAX_FOCUS_MINUTES = 180

// Turns what the user typed into minutes, or null if it isn't a valid session length
fun parseFocusMinutes(text: String): Int? =
    text.trim().toIntOrNull()?.takeIf { it in MIN_FOCUS_MINUTES..MAX_FOCUS_MINUTES }

// The focus-mode timer. It lives in SpzApplication, so every screen sees the same one.
// It is saved in SharedPreferences, so a session survives closing the app.
class FocusTimer(private val prefs: SharedPreferences) {

    private val scope = MainScope()
    private var loop: Job? = null

    private val _state = MutableStateFlow(FocusTimerState())
    val state: StateFlow<FocusTimerState> = _state.asStateFlow()

    // What decides if the timer may count down
    private var appVisible = false
    private var readerOpen = false
    private var audioPlaying = false

    // Counted time not saved yet. We save every few seconds, not 4 times a second.
    private var unsavedMs = 0L

    init {
        restore()
    }

    fun start(mode: FocusMode, minutes: Int) {
        val total = minutes * 60_000L
        _state.value = FocusTimerState(mode = mode, totalMs = total, remainingMs = total, isActive = true)
        save()
        startLoop()
    }

    fun stop() {
        loop?.cancel()
        _state.value = FocusTimerState()
        save()
    }

    fun dismissFinished() {
        _state.update { it.copy(finished = false) }
        save()
    }

    // Called by MainActivity when the app goes to the background and back
    fun setAppVisible(visible: Boolean) {
        appVisible = visible
        if (!visible) save() // the app might be closed after this
    }

    // Called by the PDF and EPUB readers when they open and close
    fun setReaderOpen(open: Boolean) {
        readerOpen = open
    }

    // Called by the audio player
    fun setAudioPlaying(playing: Boolean) {
        audioPlaying = playing
    }

    private fun startLoop() {
        loop?.cancel()
        loop = scope.launch {
            var last = SystemClock.elapsedRealtime()
            while (_state.value.isActive) {
                delay(250)
                val now = SystemClock.elapsedRealtime()
                tick(now - last)
                last = now
            }
        }
    }

    private fun canCount(mode: FocusMode): Boolean {
        if (!appVisible) return false // leaving the app pauses the timer
        return when (mode) {
            FocusMode.READING -> readerOpen // only while a PDF or EPUB is on screen
            FocusMode.LISTENING -> audioPlaying // only while an audiobook is playing
        }
    }

    private fun tick(elapsedMs: Long) {
        val current = _state.value
        if (!current.isActive) return

        val ticking = canCount(current.mode)
        val remaining = if (ticking) current.remainingMs - elapsedMs else current.remainingMs

        if (remaining <= 0) {
            _state.value = current.copy(remainingMs = 0, isActive = false, isTicking = false, finished = true)
            save()
            return
        }

        _state.value = current.copy(remainingMs = remaining, isTicking = ticking)

        // Save every 5 seconds of counting, and every time it pauses
        if (ticking) unsavedMs += elapsedMs
        if (unsavedMs >= 5_000 || ticking != current.isTicking) save()
    }

    private fun save() {
        unsavedMs = 0
        val s = _state.value
        prefs.edit()
            .putString(KEY_MODE, s.mode.name)
            .putLong(KEY_TOTAL, s.totalMs)
            .putLong(KEY_REMAINING, s.remainingMs)
            .putBoolean(KEY_ACTIVE, s.isActive)
            .putBoolean(KEY_FINISHED, s.finished)
            .apply()
    }

    // Brings back the session that was running when the app was closed.
    // It comes back paused and goes on as soon as the user reads or listens again.
    private fun restore() {
        val active = prefs.getBoolean(KEY_ACTIVE, false)
        val finished = prefs.getBoolean(KEY_FINISHED, false)
        if (!active && !finished) return

        val mode = if (prefs.getString(KEY_MODE, null) == FocusMode.LISTENING.name) {
            FocusMode.LISTENING
        } else {
            FocusMode.READING
        }
        _state.value = FocusTimerState(
            mode = mode,
            totalMs = prefs.getLong(KEY_TOTAL, 0),
            remainingMs = prefs.getLong(KEY_REMAINING, 0),
            isActive = active,
            isTicking = false,
            finished = finished
        )
        if (active) startLoop()
    }

    private companion object {
        const val KEY_MODE = "mode"
        const val KEY_TOTAL = "total_ms"
        const val KEY_REMAINING = "remaining_ms"
        const val KEY_ACTIVE = "active"
        const val KEY_FINISHED = "finished"
    }
}