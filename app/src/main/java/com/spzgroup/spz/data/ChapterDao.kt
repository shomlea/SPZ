package com.spzgroup.spz.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChapterDao {

    @Insert
    suspend fun insertAll(chapters: List<Chapter>)

    @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY number")
    suspend fun getForBook(bookId: Long): List<Chapter>

    @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY number")
    fun observeForBook(bookId: Long): Flow<List<Chapter>>

    // Chapters that are being downloaded right now
    @Query("SELECT * FROM chapters WHERE downloadId != 0")
    suspend fun getDownloading(): List<Chapter>

    @Query(
        "SELECT bookId, COUNT(*) AS total, " +
            "SUM(CASE WHEN filePath != '' THEN 1 ELSE 0 END) AS downloaded " +
            "FROM chapters GROUP BY bookId"
    )
    fun observeStats(): Flow<List<ChapterStats>>

    @Query("UPDATE chapters SET downloadId = :downloadId WHERE id = :chapterId")
    suspend fun setDownload(chapterId: Long, downloadId: Long)

    // The download finished: remember the file and forget the download
    @Query("UPDATE chapters SET filePath = :filePath, downloadId = 0 WHERE id = :chapterId")
    suspend fun setFile(chapterId: Long, filePath: String)

    @Query("UPDATE chapters SET durationMs = :durationMs WHERE id = :chapterId")
    suspend fun setDuration(chapterId: Long, durationMs: Long)
}
