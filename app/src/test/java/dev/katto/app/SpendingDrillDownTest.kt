package dev.katto.app

import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test fun tapTargetsUseTheDrawnArcAnglesAndIgnoreTheCenterAndGaps() {
        val arcs = spendingArcs(linkedMapOf("home" to 60L, "food" to 30L, "leisure" to 10L), 100)
        assertEquals("home", spendingArcAt(arcs, 95f, 0f, 95f, 24f))
        assertEquals("food", spendingArcAt(arcs, -95f, 0f, 95f, 24f))
        assertEquals("leisure", spendingArcAt(arcs, -30f, -90f, 95f, 24f))
        assertNull(spendingArcAt(arcs, 0f, 0f, 95f, 24f))
        assertNull(spendingArcAt(arcs, 0f, -95f, 95f, 24f))
        assertNull(spendingArcAt(arcs, 120f, 0f, 95f, 24f))
        val single = spendingArcs(mapOf("home" to 10L), 10)
        assertEquals("home", spendingArcAt(single, 0f, -95f, 95f, 24f))
    }
}
