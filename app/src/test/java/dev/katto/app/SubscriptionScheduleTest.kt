package dev.katto.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SubscriptionScheduleTest {
    @Test fun upcomingChargesUsePersistedOccurrencesOnceAndExcludePaidOrPastRows() {
        val month = YearMonth.of(2026, 12)
        val pixRule = Recurring("pix", "Spotify", 4090, "expense", "subscriptions", 12,
            subscription = true, startMonth = "2026-10", payment = SubscriptionPayment.PIX)
        val cardRule = Recurring("card", "Netflix", 5590, "expense", "subscriptions", 20,
            subscription = true, startMonth = "2026-10", payment = SubscriptionPayment.CARD)
        val upcomingPix = Finance.recurringEntry(pixRule, month)!!
        val upcomingCard = Finance.recurringEntry(cardRule, month)!!
        val completedRule = Recurring("completed", "Cloud", 1000, "expense", "subscriptions", 25,
            subscription = true, startMonth = "2026-10", payment = SubscriptionPayment.PIX)
        val completed = Finance.recurringEntry(completedRule, month)!!.copy(paid = true)
        val linkedPosted = upcomingCard.copy(id = "ofx:netflix", bankAccountId = "account",
            bankManualEntryId = upcomingCard.id, bankStatus = "POSTED")
        val snapshot = Snapshot(
            entries = listOf(upcomingPix, upcomingPix, upcomingCard, completed, linkedPosted),
            recurring = listOf(pixRule, cardRule, completedRule),
        )

        val result = upcomingSubscriptionCharges(snapshot, month, LocalDate.of(2026, 12, 6))

        assertEquals(listOf("Spotify", "Netflix", "Cloud"), result.map { it.rule.title })
        assertEquals(listOf(SubscriptionPayment.PIX, SubscriptionPayment.CARD, SubscriptionPayment.PIX), result.map { it.payment })
        assertEquals(listOf("2026-12-12", "2027-01-20", "2027-01-25"), result.map { it.entry.date })
        assertEquals(listOf(true, false, false), result.map { it.persisted })
        assertTrue(result.all { it.entry.cardId.isEmpty() })
    }

    @Test fun annualSubscriptionAppearsOnlyInItsOccurrenceMonth() {
        val rule = Recurring("annual", "Clube", 12000, "expense", "subscriptions", 15,
            subscription = true, startMonth = "2026-12", annual = true, payment = SubscriptionPayment.PIX)
        val due = Finance.recurringEntry(rule, YearMonth.of(2026, 12))!!
        val snapshot = Snapshot(entries = listOf(due), recurring = listOf(rule))

        assertEquals(listOf(due), upcomingSubscriptionCharges(snapshot, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 1)).map { it.entry })
        val nextYear = upcomingSubscriptionCharges(snapshot, YearMonth.of(2027, 1), LocalDate.of(2027, 1, 1)).single()
        assertEquals("2027-12-15", nextYear.entry.date)
        assertTrue(!nextYear.persisted)
    }

    @Test fun postponedOccurrenceUsesItsActualDateAndDeletedOccurrenceDoesNotReappear() {
        val month = YearMonth.of(2026, 12)
        val postponed = Recurring("postponed", "Clube", 12000, "expense", "subscriptions", 3,
            subscription = true, startMonth = "2026-11")
        val cancelled = postponed.copy(id = "cancelled", day = 12)
        val edited = Finance.recurringEntry(postponed, month.minusMonths(1))!!.copy(date = "2026-12-09")
        val snapshot = Snapshot(entries = listOf(edited), recurring = listOf(postponed, cancelled),
            deletedRecurringOccurrences = setOf("recurring:cancelled:2026-12"))
        val upcoming = upcomingSubscriptionCharges(snapshot, month, LocalDate.of(2026, 12, 6))

        assertEquals(listOf("2026-12-09", "2027-01-12"), upcoming.map { it.entry.date })
        assertEquals(listOf(true, false), upcoming.map { it.persisted })

        val moved = Finance.recurringEntry(postponed, month)!!.copy(date = "2026-12-09")
        val beforeOriginalDate = upcomingSubscriptionCharges(
            Snapshot(entries = listOf(moved), recurring = listOf(postponed)), month, month.atDay(1),
        ).single()
        assertEquals("2026-12-09", beforeOriginalDate.entry.date)
        assertTrue(beforeOriginalDate.persisted)
    }
}
