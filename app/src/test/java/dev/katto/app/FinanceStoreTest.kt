package dev.katto.app

import android.content.Context
import android.content.ContentValues
import org.json.JSONArray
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

    @Test fun ofxImportIsIdempotentAcrossReopenAndBackupWhileKeepingEqualPurchases() {
        val first = expense("ofx:first", 1890).copy(title = "Café", paid = true)
        val second = first.copy(id = "ofx:second")
        assertEquals(2, store.importOfx(listOf(first, second)))
        store.close()
        store = FinanceStore(context)
        assertEquals(0, store.importOfx(listOf(first, second)))
        assertEquals(setOf(first, second), store.read().entries.toSet())
        store.deleteEntry(first.id)
        val backup = store.exportBackup()
        store.importBackup(backup)
        assertEquals(0, store.importOfx(listOf(first, second)))
        assertTrue(first.id in store.importedOfxIds())
        assertEquals(listOf(second), store.read().entries)
    }

    @Test fun settlingAnInvoiceWithAnExistingOfxDebitKeepsOneCashMovement() {
        val today = LocalDate.now()
        val month = YearMonth.from(today)
        val card = Card("test-card", "Cartão", 100_000, 10, 20)
        store.saveCard(card)
        val debit = expense("ofx:known-payment", 30_000).copy(paid = true)
        store.importOfx(listOf(debit))
        store.saveEntry(expense("card-purchase", 30_000).copy(cardId = card.id))
        store.saveCardPayment(card.id, month, ofxId = debit.id)
        val saved = store.read().entries
        assertEquals("transfer", saved.single { it.id == debit.id }.kind)
        assertEquals(0L, Finance.billDue(saved, card.id, month))
        assertEquals(-30_000L, Finance.balance(saved))
        assertEquals(0, store.importOfx(listOf(debit)))
        val newRow = OfxRow("ofx:other", "Pagamento", today, -30_000, true)
        assertTrue(newRow.id !in possibleOfxDuplicates(listOf(newRow), saved, emptySet()))
        val manuallyRecorded = saved.single { it.id == debit.id }.copy(id = "manual-payment")
        assertTrue(newRow.id in possibleOfxDuplicates(listOf(newRow), listOf(manuallyRecorded), emptySet()))
    }

    @Test fun annualSubscriptionGeneratesOnlyInItsMonthAndPreservesCadenceAfterRestore() {
        val january = YearMonth.of(2026, 1)
        val december = YearMonth.of(2026, 12)
        val annual = Recurring("cloud", "Nuvem", 12_000, "expense", "subscriptions", 18, true, december.toString(), annual = true)
        val monthly = Recurring("music", "Música", 3990, "expense", "subscriptions", 26, true, january.toString())
        store.saveRecurring(annual)
        store.saveRecurring(monthly)
        store.generateMonth(december.minusMonths(1))
        assertTrue(store.read().entries.none { it.id.startsWith("recurring:cloud:") })
        store.generateMonth(december.plusMonths(1))
        val annualEntry = store.read().entries.single { it.id.startsWith("recurring:cloud:") }
        assertEquals("2026-12-18", annualEntry.date)
        assertEquals(12_000L, annualEntry.amount)
        assertEquals(1_000L, annual.annualCost / 12)
        assertEquals(0L, Finance.balance(listOf(annualEntry), december.atEndOfMonth()))
        store.saveEntry(annualEntry.copy(paid = true))
        assertEquals(-12_000L, Finance.balance(store.read().entries))
        store.importBackup(store.exportBackup())
        assertEquals(setOf(annual, monthly), store.read().recurring.toSet())
        store.generateMonth(december.plusYears(1))
        assertEquals(setOf("2026-12-18", "2027-12-18"), store.read().entries.filter { it.id.startsWith("recurring:cloud:") }.map(Entry::date).toSet())
    }

    @Test fun editingAndDeletingOneCardInstallmentPreservesOtherDatesAfterRestore() {
        val card = Card("card", "Cartão", 0, 5, 10)
        store.saveCard(card)
        val purchaseDate = LocalDate.of(2026, 1, 4)
        val installments = Finance.installmentEntries("Compra", 9000, 3, purchaseDate, card, "food")
        store.saveEntries(installments)
        store.updateCardInstallment(installments[0].id, "Compra corrigida", 2800, "food")
        store.deleteEntry(installments[1].id)
        store.importBackup(store.exportBackup())
        val entries = store.read().entries.associateBy(Entry::id)
        assertEquals(installments[0].copy(title = "Compra corrigida", amount = 2800), entries[installments[0].id])
        assertFalse(installments[1].id in entries)
        assertEquals(installments[2], entries[installments[2].id])
        assertEquals(2800L, Finance.billDue(entries.values.toList(), card.id, YearMonth.of(2026, 1)))
    }

    @Test fun archivedCardsKeepPaymentHistoryAndRejectNewPurchases() {
        val card = Card("card", "Cartão", 0, 5, 10)
        val unused = card.copy(id = "unused")
        store.saveCard(card)
        store.saveCard(unused)
        val installments = Finance.installmentEntries("Compra", 9000, 3, LocalDate.of(2026, 1, 4), card, "food")
        store.saveEntries(installments)
        store.saveCardPayment(card.id, YearMonth.of(2026, 1), amount = 1000)
        expectInvalid { store.updateCardInstallment(installments[0].id, "Alteração", 500, "food") }
        expectInvalid { store.deleteEntry(installments[0].id) }
        assertEquals(2000L, Finance.billDue(store.read().entries, card.id, YearMonth.of(2026, 1)))
        store.removeCard(card.id)
        store.removeCard(unused.id)
        store.importBackup(store.exportBackup())
        assertEquals(listOf(card.copy(archived = true)), store.read().cards)
        assertEquals(4, store.read().entries.size)
        expectInvalid { store.saveEntries(Finance.installmentEntries("Nova compra", 2000, 1, LocalDate.of(2026, 4, 1), card, "food")) }
        store.saveCardPayment(card.id, YearMonth.of(2026, 1))
        assertEquals(0L, Finance.billDue(store.read().entries, card.id, YearMonth.of(2026, 1)))
    }

    @Test fun subscriptionsPreservePaymentMethodsAndReclassificationDoesNotRegenerateEntries() {
        val month = YearMonth.of(2026, 12)
        val card = Recurring("card", "Netflix", 3990, "expense", "subscriptions", 5, true,
            month.toString(), payment = SubscriptionPayment.CARD)
        val pix = card.copy(id = "pix", title = "Spotify", annual = true, payment = SubscriptionPayment.PIX)
        val legacy = card.copy(id = "legacy", payment = null)
        listOf(card, pix, legacy).forEach { store.saveRecurring(it, month) }
        val entries = store.read().entries
        store.importBackup(store.exportBackup())
        assertEquals(setOf(card, pix, legacy), store.read().recurring.toSet())
        store.updateSubscriptionPayment(legacy.id, SubscriptionPayment.PIX)
        store.generateMonth(month)
        assertEquals(entries, store.read().entries)
        assertEquals(SubscriptionPayment.PIX, store.read().recurring.single { it.id == legacy.id }.payment)
    }

    @Test fun personalCategoryIsSeededOnMigrationAndRestoreWithoutOverwritingExistingCategories() {
        val custom = Category("renamed", "Roupas", "#123456", 70, "shopping-bag", "lifestyle")
        store.saveCategory(custom)
        val previous = JSONObject(store.exportBackup())
        val categories = previous.getJSONArray("categories")
        for (index in 0 until categories.length()) {
            if (categories.getJSONObject(index).getString("id") == "personal-spending") {
                categories.remove(index)
                break
            }
        }
        store.writableDatabase.delete("categories", "id = ?", arrayOf("personal-spending"))
        store.writableDatabase.version = 2
        store.close()
        store = FinanceStore(context)
        val personal = store.read().categories.single { it.id == "personal-spending" }
        assertEquals("Gastos pessoais", personal.name)
        assertEquals(71, personal.position)
        assertEquals("personal", personal.icon)
        store.importBackup(previous.toString())
        assertEquals(1, store.read().categories.count { it == personal })
        assertTrue(custom in store.read().categories)
    }

    @Test fun changingSubscriptionMethodPreservesOldOccurrencesAndLinksInBackup() {
        val november = YearMonth.of(2026, 11)
        val rule = Recurring("plan", "Internet", 9900, "expense", "subscriptions", 10,
            subscription = true, startMonth = november.toString(), payment = SubscriptionPayment.PIX)
        store.saveRecurring(rule)
        val legacy = Finance.recurringEntry(rule, november)!!.copy(subscriptionPayment = null)
        store.saveEntry(legacy)
        store.updateSubscriptionPayment(rule.id, SubscriptionPayment.CARD)
        store.generateMonth(november.plusMonths(1))
        store.importBackup(store.exportBackup())

        val snapshot = store.read()
        val byDate = snapshot.entries.associateBy(Entry::date)
        val old = byDate.getValue("2026-11-10")
        val current = byDate.getValue("2026-12-10")
        assertEquals(SubscriptionPayment.PIX, old.subscriptionPayment)
        assertEquals(SubscriptionPayment.CARD, current.subscriptionPayment)
        val bank = old.copy(id = "bank", bankAccountId = "bank-account", bankStatus = "POSTED")
        val rules = snapshot.recurring.associateBy { it.id }
        assertTrue(BankLedgerIntegration.canLink(bank, old, rules))
        assertFalse(BankLedgerIntegration.canLink(bank.copy(bankIsCard = true), old, rules))
    }

    @Test fun closingDayRepairUpdatesUnpaidSeriesAcrossUpgradeAndRestoreOnlyOnce() {
        val card = Card("closing-day", "Cartão", 0, 5, 10)
        val paidCard = card.copy(id = "paid-card")
        val futurePaidCard = card.copy(id = "future-paid-card")
        listOf(card, paidCard, futurePaidCard).forEach(store::saveCard)
        val date = LocalDate.of(2026, 11, 5)
        val november = YearMonth.from(date)
        fun oldSchedule(forCard: Card) = Finance.installmentEntries("Compra", 3000, 3, date, forCard, "food").map {
            it.copy(date = LocalDate.parse(it.date).minusMonths(1).toString())
        }
        val unpaid = oldSchedule(card)
        val protected = oldSchedule(paidCard)
        val protectedByLaterInvoice = oldSchedule(futurePaidCard)
        val older = unpaid[0].copy(id = "no-original-date", purchaseId = "legacy", purchaseDate = "", installmentCount = 1)
        store.saveEntries(unpaid + protected + protectedByLaterInvoice + older)
        store.saveCardPayment(paidCard.id, november)
        store.saveCardPayment(futurePaidCard.id, november.plusMonths(2), amount = 500)
        val oldBackup = JSONObject(store.exportBackup()).put("version", 5).toString()
        val oldSnapshot = store.read()
        store.writableDatabase.version = 3
        store.close()
        store = FinanceStore(context)
        val migrated = store.read().entries.associateBy(Entry::id)
        assertEquals(listOf("2026-12-10", "2027-01-10", "2027-02-10"), unpaid.map { migrated.getValue(it.id).date })
        (protected + protectedByLaterInvoice + older).forEach { assertEquals(it, migrated[it.id]) }
        assertEquals(oldSnapshot.entries.filter { it.kind == "transfer" }.toSet(), migrated.values.filter { it.kind == "transfer" }.toSet())
        store.importBackup(oldBackup)
        assertEquals(migrated, store.read().entries.associateBy(Entry::id))
        store.importBackup(store.exportBackup())
        assertEquals(migrated, store.read().entries.associateBy(Entry::id))
    }

    @Test fun currentBackupPreservesLegacyDueDatesAfterDeletingPayment() {
        val card = Card("card", "Cartão", 0, 5, 10)
        val purchaseDate = LocalDate.of(2026, 11, 5)
        val november = YearMonth.from(purchaseDate)
        val oldSchedule = Finance.installmentEntries("Compra", 3000, 3, purchaseDate, card, "food").map {
            it.copy(date = LocalDate.parse(it.date).minusMonths(1).toString())
        }
        store.saveCard(card)
        store.saveEntries(oldSchedule)
        store.saveCardPayment(card.id, november)
        store.writableDatabase.version = 3
        store.close()
        store = FinanceStore(context)
        val payment = store.read().entries.single { it.kind == "transfer" }
        store.deleteEntry(payment.id)
        val backup = store.exportBackup()
        assertEquals(6, JSONObject(backup).getInt("version"))
        store.importBackup(backup)
        assertEquals(oldSchedule.toSet(), store.read().entries.toSet())
    }

    private fun expense(id: String = "food", amount: Long = 1000) = Entry(id = id, title = "Mercado", amount = amount, kind = "expense", date = LocalDate.now().toString(), category = "food")
    private fun expectInvalid(action: () -> Unit) {
        try { action(); fail("A restauração deveria ser recusada.") } catch (_: IllegalArgumentException) { }
    }
    private fun legacyBackup(): JSONObject = JSONObject(store.exportBackup()).apply {
        put("version", 1)
        remove("preferences")
        val categories = getJSONArray("categories")
        for (index in 0 until categories.length()) {
            categories.getJSONObject(index).remove("icon")
            categories.getJSONObject(index).remove("group")
        }
        val cards = getJSONArray("cards")
        for (index in 0 until cards.length()) {
            cards.getJSONObject(index).remove("color")
            cards.getJSONObject(index).remove("texture")
        }
        val goals = getJSONArray("goals")
        for (index in 0 until goals.length()) {
            goals.getJSONObject(index).remove("targetDate")
            goals.getJSONObject(index).remove("archived")
        }
    }

    @Test fun backupRoundTripPreservesEveryCollectionAndTransfer() {
        val card = Card("card", "Cartão", 500_000, 20, 5)
        store.saveCard(card)
        val purchase = Finance.installmentEntries("Notebook", 10_001, 3, LocalDate.of(2026, 11, 21), card, "other")
        store.saveEntries(purchase)
        val storedPurchase = store.read().entries.filter { it.purchaseId == purchase.first().purchaseId }
        assertEquals(purchase, storedPurchase.sortedBy { it.installment })
        store.saveEntry(expense())
        store.saveRecurring(Recurring("rent", "Aluguel", 20_000, "expense", "home", 10))
        store.generateMonth(YearMonth.now())
        store.saveGoal(Goal("reserve", "Reserva", 100_000, targetDate = "2028-02-29"))
        store.addGoalFunds("reserve", 5000)
        store.saveInvestment(Investment("fund", "Reserva investida", 10_000, 11_000))
        store.contributeInvestment("fund", 2000)
        val expected = store.read()
        val backup = store.exportBackup()
        store.saveEntry(expense("temporary"))
        store.importBackup(backup)
        assertEquals(expected, store.read())
    }
    @Test fun restoresCardPurchaseWithoutAnOriginalDateFromOlderBackup() {
        val card = Card("card", "Cartão", 500_000, 22, 25)
        store.saveCard(card)
        val purchase = Finance.installmentEntries("Notebook", 10_001, 1, LocalDate.of(2026, 11, 20), card, "other").single()
        store.saveEntries(listOf(purchase))
        val backup = JSONObject(store.exportBackup())
        val row = backup.getJSONArray("entries").getJSONObject(0)

        row.put("purchaseDate", "2026-02-30")
        expectInvalid { store.importBackup(backup.toString()) }
        assertEquals(purchase, store.read().entries.single())

        row.remove("purchaseDate")
        store.importBackup(backup.toString())
        assertEquals(purchase.copy(purchaseDate = ""), store.read().entries.single())
        assertEquals("2026-11-25", store.read().entries.single().date)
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
    @Test fun rejectsExcessiveBackupDepthBeforeReplacingRecords() {
        store.saveEntry(expense())
        val expected = store.read()
        val backup = store.exportBackup().trimEnd().dropLast(1)
        val nested = "[".repeat(32) + "0" + "]".repeat(32)
        expectInvalid { store.importBackup("$backup,\"metadata\":$nested}") }
        assertEquals(expected, store.read())
    }
    @Test fun acceptsBracketsAndEscapesInsideBackupStrings() {
        store.saveEntry(expense().copy(title = "Mercado [caixa] {feira} \"local\" / #"))
        val expected = store.read()
        val backup = store.exportBackup()
        expectInvalid { store.importBackup("$backup {}") }
        assertEquals(expected, store.read())
        store.importBackup(backup)
        assertEquals(expected, store.read())
    }
    @Test fun twoStoreInstancesKeepGoalBalanceEqualToRecordedTransfers() {
        store.saveGoal(Goal("reserve", "Reserva", 50_000))
        val executor = java.util.concurrent.Executors.newFixedThreadPool(2)
        val ready = java.util.concurrent.CountDownLatch(2)
        val start = java.util.concurrent.CountDownLatch(1)
        try {
            FinanceStore(context).use { second ->
                val tasks = listOf(store, second).map { writer ->
                    executor.submit {
                        ready.countDown()
                        check(start.await(5, java.util.concurrent.TimeUnit.SECONDS))
                        repeat(10) { writer.addGoalFunds("reserve", 100) }
                    }
                }
                assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS))
                start.countDown()
                tasks.forEach { it.get(15, java.util.concurrent.TimeUnit.SECONDS) }
            }
        } finally {
            executor.shutdownNow()
        }
        val actual = store.read()
        assertEquals(20, actual.entries.size)
        assertEquals(2000L, actual.goals.single().saved)
        assertEquals(-2000L, Finance.balance(actual.entries))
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
    @Test fun rollsBackNewRecurrenceIfItsOccurrencesCannotBeGenerated() {
        val earlierMonth = YearMonth.now().minusYears(20)
        val rule = Recurring("old-rule", "Aluguel", 2190, "expense", "home", 1, startMonth = earlierMonth.toString())
        val before = store.read()
        expectInvalid { store.saveRecurring(rule, generateThrough = YearMonth.now()) }
        assertEquals(before, store.read())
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
    @Test fun editsGoalPlanWithoutOverwritingSavedFundsOrHistory() {
        store.saveGoal(Goal("reserve", "Reserva", 50_000))
        FinanceStore(context).use { contributor ->
            contributor.addGoalFunds("reserve", 5000)
        }
        val entriesBeforeEdit = store.read().entries
        store.updateGoalPlan("reserve", "Viagem", 4000, "2028-02-29")
        val updated = store.read()
        assertEquals(Goal("reserve", "Viagem", 4000, saved = 5000, targetDate = "2028-02-29"), updated.goals.single())
        assertEquals(entriesBeforeEdit, updated.entries)
        expectInvalid { store.saveGoal(Goal("reserve", "Não sobrescrever", 30_000)) }
        expectInvalid { store.updateGoalPlan("reserve", "Prazo inválido", 6000, "2027-02-29") }
        assertEquals(updated, store.read())
    }

    @Test fun olderBackupsRestoreGoalsWithNoDeadlineAndKeepBalances() {
        store.saveGoal(Goal("reserve", "Reserva", 50_000))
        store.addGoalFunds("reserve", 5000)
        val expected = store.read()
        val versionOne = legacyBackup()
        val versionTwo = JSONObject(store.exportBackup()).apply {
            put("version", 2)
            val goal = getJSONArray("goals").getJSONObject(0)
            goal.remove("targetDate")
            goal.remove("archived")
        }
        for (backup in listOf(versionOne, versionTwo)) {
            store.updateGoalPlan("reserve", "Prazo temporário", 50_000, "2028-02-29")
            store.importBackup(backup.toString())
            assertEquals(expected, store.read())
        }
    }

    @Test fun deleteGoalReturnsTheCurrentBalanceAndKeepsPreviousTransfers() {
        store.saveEntry(Entry(id = "salary", title = "Recebimento", amount = 12_000,
            kind = "income", date = LocalDate.now().toString(), category = "income", paid = true))
        store.saveGoal(Goal("reserve", "Viagem", 50_000, targetDate = "2028-02-29"))
        store.addGoalFunds("reserve", 5000)
        store.withdrawGoalFunds("reserve", 1000)
        val before = store.read()

        store.deleteGoal("reserve")
        val after = store.read()
        val refund = (after.entries - before.entries.toSet()).single()
        assertEquals(before.goals.single().copy(saved = 0, archived = true), after.goals.single())
        assertTrue(after.entries.containsAll(before.entries))
        assertEquals("transfer", refund.kind)
        assertEquals("goal:reserve", refund.assetId)
        assertEquals(4000L, refund.amount)
        assertTrue(refund.transferIn && refund.paid)
        assertEquals(12_000L, Finance.balance(after.entries))
        assertEquals(Finance.balance(before.entries) + before.goals.sumOf { it.saved },
            Finance.balance(after.entries) + after.goals.sumOf { it.saved })
        assertEquals(before.entries.filter { it.kind == "income" || it.kind == "expense" },
            after.entries.filter { it.kind == "income" || it.kind == "expense" })

        FinanceStore(context).use { retry -> retry.deleteGoal("reserve") }
        expectInvalid { store.addGoalFunds("reserve", 1) }
        expectInvalid { store.withdrawGoalFunds("reserve", 1) }
        expectInvalid { store.updateGoalPlan("reserve", "Viagem nova", 3000, "") }
        assertEquals(after, store.read())

        val backup = store.exportBackup()
        assertEquals(6, JSONObject(backup).getInt("version"))
        store.importBackup(backup)
        assertEquals(after, store.read())
    }

    @Test fun deletingEmptyGoalDoesNotCreateATransfer() {
        store.saveGoal(Goal("empty", "Reserva vazia", 50_000))
        store.deleteGoal("empty")
        assertTrue(store.read().goals.single().archived)
        assertTrue(store.read().entries.isEmpty())
    }

    @Test fun deletingGoalAfterLongRenameKeepsRefundTitleValid() {
        store.saveGoal(Goal("reserve", "Reserva", 50_000))
        store.addGoalFunds("reserve", 5000)
        val maxLengthName = "a".repeat(149) + "💰" + "b".repeat(9)
        store.updateGoalPlan("reserve", maxLengthName, 50_000, "")
        store.deleteGoal("reserve")
        val refund = store.read().entries.single { it.transferIn }
        assertEquals("Resgate • " + "a".repeat(149), refund.title)
        assertEquals(maxLengthName, store.read().goals.single().name)
        assertEquals(5000L, refund.amount)
    }

    @Test fun versionThreeGoalKeepsItsDeadlineAndDefaultsToActive() {
        store.saveGoal(Goal("reserve", "Viagem", 50_000, targetDate = "2028-02-29"))
        store.addGoalFunds("reserve", 5000)
        val before = store.read()
        val versionThree = JSONObject(store.exportBackup()).apply {
            put("version", 3)
            getJSONArray("goals").getJSONObject(0).remove("archived")
        }
        store.deleteGoal("reserve")
        store.importBackup(versionThree.toString())
        assertEquals(before, store.read())
        assertFalse(store.read().goals.single().archived)
    }

    @Test fun rejectsArchivedGoalsWithFundsAndNonBooleanArchiveFlags() {
        store.saveGoal(Goal("reserve", "Reserva", 50_000))
        store.addGoalFunds("reserve", 5000)
        val before = store.read()
        val backup = store.exportBackup()
        for (invalid in listOf(true, "false", 1, JSONObject.NULL)) {
            val malformed = JSONObject(backup)
            malformed.getJSONArray("goals").getJSONObject(0).put("archived", invalid)
            expectInvalid { store.importBackup(malformed.toString()) }
            assertEquals(before, store.read())
        }
    }

    @Test fun rejectsInvalidGoalDeadlineInBackupBeforeChangingLocalData() {
        store.saveGoal(Goal("reserve", "Reserva", 50_000, targetDate = "2028-02-29"))
        store.addGoalFunds("reserve", 5000)
        val expected = store.read()
        val original = store.exportBackup()
        for (invalid in listOf("2027-02-29", 20280229, JSONObject.NULL)) {
            val backup = JSONObject(original)
            backup.getJSONArray("goals").getJSONObject(0).put("targetDate", invalid)
            expectInvalid { store.importBackup(backup.toString()) }
            assertEquals(expected, store.read())
        }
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
    @Test fun payingCardWithMaximumLengthNameKeepsTransferTitleValid() {
        val month = YearMonth.now()
        val name = "a".repeat(147) + "💳" + "b".repeat(11)
        store.saveCard(Card("card", name, 500_000, 20, 5))
        store.saveEntry(expense().copy(cardId = "card", date = month.atDay(5).toString()))

        store.saveCardPayment("card", month)

        val snapshot = store.read()
        val payment = snapshot.entries.single { it.kind == "transfer" }
        assertEquals("Pagamento • " + "a".repeat(147), payment.title)
        assertEquals(name, snapshot.cards.single().name)
        assertEquals(0L, Finance.billDue(snapshot.entries, "card", month))
        assertEquals(-1000L, Finance.balance(snapshot.entries))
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
        val restored = store.read()
        assertEquals(setOf("recurring:rent:2026-01"), restored.deletedRecurringOccurrences)
        val entries = restored.entries
        assertEquals(listOf("2026-04-30", "2026-03-31", "2026-02-28"), entries.map { it.date })
        assertEquals(-3000L, Finance.projected(entries, LocalDate.of(2026, 4, 30)))
    }
    @Test fun excessiveRecurrenceGapDoesNotBlockExistingReminders() {
        val today = LocalDate.of(2037, 1, 30)
        store.saveRecurring(Recurring("old", "Regra antiga", 1000, "expense", "home", 1, startMonth = "2026-01"))
        expectInvalid { store.generateMonth(YearMonth.from(today)) }
        assertFalse(hasDueReminder(store, today))
        store.saveEntry(expense().copy(date = "2037-02-02", paid = false))
        assertTrue(hasDueReminder(store, today))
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
        val problem = assertThrows(BackupProblem::class.java) { store.exportBackup() }
        assertEquals(R.string.backup_export_too_large, problem.messageId)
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
        expectInvalid { store.deleteInvestment("fund") }
        assertEquals(before, store.read())
    }

    @Test fun investmentRemovalPreservesMovementsAcrossArchiveAndBackup() {
        store.saveInvestment(Investment("unused", "Posição sem lançamentos", 1200, 1200))
        store.saveInvestment(Investment("fund", "Fundo", 1000, 1000))
        store.contributeInvestment("fund", 500)
        val before = store.read()
        val legacy = store.exportBackup()
        val legacyPosition = JSONObject(legacy).getJSONArray("investments").getJSONObject(0)
        assertFalse(legacyPosition.has("archived"))
        store.importBackup(legacy)
        assertTrue(store.read().investments.none { it.archived })

        store.deleteInvestment("unused")
        expectInvalid { store.deleteInvestment("fund") }
        store.setInvestmentArchived("fund", true)
        expectInvalid { store.contributeInvestment("fund", 100) }
        assertEquals(before.entries, store.read().entries)
        assertTrue(store.read().investments.single().archived)

        val backup = store.exportBackup()
        store.importBackup(backup)
        store.close()
        store = FinanceStore(context)
        assertEquals(before.entries, store.read().entries)
        assertEquals(before.investments.first { it.id == "fund" }.copy(archived = true), store.read().investments.single())
        store.setInvestmentArchived("fund", false)
        assertEquals(before.investments.first { it.id == "fund" }, store.read().investments.single())
        assertEquals(before.entries, store.read().entries)
    }

    @Test fun invalidBackupsReturnFriendlyReasonsAndLeaveDataIntact() {
        store.saveEntry(expense("existing"))
        val before = store.read()
        val unsupported = JSONObject(store.exportBackup()).put("version", 999)
        val tooNew = assertThrows(BackupProblem::class.java) { store.importBackup(unsupported.toString()) }
        assertEquals(R.string.backup_incompatible, tooNew.messageId)

        val incomplete = assertThrows(BackupProblem::class.java) { store.importBackup("""{"format":"katto-backup"}""") }
        assertEquals(R.string.backup_invalid_file, incomplete.messageId)
        assertEquals(before, store.read())
    }

    @Test fun databaseVersionOneMigratesWithoutLosingFinancialRows() {
        store.saveEntry(expense("legacy-entry", 4321))
        store.saveCard(Card("legacy-card", "Cartão legado", 100_000, 20, 5))
        val legacy = legacyBackup()
        val expectedEntries = store.read().entries
        store.close()
        context.deleteDatabase("katto.db")
        // Recria um arquivo real com schema1 e JSON anterior aos metadados de UI.
        context.openOrCreateDatabase("katto.db", Context.MODE_PRIVATE, null).use { db ->
            for (table in listOf("entries", "categories", "cards", "recurring", "goals", "investments", "deleted_occurrences")) {
                db.execSQL("CREATE TABLE $table (id TEXT PRIMARY KEY NOT NULL, body TEXT NOT NULL)")
                val rows = legacy.getJSONArray(table)
                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    db.insertOrThrow(table, null, ContentValues().apply { put("id", row.getString("id")); put("body", row.toString()) })
                }
            }
            db.version = 1
        }
        store = FinanceStore(context)
        val restored = store.read()
        assertEquals(4, store.readableDatabase.version)
        assertEquals(expectedEntries, restored.entries)
        assertEquals("#235A43", restored.cards.single().color)
        assertEquals("shopping-cart", restored.categories.single { it.id == "food" }.icon)
        assertEquals(DashboardLayout(), restored.dashboard)
        val layout = DashboardLayout().moved("categories", -1).toggled("upcoming")
        store.saveDashboardLayout(layout)
        store.close()
        store = FinanceStore(context)
        assertEquals(layout, store.read().dashboard)
        assertEquals(expectedEntries, store.read().entries)
    }

    @Test fun investmentContributionAcceptsMaximumLengthPositionName() {
        val name = "Reserva de longo prazo ".repeat(8).take(160).trimEnd()
        store.saveInvestment(Investment("fund", name, 1_000, 1_200))
        store.contributeInvestment("fund", 500)

        val snapshot = store.read()
        assertEquals(name, snapshot.investments.single().name)
        assertEquals(1_500L, snapshot.investments.single().contributed)
        assertEquals(1_700L, snapshot.investments.single().current)
        val transfer = snapshot.entries.single()
        assertEquals("investment:fund", transfer.assetId)
        assertEquals(500L, transfer.amount)
        assertEquals(160, transfer.title.length)
    }

    @Test fun legacyBackupRestoresUiDefaultsAndClearsPreviousLayout() {
        store.saveEntry(expense())
        store.saveCard(Card("card", "Cartão", 100_000, 20, 5, color = "#112233"))
        val legacy = legacyBackup()
        store.saveDashboardLayout(DashboardLayout().toggled("accounts").moved("accounts", -1))
        store.saveCategory(store.read().categories.first { it.id == "food" }.copy(icon = "coffee", group = "lifestyle"))
        store.importBackup(legacy.toString())
        val restored = store.read()
        assertEquals(DashboardLayout(), restored.dashboard)
        assertEquals("shopping-cart", restored.categories.single { it.id == "food" }.icon)
        assertEquals("everyday", restored.categories.single { it.id == "food" }.group)
        assertEquals("lifestyle", restored.categories.single { it.id == "leisure" }.group)
        assertEquals("#235A43", restored.cards.single().color)
        assertEquals(CardTexture.PLAIN, restored.cards.single().texture)
        assertEquals(1, restored.entries.size)
    }

    @Test fun backupRoundTripPreservesCategoryCardAndDashboardStyles() {
        store.saveCategory(store.read().categories.first { it.id == "food" }.copy(icon = "coffee", group = "lifestyle", color = "#654321"))
        store.saveCard(Card("card", "Cartão", 100_000, 20, 5, color = "#123456", texture = CardTexture.DIAGONAL))
        store.saveDashboardLayout(DashboardLayout().moved("categories", -1).moved("accounts", -1).toggled("evolution"))
        val expected = store.read()
        val backup = store.exportBackup()
        assertEquals(6, JSONObject(backup).getInt("version"))
        store.saveDashboardLayout(DashboardLayout())
        store.saveCategory(expected.categories.first { it.id == "food" }.copy(icon = "restaurant", group = "everyday"))
        store.importBackup(backup)
        assertEquals(expected, store.read())
    }

    @Test fun backupRoundTripPreservesMixedColorChoices() {
        val legacyCategory = Category("legacy-category", "Antiga", color = "#DEE9E3")
        val newCategory = Category("new-category", "Nova", color = AppearanceTone.ELEVATED.key)
        val legacyCard = Card("legacy-card", "Antigo", 0, 5, 10, color = "#04704E")
        val newCard = Card("new-card", "Novo", 0, 5, 10, color = AppearanceTone.INVERSE.key)
        listOf(legacyCategory, newCategory).forEach(store::saveCategory)
        listOf(legacyCard, newCard).forEach(store::saveCard)

        val expected = store.read()
        val backup = store.exportBackup()
        val encoded = JSONObject(backup)
        for ((table, id, oldValue) in listOf(
            Triple("categories", newCategory.id, "#E2E7EA"),
            Triple("cards", newCard.id, "#0A0A11"),
        )) {
            val rows = encoded.getJSONArray(table)
            val row = (0 until rows.length()).map(rows::getJSONObject).first { it.getString("id") == id }
            assertEquals(oldValue, row.getString("color"))
        }
        store.saveCategory(legacyCategory.copy(color = AppearanceTone.TINTED.key))
        store.updateCardAppearance(legacyCard.id, legacyCard.name, AppearanceTone.INVERSE.key, legacyCard.texture)
        store.importBackup(backup)

        assertEquals(expected, store.read())
    }

    @Test fun editingCoverPreservesCardTermsAndInstallments() {
        val card = Card("cover", "Cartão", 100_000, 20, 5)
        store.saveCard(card)
        store.saveEntries(Finance.installmentEntries("Compra", 10_000, 2, LocalDate.now(), card, "other"))
        val before = store.read()
        store.updateCardAppearance(card.id, "Dia a dia", "#F22F16", CardTexture.RINGS)
        val after = store.read()
        assertEquals(card.copy(name = "Dia a dia", color = "#F22F16", texture = CardTexture.RINGS), after.cards.single())
        assertEquals(before.entries, after.entries)
        assertEquals(Finance.outstandingBills(before.entries), Finance.outstandingBills(after.entries))
        expectInvalid { store.updateCardAppearance(card.id, "", "#F22F16", CardTexture.DOTS) }
        assertEquals(after, store.read())
    }

    @Test fun invalidDashboardWidgetsAndDuplicatesNeverModifyTheDatabase() {
        store.saveEntry(expense())
        store.saveDashboardLayout(DashboardLayout().toggled("accounts"))
        val expected = store.read()
        val backup = store.exportBackup()
        val invalidOrders = listOf(listOf("evolution", "accounts", "upcoming", "unknown"), listOf("evolution", "accounts", "accounts", "categories"))
        for (order in invalidOrders) {
            val malformed = JSONObject(backup)
            malformed.getJSONArray("preferences").getJSONObject(0).put("order", JSONArray(order))
            expectInvalid { store.importBackup(malformed.toString()) }
            expectInvalid { store.saveDashboardLayout(DashboardLayout(order)) }
            assertEquals(expected, store.read())
        }
        for (hidden in listOf(listOf("unknown"), listOf("accounts", "accounts"))) {
            val malformed = JSONObject(backup)
            malformed.getJSONArray("preferences").getJSONObject(0).put("hidden", JSONArray(hidden))
            expectInvalid { store.importBackup(malformed.toString()) }
            assertEquals(expected, store.read())
        }
    }

    @Test fun presentStyleFieldsMustHaveStrictTypesAndKnownValues() {
        store.saveCard(Card("card", "Cartão", 100_000, 20, 5))
        val expected = store.read()
        val backup = store.exportBackup()
        for ((key, value) in listOf("icon" to 123, "group" to true, "icon" to "unknown", "group" to "unknown")) {
            val malformed = JSONObject(backup)
            malformed.getJSONArray("categories").getJSONObject(0).put(key, value)
            expectInvalid { store.importBackup(malformed.toString()) }
            assertEquals(expected, store.read())
        }
        for (value in listOf<Any>(123, "not-a-color")) {
            val malformed = JSONObject(backup)
            malformed.getJSONArray("cards").getJSONObject(0).put("color", value)
            expectInvalid { store.importBackup(malformed.toString()) }
            assertEquals(expected, store.read())
        }
    }
}
