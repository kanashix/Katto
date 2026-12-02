package dev.katto.app

import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class BankLedgerIntegrationTest {
    private val connection=BankConnection("11111111-1111-4111-8111-111111111111","Banco","UPDATED","SUCCESS",null,null)
    private val account=BankAccount("22222222-2222-4222-8222-222222222222",connection.id,"Conta","BANK",null,"BRL",50000)
    private fun tx(id: String="33333333-3333-4333-8333-333333333333", amount: Long=1000, description: String="Mercado")=BankTransaction(id,account.id,description,amount,"DEBIT","POSTED","BRL","2026-11-20",Instant.now().toString(),category="Groceries")
    private fun snapshot(vararg transactions: BankTransaction)=BankSnapshot(listOf(connection),listOf(account),transactions.toList(),Instant.now().toString())
    private fun store()=OpenFinanceStore(RuntimeEnvironment.getApplication()).also { it.clear() }
    @Test fun `categories and rules persist across snapshots but clear on logout`() {
        store().use { store ->
            val first=tx();store.replace(snapshot(first))
            store.classify(BankTransactionKey(account.id,first.id),"food",true)
            val second=tx("44444444-4444-4444-8444-444444444444",2000," mercado ")
            store.replace(snapshot(first.copy(amountMinor=1500),second))
            val choices=store.classifications(store.read())
            assertEquals("food",choices[BankTransactionKey(account.id,first.id)])
            assertEquals("food",choices[BankTransactionKey(account.id,second.id)])
            store.clear();store.replace(snapshot(second));assertTrue(store.classifications(store.read()).isEmpty())
        }
    }
    @Test fun `reconciliation is one to one visible and removable`() {
        store().use { store ->
            val one=tx();val two=tx("44444444-4444-4444-8444-444444444444",2000)
            val bank=snapshot(one,two);store.replace(bank)
            store.classify(BankTransactionKey(account.id,one.id),"food",manualId="manual")
            assertThrows(IllegalArgumentException::class.java) { store.classify(BankTransactionKey(account.id,two.id),"food",manualId="manual") }
            val manual=Entry(id="manual",title="Mercado",amount=1000,kind="expense",date="2026-11-20",category="food",paid=true)
            val view=BankLedgerIntegration.combine(Snapshot(entries=listOf(manual),categories=FinanceStore.defaultCategories()),bank,store.classifications(bank),store.manualLinks())
            assertEquals(3,view.entries.size)
            assertEquals(1,view.entries.count { it.bankManualEntryId=="manual" })
            assertEquals(3000L,Finance.spendingByCategory(view.entries,java.time.YearMonth.of(2026,11)).values.sum())
            assertEquals(-1000L,Finance.balance(view.entries,java.time.LocalDate.of(2026,11,21)))
            assertEquals(50000L,view.bankBalance)
            store.pruneInvalidLinks(Snapshot(entries=listOf(manual.copy(amount=2000)),categories=FinanceStore.defaultCategories()))
            assertTrue(store.manualLinks().isEmpty())
            assertTrue(BankLedgerIntegration.canLink(BankLedger.project(bank,FinanceStore.defaultCategories()).first { it.amount==2000L },manual.copy(amount=2000)))
            store.classify(BankTransactionKey(account.id,two.id),"food",manualId="manual")
            store.classify(BankTransactionKey(account.id,two.id),"food")
            assertTrue(store.manualLinks().isEmpty())
        }
    }
    @Test fun `disconnect removes classifications and rules for last account`() {
        store().use { store ->
            val movement=tx();store.replace(snapshot(movement));store.classify(BankTransactionKey(account.id,movement.id),"food",true,"manual")
            store.removeConnection(connection.id)
            assertTrue(store.manualLinks().isEmpty());assertTrue(store.read().transactions.isEmpty())
            store.replace(snapshot(movement));assertTrue(store.classifications(store.read()).isEmpty())
        }
    }
    @Test fun `pending and foreign currency never alter reais or cash metrics`() {
        val bank=snapshot(tx().copy(status="PENDING"),tx("44444444-4444-4444-8444-444444444444").copy(currency="USD"))
        val view=BankLedgerIntegration.combine(Snapshot(categories=FinanceStore.defaultCategories()),bank,emptyMap(),emptyMap())
        assertEquals(2,view.entries.size)
        assertTrue(Finance.spendingByCategory(view.entries,java.time.YearMonth.of(2026,11)).isEmpty())
        assertEquals(0L,Finance.balance(view.entries))
        assertEquals(0L,Finance.projected(view.entries))
    }
    @Test fun `review keeps both visible until a user confirms the pair`() {
        val movement = tx(description = "Débito no mercado")
        val bank = snapshot(movement)
        val manual = Entry("manual", "Compra da semana", 1000, "expense", "2026-11-20", "food", paid = true)
        val local = Snapshot(entries = listOf(manual), categories = FinanceStore.defaultCategories())
        val pair = DuplicatePair(BankTransactionKey(account.id, movement.id), manual.id)
        store().use { store ->
            fun view(): Snapshot {
                val state = store.ledgerState()
                return BankLedgerIntegration.combine(local, state.bank, state.overrides, state.links, state.dismissed)
            }
            store.replace(bank)
            assertFalse(view().duplicateReviews.single().automatic)
            assertEquals(pair, view().duplicateReviews.single().pair)
            assertEquals(2, BankLedgerIntegration.visibleEntries(view().entries).size)
            store.reviewDuplicate(local, pair, duplicate = true)
            store.replace(bank)
            assertTrue(view().duplicateReviews.isEmpty())
            assertEquals(1, BankLedgerIntegration.visibleEntries(view().entries).size)
            assertEquals(pair.manualId, store.manualLinks()[pair.bank])
            assertEquals(2, view().entries.size)
            store.reviewDuplicate(local, pair, duplicate = false)
            assertTrue(view().duplicateReviews.isEmpty())
            assertEquals(2, BankLedgerIntegration.visibleEntries(view().entries).size)
        }
    }

    @Test fun `undo restores prior classification and reopens both review decisions`() {
        val movement = tx(description = "Débito no mercado")
        val manual = Entry("manual", "Compra da semana", 1000, "expense", "2026-11-20", "food", paid = true)
        val local = Snapshot(entries = listOf(manual), categories = FinanceStore.defaultCategories())
        val pair = DuplicatePair(BankTransactionKey(account.id, movement.id), manual.id)
        store().use { store ->
            fun view(): Snapshot {
                val state = store.ledgerState()
                return BankLedgerIntegration.combine(local, state.bank, state.overrides, state.links, state.dismissed)
            }
            store.replace(snapshot(movement))
            store.classify(pair.bank, "health")
            val merged = store.reviewDuplicate(local, pair, duplicate = true)
            store.replace(snapshot(movement))
            assertEquals(1, BankLedgerIntegration.visibleEntries(view().entries).size)
            store.undoDuplicate(local, merged)
            assertEquals("health", store.ledgerState().overrides[pair.bank])
            assertEquals(pair, view().duplicateReviews.single().pair)
            assertEquals(2, BankLedgerIntegration.visibleEntries(view().entries).size)

            val separate = store.reviewDuplicate(local, pair, duplicate = false)
            assertTrue(view().duplicateReviews.isEmpty())
            store.undoDuplicate(local, separate)
            assertEquals(pair, view().duplicateReviews.single().pair)
            assertEquals("health", store.ledgerState().overrides[pair.bank])
        }
    }

    @Test fun `undo refuses to overwrite subsequent classification or resurrect unavailable movements`() {
        val movement = tx(description = "Débito no mercado")
        val manual = Entry("manual", "Compra da semana", 1000, "expense", "2026-11-20", "food", paid = true)
        val local = Snapshot(entries = listOf(manual), categories = FinanceStore.defaultCategories())
        val pair = DuplicatePair(BankTransactionKey(account.id, movement.id), manual.id)
        store().use { store ->
            store.replace(snapshot(movement))
            val decision = store.reviewDuplicate(local, pair, duplicate = true)
            store.classify(pair.bank, "health", manualId = manual.id)
            assertTrue(runCatching { store.undoDuplicate(local, decision) }.exceptionOrNull() is IllegalArgumentException)
            assertEquals("health", store.ledgerState().overrides[pair.bank])
            assertEquals(manual.id, store.manualLinks()[pair.bank])
            val separate = store.reviewDuplicate(local, pair, duplicate = false)
            store.replace(BankSnapshot())
            assertTrue(runCatching { store.undoDuplicate(local, separate) }.exceptionOrNull() is IllegalArgumentException)
            assertTrue(store.ledgerState().links.isEmpty())
            assertTrue(store.ledgerState().dismissed.isEmpty())
        }
    }

    @Test fun `rejecting an automatic match survives sync and leaves other matches reviewable`() {
        val movement = tx()
        val localEntry = Entry("manual", "Mercado", 1000, "expense", "2026-11-20", "food", paid = true)
        val local = Snapshot(entries = listOf(localEntry), categories = FinanceStore.defaultCategories())
        val pair = DuplicatePair(BankTransactionKey(account.id, movement.id), localEntry.id)
        store().use { store ->
            fun view(snapshot: Snapshot): Snapshot {
                val state = store.ledgerState()
                return BankLedgerIntegration.combine(snapshot, state.bank, state.overrides, state.links, state.dismissed)
            }
            store.replace(snapshot(movement))
            assertTrue(view(local).duplicateReviews.single().automatic)
            assertEquals(1, BankLedgerIntegration.visibleEntries(view(local).entries).size)
            store.reviewDuplicate(local, pair, duplicate = false)
            store.replace(snapshot(movement))
            assertTrue(view(local).duplicateReviews.isEmpty())
            assertEquals(2, BankLedgerIntegration.visibleEntries(view(local).entries).size)
            val another = localEntry.copy(id = "another", title = "Compras do mês")
            val pending = view(local.copy(entries = listOf(localEntry, another))).duplicateReviews.single()
            assertEquals("another", pending.manual.id)
            assertFalse(pending.automatic)
            assertThrows(IllegalArgumentException::class.java) {
                store.reviewDuplicate(local, pair, duplicate = true)
            }
        }
    }

    @Test fun `cache version one migrates without deleting bank records`() {
        val context: android.content.Context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("katto-open-finance.db")
        context.openOrCreateDatabase("katto-open-finance.db",android.content.Context.MODE_PRIVATE,null).use { db ->
            db.execSQL("CREATE TABLE connections(id TEXT PRIMARY KEY NOT NULL, body TEXT NOT NULL)")
            db.execSQL("CREATE TABLE accounts(id TEXT PRIMARY KEY NOT NULL,connection_id TEXT NOT NULL REFERENCES connections(id) ON DELETE CASCADE,body TEXT NOT NULL)")
            db.execSQL("CREATE TABLE transactions(id TEXT NOT NULL,account_id TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,body TEXT NOT NULL,PRIMARY KEY(account_id,id))")
            db.execSQL("CREATE TABLE metadata(id TEXT PRIMARY KEY NOT NULL,value TEXT NOT NULL)")
            db.execSQL("INSERT INTO connections VALUES(?,?)",arrayOf(connection.id,BankJson.connectionJson(connection).toString()))
            db.execSQL("INSERT INTO accounts VALUES(?,?,?)",arrayOf(account.id,connection.id,BankJson.accountJson(account).toString()))
            val movement=tx()
            db.execSQL("INSERT INTO transactions VALUES(?,?,?)",arrayOf(movement.id,account.id,BankJson.transactionJson(movement).toString()))
            db.version=1
        }
        OpenFinanceStore(context).use { store ->
            assertEquals(1,store.read().transactions.size)
            assertEquals(4,store.readableDatabase.version)
            store.classify(BankTransactionKey(account.id,tx().id),"food")
            assertEquals("food",store.classifications(store.read())[BankTransactionKey(account.id,tx().id)])
        }
    }


    @Test fun `subscriptions on Pix and card reconcile only with their payment method`() {
        val card = account.copy(id = "card-account", type = "CREDIT", name = "Cartão")
        val pixRule = Recurring("music", "Spotify", 1000, "expense", "subscriptions", 20, subscription = true, payment = SubscriptionPayment.PIX)
        val manual = Entry("recurring:music:2026-11", "Spotify", 1000, "expense", "2026-11-20", "subscriptions")
        val cardCharge = tx(description = "Spotify").copy(accountId = card.id)
        val pixCharge = tx(id = "pix-charge", description = "Spotify")
        val bank = snapshot(cardCharge, pixCharge).copy(accounts = listOf(account, card))
        val local = Snapshot(entries = listOf(manual), categories = FinanceStore.defaultCategories(), recurring = listOf(pixRule))
        fun check(payment: SubscriptionPayment, expectedBankAccount: String) {
            val view = BankLedgerIntegration.combine(local.copy(recurring = listOf(pixRule.copy(payment = payment))), bank, emptyMap(), emptyMap())
            assertEquals(2, BankLedgerIntegration.visibleEntries(view.entries).size)
            assertEquals(expectedBankAccount, view.entries.single { it.bankManualEntryId == manual.id }.bankAccountId)
            assertEquals(expectedBankAccount, view.duplicateReviews.single().pair.bank.accountId)
        }
        check(SubscriptionPayment.PIX, account.id)
        check(SubscriptionPayment.CARD, card.id)
    }

    @Test fun `agenda keeps a card installment on its invoice date despite bank reconciliation`() {
        val account = account.copy(type = "CREDIT")
        val movement = tx().copy(occurredOn = "2026-11-05")
        val manual = Entry("manual-card", movement.description, movement.amountMinor, "expense", "2026-12-10", "food",
            cardId = "card", purchaseDate = movement.occurredOn)
        val bank = snapshot(movement).copy(accounts = listOf(account))
        val view = BankLedgerIntegration.combine(
            Snapshot(entries = listOf(manual), categories = FinanceStore.defaultCategories()),
            bank, emptyMap(), mapOf(BankTransactionKey(account.id, movement.id) to manual.id),
        )
        assertEquals(manual.id, view.entries.single { it.bankAccountId == account.id }.bankManualEntryId)
        assertTrue(manual in BankLedgerIntegration.agendaEntries(view.entries))
        assertEquals(manual.amount, Finance.billDue(view.entries, "card", java.time.YearMonth.of(2026, 12)))
    }

    @Test fun `a bank debit that confirms a local expense clears the due reminder until data is unavailable`() {
        val due = java.time.LocalDate.parse("2026-11-20")
        val movement = tx()
        val manual = Entry("manual", movement.description, movement.amountMinor, "expense", due.toString(), "food")
        val context = RuntimeEnvironment.getApplication()
        FinanceStore(context).use { finance ->
            store().use { bank ->
                finance.saveEntry(manual)
                assertTrue(hasDueReminder(finance, due))
                bank.replace(snapshot(movement))
                val state = bank.ledgerState()
                assertFalse(hasDueReminder(finance, due) { state })
                val visible = BankLedgerIntegration.agendaEntries(
                    BankLedgerIntegration.combine(finance.read(), state.bank, state.overrides, state.links, state.dismissed).entries,
                )
                assertEquals(movement.id, BankLedger.transactionKey(visible.single())?.transactionId)
                assertTrue(visible.single().paid)
            }
        }
    }
}
