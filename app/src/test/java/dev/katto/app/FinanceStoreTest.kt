package dev.katto.app

import android.content.Context
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FinanceStoreTest {
    private lateinit var context: Context
    private lateinit var store: FinanceStore
    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("katto.db")
        store = FinanceStore(context)
    }
    @After fun cleanup() { store.close(); context.deleteDatabase("katto.db") }

    private fun expense(id: String = "food", amount: Long = 1000) = Entry(id = id, title = "Mercado", amount = amount, kind = "expense", date = LocalDate.now().toString(), category = "food")
    private fun expectInvalid(action: () -> Unit) {
        try { action(); fail("A restauração deveria ser recusada.") } catch (_: IllegalArgumentException) { }
    }

    @Test fun backupRoundTripPreservesEveryCollectionAndTransfer() {
        val card = Card("card", "Cartão", 500_000, 20, 5)
        store.saveCard(card)
        store.saveEntries(Finance.installmentEntries("Notebook", 10_001, 3, LocalDate.now(), card, "other"))
        store.saveEntry(expense())
        store.saveRecurring(Recurring("rent", "Aluguel", 20_000, "expense", "home", 10))
        store.generateMonth(YearMonth.now())
        store.saveGoal(Goal("reserve", "Reserva", 100_000))
        store.addGoalFunds("reserve", 5000)
        store.saveInvestment(Investment("fund", "Reserva investida", 10_000, 11_000))
        store.contributeInvestment("fund", 2000)
        val expected = store.read()
        val backup = store.exportBackup()
        store.saveEntry(expense("temporary"))
        store.importBackup(backup)
        assertEquals(expected, store.read())
    }
    @Test fun invalidLastCollectionDoesNotEraseOrPartiallyReplaceData() {
        store.saveEntry(expense())
        store.saveInvestment(Investment("fund", "Fundo", 1000, 1000))
        val expected = store.read()
        val json = JSONObject(store.exportBackup())
        json.getJSONArray("entries").getJSONObject(0).put("title", "Alteração que não deve entrar")
        json.getJSONArray("investments").getJSONObject(0).put("current", -1)
        expectInvalid { store.importBackup(json.toString()) }
        assertEquals(expected, store.read())
    }
    @Test fun rejectsFractionalCentsWithoutChangingData() {
        store.saveEntry(expense())
        val expected = store.read()
        val json = JSONObject(store.exportBackup())
        json.getJSONArray("entries").getJSONObject(0).put("amount", 1000.5)
        expectInvalid { store.importBackup(json.toString()) }
        assertEquals(expected, store.read())
    }
    @Test fun rejectsDuplicateIdentifiersWithoutChangingData() {
        store.saveEntry(expense())
        val expected = store.read()
        val json = JSONObject(store.exportBackup())
        json.getJSONArray("entries").put(json.getJSONArray("entries").getJSONObject(0))
        expectInvalid { store.importBackup(json.toString()) }
        assertEquals(expected, store.read())
    }
    @Test fun rejectsUnknownCardReferenceWithoutChangingData() {
        store.saveEntry(expense())
        val expected = store.read()
        val json = JSONObject(store.exportBackup())
        json.getJSONArray("entries").getJSONObject(0).put("cardId", "missing-card")
        expectInvalid { store.importBackup(json.toString()) }
        assertEquals(expected, store.read())
    }
    @Test fun recurrenceIsIdempotentAndDeletionSurvivesRestore() {
        val month = YearMonth.now()
        store.saveRecurring(Recurring("subscription", "Música", 2190, "expense", "subscriptions", 31, true))
        repeat(3) { store.generateMonth(month) }
        assertEquals(1, store.read().entries.size)
        val id = store.read().entries.single().id
        store.deleteEntry(id)
        val backup = store.exportBackup()
        store.importBackup(backup)
        store.generateMonth(month)
        assertTrue(store.read().entries.isEmpty())
        store.generateMonth(month.plusMonths(1))
        assertEquals(1, store.read().entries.size)
    }
    @Test fun goalDepositAndWithdrawalKeepCashAndPositionConsistent() {
        store.saveGoal(Goal("reserve", "Reserva", 50_000))
        store.addGoalFunds("reserve", 5000)
        store.withdrawGoalFunds("reserve", 1000)
        assertEquals(4000L, store.read().goals.single().saved)
        assertEquals(-4000L, Finance.balance(store.read().entries))
        assertTrue(Finance.spendingByCategory(store.read().entries, YearMonth.now()).isEmpty())
        expectInvalid { store.withdrawGoalFunds("reserve", 5000) }
        assertEquals(4000L, store.read().goals.single().saved)
        assertEquals(2, store.read().entries.size)
    }
    @Test fun investmentContributionUpdatesBothValuesWithoutExpense() {
        store.saveInvestment(Investment("fund", "Fundo", 1000, 1200))
        store.contributeInvestment("fund", 500)
        assertEquals(1500L, store.read().investments.single().contributed)
        assertEquals(1700L, store.read().investments.single().current)
        assertEquals(-500L, Finance.balance(store.read().entries))
        assertTrue(Finance.spendingByCategory(store.read().entries, YearMonth.now()).isEmpty())
    }
    @Test fun cardPaymentIsIdempotentAndUsesActualCashDate() {
        val month = YearMonth.now().plusMonths(1)
        store.saveCard(Card("card", "Cartão", 500_000, 20, 5))
        store.saveEntry(expense().copy(cardId = "card", date = month.atDay(5).toString()))
        store.saveCardPayment("card", month)
        store.saveCardPayment("card", month)
        val snapshot = store.read()
        val payment = snapshot.entries.single { it.kind == "transfer" }
        assertEquals(LocalDate.now().toString(), payment.date)
        assertEquals(month.toString(), payment.invoiceMonth)
        assertEquals(-1000L, Finance.balance(snapshot.entries))
        assertEquals(0L, Finance.billDue(snapshot.entries, "card", month))
        assertEquals(2, snapshot.entries.size)
    }
    @Test fun settlingAnExistingBillUsesTodayAndKeepsOriginalDueDate() {
        val entry = expense().copy(date = "2020-01-01")
        store.saveEntry(entry)
        store.saveEntry(entry.copy(paid = true))
        val settled = store.read().entries.single()
        assertEquals("2020-01-01", settled.date)
        assertEquals(LocalDate.now().toString(), settled.settledOn)
        assertEquals(0L, Finance.balance(listOf(settled), LocalDate.of(2020, 1, 2)))
        store.saveEntry(settled.copy(paid = false))
        assertEquals("", store.read().entries.single().settledOn)
    }
    @Test fun reopeningAfterMissingMonthsIncludesOverdueOccurrencesOnlyOnce() {
        val start = YearMonth.of(2026, 1)
        store.saveRecurring(Recurring("rent", "Aluguel", 1000, "expense", "home", 31, startMonth = start.toString()))
        store.generateMonth(start)
        store.deleteEntry("recurring:rent:2026-01")
        store.generateMonth(start.plusMonths(3))
        store.generateMonth(start.plusMonths(3))
        val entries = store.read().entries
        assertEquals(listOf("2026-04-30", "2026-03-31", "2026-02-28"), entries.map { it.date })
        assertEquals(-3000L, Finance.projected(entries, LocalDate.of(2026, 4, 30)))
    }
    @Test fun excessiveCatchUpFailsBeforeWritingAndDoesNotTruncate() {
        val start = YearMonth.of(2026, 1)
        store.saveRecurring(Recurring("rent", "Aluguel", 1000, "expense", "home", 1, startMonth = start.toString()))
        expectInvalid { store.generateMonth(start.plusMonths(120)) }
        assertTrue(store.read().entries.isEmpty())
        store.generateMonth(start.plusMonths(119))
        assertEquals(120, store.read().entries.size)
        // Uma regra de dez anos continua válida depois de gerada; o limite é da lacuna.
        store.generateMonth(start.plusMonths(120))
        assertEquals(121, store.read().entries.size)
    }
    @Test fun exportUsesTheSameReferenceValidationAsRestore() {
        store.saveCard(Card("card", "Cartão", 500_000, 20, 5))
        store.saveEntry(expense().copy(cardId = "card"))
        // Simula base inconsistente para provar que o exportador não entrega arquivo irrestaurável.
        store.writableDatabase.delete("cards", null, null)
        expectInvalid { store.exportBackup() }
        assertEquals(1, store.read().entries.size)
    }
    @Test fun exportRejectsOversizedDataBeforeSerializingIt() {
        store.saveEntry(expense())
        // Fixture direta no banco evita criar dezenas de milhares de objetos para testar o limite.
        store.writableDatabase.execSQL("UPDATE entries SET body = ?", arrayOf("x".repeat(FinanceStore.MAX_BACKUP_BYTES + 1)))
        try {
            store.exportBackup()
            fail("Um arquivo maior que o limite de restauração não deve ser exportado.")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("10 MB"))
        }
    }
    @Test fun orphanCategoriesInEntriesOrRulesAreRejectedWithoutChangingData() {
        store.saveEntry(expense())
        store.saveRecurring(Recurring("rent", "Aluguel", 1000, "expense", "home", 10))
        val before = store.read()
        val backup = store.exportBackup()
        expectInvalid { store.saveEntry(expense("invalid").copy(category = "missing-category")) }
        expectInvalid { store.saveRecurring(before.recurring.single().copy(category = "missing-category")) }
        for (table in listOf("entries", "recurring")) {
            val malformed = JSONObject(backup)
            malformed.getJSONArray(table).getJSONObject(0).put("category", "missing-category")
            expectInvalid { store.importBackup(malformed.toString()) }
            assertEquals(before, store.read())
        }
    }
    @Test fun orphanGoalsAndInvestmentsAreRejectedWithoutChangingData() {
        store.saveGoal(Goal("reserve", "Reserva", 10_000))
        store.addGoalFunds("reserve", 1000)
        store.saveInvestment(Investment("fund", "Fundo", 1000, 1000))
        store.contributeInvestment("fund", 1000)
        val before = store.read()
        val backup = store.exportBackup()
        for (asset in listOf("goal:missing", "investment:missing")) {
            val malformed = JSONObject(backup)
            malformed.getJSONArray("entries").getJSONObject(0).put("assetId", asset)
            expectInvalid { store.importBackup(malformed.toString()) }
            expectInvalid { store.saveEntry(before.entries.first().copy(id = "invalid", assetId = asset)) }
            assertEquals(before, store.read())
        }
        expectInvalid { store.deleteGoal("reserve") }
        expectInvalid { store.deleteInvestment("fund") }
        assertEquals(before, store.read())
    }
}
