package com.spzgroup.spz.discover

// An audiobook with chapters is saved as one long timeline: position 0 is the start of
// chapter 1 and the end is the end of the last chapter. These functions move between
// that position and "chapter X, at Y ms", which is what the player understands.
object ChapterTimeline {

    // Where a position falls: the chapter (from 0) and the time inside it
    fun locate(durations: List<Long>, positionMs: Long): Pair<Int, Long> {
        if (durations.isEmpty()) return 0 to 0L
        var start = 0L
        for ((index, duration) in durations.withIndex()) {
            if (positionMs < start + duration) return index to (positionMs - start).coerceAtLeast(0L)
            start += duration
        }
        // Past the end: the end of the last chapter
        return durations.lastIndex to durations.last()
    }

    // The position on the whole timeline of "chapter index, at offset ms"
    fun position(durations: List<Long>, index: Int, offsetMs: Long): Long =
        durations.take(index.coerceAtLeast(0)).sum() + offsetMs.coerceAtLeast(0L)
}
