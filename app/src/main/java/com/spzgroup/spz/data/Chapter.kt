package com.spzgroup.spz.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// One chapter of an audiobook from LibriVox. Each chapter is its own MP3 file.
@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = Book::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class Chapter(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val number: Int, // 1, 2, 3...
    val title: String,
    val remoteUrl: String, // where it can be streamed or downloaded from
    val filePath: String = "", // the downloaded MP3, empty while it is only online
    val durationMs: Long = 0,
    val downloadId: Long = 0 // the Android download bringing it now, 0 if none, -1 waiting in line
)

// How many chapters of a book are downloaded, for the Library
data class ChapterStats(
    val bookId: Long,
    val total: Int,
    val downloaded: Int
)
