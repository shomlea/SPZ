package com.spzgroup.spz.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class Book(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String = "",
    val mediaType: String, // "EBOOK" or "AUDIOBOOK"
    val format: String = "", // "PDF", "EPUB" or "AUDIO"
    val filePath: String = "", // the file on the phone, empty until it is downloaded
    val fileSizeBytes: Long = 0,
    val position: Long = 0, // PDF page, EPUB chapter or audio position in ms
    val totalUnits: Long = 0, // number of pages, chapters or audio length in ms
    val lastOpenedAt: Long = 0, // 0 = never opened
    val coverPath: String = "", // a cover image: a web address for titles from Discover
    // true when the file can't be found on the phone anymore
    @ColumnInfo(defaultValue = "0") val missing: Boolean = false,
    // Where the title comes from: "" for files the user added, "GUTENBERG" or "LIBRIVOX"
    val source: String = "",
    // The title's id at its source, so it is never added twice
    val sourceId: String = "",
    // Gutenberg: where the EPUB is downloaded from
    val remoteUrl: String = "",
    // The Android download that is bringing the file right now, 0 if none
    @ColumnInfo(defaultValue = "0") val downloadId: Long = 0
) {
    companion object {
        const val EBOOK = "EBOOK"
        const val AUDIOBOOK = "AUDIOBOOK"

        const val SOURCE_GUTENBERG = "GUTENBERG"
        const val SOURCE_LIBRIVOX = "LIBRIVOX"
    }
}
