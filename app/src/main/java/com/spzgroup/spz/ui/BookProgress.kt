package com.spzgroup.spz.ui

import com.spzgroup.spz.data.Book
import java.util.Locale

// True for audiobooks, false for PDF and EPUB books
fun Book.isAudio(): Boolean = mediaType == Book.AUDIOBOOK

// "book" or "audiobook", for texts like "Delete audiobook"
fun Book.kindLabel(): String = if (isAudio()) "audiobook" else "book"

// True for titles downloaded from Discover
fun Book.isFromDiscover(): Boolean = source.isNotEmpty()

// "Project Gutenberg", "LibriVox", or "" for files the user added
fun Book.sourceLabel(): String = when (source) {
    Book.SOURCE_GUTENBERG -> "Project Gutenberg"
    Book.SOURCE_LIBRIVOX -> "LibriVox"
    else -> ""
}

// A Gutenberg book whose EPUB hasn't arrived yet
fun Book.isStillDownloading(): Boolean = downloadId != 0L && filePath.isEmpty()

// "1 book", "3 books", "1 audiobook"... Empty when the count is 0.
fun countLabel(count: Int, word: String): String = when (count) {
    0 -> ""
    1 -> "1 $word"
    else -> "$count ${word}s"
}

// "2 books · 1 audiobook", skipping the part that is 0
fun libraryLabel(ebooks: Int, audiobooks: Int): String =
    listOf(countLabel(ebooks, "book"), countLabel(audiobooks, "audiobook"))
        .filter { it.isNotEmpty() }
        .joinToString(" · ")

// Short progress text for lists, like "Page 3 of 120" or "12:30 / 45:00"
fun Book.progressLabel(): String {
    if (totalUnits <= 0) return ""
    return when (format) {
        "PDF" -> "Page ${position + 1} of $totalUnits"
        "EPUB" -> "Chapter ${position + 1} of $totalUnits"
        "AUDIO" -> "${formatTime(position)} / ${formatTime(totalUnits)}"
        else -> ""
    }
}

// How far along the book is, from 0 to 1, for progress bars
fun Book.progressFraction(): Float {
    if (totalUnits <= 0) return 0f
    // Pages and chapters start from 0, so page 0 already counts as one page read
    val done = if (format == "AUDIO") position else position + 1
    return (done.toFloat() / totalUnits).coerceIn(0f, 1f)
}

// 75000 ms -> "1:15", 3725000 ms -> "1:02:05"
fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}