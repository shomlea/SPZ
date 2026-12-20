package com.spzgroup.spz.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spzgroup.spz.data.Book
import com.spzgroup.spz.timer.FocusMode
import com.spzgroup.spz.timer.FocusTimerState
import com.spzgroup.spz.ui.AppViewModelFactory
import com.spzgroup.spz.ui.formatTime
import com.spzgroup.spz.ui.isStillDownloading
import java.io.File

// Loads the book and shows the right screen for its format.
@Composable
fun ReaderRouter(
    bookId: Long,
    factory: AppViewModelFactory,
    onClose: () -> Unit
) {
    val viewModel: ReaderViewModel = viewModel(factory = factory)
    val timer by viewModel.timerState.collectAsState()
    var book by remember(bookId) { mutableStateOf<Book?>(null) }
    var loaded by remember(bookId) { mutableStateOf(false) }

    // The phone's back button closes the reader instead of the app
    BackHandler(onBack = onClose)

    LaunchedEffect(bookId) {
        book = viewModel.openBook(bookId)
        loaded = true
    }

    // The Scaffold keeps the content away from the status and navigation bars
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (timer.isActive) {
                FocusModeBanner(timer)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val currentBook = book
                when {
                    !loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    currentBook == null -> Message("This title could not be found.", onClose)
                    // LibriVox audiobooks can play from the internet, chapter by chapter
                    currentBook.source == Book.SOURCE_LIBRIVOX ->
                        AudioPlayerScreen(currentBook, factory, onClose)
                    currentBook.isStillDownloading() -> Message(
                        "Still downloading \"${currentBook.title}\". " +
                                "It will open as soon as the download is done.",
                        onClose
                    )
                    currentBook.filePath.isEmpty() || !File(currentBook.filePath).exists() ->
                        Message(
                            "This file is no longer on your phone. " +
                                    "In the Library, use \"Find file\" to add it again.",
                            onClose
                        )
                    currentBook.format == "PDF" -> PdfReaderScreen(currentBook, viewModel, onClose)
                    currentBook.format == "EPUB" -> EpubReaderScreen(currentBook, viewModel, onClose)
                    currentBook.format == "AUDIO" -> AudioPlayerScreen(currentBook, factory, onClose)
                    else -> Message("This file type is not supported.", onClose)
                }
            }
        }
    }
}

// A thin strip above the book that tells the user what the focus-mode timer is doing
@Composable
private fun FocusModeBanner(timer: FocusTimerState) {
    val left = formatTime(timer.remainingMs)
    val text = when {
        timer.isTicking -> "Focus mode: $left left"
        timer.mode == FocusMode.READING ->
            "Focus mode paused ($left left). It counts only while a PDF or EPUB is open."
        else -> "Focus mode paused ($left left). It counts only while an audiobook is playing."
    }

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun Message(text: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onBack) { Text("Back") }
    }
}