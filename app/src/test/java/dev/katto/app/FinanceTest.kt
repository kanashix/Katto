package dev.katto.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FinanceTest {
    private val november = YearMonth.of(2026, 11)
    private val card = Card("card", "Cartão", 500_000, 20, 5)
    private fun income(amount: Long, paid: Boolean = true) = Entry(title = "Salário", amount = amount, kind = "income", date = "2026-11-01", category = "income", paid = paid)
    private fun expense(amount: Long, paid: Boolean = false, cardId: String = "", date: String = "2026-11-05") = Entry(title = "Compra", amount = amount, kind = "expense", date = date, category = "food", paid = paid, cardId = cardId)
    private fun payment(amount: Long, date: String, month: String = "2026-11") = Entry(title = "Fatura", amount = amount, kind = "transfer", date = date, category = "card-payment", paid = true, cardId = card.id, invoiceMonth = month)

    @Test fun projectionExplainsTheSameTotalBeforeAndAfterAnInvoicePayment() {
        val today = LocalDate.of(2026, 12, 1)
        val due = LocalDate.of(2026, 12, 18)
        val starting = Entry(title = "Saldo inicial", amount = 200_000, kind = "income", date = today.toString(), category = "income", paid = true)
        val salary = starting.copy(id = "salary", title = "Salário", amount = 150_000, date = due.toString(), paid = false)
        val rent = Entry(title = "Aluguel", amount = 100_000, kind = "expense", date = due.toString(), category = "home")
        val purchase = rent.copy(id = "purchase", amount = 30_000, cardId = "card")
        val entries = listOf(starting, salary, rent, purchase)
        val before = Finance.projection(entries, due, today)
        assertEquals(200_000L, before.cash)
        assertEquals(listOf(salary), before.incoming)
        assertEquals(listOf(rent), before.outgoing)
        assertEquals(130_000L, before.outgoingTotal)
        assertEquals(220_000L, before.total)
        val payment = Entry(title = "Pagamento", amount = 30_000, kind = "transfer", date = today.toString(), category = "card-payment", paid = true, cardId = "card", invoiceMonth = "2026-12")
        val after = Finance.projection(entries + payment, due, today)
        assertEquals(170_000L, after.cash)
        assertTrue(after.invoices.isEmpty())
        assertEquals(220_000L, after.total)
    }

    @Test fun installmentsPreserveEveryCent() {
        assertEquals(listOf(334L, 333L, 333L), Finance.splitInstallments(1000, 3))
        for (total in listOf(1L, 29L, 1000L, 1_000_003L, Finance.MAX_AMOUNT)) {
            for (count in listOf(1, 2, 3, 12, 360).filter { it <= total }) {
                val values = Finance.splitInstallments(total, count)
                assertEquals(total, values.sum())
                assertTrue(values.max() - values.min() <= 1)
            }
        }
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsZeroCentInstallments() { Finance.splitInstallments(2, 3) }
    @Test(expected = IllegalArgumentException::class) fun rejectsNegativeValue() { Finance.validate(expense(-1)) }
    @Test(expected = java.time.format.DateTimeParseException::class) fun rejectsInvalidDate() { Finance.validate(expense(100, date = "2026-02-30")) }
    @Test fun shortMonthClampsDayAndHandlesLeapYears() {
        assertEquals(LocalDate.of(2028, 2, 29), Finance.dayInMonth(YearMonth.of(2028, 2), 31))
        assertEquals(LocalDate.of(2027, 2, 28), Finance.dayInMonth(YearMonth.of(2027, 2), 31))
    }
    @Test fun closingDayBelongsToNextStatement() {
        assertEquals(LocalDate.of(2026, 12, 5), Finance.invoiceDueDate(LocalDate.of(2026, 11, 19), card))
        assertEquals(LocalDate.of(2027, 1, 5), Finance.invoiceDueDate(LocalDate.of(2026, 11, 20), card))
        assertEquals(LocalDate.of(2027, 1, 5), Finance.invoiceDueDate(LocalDate.of(2026, 11, 21), card))
    }
    @Test fun novemberClosingDayPurchaseStartsInDecemberAndKeepsOriginalDate() {
        val sameMonthCard = card.copy(closingDay = 5, dueDay = 10)
        val purchase = LocalDate.of(2026, 11, 5)
        assertEquals(LocalDate.of(2026, 11, 10), Finance.invoiceDueDate(purchase.minusDays(1), sameMonthCard))
        assertEquals(LocalDate.of(2026, 12, 10), Finance.invoiceDueDate(purchase.plusDays(1), sameMonthCard))
        val rows = Finance.installmentEntries("Compra", 3000, 3, purchase, sameMonthCard, "food")
        assertEquals(listOf("2026-12-10", "2027-01-10", "2027-02-10"), rows.map(Entry::date))
        assertEquals(List(3) { "2026-11-05" }, rows.map(Entry::purchaseDate))
        assertEquals(0L, Finance.billDue(rows, sameMonthCard.id, november))
        assertEquals(1000L, Finance.billDue(rows, sameMonthCard.id, november.plusMonths(1)))
    }
    @Test fun dueDayAfterClosingStaysInSameMonth() {
        assertEquals(LocalDate.of(2026, 11, 25), Finance.invoiceDueDate(LocalDate.of(2026, 11, 3), card.copy(closingDay = 10, dueDay = 25)))
    }
    @Test fun installmentsUseCardDayRatherThanDriftingAfterFebruary() {
        val rows = Finance.installmentEntries("Viagem", 1000, 3, LocalDate.of(2027, 1, 3), card.copy(closingDay = 10, dueDay = 31), "leisure")
        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31"), rows.map { it.date })
        assertEquals(List(3) { "2027-01-03" }, rows.map { it.purchaseDate })
        assertEquals(1, rows.map { it.purchaseId }.distinct().size)
        assertEquals(listOf(1, 2, 3), rows.map { it.installment })
    }
    @Test fun cashSeparatesPendingAndCreditPurchases() {
        val rows = listOf(income(10_000), expense(1000, true), expense(2000), expense(3000, cardId = card.id))
        assertEquals(9000L, Finance.balance(rows, november.atEndOfMonth()))
        assertEquals(4000L, Finance.projected(rows, november.atEndOfMonth()))
    }
    @Test fun billPaymentDoesNotCountSpendingTwice() {
        val rows = listOf(income(10_000), expense(3000, cardId = card.id), payment(3000, "2026-11-05"))
        assertEquals(7000L, Finance.balance(rows, november.atEndOfMonth()))
        assertEquals(7000L, Finance.projected(rows, november.atEndOfMonth()))
        assertEquals(3000L, Finance.spendingByCategory(rows, november).getValue("food"))
        assertEquals(0L, Finance.billDue(rows, card.id, november))
    }
    @Test fun partialPaymentLeavesOnlyRemainingInvoiceInProjection() {
        val rows = listOf(income(10_000), expense(3000, cardId = card.id), payment(1000, "2026-11-04"))
        assertEquals(2000L, Finance.billDue(rows, card.id, november))
        assertEquals(9000L, Finance.balance(rows, november.atEndOfMonth()))
        assertEquals(7000L, Finance.projected(rows, november.atEndOfMonth()))
    }
    @Test fun cardInvoiceKeepsTotalAndPurchasesAfterPayment() {
        val legacy = expense(6000, cardId = card.id)
        val recent = expense(6500, cardId = card.id).copy(purchaseDate = "2026-10-18")
        val future = expense(6500, cardId = card.id, date = "2026-12-05")
        val firstPayment = payment(6000, "2026-11-02")
        val finalPayment = payment(6500, "2026-11-07")
        val partial = listOf(legacy, recent, future, firstPayment)
        val unpaid = Finance.cardInvoices(partial, november, Finance.outstandingBills(partial)).getValue(card.id)
        assertEquals(InvoiceStatus.OPEN, unpaid.status)
        assertEquals(12500L, unpaid.total)
        assertEquals(6500L, unpaid.due)
        assertNull(unpaid.paidOn)

        // Date selection must follow the latest payment even when imported entries arrive out of order.
        val paid = listOf(finalPayment) + partial
        val outstanding = Finance.outstandingBills(paid)
        val settled = Finance.cardInvoices(paid, november, outstanding).getValue(card.id)
        assertEquals(InvoiceStatus.PAID, settled.status)
        assertEquals(unpaid.total, settled.total)
        assertEquals(unpaid.purchases, settled.purchases)
        assertEquals(listOf("", "2026-10-18"), settled.purchases.map { it.purchaseDate })
        assertEquals(0L, settled.due)
        assertEquals(LocalDate.of(2026, 11, 7), settled.paidOn)
        assertEquals(6500L, outstanding[card.id to november.plusMonths(1)])
        assertTrue(Finance.cardInvoices(listOf(firstPayment), november, emptyMap()).isEmpty())
    }
    @Test fun earlyPaymentUsesActualCashDateAndInvoiceCompetence() {
        val rows = listOf(income(10_000), expense(3000, cardId = card.id, date = "2026-12-05"), payment(3000, "2026-11-12", "2026-12"))
        assertEquals(10_000L, Finance.balance(rows, LocalDate.of(2026, 11, 11)))
        assertEquals(7000L, Finance.balance(rows, LocalDate.of(2026, 11, 12)))
        assertEquals(7000L, Finance.projected(rows, LocalDate.of(2026, 12, 31)))
        assertEquals(0L, Finance.billDue(rows, card.id, YearMonth.of(2026, 12)))
    }
    @Test fun latePaymentDoesNotRewriteHistoricalCash() {
        val rows = listOf(income(10_000), expense(3000, cardId = card.id), payment(3000, "2026-12-02"))
        assertEquals(10_000L, Finance.balance(rows, november.atEndOfMonth()))
        assertEquals(7000L, Finance.projected(rows, november.atEndOfMonth()))
        assertEquals(7000L, Finance.balance(rows, LocalDate.of(2026, 12, 2)))
        assertEquals(7000L, Finance.projected(rows, LocalDate.of(2026, 12, 31)))
    }
    @Test fun savingsTransferReducesCashWithoutExpenseOrIncomeInflation() {
        val saving = Entry(title = "Reserva", amount = 2000, kind = "transfer", date = "2026-11-05", category = "goal-transfer", paid = true, assetId = "goal:reserve")
        val withdrawal = saving.copy(id = "withdrawal", amount = 500, transferIn = true)
        val rows = listOf(income(10_000), saving, withdrawal)
        assertEquals(8500L, Finance.balance(rows, november.atEndOfMonth()))
        assertTrue(Finance.spendingByCategory(rows, november).isEmpty())
    }
    @Test fun pendingIncomeAndOverdueExpensesRemainInForecast() {
        val rows = listOf(income(10_000, false), expense(3000, date = "2026-10-05"))
        assertEquals(0L, Finance.balance(rows, november.atEndOfMonth()))
        assertEquals(7000L, Finance.projected(rows, november.atEndOfMonth()))
    }
    @Test fun settlingDirectExpensePreservesCompetenceButUsesActualCashDate() {
        val settled = expense(3000, paid = true, date = "2026-11-05").copy(settledOn = "2026-12-02")
        val rows = listOf(income(10_000), settled)
        assertEquals(10_000L, Finance.balance(rows, november.atEndOfMonth()))
        assertEquals(7000L, Finance.projected(rows, november.atEndOfMonth()))
        assertEquals(7000L, Finance.balance(rows, LocalDate.of(2026, 12, 2)))
        assertEquals(3000L, Finance.spendingByCategory(rows, november).getValue("food"))
    }
    @Test fun recurringOccurrenceHasStableIdAndStartMonth() {
        val rule = Recurring("rent", "Aluguel", 200_000, "expense", "home", 31, startMonth = "2026-11")
        assertNull(Finance.recurringEntry(rule, YearMonth.of(2026, 10)))
        val first = Finance.recurringEntry(rule, november)!!
        assertEquals("2026-11-30", first.date)
        assertEquals(first.id, Finance.recurringEntry(rule, november)!!.id)
        assertNotEquals(first.id, Finance.recurringEntry(rule, november.plusMonths(1))!!.id)
    }
    @Test(expected = java.time.format.DateTimeParseException::class) fun cardTransferRequiresInvoiceMonth() { Finance.validate(payment(1000, "2026-11-05").copy(invoiceMonth = "")) }
    @Test fun indexedInstallmentsCountPartialAndFullyPaidBillsAcrossPurchases() {
        val first = Finance.installmentEntries("Compra 1", 3000, 3, LocalDate.of(2026, 10, 3), card, "other")
        val second = Finance.installmentEntries("Compra 2", 1000, 1, LocalDate.of(2026, 10, 3), card, "other")
        val purchases = first + second
        val partial = purchases + payment(1000, "2026-11-05")
        val paid = purchases + payment(2000, "2026-11-05")
        assertEquals(mapOf(first.first().purchaseId to 3, second.first().purchaseId to 1),
            Finance.pendingInstallments(partial, Finance.outstandingBills(partial)))
        assertEquals(mapOf(first.first().purchaseId to 2),
            Finance.pendingInstallments(paid, Finance.outstandingBills(paid)))
    }

    @Test fun indexedInstallmentsAcceptExtendedIsoYearsFromBackup() {
        val rows = Finance.installmentEntries("Compra", 1000, 1, LocalDate.of(10000, 1, 3), card, "other")
        assertEquals(mapOf(rows.single().purchaseId to 1), Finance.pendingInstallments(rows, Finance.outstandingBills(rows)))
    }

    @Test fun remainingInstallmentsFollowUnpaidBills() {
        val rows = Finance.installmentEntries("Compra", 3000, 3, LocalDate.of(2026, 10, 3), card, "other")
        assertEquals(3, Finance.remainingInstallments(rows, rows.first().purchaseId))
        assertEquals(2, Finance.remainingInstallments(rows + payment(1000, "2026-11-05"), rows.first().purchaseId))
    }
}
