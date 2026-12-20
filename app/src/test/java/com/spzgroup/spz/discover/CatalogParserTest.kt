package com.spzgroup.spz.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Checks that we read the catalog answers correctly, using small hand-written samples
// shaped like the real Gutendex and Internet Archive responses.
class CatalogParserTest {

    // Shaped like www.gutenberg.org/ebooks/search.opds/ : navigation entries, then books
    private val opds = """
        <?xml version="1.0" encoding="utf-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom" xmlns:opds="http://opds-spec.org/">
          <title>Books: Most popular</title>
          <link rel="self" href="/ebooks/search.opds/?sort_order=downloads"/>
          <link rel="next" title="Next Page" href="/ebooks/search.opds/?sort_order=downloads&amp;start_index=26"/>
          <entry>
            <title>Sort Alphabetically by Title</title>
            <id>https://www.gutenberg.org/ebooks/search.opds/?sort_order=title</id>
            <link rel="subsection" href="/ebooks/search.opds/?sort_order=title"/>
          </entry>
          <entry>
            <title>Pride and Prejudice</title>
            <content type="text">Jane Austen</content>
            <id>https://www.gutenberg.org/ebooks/1342.opds</id>
            <link rel="subsection" href="/ebooks/1342.opds"/>
          </entry>
          <entry>
            <title>Dracula</title>
            <author><name>Bram Stoker</name></author>
            <id>urn:example</id>
            <link rel="subsection" href="/ebooks/345.opds"/>
          </entry>
        </feed>
    """.trimIndent()

    @Test
    fun gutenbergOpds_readsBooksAndSkipsMenuEntries() {
        val page = CatalogParser.parseGutenbergOpds(opds)

        assertEquals(listOf("1342", "345"), page.items.map { it.sourceId })
        val book = page.items[0]
        assertEquals(CatalogSource.GUTENBERG, book.source)
        assertEquals("Pride and Prejudice", book.title)
        assertEquals("Jane Austen", book.author)
        assertEquals("https://www.gutenberg.org/ebooks/1342.epub3.images", book.epubUrl)
        assertEquals("https://www.gutenberg.org/cache/epub/1342/pg1342.cover.medium.jpg", book.coverUrl)
        assertEquals("GUTENBERG:1342", book.key)
        // The author can also be in <author><name>, and the number only in a link
        assertEquals("Bram Stoker", page.items[1].author)
        assertEquals(
            "https://www.gutenberg.org/ebooks/search.opds/?sort_order=downloads&start_index=26",
            page.nextPage
        )
    }

    @Test
    fun gutenbergOpds_lastPageHasNoNext() {
        val page = CatalogParser.parseGutenbergOpds(
            """<feed xmlns="http://www.w3.org/2005/Atom"><title>Empty</title></feed>"""
        )
        assertTrue(page.items.isEmpty())
        assertNull(page.nextPage)
    }

    @Test
    fun gutenbergSearchUrl_putsFiltersInTheQuery() {
        val url = CatalogApi.gutenbergSearchUrl("dickens", TOPICS.first { it.label == "Science fiction" }, CatalogLanguage.ROMANIAN)
        assertEquals(
            "https://www.gutenberg.org/ebooks/search.opds/?sort_order=downloads" +
                "&query=dickens%20s.science%20s.fiction%20l.ro",
            url
        )
        assertEquals(
            "https://www.gutenberg.org/ebooks/search.opds/?sort_order=downloads",
            CatalogApi.gutenbergSearchUrl("", null, CatalogLanguage.ANY)
        )
    }

    @Test
    fun archiveSearch_readsTextOrListFields() {
        val json = """
            {"response": {"numFound": 45, "start": 0, "docs": [
              {"identifier": "pride_prejudice_librivox", "title": "Pride and Prejudice (version 3), by Jane Austen",
               "creator": ["Jane Austen"], "language": "English",
               "description": "<p>Read by <b>volunteers</b>.</p>", "downloads": 9000},
              {"title": "No identifier, skipped"}
            ]}}
        """.trimIndent()

        val page = CatalogParser.parseArchiveSearch(json, page = 1, pageSize = 30)

        assertEquals(1, page.items.size)
        val item = page.items[0]
        assertEquals(CatalogSource.LIBRIVOX, item.source)
        assertEquals("pride_prejudice_librivox", item.sourceId)
        assertEquals("Pride and Prejudice", item.title)
        assertEquals("Jane Austen", item.author)
        assertEquals("Read by volunteers.", item.description)
        assertEquals("https://archive.org/services/img/pride_prejudice_librivox", item.coverUrl)
        // 45 results, 30 per page: there is a page 2 but no page 3
        assertEquals("2", page.nextPage)
        assertNull(CatalogParser.parseArchiveSearch(json, page = 2, pageSize = 30).nextPage)
    }

    @Test
    fun audiobookFiles_picksOneQualityInTrackOrder() {
        val json = """
            {"metadata": {"identifier": "book_lv", "description": "A story."},
             "files": [
               {"name": "book_02_64kb.mp3", "format": "64Kbps MP3", "track": "02/03", "title": "Chapter Two", "length": "61.5"},
               {"name": "book_01_64kb.mp3", "format": "64Kbps MP3", "track": "01/03", "title": "Chapter One", "length": "12:30"},
               {"name": "book_03_64kb.mp3", "format": "64Kbps MP3", "track": "03/03", "length": "1:00:00"},
               {"name": "book_01.mp3", "format": "128Kbps MP3", "track": "01/03", "title": "Chapter One"},
               {"name": "book.jpg", "format": "JPEG"}
             ]}
        """.trimIndent()

        val details = CatalogParser.parseAudiobookFiles(json, "book_lv")

        assertEquals("A story.", details.description)
        assertEquals(3, details.chapters.size)
        assertEquals(listOf("Chapter One", "Chapter Two", "Chapter 3"), details.chapters.map { it.title })
        assertEquals(listOf(1, 2, 3), details.chapters.map { it.number })
        assertEquals("https://archive.org/download/book_lv/book_01_64kb.mp3", details.chapters[0].url)
        assertEquals(750_000L + 61_500L + 3_600_000L, details.totalMs)
    }

    @Test
    fun parseDuration_acceptsSecondsAndClockTimes() {
        assertEquals(754_320L, CatalogParser.parseDuration("754.32"))
        assertEquals(754_000L, CatalogParser.parseDuration("12:34"))
        assertEquals(3_723_000L, CatalogParser.parseDuration("1:02:03"))
        assertEquals(0L, CatalogParser.parseDuration(""))
        assertEquals(0L, CatalogParser.parseDuration("abc"))
    }

    @Test
    fun trackNumber_readsTheFirstNumber() {
        assertEquals(3, CatalogParser.trackNumber("03/24"))
        assertEquals(7, CatalogParser.trackNumber("7"))
        assertEquals(Int.MAX_VALUE, CatalogParser.trackNumber(""))
    }

    @Test
    fun cleanTitle_removesVersionAndLibriVox() {
        assertEquals("Dracula", CatalogParser.cleanTitle("Dracula (Version 2)"))
        assertEquals("Emma", CatalogParser.cleanTitle("Emma - LibriVox"))
        assertEquals("The Raven", CatalogParser.cleanTitle("The Raven"))
    }

    @Test
    fun stripHtml_keepsOnlyText() {
        assertEquals(
            "Tom & Huck\nOn the river.",
            CatalogParser.stripHtml("<p>Tom &amp; Huck</p><i>On the river.</i>")
        )
    }
}
