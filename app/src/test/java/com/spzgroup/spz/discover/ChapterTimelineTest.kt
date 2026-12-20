package com.spzgroup.spz.discover

import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterTimelineTest {

    // Three chapters: 10 s, 20 s and 30 s
    private val durations = listOf(10_000L, 20_000L, 30_000L)

    @Test
    fun locate_findsChapterAndOffset() {
        assertEquals(0 to 0L, ChapterTimeline.locate(durations, 0))
        assertEquals(0 to 9_999L, ChapterTimeline.locate(durations, 9_999))
        assertEquals(1 to 0L, ChapterTimeline.locate(durations, 10_000))
        assertEquals(2 to 5_000L, ChapterTimeline.locate(durations, 35_000))
    }

    @Test
    fun locate_pastTheEndStaysOnLastChapter() {
        assertEquals(2 to 30_000L, ChapterTimeline.locate(durations, 99_000))
    }

    @Test
    fun locate_withoutChapters() {
        assertEquals(0 to 0L, ChapterTimeline.locate(emptyList(), 5_000))
    }

    @Test
    fun position_isTheOppositeOfLocate() {
        assertEquals(35_000L, ChapterTimeline.position(durations, 2, 5_000))
        assertEquals(0L, ChapterTimeline.position(durations, 0, 0))
        for (ms in listOf(0L, 1L, 10_000L, 29_999L, 59_999L)) {
            val (index, offset) = ChapterTimeline.locate(durations, ms)
            assertEquals(ms, ChapterTimeline.position(durations, index, offset))
        }
    }
}
