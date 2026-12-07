package dev.katto.app

import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class SpendingDrillDownTest {
    @Test fun entriesMatchTheChartWithoutCountingTransfersOrLinkedBankCopies() {
        val month = YearMonth.of(2026, 11)
        val manual = Entry(id = "manual", title = "Mercado", amount = 2000, kind = "expense",
            date = "2026-11-04", category = "food", paid = true)
        val bank = manual.copy(id = "bank", amount = 1500, bankAccountId = "account", bankStatus = "POSTED")
        val card = manual.copy(id = "card", title = "Parcela", category = "personal", cardId = "credit", paid = false)
        val rows = listOf(
            manual, bank, card,
            bank.copy(id = "linked", bankManualEntryId = manual.id),
            bank.copy(id = "foreign", bankCurrency = "USD"),
            bank.copy(id = "pending", bankStatus = "PENDING"),
            manual.copy(id = "prior", date = "2026-10-04"),
            card.copy(id = "paid-bill", kind = "transfer"),
        )

        assertEquals(listOf("manual", "bank"), Finance.spendingEntries(rows, month, "food").map(Entry::id))
        assertEquals(listOf("manual", "bank", "card"), Finance.spendingEntries(rows, month).map(Entry::id))
        assertEquals(mapOf("food" to 3500L, "personal" to 2000L), Finance.spendingByCategory(rows, month))
    }

    @Test fun categoriesRankBySpendingAndRetainOneCentEntries() {
        val month = YearMonth.of(2026, 12)
        val expense = Entry(id = "tiny", title = "Tarifa", amount = 1L, kind = "expense",
            date = "2026-12-10", category = "other", paid = true)
        val rows = listOf(
            expense,
            expense.copy(id = "rent", title = "Aluguel", category = "home", amount = 194_400L),
            expense.copy(id = "market", title = "Mercado", category = "food", amount = 20_000L),
        )

        assertEquals(listOf("home" to 194_400L, "food" to 20_000L, "other" to 1L),
            Finance.spendingByCategory(rows, month).toList())
    }
}
