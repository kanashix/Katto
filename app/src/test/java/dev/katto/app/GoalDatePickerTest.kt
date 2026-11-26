package dev.katto.app

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalDatePickerTest {
    @Test fun utcRoundTripPreservesCalendarDay() {
        listOf("1969-12-31", "2028-02-29", "2030-01-01").forEach {
            val date = LocalDate.parse(it)
            assertEquals(date, pickerUtcMillisToDate(pickerDateToUtcMillis(date)))
        }
    }

    @Test fun pastDateAllowedOnlyWhenItWasPreviouslySaved() {
        val today = LocalDate.parse("2028-03-01")
        val previous = today.minusDays(2)
        assertTrue(goalDateAllowed(today, today, previous))
        assertTrue(goalDateAllowed(today.plusDays(1), today, previous))
        assertTrue(goalDateAllowed(previous, today, previous))
        assertFalse(goalDateAllowed(today.minusDays(1), today, previous))
        assertFalse(goalDateAllowed(previous, today, null))
    }
}
