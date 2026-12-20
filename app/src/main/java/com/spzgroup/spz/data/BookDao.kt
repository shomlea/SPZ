package com.spzgroup.spz.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {

    // All books, missing ones included (the Library shows them in their own section)
    @Query("SELECT * FROM books ORDER BY title")
    fun getAll(): Flow<List<Book>>

    @Query("SELECT * FROM books")
    suspend fun getAllOnce(): List<Book>

    // Books or audiobooks whose file is on the phone
    @Query("SELECT COUNT(*) FROM books WHERE mediaType = :mediaType AND missing = 0")
    fun countByType(mediaType: String): Flow<Int>

    // Titles the user has opened at least once
    @Query("SELECT COUNT(*) FROM books WHERE lastOpenedAt > 0 AND missing = 0")
    fun countOpened(): Flow<Int>

    @Query("SELECT * FROM books WHERE id = :bookId")
    suspend fun getById(bookId: Long): Book?

    // The title opened most recently (lastOpenedAt is 0 for titles never opened)
    @Query("SELECT * FROM books WHERE lastOpenedAt > 0 AND missing = 0 ORDER BY lastOpenedAt DESC LIMIT 1")
    fun getLastOpened(): Flow<Book?>

    @Query("SELECT * FROM books WHERE title = :title AND fileSizeBytes = :size LIMIT 1")
    suspend fun findByTitleAndSize(title: String, size: Long): Book?

    @Insert
    suspend fun insert(book: Book): Long

    @Delete
    suspend fun delete(book: Book)

    @Query("UPDATE books SET lastOpenedAt = :time WHERE id = :bookId")
    suspend fun markOpened(bookId: Long, time: Long)

    @Query("UPDATE books SET position = :position, totalUnits = :totalUnits WHERE id = :bookId")
    suspend fun updateProgress(bookId: Long, position: Long, totalUnits: Long)

    @Query("UPDATE books SET position = position + 1 WHERE id = :bookId")
    suspend fun increasePosition(bookId: Long)

    @Query("UPDATE books SET missing = :missing WHERE id = :bookId")
    suspend fun setMissing(bookId: Long, missing: Boolean)

    // "Find file": the book gets a new file, but keeps its progress, notes and reflections
    @Query("UPDATE books SET filePath = :filePath, fileSizeBytes = :size, missing = 0 WHERE id = :bookId")
    suspend fun updateFile(bookId: Long, filePath: String, size: Long)

    // --- Titles from Discover ---

    @Query("SELECT * FROM books WHERE source = :source AND sourceId = :sourceId LIMIT 1")
    suspend fun findBySource(source: String, sourceId: String): Book?

    // Books whose file is being downloaded right now
    @Query("SELECT * FROM books WHERE downloadId != 0")
    suspend fun getDownloading(): List<Book>

    @Query("UPDATE books SET downloadId = :downloadId WHERE id = :bookId")
    suspend fun setDownload(bookId: Long, downloadId: Long)

    // The download finished: remember the file and forget the download
    @Query(
        "UPDATE books SET filePath = :filePath, fileSizeBytes = :size, downloadId = 0, missing = 0 " +
            "WHERE id = :bookId"
    )
    suspend fun finishDownload(bookId: Long, filePath: String, size: Long)
}