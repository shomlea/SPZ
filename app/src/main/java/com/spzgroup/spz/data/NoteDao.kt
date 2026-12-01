package com.spzgroup.spz.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    // In reading order: first by page or chapter, then by when they were written
    @Query("SELECT * FROM notes WHERE bookId = :bookId ORDER BY position, createdAt")
    fun getForBook(bookId: Long): Flow<List<Note>>

    @Insert
    suspend fun insert(note: Note)

    @Delete
    suspend fun delete(note: Note)
}