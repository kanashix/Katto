package dev.katto.app

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BankEnrichmentTest {
    private val nov = YearMonth.of(2026, 11)
    private val bank = BankAccount("bank", "connection", "Conta", "BANK", null, "BRL", 100_000)
    private val card = bank.copy(id = "credit", name = "Cartão", type = "CREDIT")
    private val categories = FinanceStore.defaultCategories()
    private fun tx(id: String, title: String, account: String = bank.id) = BankTransaction(
        id, account, title, 10_000, "DEBIT", "POSTED", "BRL", "2026-11-20", "2026-11-21T12:00:00Z",
    )
    private fun combine(manual: Snapshot, vararg transactions: BankTransaction, overrides: Map<BankTransactionKey,String> = emptyMap()) =
        BankLedgerIntegration.combine(manual, BankSnapshot(emptyList(), listOf(bank, card), transactions.toList(), null), overrides, emptyMap())
    private fun visible(s: Snapshot) = BankLedgerIntegration.visibleEntries(s.entries)

    @Test fun installmentUsesTheBillMonthAndDoesNotInventAnEndWithoutEvidence() {
        val plan = BankInstallment(2, 6, "2026-10-20", "2026-11")
        val transaction = tx("purchase", "Loja", card.id).copy(category = "Shopping", installments = plan)
        assertEquals(plan, BankJson.transaction(BankJson.transactionJson(transaction)).installments)
        assertNull(BankJson.transaction(BankJson.transactionJson(transaction.copy(installments = null))).installments)
        val entry = visible(combine(Snapshot(categories = categories), transaction)).single()
        assertEquals("bank-shopping", entry.category)
        assertEquals("Parcela 2/6 · faltam 4 após esta · fim estimado 03/2027", entry.bankInstallment!!.summary(entry.date))
        assertTrue(plan.copy(purchaseDate = null, billMonth = null).summary(entry.date).contains("fim não informado"))
        assertTrue(plan.copy(number = 6).summary(entry.date).contains("última parcela"))
    }

    @Test fun payrollIsTaggedAndOrdinaryPixIsNotTreatedAsSalary() {
        val payroll = tx("payroll", "Crédito em conta").copy(direction = "CREDIT", operationType = "FOLHA_PAGAMENTO")
        val described = payroll.copy(id = "salary", description = "Crédito de salário Empresa", operationType = null)
        val pix = payroll.copy(id = "pix", description = "PIX Empresa", operationType = "PIX")
        val view = combine(Snapshot(categories = categories), payroll, described, pix)
        assertEquals(setOf("Crédito em conta", "Crédito de salário Empresa"),
            BankLedgerIntegration.detectedSalaries(view.entries, nov).map { it.title }.toSet())
        assertNull(view.entries.single { it.title == "PIX Empresa" }.recurringTag)
        val overridden = combine(Snapshot(categories = categories), payroll, overrides = mapOf(BankTransactionKey(bank.id, payroll.id) to "income"))
        assertTrue(BankLedgerIntegration.detectedSalaries(overridden.entries, nov).isEmpty())
    }

    @Test fun taggedRecurringChargeAndSalaryAreEachCountedOnce() {
        val rent = Recurring(id = "rent-rule", title = "Apartamento", amount = 10_000, kind = "expense", category = "home",
            day = 19, startMonth = nov.toString(), tag = RecurringTag.RENT)
        val salary = rent.copy(id = "salary-rule", title = "Pagamento da empresa", kind = "income", category = "income", tag = RecurringTag.SALARY)
        val original = Snapshot(categories = categories, recurring = listOf(rent, salary),
            entries = listOf(rent, salary).map { Finance.recurringEntry(it, nov)!! })
        val charges = arrayOf(tx("rent", "Débito imobiliária").copy(category = "Rent"),
            tx("salary", "Crédito da empresa").copy(direction = "CREDIT", categoryId = "01010000"))
        val combined = combine(original, *charges)
        assertEquals(2, visible(combined).size)
        assertTrue(visible(combined).all { it.bankManualEntryId.isNotEmpty() })
        assertEquals(10_000L, Finance.spendingByCategory(combined.entries, nov).values.sum())
        assertEquals(0L, Finance.balance(combined.entries, LocalDate.of(2026,11,21)))
        assertTrue(BankLedgerIntegration.detectedSalaries(combined.entries, nov).isEmpty())
        assertTrue(original.entries.none { it.paid })
        FinanceStore(RuntimeEnvironment.getApplication()).use { store ->
            store.saveRecurring(rent)
            store.importBackup(store.exportBackup())
            assertEquals(RecurringTag.RENT, store.read().recurring.single { it.id == rent.id }.tag)
        }
    }

    @Test fun equivalentCardInstallmentReconcilesButUnrelatedAndAmbiguousMatchesRemain() {
        val purchase = Entry("manual", "Loja", 10_000, "expense", "2026-11-28", "home",
            cardId = "local-card", purchaseId = "p", installment = 2, installmentCount = 6, purchaseDate = "2026-10-20")
        val original = Snapshot(categories = categories, entries = listOf(purchase))
        val bankPurchase = tx("purchase", "Loja", card.id).copy(
            status = "PENDING", installments = BankInstallment(2, 6, "2026-10-20", "2026-11"),
        )
        assertEquals("manual", visible(combine(original, bankPurchase)).single().bankManualEntryId)
        val other = bankPurchase.copy(id = "another", description = "Outra loja")
        assertEquals(2, visible(combine(original, bankPurchase, other)).size)
        assertEquals(3, visible(combine(original, bankPurchase, bankPurchase.copy(id = "ambiguous"))).size)
        assertEquals(2, visible(combine(original, bankPurchase.copy(installments = null))).size)
    }
}
