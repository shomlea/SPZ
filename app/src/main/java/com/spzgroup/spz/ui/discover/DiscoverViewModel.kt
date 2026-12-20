package com.spzgroup.spz.ui.discover

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spzgroup.spz.data.Book
import com.spzgroup.spz.data.ChapterStats
import com.spzgroup.spz.discover.AudiobookDetails
import com.spzgroup.spz.discover.CatalogItem
import com.spzgroup.spz.discover.CatalogLanguage
import com.spzgroup.spz.discover.CatalogSource
import com.spzgroup.spz.discover.DiscoverMode
import com.spzgroup.spz.discover.DiscoverRepository
import com.spzgroup.spz.discover.DownloadProgress
import com.spzgroup.spz.discover.Topic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiscoverUiState(
    val mode: DiscoverMode = DiscoverMode.BOOKS,
    val query: String = "",
    val topic: Topic? = null,
    val language: CatalogLanguage = CatalogLanguage.ENGLISH,
    val items: List<CatalogItem> = emptyList(),
    val nextPage: String? = null,
    val loading: Boolean = false, // first page
    val loadingMore: Boolean = false, // next pages
    val error: Boolean = false
)

// The detail page of one title
data class DetailState(
    val item: CatalogItem,
    val audio: AudiobookDetails? = null, // chapters, loaded when the page opens
    val loading: Boolean = false,
    val error: Boolean = false,
    val busy: Boolean = false // adding to the library right now
)

// How a search result relates to the library
data class LibraryStatus(
    val bookId: Long,
    val ready: Boolean, // can be opened (book downloaded, or audiobook that can be streamed)
    val downloading: Boolean,
    val progress: Float,
    val downloadedChapters: Int = 0,
    val totalChapters: Int = 0
) {
    val fullyDownloaded: Boolean get() = totalChapters > 0 && downloadedChapters == totalChapters
}

class DiscoverViewModel(private val discover: DiscoverRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(DiscoverUiState())
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    private val _detail = MutableStateFlow<DetailState?>(null)
    val detail: StateFlow<DetailState?> = _detail.asStateFlow()

    // The screen opens the reader or player when this has a book id, then calls bookOpened()
    private val _openBook = MutableStateFlow<Long?>(null)
    val openBook: StateFlow<Long?> = _openBook.asStateFlow()

    // Short messages shown as a Toast: download problems and failed actions
    private val localMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: Flow<String> = merge(discover.messages, localMessages)

    // Which results are already in the library, and how far their downloads are
    val library: StateFlow<Map<String, LibraryStatus>> =
        combine(discover.libraryTitles, discover.chapterStats, discover.downloadProgress) { titles, stats, progress ->
            titles.mapValues { (_, book) -> statusOf(book, stats[book.id], progress[book.id]) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private var searchJob: Job? = null
    private var detailJob: Job? = null

    init {
        search()
    }

    // --- Search ---

    fun setMode(mode: DiscoverMode) {
        if (mode == _uiState.value.mode) return
        _uiState.update { it.copy(mode = mode, items = emptyList(), nextPage = null) }
        search()
    }

    // Typing waits a moment before searching, so we don't ask the server on every letter
    fun setQuery(query: String) {
        _uiState.update { it.copy(query = query) }
        search(delayMs = 450)
    }

    fun setTopic(topic: Topic?) {
        _uiState.update { it.copy(topic = if (it.topic == topic) null else topic) }
        search()
    }

    fun setLanguage(language: CatalogLanguage) {
        if (language == _uiState.value.language) return
        _uiState.update { it.copy(language = language) }
        search()
    }

    fun retry() = search()

    private fun search(delayMs: Long = 0) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (delayMs > 0) delay(delayMs)
            val state = _uiState.value
            _uiState.update { it.copy(loading = true, error = false) }
            try {
                val page = discover.search(state.mode, state.query, state.topic, state.language, null)
                _uiState.update { it.copy(items = page.items, nextPage = page.nextPage, loading = false) }
            } catch (e: CancellationException) {
                throw e // a newer search replaced this one
            } catch (e: Exception) {
                Log.w("Discover", "Search failed", e)
                _uiState.update { it.copy(loading = false, error = true, items = emptyList(), nextPage = null) }
            }
        }
    }

    // Called when the user scrolls near the end of the list
    fun loadMore() {
        val state = _uiState.value
        val next = state.nextPage ?: return
        if (state.loading || state.loadingMore) return

        _uiState.update { it.copy(loadingMore = true) }
        searchJob = viewModelScope.launch {
            try {
                val page = discover.search(state.mode, state.query, state.topic, state.language, next)
                _uiState.update { current ->
                    // Skip titles we already show (pages can overlap a little)
                    val known = current.items.map { it.key }.toSet()
                    current.copy(
                        items = current.items + page.items.filter { it.key !in known },
                        nextPage = page.nextPage,
                        loadingMore = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Stop loading more; scrolling to the end again tries again
                _uiState.update { it.copy(loadingMore = false) }
            }
        }
    }

    // --- Detail page ---

    fun openDetail(item: CatalogItem) {
        _detail.value = DetailState(item = item, loading = item.source == CatalogSource.LIBRIVOX)
        if (item.source == CatalogSource.LIBRIVOX) loadAudioDetails(item)
    }

    fun closeDetail() {
        detailJob?.cancel()
        _detail.value = null
    }

    fun retryDetail() {
        _detail.value?.let { loadAudioDetails(it.item) }
    }

    private fun loadAudioDetails(item: CatalogItem) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _detail.update { it?.copy(loading = true, error = false) }
            try {
                val details = discover.audiobookDetails(item.sourceId)
                _detail.update { it?.copy(audio = details, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _detail.update { it?.copy(loading = false, error = true) }
            }
        }
    }

    // --- Actions ---

    // Books: download the EPUB. Audiobooks: add them and download every chapter.
    fun download(item: CatalogItem) {
        viewModelScope.launch {
            setBusy(true)
            try {
                when (item.source) {
                    CatalogSource.GUTENBERG -> discover.downloadBook(item)
                    CatalogSource.LIBRIVOX -> {
                        val bookId = discover.addAudiobook(item, audioDetailsFor(item))
                        discover.downloadAudiobook(bookId)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showError()
            } finally {
                setBusy(false)
            }
        }
    }

    // Audiobooks: add them to the library and start playing from the internet right away
    fun playNow(item: CatalogItem) {
        viewModelScope.launch {
            setBusy(true)
            try {
                _openBook.value = discover.addAudiobook(item, audioDetailsFor(item))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showError()
            } finally {
                setBusy(false)
            }
        }
    }

    // Opens a title that is already in the library
    fun open(bookId: Long) {
        _openBook.value = bookId
    }

    fun bookOpened() {
        _openBook.value = null
    }

    fun cancelDownload(bookId: Long) {
        viewModelScope.launch { discover.cancelDownloads(bookId) }
    }

    // The chapters, from the detail page if they are loaded already
    private suspend fun audioDetailsFor(item: CatalogItem): AudiobookDetails {
        _detail.value?.audio?.takeIf { _detail.value?.item?.key == item.key }?.let { return it }
        return discover.audiobookDetails(item.sourceId)
    }

    private fun setBusy(busy: Boolean) {
        _detail.update { it?.copy(busy = busy) }
    }

    private fun showError() {
        localMessages.tryEmit("Something went wrong. Check your internet connection and try again.")
    }

    private fun statusOf(book: Book, stats: ChapterStats?, progress: DownloadProgress?): LibraryStatus {
        val isAudiobook = book.source == Book.SOURCE_LIBRIVOX
        return LibraryStatus(
            bookId = book.id,
            ready = if (isAudiobook) true else book.filePath.isNotEmpty(),
            downloading = progress != null || book.downloadId != 0L,
            progress = progress?.fraction ?: 0f,
            downloadedChapters = stats?.downloaded ?: 0,
            totalChapters = stats?.total ?: 0
        )
    }
}
