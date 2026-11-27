package dev.katto.app

import org.junit.Assert.assertEquals
import org.junit.Test

class BankReviewTest {
    private val example = Entry(title = "Exemplo", kind = "expense", amount = 1000, category = "food", date = "2026-11-24")

    @Test fun `date groups are newest first and preserve stable order within a day`() {
        val a = example.copy(id = "a")
        val b = example.copy(id = "b", date = "2026-11-25")
        val c = example.copy(id = "c")
        val groups = ledgerDayGroups(listOf(a, b, c))
        assertEquals(listOf("2026-11-25", "2026-11-24"), groups.keys.toList())
        assertEquals(listOf(a, c), groups.getValue("2026-11-24"))
        assertEquals(emptyMap<String, List<Entry>>(), ledgerDayGroups(emptyList()))
    }

    @Test fun `daily expenses use the displayed group and never add transfers or foreign currency`() {
        val bank = example.copy(bankAccountId = "bank", bankCurrency = "BRL", amount = 350)
        val nextDay = example.copy(date = "2026-11-25", kind = "income")
        val rows = listOf(example, bank, bank.copy(bankCurrency = "USD"), example.copy(kind = "transfer"), nextDay)
        assertEquals(mapOf(nextDay.date to 0L, example.date to 1350L), ledgerDailyExpenses(ledgerDayGroups(rows)))
    }

    @Test fun `review is scoped to current bank accounts and never includes manual rows`() {
        val visible = example.copy(bankAccountId = "current")
        val other = example.copy(bankAccountId = "other")
        val removed = example.copy(bankAccountId = "removed")
        val available = setOf("current", "other")
        val entries = listOf(example, visible, other, removed)
        assertEquals(listOf(visible, other), bankReviewEntries(entries, available, null))
        assertEquals(listOf(visible), bankReviewEntries(entries, available, "current"))
        assertEquals(emptyList<Entry>(), bankReviewEntries(entries, available, "removed"))
    }

    @Test fun `pending and category review are independent states`() {
        val pending = example.copy(bankAccountId = "current", bankStatus = "PENDING", bankNeedsReview = false)
        val review = pending.copy(bankStatus = "POSTED", bankNeedsReview = true)
        val both = pending.copy(bankNeedsReview = true)
        val entries = listOf(pending, review, both)
        assertEquals(entries, entries.filter(BankReviewFilter.ALL::includes))
        assertEquals(listOf(pending, both), entries.filter(BankReviewFilter.PENDING::includes))
        assertEquals(listOf(review, both), entries.filter(BankReviewFilter.REVIEW::includes))
    }
}
