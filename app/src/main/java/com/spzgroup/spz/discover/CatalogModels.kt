package com.spzgroup.spz.discover

// What the Discover tab shows. The same classes are used for both sources.

enum class CatalogSource { GUTENBERG, LIBRIVOX }

// Books come from Project Gutenberg, audiobooks from LibriVox
enum class DiscoverMode { BOOKS, AUDIOBOOKS }

// One title in the search results
data class CatalogItem(
    val source: CatalogSource,
    val sourceId: String, // Gutenberg book number or LibriVox (Internet Archive) identifier
    val title: String,
    val author: String,
    val coverUrl: String,
    val language: String, // a language code like "en", or a name like "English"
    val description: String,
    val popularity: Int, // number of downloads
    val epubUrl: String = "", // books only
    val subjects: List<String> = emptyList()
) {
    // Used to match a result with a title that is already in the library
    val key: String get() = libraryKey(source.name, sourceId)
}

// One page of results. nextPage is null on the last page.
data class CatalogPage(val items: List<CatalogItem>, val nextPage: String?)

// One chapter of an audiobook, as LibriVox lists it
data class RemoteChapter(
    val number: Int,
    val title: String,
    val url: String,
    val durationMs: Long
)

// What the detail page of an audiobook needs besides the search result
data class AudiobookDetails(
    val description: String,
    val chapters: List<RemoteChapter>
) {
    val totalMs: Long get() = chapters.sumOf { it.durationMs }
}

// A category chip. Each source names its categories a bit differently.
data class Topic(val label: String, val gutenberg: String, val archive: String)

val TOPICS = listOf(
    Topic("Fiction", "fiction", "fiction"),
    Topic("Adventure", "adventure", "adventure"),
    Topic("Mystery", "detective", "mystery OR detective"),
    Topic("Science fiction", "science fiction", "\"science fiction\""),
    Topic("Romance", "love stories", "romance OR love"),
    Topic("Horror", "horror", "horror OR ghost"),
    Topic("Children", "children", "children"),
    Topic("Poetry", "poetry", "poetry"),
    Topic("Philosophy", "philosophy", "philosophy"),
    Topic("History", "history", "history")
)

enum class CatalogLanguage(val label: String, val gutenbergCode: String, val archiveQuery: String) {
    ENGLISH("English", "en", "(english OR eng)"),
    ROMANIAN("Română", "ro", "(romanian OR rum OR ron)"),
    ANY("All languages", "", "")
}

// "GUTENBERG:1342"
fun libraryKey(source: String, sourceId: String): String = "$source:$sourceId"

// "en" -> "English". Unknown codes are shown as they are.
fun languageName(code: String): String = when (code.lowercase()) {
    "en", "eng", "english" -> "English"
    "ro", "rum", "ron", "romanian" -> "Română"
    "fr", "fre", "fra", "french" -> "French"
    "de", "ger", "deu", "german" -> "German"
    "es", "spa", "spanish" -> "Spanish"
    "it", "ita", "italian" -> "Italian"
    "pt", "por", "portuguese" -> "Portuguese"
    "nl", "dut", "nld", "dutch" -> "Dutch"
    "fi", "fin", "finnish" -> "Finnish"
    "la", "lat", "latin" -> "Latin"
    "" -> ""
    else -> code.replaceFirstChar { it.uppercase() }
}
