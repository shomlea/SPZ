package com.spzgroup.spz

import com.spzgroup.spz.ui.theme.warmthAt
import org.junit.Assert.assertEquals
import org.junit.Test

class NightFilterTest {

    @Test
    fun day_hasNoTint() {
        assertEquals(0f, warmthAt(12f), 0.001f)
    }

    @Test
    fun night_hasFullTint() {
        assertEquals(1f, warmthAt(23f), 0.001f)
        assertEquals(1f, warmthAt(3f), 0.001f)
    }

    @Test
    fun evening_growsSlowly() {
        assertEquals(0.5f, warmthAt(19f), 0.001f) // halfway between 17:00 and 21:00
    }

    @Test
    fun morning_fadesOut() {
        assertEquals(0.5f, warmthAt(6f), 0.001f) // halfway between 5:00 and 7:00
    }
}