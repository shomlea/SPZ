package com.spzgroup.spz.discover

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// Builds the web addresses we ask, and downloads their answers as text.
// Both services are free and need no account or key.
object CatalogApi {

    // Some servers refuse requests that don't say who is asking
    const val USER_AGENT = "SPZ/1.0 (student reading app for Android)"

    // Results per page for audiobooks (Gutenberg decides its own page size)
    const val ARCHIVE_PAGE_SIZE = 30

    // --- Project Gutenberg, through its own OPDS catalog (an Atom/XML feed for apps) ---

    const val GUTENBERG = "https://www.gutenberg.org"

    // Public-domain books, the most downloaded first. Gutenberg's search understands
    // "s.word" for a subject and "l.en" for a language, so filters go into the query.
    fun gutenbergSearchUrl(query: String, topic: Topic?, language: CatalogLanguage): String {
        val words = mutableListOf<String>()
        if (query.isNotBlank()) words += query.trim()
        topic?.gutenberg?.split(" ")?.forEach { words += "s.$it" }
        if (language.gutenbergCode.isNotEmpty()) words += "l." + language.gutenbergCode
        val search = if (words.isEmpty()) "" else "&query=" + encode(words.joinToString(" "))
        return "$GUTENBERG/ebooks/search.opds/?sort_order=downloads$search"
    }

    // Gutenberg's own addresses for a book's EPUB and cover
    fun gutenbergEpubUrl(id: String): String = "$GUTENBERG/ebooks/$id.epub3.images"
    fun gutenbergCoverUrl(id: String): String = "$GUTENBERG/cache/epub/$id/pg$id.cover.medium.jpg"

    // --- LibriVox audiobooks, through the Internet Archive, which stores all of them ---

    private const val ARCHIVE_SEARCH = "https://archive.org/advancedsearch.php"

    fun audiobookSearchUrl(query: String, topic: Topic?, language: CatalogLanguage, page: Int): String {
        val parts = mutableListOf("collection:librivoxaudio", "mediatype:audio")

        // Only letters, digits and spaces, so the user's text can't break the search
        val words = query.replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim().replace(Regex("\\s+"), " ")
        if (words.isNotEmpty()) parts += "(title:($words) OR creator:($words))"
        if (topic != null) parts += "subject:(${topic.archive})"
        if (language.archiveQuery.isNotEmpty()) parts += "language:${language.archiveQuery}"

        val fields = listOf("identifier", "title", "creator", "description", "language", "downloads")
            .joinToString("") { "&fl%5B%5D=$it" }
        return ARCHIVE_SEARCH + "?q=" + encode(parts.joinToString(" AND ")) + fields +
            "&sort%5B%5D=downloads+desc&rows=$ARCHIVE_PAGE_SIZE&page=$page&output=json"
    }

    // The list of files (chapters) of one audiobook
    fun audiobookFilesUrl(identifier: String): String = "https://archive.org/metadata/" + encode(identifier)

    // The cover the Internet Archive keeps for every item
    fun audiobookCoverUrl(identifier: String): String = "https://archive.org/services/img/" + encode(identifier)

    // Where one file of an audiobook can be streamed or downloaded
    fun audiobookFileUrl(identifier: String, fileName: String): String =
        "https://archive.org/download/" + encode(identifier) + "/" +
            fileName.split("/").joinToString("/") { encode(it) }

    // Spaces become %20, not "+", so the address also works as a path
    fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    // Downloads a web page as text. Call it off the main thread. Throws IOException on errors.
    fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", USER_AGENT)
        connection.setRequestProperty("Accept", "application/json, application/atom+xml")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("The server answered $code")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
