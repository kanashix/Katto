package dev.katto.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class BankLedgerTest {
    private val checking = BankAccount("checking", "connection", "Conta corrente", "BANK", null, "BRL", 200_000)
    private val credit = BankAccount("card", "connection", "Cartão", "CREDIT", null, "BRL", 25_000)
    private val categories = FinanceStore.defaultCategories()
    private val outgoing = BankTransaction(
        "test-1", checking.id, "Compra", 2_950, "DEBIT", "POSTED", "BRL", "2026-11-20", "2026-11-20T10:00:00Z",
    )

    private fun entries(vararg transactions: BankTransaction, overrides: Map<BankTransactionKey, String> = emptyMap()): List<Entry> =
        BankLedger.project(BankSnapshot(accounts = listOf(checking, credit), transactions = transactions.toList()), categories, overrides)

    @Test fun `structured categories map purchases and salary while ordinary PIX stays reviewable`() {
        val rows = entries(
            outgoing.copy(category = "Groceries"),
            outgoing.copy(id = "test-2", direction = "CREDIT", operationType = "FOLHA_PAGAMENTO"),
            outgoing.copy(id = "test-3", operationType = "PIX", category = "Transfer - PIX"),
            outgoing.copy(id = "test-4", direction = "CREDIT", operationType = "PIX"),
            outgoing.copy(id = "test-5", categoryId = "01010000", direction = "CREDIT"),
        )
        assertEquals(listOf("food", "bank-salary", BankLedger.REVIEW_EXPENSE, BankLedger.REVIEW_INCOME, "bank-salary"), rows.map { it.category })
        assertEquals(listOf("expense", "income", "expense", "income", "income"), rows.map { it.kind })
        assertEquals(listOf(false, false, true, true, false), rows.map { it.bankNeedsReview })
    }

    @Test fun `explicit movements get distinct categories without inflating income or spending`() {
        val rows = entries(
            outgoing.copy(category = "Same person transfer - PIX"),
            outgoing.copy(id = "test-2", direction = "CREDIT", category = "Same person transfer - TED"),
            outgoing.copy(id = "test-3", operationType = "PAGAMENTO_FATURA"),
            outgoing.copy(id = "test-4", accountId = credit.id, direction = "CREDIT", category = "Credit card payment"),
            outgoing.copy(id = "test-5", accountId = credit.id, direction = "CREDIT", operationType = "ESTORNO", category = "Groceries"),
            outgoing.copy(id = "test-6", accountId = credit.id, direction = "CREDIT"),
        )
        assertTrue(rows.all { it.kind == "transfer" })
        assertEquals(listOf(false, true, false, true, true, true), rows.map { it.transferIn })
        assertEquals(listOf(BankLedger.OWN_TRANSFER, BankLedger.OWN_TRANSFER, BankLedger.CARD_PAYMENT,
            BankLedger.CARD_PAYMENT, BankLedger.REFUND, BankLedger.CARD_CREDIT), rows.map { it.category })
        assertTrue(rows.last().bankNeedsReview)
    }

    @Test fun `provider category ids identify roles and subcategories without a label`() {
        val rows = entries(
            outgoing.copy(categoryId = "05100000"),
            outgoing.copy(id = "test-2", categoryId = "05090000", operationType = "TRANSFERENCIA_MESMA_INSTITUICAO"),
            outgoing.copy(id = "test-3", categoryId = "04020000"),
            outgoing.copy(id = "test-4", categoryId = "200100000"),
            outgoing.copy(id = "test-5", categoryId = "07020002"),
            outgoing.copy(id = "test-6", categoryId = "11020000"),
        )
        assertEquals(listOf(BankLedger.CARD_PAYMENT, BankLedger.REVIEW_EXPENSE, BankLedger.OWN_TRANSFER,
            "bank-insurance", "bank-education", "food"), rows.map { it.category })
        assertEquals(listOf("transfer", "expense", "transfer", "expense", "expense", "expense"), rows.map { it.kind })
    }

    @Test fun `principal movements stay neutral while identified interest and fees affect totals`() {
        val rows = entries(
            outgoing.copy(categoryId = "03010000"),
            outgoing.copy(id = "test-2", direction = "CREDIT", operationType = "RESGATE_APLIC_FINANCEIRA"),
            outgoing.copy(id = "test-3", direction = "CREDIT", categoryId = "02040000"),
            outgoing.copy(id = "test-4", operationType = "OPERACAO_CREDITO"),
            outgoing.copy(id = "test-5", direction = "CREDIT", categoryId = "03060000"),
            outgoing.copy(id = "test-6", direction = "CREDIT", categoryId = "03020000", operationType = "RENDIMENTO_APLIC_FINANCEIRA"),
            outgoing.copy(id = "test-7", categoryId = "02010000"),
            outgoing.copy(id = "test-8", categoryId = "02020000", operationType = "OPERACAO_CREDITO"),
        )
        assertEquals(listOf("transfer", "transfer", "transfer", "transfer", "income", "income", "expense", "expense"), rows.map { it.kind })
        assertEquals(listOf("bank-investments", "bank-investments", "bank-loans", "bank-loans", "bank-yield", "bank-yield", "bank-fees", "bank-fees"), rows.map { it.category })
        assertEquals(mapOf("bank-fees" to 5_900L), Finance.spendingByCategory(rows, YearMonth.of(2026, 11)))
    }

    @Test fun `a pending purchase preserves its currency and stable account scoped identity`() {
        val cardPurchase = outgoing.copy(accountId = credit.id, currency = "USD", status = "PENDING", category = "Shopping")
        val rows = entries(outgoing, cardPurchase, cardPurchase, outgoing.copy(id = "zero", amountMinor = 0))
        assertEquals(2, rows.size)
        val cardRow = rows.last()
        assertEquals("bank-shopping", cardRow.category)
        assertEquals("expense", cardRow.kind)
        assertEquals("USD", cardRow.bankCurrency)
        assertEquals("PENDING", cardRow.bankStatus)
        assertFalse(cardRow.paid)
        assertEquals(BankTransactionKey(credit.id, outgoing.id), BankLedger.transactionKey(cardRow))
        assertEquals(BankTransactionKey(checking.id, outgoing.id), BankLedger.transactionKey(rows.first()))
        assertEquals(2, rows.map { it.id }.toSet().size)
    }

    @Test fun `manual corrections win over changing suggestions and can identify an own transfer`() {
        val key = BankTransactionKey(checking.id, outgoing.id)
        val category = mapOf(key to "transport")
        assertEquals("transport", entries(outgoing, overrides = category).single().category)
        val categorized = entries(outgoing.copy(category = "Shopping"), overrides = category).single()
        assertEquals("transport", categorized.category)
        assertFalse(categorized.bankNeedsReview)
        val payment = entries(outgoing.copy(operationType = "PIX"), overrides = mapOf(key to BankLedger.OWN_TRANSFER)).single()
        assertEquals("transfer", payment.kind)
        assertEquals(BankLedger.OWN_TRANSFER, payment.category)
        assertTrue(entries(outgoing, overrides = mapOf(key to "deleted-category")).single().bankNeedsReview)
    }

    @Test fun `recategorizing a card refund preserves expense categories and stays neutral`() {
        val cardRefund = outgoing.copy(accountId = credit.id, direction = "CREDIT", operationType = "ESTORNO")
        val corrected = entries(cardRefund, overrides = mapOf(BankTransactionKey(credit.id, outgoing.id) to "food")).single()
        assertEquals("food", corrected.category)
        assertEquals("transfer", corrected.kind)
        assertTrue(corrected.transferIn)
        val choices = BankLedger.categoryChoices(corrected, categories + BankLedger.categories).map { it.id }
        assertTrue("food" in choices)
        assertFalse("income" in choices)
    }

    @Test fun `opposite direction labels are excluded from the picker and ignored as overrides`() {
        val key = BankTransactionKey(checking.id, outgoing.id)
        val rows = entries(outgoing, overrides = mapOf(key to "income"))
        assertEquals(BankLedger.REVIEW_EXPENSE, rows.single().category)
        assertFalse("income" in BankLedger.categoryChoices(rows.single(), categories).map { it.id })

        val deposit = outgoing.copy(direction = "CREDIT", operationType = "PIX")
        val income = entries(deposit, overrides = mapOf(key to "food")).single()
        assertEquals(BankLedger.REVIEW_INCOME, income.category)
        val neutral = entries(deposit, overrides = mapOf(key to BankLedger.OWN_TRANSFER)).single()
        val choices = BankLedger.categoryChoices(neutral, categories + BankLedger.categories).map { it.id }
        assertTrue("income" in choices)
        assertFalse("food" in choices)
    }

    @Test fun `a confirmed card payment accepts only movement categories`() {
        val payment = outgoing.copy(accountId = credit.id, direction = "CREDIT", category = "Credit card payment")
        val row = entries(payment, overrides = mapOf(BankTransactionKey(credit.id, payment.id) to "food")).single()
        assertEquals(BankLedger.CARD_PAYMENT, row.category)
        assertEquals("transfer", row.kind)
        val choices = BankLedger.categoryChoices(row, categories + BankLedger.categories).map { it.id }
        assertEquals(listOf(BankLedger.CARD_PAYMENT), choices)
    }
}
