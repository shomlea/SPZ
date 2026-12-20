package com.spzgroup.spz.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spzgroup.spz.data.AppRepository
import com.spzgroup.spz.data.Book
import com.spzgroup.spz.data.ChapterStats
import com.spzgroup.spz.data.ImportResult
import com.spzgroup.spz.data.Reflection
import com.spzgroup.spz.discover.DiscoverRepository
import com.spzgroup.spz.discover.DownloadProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val repository: AppRepository,
    private val discover: DiscoverRepository
) : ViewModel() {

    // Every title, missing ones included. The screen shows those in their own section.
    val books: StateFlow<List<Book>> =
        repository.books.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Running downloads per book id (books and audiobooks from Discover)
    val downloads: StateFlow<Map<Long, DownloadProgress>> = discover.downloadProgress

    // How many chapters of each LibriVox audiobook are on the phone
    val chapterStats: StateFlow<Map<Long, ChapterStats>> =
        discover.chapterStats.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // The title whose details dialog is open, or null when no dialog is shown
    private val _selectedBook = MutableStateFlow<Book?>(null)
    val selectedBook: StateFlow<Book?> = _selectedBook.asStateFlow()

    // Every time the selected title changes, we switch to its reflections
    @OptIn(ExperimentalCoroutinesApi::class)
    val reflections: StateFlow<List<Reflection>> =
        _selectedBook.flatMapLatest { book ->
            if (book == null) flowOf(emptyList()) else repository.reflectionsFor(book.id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Short text shown as a Toast, then cleared
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    // True while a file is being copied into the app
    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    // The missing title we are finding a new file for (while the file picker is open)
    private var relinkTarget: Book? = null

    fun selectBook(book: Book?) {
        _selectedBook.value = book
    }

    fun saveReflection(text: String, rating: Int) {
        val book = _selectedBook.value ?: return
        viewModelScope.launch { repository.addReflection(book.id, text.trim(), rating) }
    }

    // Called only after the user confirmed in the "Delete?" dialog
    fun deleteBook(book: Book) {
        if (_selectedBook.value?.id == book.id) _selectedBook.value = null
        viewModelScope.launch {
            repository.deleteBook(book)
            _message.value = "\"${book.title}\" was deleted"
        }
    }

    // LibriVox audiobooks: download every chapter so it plays without internet
    fun downloadForOffline(book: Book) {
        viewModelScope.launch {
            discover.downloadAudiobook(book.id)
            _message.value = "Downloading \"${book.title}\""
        }
    }

    fun cancelDownload(book: Book) {
        viewModelScope.launch { discover.cancelDownloads(book.id) }
    }

    fun importBook(uri: Uri) {
        _importing.value = true
        viewModelScope.launch {
            val result = repository.importBook(uri)
            _importing.value = false
            _message.value = when (result) {
                ImportResult.SUCCESS -> "Added to your library"
                ImportResult.DUPLICATE -> "This is already in your library"
                ImportResult.UNSUPPORTED -> "Only PDF, EPUB and audio files are supported"
                ImportResult.WRONG_FORMAT, ImportResult.FAILED -> "Could not add this file"
            }
        }
    }

    // The Library always shows the files that are on the phone right now
    fun refreshAvailability() {
        viewModelScope.launch { repository.refreshAvailability() }
    }

    // "Find file": remember the title, then the screen opens the file picker
    fun startRelink(book: Book) {
        relinkTarget = book
    }

    // The file picker closed. uri is null if the user cancelled.
    fun finishRelink(uri: Uri?) {
        val book = relinkTarget ?: return
        relinkTarget = null
        if (uri == null) return

        viewModelScope.launch {
            _message.value = when (repository.relinkBook(book, uri)) {
                ImportResult.SUCCESS -> "\"${book.title}\" is back in your library"
                ImportResult.WRONG_FORMAT -> "Please pick a ${formatName(book.format)} file"
                ImportResult.UNSUPPORTED -> "Only PDF, EPUB and audio files are supported"
                ImportResult.DUPLICATE, ImportResult.FAILED -> "Could not use this file"
            }
        }
    }

    fun messageShown() {
        _message.value = null
    }

    private fun formatName(format: String): String = if (format == "AUDIO") "audio" else format
}