package com.spzgroup.spz.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.spzgroup.spz.discover.DownloadCenter
import com.spzgroup.spz.reminders.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ImportResult { SUCCESS, DUPLICATE, UNSUPPORTED, WRONG_FORMAT, FAILED }

class AppRepository(
    database: AppDatabase,
    private val context: Context,
    private val downloads: DownloadCenter
) {
    private val bookDao = database.bookDao()
    private val reflectionDao = database.reflectionDao()
    private val progressDao = database.dailyProgressDao()
    private val milestoneDao = database.milestoneDao()
    private val reminderDao = database.reminderDao()
    private val noteDao = database.noteDao()
    private val chapterDao = database.chapterDao()

    // --- Books and audiobooks ---

    val books: Flow<List<Book>> = bookDao.getAll()
    val ebookCount: Flow<Int> = bookDao.countByType(Book.EBOOK)
    val audiobookCount: Flow<Int> = bookDao.countByType(Book.AUDIOBOOK)
    val lastOpenedBook: Flow<Book?> = bookDao.getLastOpened()

    suspend fun getBook(bookId: Long): Book? = bookDao.getById(bookId)

    suspend fun markOpened(bookId: Long) = bookDao.markOpened(bookId, System.currentTimeMillis())

    suspend fun saveProgress(bookId: Long, position: Long, totalUnits: Long) =
        bookDao.updateProgress(bookId, position, totalUnits)

    suspend fun increasePosition(bookId: Long) = bookDao.increasePosition(bookId)

    suspend fun deleteBook(book: Book) = withContext(Dispatchers.IO) {
        // Audiobooks from LibriVox: stop their downloads and remove the downloaded chapters
        val chapters = chapterDao.getForBook(book.id)
        downloads.cancel(
            listOfNotNull(book.downloadId.takeIf { it != 0L }) +
                chapters.filter { it.downloadId > 0 }.map { it.downloadId } // skip waiting ones
        )
        chapters.forEach { if (it.filePath.isNotEmpty()) File(it.filePath).delete() }
        chapters.firstOrNull { it.filePath.isNotEmpty() }?.let { File(it.filePath).parentFile?.delete() }

        bookDao.delete(book) // the chapters go with it
        if (book.filePath.isNotEmpty()) {
            File(book.filePath).delete()
            epubFolder(book).deleteRecursively()
        }
    }

    // The chapters of a LibriVox audiobook, empty for other titles
    suspend fun chaptersFor(bookId: Long): List<Chapter> = chapterDao.getForBook(bookId)

    // The player learned a chapter's real length (some are missing from LibriVox's list)
    suspend fun saveChapterDuration(chapterId: Long, durationMs: Long) =
        chapterDao.setDuration(chapterId, durationMs)

    // --- Missing files ---

    // Checks every book's file and marks the ones that are gone.
    // Called when the app comes to the front and when the Library opens.
    suspend fun refreshAvailability() = withContext(Dispatchers.IO) {
        bookDao.getAllOnce().forEach { checkAvailable(it) }
    }

    // Returns true if the book's file is on the phone, and saves the answer
    suspend fun checkAvailable(book: Book): Boolean = withContext(Dispatchers.IO) {
        val available = when {
            book.downloadId != 0L -> true // still downloading: not missing
            book.source == Book.SOURCE_LIBRIVOX -> true // can always be played from the internet
            else -> book.filePath.isNotEmpty() && File(book.filePath).exists()
        }
        // Only write when something changed, so the screens don't redraw for nothing
        if (book.missing == available) {
            bookDao.setMissing(book.id, !available)
        }
        available
    }

    // "Find file": gives a missing book a new file and keeps its progress, notes and reflections
    suspend fun relinkBook(book: Book, uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        val fileName = (getFileName(uri) ?: book.title).replace("/", "_")
        val format = detectFormat(fileName) ?: return@withContext ImportResult.UNSUPPORTED
        if (format != book.format) return@withContext ImportResult.WRONG_FORMAT

        val newFile = copyIntoApp(uri, fileName) ?: return@withContext ImportResult.FAILED

        // The old copy (if any) and the old unzipped EPUB are not needed anymore
        if (book.filePath.isNotEmpty()) {
            File(book.filePath).delete()
            epubFolder(book).deleteRecursively()
        }
        bookDao.updateFile(book.id, newFile.absolutePath, newFile.length())
        ImportResult.SUCCESS
    }

    // --- Reflections and notes ---

    fun reflectionsFor(bookId: Long): Flow<List<Reflection>> = reflectionDao.getForBook(bookId)

    suspend fun addReflection(bookId: Long, text: String, rating: Int) {
        reflectionDao.insert(Reflection(bookId = bookId, text = text, rating = rating))
    }

    fun notesFor(bookId: Long): Flow<List<Note>> = noteDao.getForBook(bookId)

    suspend fun addNote(bookId: Long, position: Long, text: String) {
        noteDao.insert(
            Note(bookId = bookId, position = position, text = text, createdAt = System.currentTimeMillis())
        )
    }

    suspend fun deleteNote(note: Note) = noteDao.delete(note)

    // --- Daily progress and statistics ---

    // Today's date, checked once a minute, so Home moves on to the new day after midnight
    private val todayDate: Flow<String> = flow {
        while (true) {
            emit(today())
            delay(60_000)
        }
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun todayProgress(): Flow<DailyProgress?> = todayDate.flatMapLatest { progressDao.observe(it) }

    val progressHistory: Flow<List<DailyProgress>> = progressDao.getAll()
    val openedBookCount: Flow<Int> = bookDao.countOpened()

    suspend fun addReadingMinutes(minutes: Int) = addMinutes(reading = minutes, listening = 0)

    suspend fun addListeningMinutes(minutes: Int) = addMinutes(reading = 0, listening = minutes)

    private suspend fun addMinutes(reading: Int, listening: Int) {
        val date = today()
        val existing = progressDao.get(date)
        if (existing == null) {
            progressDao.insert(
                DailyProgress(date = date, readingMinutes = reading, listeningMinutes = listening)
            )
        } else {
            progressDao.update(
                existing.copy(
                    readingMinutes = existing.readingMinutes + reading,
                    listeningMinutes = existing.listeningMinutes + listening
                )
            )
        }
    }

    private fun today(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    // --- Daily goals ---

    val milestones: Flow<List<Milestone>> = milestoneDao.getAll()

    suspend fun setDailyGoal(type: String, minutes: Int) =
        milestoneDao.save(Milestone(type = type, dailyGoalMinutes = minutes))

    // --- Reminders ---

    val reminders: Flow<List<Reminder>> = reminderDao.getAll()

    suspend fun getReminder(reminderId: Long): Reminder? = reminderDao.getById(reminderId)

    suspend fun saveReminder(reminder: Reminder) {
        val saved = if (reminder.id == 0L) {
            reminder.copy(id = reminderDao.insert(reminder))
        } else {
            reminderDao.update(reminder)
            reminder
        }
        ReminderScheduler.schedule(context, saved)
    }

    suspend fun deleteReminder(reminder: Reminder) {
        ReminderScheduler.cancel(context, reminder.id)
        reminderDao.delete(reminder)
    }

    suspend fun rescheduleReminders() {
        reminderDao.getAllOnce().forEach { ReminderScheduler.schedule(context, it) }
    }

    // --- Files ---

    suspend fun loadEpubChapters(book: Book): List<File> = withContext(Dispatchers.IO) {
        try {
            EpubReader.open(File(book.filePath), epubFolder(book))
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun epubFolder(book: Book) = File(context.filesDir, "epub/${File(book.filePath).name}")

    suspend fun importBook(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        val fileName = (getFileName(uri) ?: "Unknown title").replace("/", "_")
        val title = fileName.substringBeforeLast(".")
        val format = detectFormat(fileName) ?: return@withContext ImportResult.UNSUPPORTED
        val mediaType = if (format == "AUDIO") Book.AUDIOBOOK else Book.EBOOK

        val target = copyIntoApp(uri, fileName) ?: return@withContext ImportResult.FAILED

        val size = target.length()
        if (bookDao.findByTitleAndSize(title, size) != null) {
            target.delete()
            return@withContext ImportResult.DUPLICATE
        }

        try {
            bookDao.insert(
                Book(
                    title = title,
                    mediaType = mediaType,
                    format = format,
                    filePath = target.absolutePath,
                    fileSizeBytes = size
                )
            )
            ImportResult.SUCCESS
        } catch (e: Exception) {
            target.delete()
            ImportResult.FAILED
        }
    }

    // Copies the picked file into filesDir/books. Returns null if the copy failed.
    private fun copyIntoApp(uri: Uri, fileName: String): File? {
        val booksDir = File(context.filesDir, "books")
        booksDir.mkdirs()
        val target = File(booksDir, "${System.currentTimeMillis()}_$fileName")

        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { source ->
                FileOutputStream(target).use { output -> source.copyTo(output) }
            }
            target
        } catch (e: Exception) {
            target.delete()
            null
        }
    }

    private fun detectFormat(fileName: String): String? =
        when (fileName.substringAfterLast('.', "").lowercase()) {
            "pdf" -> "PDF"
            "epub" -> "EPUB"
            "mp3", "m4a", "m4b", "aac", "ogg", "wav", "flac" -> "AUDIO"
            else -> null
        }

    private fun getFileName(uri: Uri): String? {
        val cursor = context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        ) ?: return null
        cursor.use {
            return if (it.moveToFirst()) it.getString(0) else null
        }
    }
}