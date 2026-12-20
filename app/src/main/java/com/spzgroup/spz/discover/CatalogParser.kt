package com.spzgroup.spz.discover

import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

// Turns the answers of Project Gutenberg (XML) and the Internet Archive (JSON) into our own classes.
// Kept apart from the network code so it can be checked with unit tests.
object CatalogParser {

    // --- Project Gutenberg (its OPDS feed) ---

    // Each <entry> is one book. Other entries (like "Sort alphabetically") have no
    // book number in their links, so they are skipped.
    fun parseGutenbergOpds(xml: String): CatalogPage {
        val factory = DocumentBuilderFactory.newInstance()
        val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray()))
        val items = mutableListOf<CatalogItem>()
        var nextPage: String? = null

        val links = document.getElementsByTagName("link")
        for (i in 0 until links.length) {
            val link = links.item(i) as Element
            // Only the feed's own "next" link, not one inside an entry
            if (link.getAttribute("rel") == "next" && (link.parentNode as Element).tagName == "feed") {
                nextPage = absolute(link.getAttribute("href"))
            }
        }

        val entries = document.getElementsByTagName("entry")
        for (i in 0 until entries.length) {
            val entry = entries.item(i) as Element
            val id = bookNumber(entry) ?: continue
            val title = child(entry, "title")
            items += CatalogItem(
                source = CatalogSource.GUTENBERG,
                sourceId = id,
                title = title.ifEmpty { "Untitled" },
                // Search results put the author in <content>, book feeds in <author><name>
                author = child(entry, "content").ifEmpty { child(entry, "name") }.ifEmpty { "Unknown author" },
                coverUrl = CatalogApi.gutenbergCoverUrl(id),
                language = "",
                description = "",
                popularity = 0,
                epubUrl = CatalogApi.gutenbergEpubUrl(id)
            )
        }
        return CatalogPage(items.distinctBy { it.sourceId }, nextPage)
    }

    // "https://www.gutenberg.org/ebooks/1342.opds" -> "1342"
    private fun bookNumber(entry: Element): String? {
        val pattern = Regex("/ebooks/(\\d+)")
        pattern.find(child(entry, "id"))?.let { return it.groupValues[1] }
        val links = entry.getElementsByTagName("link")
        for (i in 0 until links.length) {
            pattern.find((links.item(i) as Element).getAttribute("href"))?.let { return it.groupValues[1] }
        }
        return null
    }

    private fun child(parent: Element, tag: String): String {
        val nodes = parent.getElementsByTagName(tag)
        return if (nodes.length == 0) "" else nodes.item(0).textContent.trim()
    }

    // Links in the feed may start with "/": we add the site
    private fun absolute(href: String): String =
        if (href.startsWith("/")) CatalogApi.GUTENBERG + href else href

    // --- LibriVox audiobooks (Internet Archive search) ---

    fun parseArchiveSearch(json: String, page: Int, pageSize: Int): CatalogPage {
        val response = JSONObject(json).optJSONObject("response") ?: return CatalogPage(emptyList(), null)
        val docs = response.optJSONArray("docs") ?: JSONArray()
        val items = mutableListOf<CatalogItem>()

        for (i in 0 until docs.length()) {
            val doc = docs.optJSONObject(i) ?: continue
            val id = text(doc, "identifier")
            if (id.isEmpty()) continue
            val author = oneOrFirst(doc, "creator").ifEmpty { "Unknown author" }
            items += CatalogItem(
                source = CatalogSource.LIBRIVOX,
                sourceId = id,
                // "Emma, by Jane Austen" -> "Emma": the author is shown on its own line
                title = cleanTitle(oneOrFirst(doc, "title")).removeSuffix(", by $author").ifEmpty { "Untitled" },
                author = author,
                coverUrl = CatalogApi.audiobookCoverUrl(id),
                language = oneOrFirst(doc, "language"),
                description = stripHtml(oneOrFirst(doc, "description")),
                popularity = doc.optInt("downloads")
            )
        }

        // More pages if we haven't reached the total yet
        val found = response.optInt("numFound")
        val hasMore = page * pageSize < found && docs.length() > 0
        return CatalogPage(items, nextPage = if (hasMore) (page + 1).toString() else null)
    }

    // --- One audiobook's chapters (Internet Archive metadata) ---

    fun parseAudiobookFiles(json: String, identifier: String): AudiobookDetails {
        val root = JSONObject(json)
        val metadata = root.optJSONObject("metadata") ?: JSONObject()
        val files = root.optJSONArray("files") ?: JSONArray()

        // Each chapter is stored in several qualities. We pick the smallest one that exists.
        val all = (0 until files.length()).mapNotNull { files.optJSONObject(it) }
            .filter { text(it, "name").endsWith(".mp3", ignoreCase = true) }
        val chosen = listOf("64Kbps MP3", "VBR MP3", "128Kbps MP3")
            .map { quality -> all.filter { text(it, "format") == quality } }
            .firstOrNull { it.isNotEmpty() }
            ?: all

        val chapters = chosen
            .sortedWith(compareBy({ trackNumber(text(it, "track")) }, { text(it, "name") }))
            .mapIndexed { index, file ->
                RemoteChapter(
                    number = index + 1,
                    title = text(file, "title").ifEmpty { "Chapter ${index + 1}" },
                    url = CatalogApi.audiobookFileUrl(identifier, text(file, "name")),
                    durationMs = parseDuration(text(file, "length"))
                )
            }

        return AudiobookDetails(
            description = stripHtml(oneOrFirst(metadata, "description")),
            chapters = chapters
        )
    }

    // "03/24" or "3" -> 3. Files without a number go last.
    fun trackNumber(track: String): Int =
        track.substringBefore("/").trim().toIntOrNull() ?: Int.MAX_VALUE

    // The Archive writes lengths as seconds ("754.32") or as a clock ("12:34", "1:02:03")
    fun parseDuration(text: String): Long {
        if (text.isBlank()) return 0
        if (!text.contains(":")) return ((text.toDoubleOrNull() ?: 0.0) * 1000).toLong()

        var seconds = 0.0
        for (part in text.split(":")) {
            seconds = seconds * 60 + (part.toDoubleOrNull() ?: return 0)
        }
        return (seconds * 1000).toLong()
    }

    // --- Small helpers ---

    // JSON null becomes "", not the text "null"
    private fun text(obj: JSONObject, key: String): String =
        if (obj.isNull(key)) "" else obj.optString(key).trim()

    // Some Archive fields are a single text, others a list. We want the first value either way.
    private fun oneOrFirst(obj: JSONObject, key: String): String {
        if (obj.isNull(key)) return ""
        val array = obj.optJSONArray(key)
        return if (array != null) firstString(array) else obj.optString(key).trim()
    }

    private fun firstString(array: JSONArray?): String =
        if (array == null || array.length() == 0) "" else array.optString(0).trim()

    // LibriVox titles often end in "(version 2)" or "LibriVox": we keep the part people read
    fun cleanTitle(title: String): String =
        title.replace(Regex("\\s*\\((?i:version \\d+)\\)"), "")
            .replace(Regex("(?i)\\s*-?\\s*librivox\\s*$"), "")
            .trim()

    // Descriptions come with HTML tags like <p> and <br>: we keep only the text
    fun stripHtml(html: String): String =
        html.replace(Regex("(?i)<br\\s*/?>|</p>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n\\s*\\n+"), "\n\n")
            .trim()
}
