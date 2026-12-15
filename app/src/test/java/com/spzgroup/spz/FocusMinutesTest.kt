package com.spzgroup.spz

import com.spzgroup.spz.timer.parseFocusMinutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// The "Custom time" dialog in Focus mode accepts only whole minutes from 1 to 180
class FocusMinutesTest {

    @Test
    fun acceptsNumbersInRange() {
        assertEquals(1, parseFocusMinutes("1"))
        assertEquals(40, parseFocusMinutes("40"))
        assertEquals(180, parseFocusMinutes("180"))
        assertEquals(90, parseFocusMinutes(" 90 "))
    }

    @Test
    fun rejectsNumbersOutOfRange() {
        assertNull(parseFocusMinutes("0"))
        assertNull(parseFocusMinutes("181"))
        assertNull(parseFocusMinutes("-5"))
    }

    @Test
    fun rejectsTextThatIsNotANumber() {
        assertNull(parseFocusMinutes(""))
        assertNull(parseFocusMinutes("abc"))
        assertNull(parseFocusMinutes("12.5"))
    }
}