package com.spzgroup.spz.ui.reader

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spzgroup.spz.data.AppRepository
import com.spzgroup.spz.data.AppSettings
import com.spzgroup.spz.data.Book
import com.spzgroup.spz.data.Note
import com.spzgroup.spz.timer.FocusTimer
import com.spzgroup.spz.timer.FocusTimerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

// Shared by the PDF and EPUB readers (the audio player has its own ViewModel).
class ReaderViewModel(
    private val repository: AppRepository,
    private val focusTimer: FocusTimer,
    private val settings: AppSettings
) : ViewModel() {

    // Reading time that is not yet added to daily progress (less than a minute)
    private var pendingMs = 0L

    // When the reader became visible, 0 while it is hidden
    private var visibleSince = 0L

    // The focus-mode timer, shown in a banner above the reader
    val timerState: StateFlow<FocusTimerState> = focusTimer.state

    // PDF reader: turn the screen sideways for landscape pages
    val autoRotate: StateFlow<Boolean> = settings.autoRotatePdf

    fun setAutoRotate(on: Boolean) = settings.setAutoRotatePdf(on)

    // Focus mode counts down only while a reader is open
    fun setReaderOpen(open: Boolean) = focusTimer.setReaderOpen(open)

    // Loads the book. It only counts as opened if its file is really there.
    suspend fun openBook(bookId: Long): Book? {
        val book = repository.getBook(bookId) ?: return null
        if (repository.checkAvailable(book)) {
            repository.markOpened(bookId)
        }
        return book
    }

    suspend fun loadEpubChapters(book: Book): List<File> = repository.loadEpubChapters(book)

    fun saveProgress(bookId: Long, position: Long, totalUnits: Long) {
        viewModelScope.launch { repository.saveProgress(bookId, position, totalUnits) }
    }

    // --- Reading time ---

    // The reader is on screen: start counting
    fun startCounting() {
        if (visibleSince == 0L) visibleSince = SystemClock.elapsedRealtime()
    }

    // The reader is hidden or closed: save what was counted and stop
    fun stopCounting() {
        saveCountedTime()
        visibleSince = 0L
    }

    // Saves the time counted so far and keeps counting. Called once a minute.
    fun saveCountedTime() {
        if (visibleSince == 0L) return
        val now = SystemClock.elapsedRealtime()
        addReadingTime(now - visibleSince)
        visibleSince = now
    }

    // Adds whole minutes to today's progress and keeps the leftover seconds for next time
    private fun addReadingTime(ms: Long) {
        pendingMs += ms
        val minutes = (pendingMs / 60_000).toInt()
        if (minutes > 0) {
            pendingMs -= minutes * 60_000L
            viewModelScope.launch { repository.addReadingMinutes(minutes) }
        }
    }

    // --- Notes (learning mode) ---

    fun notesFor(bookId: Long): Flow<List<Note>> = repository.notesFor(bookId)

    fun addNote(bookId: Long, position: Long, text: String) {
        viewModelScope.launch { repository.addNote(bookId, position, text.trim()) }
    }

    fun deleteNote(note: Note) {
        viewModelScope.launch { repository.deleteNote(note) }
    }
}