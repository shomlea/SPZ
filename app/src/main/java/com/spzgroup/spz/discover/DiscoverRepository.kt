package com.spzgroup.spz.discover

import com.spzgroup.spz.data.AppDatabase
import com.spzgroup.spz.data.Book
import com.spzgroup.spz.data.Chapter
import com.spzgroup.spz.data.ChapterStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.io.File

// How far a title's download has come
data class DownloadProgress(
    val fraction: Float, // 0 to 1
    val doneFiles: Int, // audiobooks: chapters already downloaded
    val totalFiles: Int
)

// Everything the Discover tab needs: searching the free catalogs, adding titles to the
// library, and downloading them.
class DiscoverRepository(
    database: AppDatabase,
    private val downloads: DownloadCenter,
    appScope: CoroutineScope
) {
    private val bookDao = database.bookDao()
    private val chapterDao = database.chapterDao()

    // Short messages for the user, like "Download failed"
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    // Titles from Discover that are already in the library, by key ("LIBRIVOX:id")
    val libraryTitles: Flow<Map<String, Book>> =
        bookDao.getAll().map { books ->
            books.filter { it.source.isNotEmpty() }.associateBy { libraryKey(it.source, it.sourceId) }
        }

    // How many chapters of each audiobook are downloaded, by book id
    val chapterStats: Flow<Map<Long, ChapterStats>> =
        chapterDao.observeStats().map { list -> list.associateBy { it.bookId } }

    // Checks the downloads about once a second while a screen is watching:
    // finished files are saved in the database, the rest report how far they are.
    val downloadProgress: StateFlow<Map<Long, DownloadProgress>> =
        flow {
            while (true) {
                emit(sync())
                delay(800)
            }
        }.stateIn(appScope, SharingStarted.WhileSubscribed(2_000), emptyMap())

    // --- Searching ---

    suspend fun search(
        mode: DiscoverMode,
        query: String,
        topic: Topic?,
        language: CatalogLanguage,
        nextPage: String?
    ): CatalogPage = withContext(Dispatchers.IO) {
        when (mode) {
            DiscoverMode.BOOKS -> {
                // The feed gives us the full address of the next page
                val url = nextPage ?: CatalogApi.gutenbergSearchUrl(query, topic, language)
                val page = CatalogParser.parseGutenbergOpds(CatalogApi.get(url))
                // The feed doesn't say the language, but we asked for one
                page.copy(items = page.items.map { it.copy(language = language.gutenbergCode) })
            }
            DiscoverMode.AUDIOBOOKS -> {
                val page = nextPage?.toIntOrNull() ?: 1
                val url = CatalogApi.audiobookSearchUrl(query, topic, language, page)
                CatalogParser.parseArchiveSearch(CatalogApi.get(url), page, CatalogApi.ARCHIVE_PAGE_SIZE)
            }
        }
    }

    suspend fun audiobookDetails(identifier: String): AudiobookDetails = withContext(Dispatchers.IO) {
        CatalogParser.parseAudiobookFiles(CatalogApi.get(CatalogApi.audiobookFilesUrl(identifier)), identifier)
    }

    // --- Adding to the library ---

    // Adds a Gutenberg book and starts downloading its EPUB. Returns the book's id.
    suspend fun downloadBook(item: CatalogItem): Long = withContext(Dispatchers.IO) {
        bookDao.findBySource(Book.SOURCE_GUTENBERG, item.sourceId)?.let { existing ->
            // Already there: only download again if the file is gone
            if (existing.downloadId == 0L && (existing.filePath.isEmpty() || !File(existing.filePath).exists())) {
                startEpubDownload(existing.id, item.epubUrl.ifEmpty { existing.remoteUrl }, existing.title, item.sourceId)
            }
            return@withContext existing.id
        }

        val bookId = bookDao.insert(
            Book(
                title = item.title,
                author = item.author,
                mediaType = Book.EBOOK,
                format = "EPUB",
                coverPath = item.coverUrl,
                source = Book.SOURCE_GUTENBERG,
                sourceId = item.sourceId,
                remoteUrl = item.epubUrl
            )
        )
        startEpubDownload(bookId, item.epubUrl, item.title, item.sourceId)
        bookId
    }

    private suspend fun startEpubDownload(bookId: Long, url: String, title: String, sourceId: String) {
        val target = File(downloads.folder("books"), "gutenberg_$sourceId.epub")
        val downloadId = downloads.enqueue(url, target, title, notifyWhenDone = true)
        bookDao.setDownload(bookId, downloadId)
    }

    // Adds a LibriVox audiobook with all its chapters. It can be played right away
    // from the internet. Returns the book's id.
    suspend fun addAudiobook(item: CatalogItem, details: AudiobookDetails): Long = withContext(Dispatchers.IO) {
        bookDao.findBySource(Book.SOURCE_LIBRIVOX, item.sourceId)?.let { return@withContext it.id }

        val bookId = bookDao.insert(
            Book(
                title = item.title,
                author = item.author,
                mediaType = Book.AUDIOBOOK,
                format = "AUDIO",
                totalUnits = details.totalMs,
                coverPath = item.coverUrl,
                source = Book.SOURCE_LIBRIVOX,
                sourceId = item.sourceId
            )
        )
        chapterDao.insertAll(
            details.chapters.map {
                Chapter(
                    bookId = bookId,
                    number = it.number,
                    title = it.title,
                    remoteUrl = it.url,
                    durationMs = it.durationMs
                )
            }
        )
        bookId
    }

    // Downloads every chapter that isn't on the phone yet, for listening offline.
    // An audiobook can have hundreds of chapters, so they wait in line (downloadId = WAITING)
    // and only a few download at the same time. sync() starts the next ones.
    suspend fun downloadAudiobook(bookId: Long) = withContext(Dispatchers.IO) {
        for (chapter in chapterDao.getForBook(bookId)) {
            if (chapter.downloadId != 0L) continue
            if (chapter.filePath.isNotEmpty() && File(chapter.filePath).exists()) continue
            chapterDao.setDownload(chapter.id, WAITING)
        }
        startWaitingChapters(bookId)
    }

    // Starts waiting chapters until PARALLEL_DOWNLOADS are running
    private suspend fun startWaitingChapters(bookId: Long) {
        val book = bookDao.getById(bookId) ?: return
        val chapters = chapterDao.getForBook(bookId)
        val free = PARALLEL_DOWNLOADS - chapters.count { it.downloadId > 0 }
        if (free <= 0) return

        val folder = downloads.folder("audiobooks/${safeName(book.sourceId)}")
        for (chapter in chapters.filter { it.downloadId == WAITING }.take(free)) {
            val target = File(folder, String.format("%03d.mp3", chapter.number))
            val title = "${book.title} · chapter ${chapter.number} of ${chapters.size}"
            val downloadId = downloads.enqueue(chapter.remoteUrl, target, title, notifyWhenDone = false)
            chapterDao.setDownload(chapter.id, downloadId)
        }
    }

    // Stops a title's downloads. A Gutenberg book that never finished is removed again.
    suspend fun cancelDownloads(bookId: Long) = withContext(Dispatchers.IO) {
        // Save what already finished first: cancelling a finished download deletes its file
        sync()
        val book = bookDao.getById(bookId) ?: return@withContext
        val chapters = chapterDao.getForBook(bookId).filter { it.downloadId != 0L }

        // Forget the downloads before stopping them, so sync() doesn't report them as failed
        chapters.forEach { chapterDao.setDownload(it.id, 0) }
        val running = chapters.map { it.downloadId }.filter { it > 0 }
        downloads.cancel(listOfNotNull(book.downloadId.takeIf { it != 0L }) + running)

        if (book.downloadId != 0L) {
            if (book.source == Book.SOURCE_GUTENBERG && book.filePath.isEmpty()) {
                bookDao.delete(book)
            } else {
                bookDao.setDownload(bookId, 0)
            }
        }
    }

    // --- Following the downloads ---

    // Saves finished downloads and returns the progress of the others, by book id.
    // Also called by DownloadReceiver when Android says a download is done.
    suspend fun sync(): Map<Long, DownloadProgress> = withContext(Dispatchers.IO) {
        val books = bookDao.getDownloading()
        val chapters = chapterDao.getDownloading()
        if (books.isEmpty() && chapters.isEmpty()) return@withContext emptyMap()

        val statuses = downloads.query(books.map { it.downloadId } + chapters.map { it.downloadId }.filter { it > 0 })
        val progress = mutableMapOf<Long, DownloadProgress>()

        // Gutenberg books: one EPUB each
        for (book in books) {
            val status = statuses[book.downloadId]
            when {
                status == null || status.failed -> {
                    // A book that never arrived is removed, so it can be tried again from Discover
                    if (book.filePath.isEmpty()) bookDao.delete(book) else bookDao.setDownload(book.id, 0)
                    _messages.tryEmit("\"${book.title}\" could not be downloaded. Check your internet connection.")
                }
                status.succeeded -> {
                    val file = File(status.localPath ?: "")
                    if (file.exists()) {
                        bookDao.finishDownload(book.id, file.absolutePath, file.length())
                    } else {
                        bookDao.setDownload(book.id, 0)
                    }
                }
                else -> progress[book.id] = DownloadProgress(fraction(status), 0, 1)
            }
        }

        // LibriVox audiobooks: one download per chapter
        for ((bookId, bookChapters) in chapters.groupBy { it.bookId }) {
            var runningFraction = 0f
            var failed = false

            for (chapter in bookChapters) {
                if (chapter.downloadId == WAITING) continue // not started yet
                val status = statuses[chapter.downloadId]
                when {
                    status == null || status.failed -> {
                        chapterDao.setDownload(chapter.id, 0)
                        failed = true
                    }
                    status.succeeded -> {
                        val file = File(status.localPath ?: "")
                        if (file.exists()) chapterDao.setFile(chapter.id, file.absolutePath)
                        else chapterDao.setDownload(chapter.id, 0)
                    }
                    else -> runningFraction += fraction(status)
                }
            }
            if (failed) _messages.tryEmit("Some chapters could not be downloaded. Tap Download to try again.")
            startWaitingChapters(bookId)

            val all = chapterDao.getForBook(bookId)
            val done = all.count { it.filePath.isNotEmpty() }
            val stillRunning = all.any { it.downloadId != 0L }
            if (stillRunning && all.isNotEmpty()) {
                progress[bookId] = DownloadProgress((done + runningFraction) / all.size, done, all.size)
            }
        }
        progress
    }

    companion object {
        // A chapter waiting for its turn to download
        const val WAITING = -1L

        // How many chapters download at the same time
        private const val PARALLEL_DOWNLOADS = 3
    }

    private fun fraction(status: DownloadCenter.Status): Float =
        if (status.totalBytes > 0) (status.downloadedBytes.toFloat() / status.totalBytes).coerceIn(0f, 1f) else 0f

    // Archive identifiers are safe already, but a folder name should never contain "/"
    private fun safeName(text: String): String = text.replace(Regex("[^A-Za-z0-9._-]"), "_")
}
