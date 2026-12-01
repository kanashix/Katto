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
    @Test fun guidanceReflectsTheSpecificFormAndLegacyDate() {
        val today = LocalDate.parse("2028-03-01")
        val old = today.minusDays(2)
        assertTrue(CalendarContext.ENTRY.guidance(today, null).contains("passado"))
        assertTrue(CalendarContext.PURCHASE.guidance(today, null).contains("anteriores"))
        assertEquals("Escolha hoje ou uma data futura.", CalendarContext.GOAL.guidance(today, null))
        assertTrue(CalendarContext.GOAL.guidance(today, old).contains(old.displayDate()))
    }

    @Test fun fieldValidationRetainsTheFieldAndOriginalMessage() {
        val invalid = runCatching { atField("Valor em reais") { readMoneyInput("0") } }.exceptionOrNull()
        assertTrue(invalid is FieldIssue)
        assertEquals("Valor em reais", (invalid as FieldIssue).field)
        assertTrue(invalid.message.orEmpty().contains("maior que zero"))
        assertEquals(3590L, atField("Valor em reais") { readMoneyInput("3590") })
    }
}
