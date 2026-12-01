package com.spzgroup.spz.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// A note the user writes while reading, tied to a page (PDF) or chapter (EPUB).
// When a book is deleted, its notes are deleted too (CASCADE).
@Entity(
    tableName = "notes",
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
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val position: Long, // the page or chapter, counted from 0
    val text: String,
    val createdAt: Long // time in milliseconds
)