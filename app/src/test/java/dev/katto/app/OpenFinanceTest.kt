package dev.katto.app

import android.content.Context
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class OpenFinanceTest {
    private lateinit var context: Context
    private lateinit var cache: OpenFinanceStore
    private lateinit var sessions: MemorySessions
    private val bankVersion = "2026-11-14T00:00:31.000Z"
    private val connection = BankConnection("connection-1","Instituição de teste","UPDATED","SUCCESS",null,"2026-11-14T00:00:00Z")
    private val account = BankAccount("account-1","connection-1","Conta de teste","BANK","CHECKING_ACCOUNT","BRL",10029)
    private val transaction = BankTransaction("transaction-1","account-1","Mercado",29,"DEBIT","PENDING","BRL","2026-11-14","2026-11-14T00:00:00Z")
    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("katto-open-finance.db")
        context.deleteDatabase("katto.db")
        cache = OpenFinanceStore(context)
        sessions = MemorySessions()
    }
    @After fun cleanup() { cache.close();context.deleteDatabase("katto-open-finance.db");context.deleteDatabase("katto.db") }
    private class MemorySessions : DeviceSessionStore {
        var value: DeviceSession? = DeviceSession("A".repeat(43),"device-1","2100-01-01T00:00:00Z")
        var waiting: PendingConnection? = null
        var login: PendingLogin? = null
        override fun read() = value
        override fun save(session: DeviceSession) { value=session;waiting=null;login=null }
        override fun clearGrant() { value=null;waiting=null }
        override fun pending() = waiting
        override fun savePending(pending: PendingConnection?) { waiting=pending }
        override fun pendingLogin() = login
        override fun savePendingLogin(pending: PendingLogin?) { login=pending }
    }
    private fun expectFailure(action: () -> Unit) {
        try { action();fail("A operação deveria ter sido rejeitada.") } catch (_: Exception) { }
    }
    private fun transport(records: List<BankTransaction> = listOf(transaction), next: String? = null, suppliedAccount: BankAccount = account): OpenFinanceTransport = object : OpenFinanceTransport {
        override fun request(method: String,path: String,body: JSONObject?,token: String?, snapshotVersion: String?): JSONObject {
            assertEquals("A".repeat(43),token)
            return when {
                path=="/api/open-finance/connections" -> JSONObject().put("connections",org.json.JSONArray().put(BankJson.connectionJson(connection)))
                path.endsWith("/accounts") -> {
                    assertNull(snapshotVersion)
                    JSONObject().put("accounts", org.json.JSONArray().put(BankJson.accountJson(suppliedAccount)))
                        .put("snapshotVersion", bankVersion)
                }
                path.contains("/transactions") -> {
                    assertEquals(bankVersion, snapshotVersion)
                    JSONObject().put("transactions", org.json.JSONArray(records.map(BankJson::transactionJson)))
                        .put("nextCursor", next ?: JSONObject.NULL)
                }
                else -> error("Unexpected test endpoint")
            }
        }
    }
    @Test fun centsAreIntegersWithoutFloatingPointTruncation() {
        assertEquals(29L,BankJson.minor(JSONObject("{\"amount\":29}"),"amount"))
        assertEquals(-29L,BankJson.minor(JSONObject("{\"amount\":-29}"),"amount"))
        expectFailure { BankJson.minor(JSONObject("{\"amount\":0.29}"),"amount") }
        expectFailure { BankJson.minor(JSONObject("{\"amount\":\"29\"}"),"amount") }
        expectFailure { BankJson.minor(JSONObject().put("amount",9_007_199_254_740_992L),"amount") }
        expectFailure { BankJson.minor(JSONObject().put("amount",-1),"amount",true) }
    }
    @Test fun currencyAndCivilDateArePreserved() {
        val foreign = transaction.copy(currency="USD",occurredOn="2026-11-14")
        assertEquals(foreign,BankJson.transaction(BankJson.transactionJson(foreign)))
        expectFailure { BankJson.transaction(BankJson.transactionJson(foreign).put("occurredOn","2026-11-14T00:00:00Z")) }
        expectFailure { BankJson.transaction(BankJson.transactionJson(foreign).put("occurredOn","2026-02-30")) }
    }
    @Test fun connectBrowserUrlNeverAllowsForeignOriginsOrPlaintext() {
        val fragment = "ticket="+"B".repeat(43)
        assertTrue(PluggyPlugin.validLaunchUrl(PluggyPlugin.ORIGIN+"/open-finance/connect#$fragment"))
        assertFalse(PluggyPlugin.validLaunchUrl("http://${PluggyPlugin.HOST}/open-finance/connect#$fragment"))
        assertFalse(PluggyPlugin.validLaunchUrl("https://example.com/open-finance/connect#$fragment"))
        assertFalse(PluggyPlugin.validLaunchUrl("https://attacker@${PluggyPlugin.HOST}/open-finance/connect#$fragment"))
        assertFalse(PluggyPlugin.validLaunchUrl(PluggyPlugin.ORIGIN+"/other#$fragment"))
        assertFalse(PluggyPlugin.validLaunchUrl(PluggyPlugin.ORIGIN+"/open-finance/connect?token=bad#$fragment"))
        assertFalse(PluggyPlugin.validLaunchUrl(PluggyPlugin.ORIGIN+"/open-finance/connect#$fragment&$fragment"))
        assertFalse(PluggyPlugin.validLaunchUrl(PluggyPlugin.ORIGIN+"/open-finance/connect#key="+"B".repeat(43)))
        assertFalse(PluggyPlugin.validLaunchUrl(PluggyPlugin.ORIGIN+"/open-finance/%63onnect#$fragment"))
    }
    @Test fun repeatedSnapshotDoesNotDuplicateAndExternalDeletionIsApplied() = runBlocking {
        val first = PluggyPlugin(sessions,cache,transport())
        first.sync();first.sync()
        assertEquals(1,cache.read().transactions.size)
        val posted = transaction.copy(status="POSTED",updatedAt="2026-11-14T01:00:00Z")
        PluggyPlugin(sessions,cache,transport(listOf(posted))).sync()
        assertEquals("POSTED",cache.read().transactions.single().status)
        PluggyPlugin(sessions,cache,transport(emptyList())).sync()
        assertTrue(cache.read().transactions.isEmpty())
        assertEquals(account,cache.read().accounts.single())
    }
    @Test fun syncReportsRealStagesBeforeReplacingTheCache() = runBlocking {
        val phases = mutableListOf<BankSyncPhase>()
        val result = PluggyPlugin(sessions, cache, transport()).sync { phase ->
            phases += phase
            assertTrue(cache.read().transactions.isEmpty())
        }
        assertEquals(BankSyncPhase.entries, phases)
        assertEquals(1, result.imported)
        assertEquals(listOf(transaction), cache.read().transactions)
    }

    @Test fun failedSecondPagePreservesEveryPreviouslyCommittedRecord() = runBlocking {
        val original = BankSnapshot(listOf(connection),listOf(account),listOf(transaction),"2026-11-13T00:00:00Z")
        cache.replace(original)
        val base = transport(listOf(transaction.copy(amountMinor=900)),"next-page")
        val broken = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject {
                if (path.contains("?cursor=")) {
                    assertEquals(bankVersion, snapshotVersion)
                    throw OpenFinanceException(409, "O Item mudou durante a sincronização")
                }
                return base.request(method,path,body,token,snapshotVersion)
            }
        }
        val phases = mutableListOf<BankSyncPhase>()
        expectFailure { runBlocking { PluggyPlugin(sessions,cache,broken).sync { phases += it } } }
        assertEquals(listOf(BankSyncPhase.CONNECTIONS, BankSyncPhase.TRANSACTIONS), phases)
        assertEquals(original,cache.read())
    }
    @Test fun completeConnectionRefreshesDespiteFailedPageInAnotherConnection() = runBlocking {
        val secondConnection = connection.copy(id = "connection-2", institutionName = "Outra instituição", dataUpdatedAt = bankVersion)
        val secondAccount = account.copy(id = "account-2", connectionId = secondConnection.id)
        val secondTransaction = transaction.copy(id = "transaction-2", accountId = secondAccount.id)
        val staleFirst = connection.copy(dataUpdatedAt = "2026-11-13T00:00:00Z")
        cache.replace(BankSnapshot(listOf(staleFirst, secondConnection), listOf(account, secondAccount), listOf(transaction, secondTransaction), bankVersion))
        val updated = transaction.copy(status = "POSTED", amountMinor = 135)
        val currentVersion = "2026-11-15T00:00:00Z"
        val base = transport(listOf(updated))
        val broken = object : OpenFinanceTransport {
            override fun request(method: String, path: String, body: JSONObject?, token: String?, snapshotVersion: String?): JSONObject =
                when {
                    path == "/api/open-finance/connections" -> JSONObject()
                        .put("connections", JSONArray(listOf(staleFirst, secondConnection.copy(dataUpdatedAt = currentVersion)).map(BankJson::connectionJson)))
                    path == "/api/open-finance/connections/connection-2/accounts" -> JSONObject()
                        .put("accounts", JSONArray().put(BankJson.accountJson(secondAccount.copy(balanceMinor = 300))))
                        .put("snapshotVersion", currentVersion)
                    path.contains("/account-2/transactions") -> {
                        assertEquals(currentVersion, snapshotVersion)
                        if (path.contains("?cursor=")) throw OpenFinanceException(409, "Extrato incompleto")
                        JSONObject().put("transactions", JSONArray().put(BankJson.transactionJson(secondTransaction.copy(amountMinor = 800))))
                            .put("nextCursor", "next")
                    }
                    else -> base.request(method, path, body, token, snapshotVersion)
                }
        }
        val result = PluggyPlugin(sessions, cache, broken).sync()
        assertTrue(result.partial)
        assertEquals(1, result.imported)
        assertEquals(listOf(BankSyncFailure(secondConnection.id, secondConnection.institutionName)), result.failedConnections)
        cache.close()
        cache = OpenFinanceStore(context)
        val stored = cache.read()
        assertEquals(setOf(secondConnection.id), stored.failedConnectionIds)
        assertEquals(bankVersion, stored.syncedAt)
        assertNotNull(stored.syncAttemptedAt)
        assertEquals(setOf(updated, secondTransaction), stored.transactions.toSet())
        assertEquals(setOf(account, secondAccount), stored.accounts.toSet())
        assertEquals(mapOf(connection.id to bankVersion, secondConnection.id to bankVersion), stored.connections.associate { it.id to it.dataUpdatedAt })

        PluggyPlugin(sessions, cache, base).sync()
        val refreshed = cache.read()
        assertTrue(refreshed.failedConnectionIds.isEmpty())
        assertEquals(refreshed.syncedAt, refreshed.syncAttemptedAt)
    }

    @Test fun authoritativeDisconnectRemovesItsDataEvenIfRemainingConnectionsFail() = runBlocking {
        val secondConnection = connection.copy(id = "connection-2")
        val original = BankSnapshot(listOf(connection, secondConnection), listOf(account), listOf(transaction), bankVersion)
        val key = BankTransactionKey(account.id, transaction.id)
        cache.replace(original)
        cache.classify(key, "food")
        val pending = connection.copy(status = "DISCONNECT_PENDING")
        val incomplete = object : OpenFinanceTransport {
            override fun request(method: String, path: String, body: JSONObject?, token: String?, snapshotVersion: String?): JSONObject =
                when (path) {
                    "/api/open-finance/connections" -> JSONObject()
                        .put("connections", JSONArray(listOf(pending, secondConnection).map(BankJson::connectionJson)))
                    "/api/open-finance/connections/connection-2/accounts" -> throw OpenFinanceException(409, "Extrato incompleto")
                    else -> error("Unexpected test endpoint")
                }
        }
        val failure = runCatching { PluggyPlugin(sessions, cache, incomplete).sync() }.exceptionOrNull()
        assertEquals(409, (failure as OpenFinanceException).status)
        val state = cache.ledgerState()
        assertEquals(bankVersion, state.bank.syncedAt)
        assertEquals(setOf(pending, secondConnection), state.bank.connections.toSet())
        assertTrue(state.bank.transactions.isEmpty())
        assertTrue(state.overrides.isEmpty())
    }

    @Test fun expiredDeviceAuthorizationAbortsEvenWhenAnotherConnectionAlreadyFetched() = runBlocking {
        val secondConnection = connection.copy(id = "connection-2")
        val original = BankSnapshot(listOf(connection, secondConnection), listOf(account), listOf(transaction))
        cache.replace(original)
        val base = transport(listOf(transaction.copy(amountMinor = 900)))
        val expired = object : OpenFinanceTransport {
            override fun request(method: String, path: String, body: JSONObject?, token: String?, snapshotVersion: String?): JSONObject =
                when {
                    path == "/api/open-finance/connections" -> JSONObject()
                        .put("connections", JSONArray(original.connections.map(BankJson::connectionJson)))
                    path == "/api/open-finance/connections/connection-2/accounts" -> throw OpenFinanceException(401, "Sessão expirada")
                    else -> base.request(method, path, body, token, snapshotVersion)
                }
        }
        val failure = runCatching { PluggyPlugin(sessions, cache, expired).sync() }.exceptionOrNull()
        assertEquals(401, (failure as OpenFinanceException).status)
        assertNull(sessions.read())
        assertEquals(original, cache.read())
    }

    @Test fun temporaryAbsencePreservesUserDecisionsThroughReopeningAndClearsOnDisconnect() {
        val linkedBank = transaction.copy(amountMinor = 1500, status = "POSTED")
        val otherBank = transaction.copy(id = "transaction-2", amountMinor = 1800, status = "POSTED")
        val manualEntry = Entry("manual-1", "Compra manual", 1500, "expense", linkedBank.occurredOn, "food", paid = true)
        val otherEntry = manualEntry.copy(id = "manual-2", amount = 1800)
        val manual = Snapshot(entries = listOf(manualEntry, otherEntry), categories = FinanceStore.defaultCategories())
        val snapshot = BankSnapshot(listOf(connection), listOf(account), listOf(linkedBank, otherBank))
        val key = BankTransactionKey(account.id, linkedBank.id)
        val dismissal = DuplicatePair(BankTransactionKey(account.id, otherBank.id), otherEntry.id)
        cache.replace(snapshot)
        cache.classify(key, "food", manualId = manualEntry.id)
        cache.reviewDuplicate(manual, dismissal, duplicate = false)
        cache.replace(snapshot.copy(accounts = emptyList(), transactions = emptyList()))
        cache.pruneInvalidLinks(manual)
        cache.close()
        cache = OpenFinanceStore(context)
        cache.replace(snapshot)
        with(cache.ledgerState()) {
            assertEquals("food", overrides[key])
            assertEquals(manualEntry.id, links[key])
            assertEquals(setOf(dismissal), dismissed)
        }

        cache.replace(snapshot.copy(accounts = emptyList(), transactions = emptyList()))
        cache.removeConnection(connection.id)
        cache.replace(snapshot)
        with(cache.ledgerState()) {
            assertTrue(overrides.isEmpty())
            assertTrue(links.isEmpty())
            assertTrue(dismissed.isEmpty())
        }
    }

    @Test fun missingDecisionsExpireAndRemovingManualEntryAlsoReleasesItsLink() {
        var clock = Instant.parse("2026-11-14T00:00:00Z")
        cache.close()
        cache = OpenFinanceStore(context) { clock }
        val snapshot = BankSnapshot(listOf(connection), listOf(account), listOf(transaction))
        val key = BankTransactionKey(account.id, transaction.id)
        cache.replace(snapshot)
        cache.classify(key, "food", manualId = "manual-1")
        cache.replace(snapshot.copy(transactions = emptyList()))
        cache.pruneInvalidLinks(Snapshot())
        assertTrue(cache.manualLinks().isEmpty())
        assertEquals("food", cache.ledgerState().overrides[key])

        clock = clock.plusSeconds(30 * 24 * 60 * 60L)
        cache.replace(snapshot)
        assertTrue(cache.ledgerState().overrides.isEmpty())
    }

    @Test fun migratingVersionThreePreservesDecisionsWhenTheirAccountDisappears() {
        val snapshot = BankSnapshot(listOf(connection), listOf(account), listOf(transaction))
        val key = BankTransactionKey(account.id, transaction.id)
        cache.replace(snapshot)
        cache.classify(key, "food", manualId = "manual-1")
        // Recreate the v3 schema without the retention columns, leaving the user's rows intact.
        val db = cache.writableDatabase
        listOf("classifications", "duplicate_dismissals").forEach { table ->
            db.execSQL("ALTER TABLE $table DROP COLUMN connection_id")
            db.execSQL("ALTER TABLE $table DROP COLUMN missing_since")
        }
        db.version = 3
        cache.close()
        cache = OpenFinanceStore(context)
        cache.replace(snapshot.copy(accounts = emptyList(), transactions = emptyList()))
        cache.replace(snapshot)
        assertEquals("food", cache.ledgerState().overrides[key])
        assertEquals("manual-1", cache.manualLinks()[key])
    }

    @Test fun categoryRulesCanBeReviewedEditedAndDeletedWithoutChangingExplicitReviewsOrManualLinks() {
        val mixedCaseMatch = transaction.copy(id = "transaction-2", description = "  mercado   ")
        val unreviewedMatch = transaction.copy(id = "transaction-3", description = "Mercado")
        val linkedMatch = transaction.copy(id = "transaction-4", description = "Mercado")
        val oppositeDirection = transaction.copy(id = "transaction-5", direction = "CREDIT")
        val otherAccountType = account.copy(id = "44444444-4444-4444-8444-444444444444", name = "Cartão", type = "CREDIT")
        val otherTypeMatch = transaction.copy(id = "transaction-6", accountId = otherAccountType.id)
        val categories = listOf(
            Category("food", "Alimentação", group = "everyday"),
            Category("personal-spending", "Gastos pessoais", group = "lifestyle"),
            Category("home", "Moradia", group = "everyday"),
            Category("transport", "Transporte", group = "everyday"),
        )
        val snapshot = BankSnapshot(
            listOf(connection),
            listOf(account, otherAccountType),
            listOf(transaction, mixedCaseMatch, linkedMatch, unreviewedMatch, oppositeDirection, otherTypeMatch),
        )
        cache.replace(snapshot)
        val first = BankTransactionKey(account.id, transaction.id)
        val second = BankTransactionKey(account.id, mixedCaseMatch.id)
        cache.classify(first, "food", applyToSimilar = true)
        cache.classify(second, "personal-spending", manualId = "manual-second")
        val linked = BankTransactionKey(account.id, linkedMatch.id)
        cache.classify(linked, "transport", applyToSimilar = true, manualId = "manual-linked")
        cache.classify(linked, "food", applyToSimilar = true)

        val rule = cache.categoryRules(snapshot, categories).single()
        assertEquals(4, rule.matchCount)
        assertEquals(BankCategoryDirection.DEBIT, rule.direction)
        assertEquals(3, rule.examples.size)
        assertTrue(rule.examples.all { it.transaction.direction == "DEBIT" })
        assertTrue(rule.examples.all { it.transaction.accountId == account.id })
        assertEquals("Conta de teste", rule.examples.first().accountName)
        assertTrue(rule.examples.any { it.transaction.id == linkedMatch.id && it.manualEntryLinked })

        cache.updateCategoryRule(rule.id, "home", categories)
        expectFailure { cache.updateCategoryRule(rule.id, "bank-salary", categories) }
        val edited = cache.classifications(snapshot)
        assertEquals("home", edited[first])
        assertEquals("personal-spending", edited[second])
        assertEquals("home", edited[BankTransactionKey(account.id, unreviewedMatch.id)])
        assertEquals("transport", edited[linked])
        assertEquals(mapOf(second to "manual-second", linked to "manual-linked"), cache.manualLinks())

        cache.deleteCategoryRule(rule.id)
        val afterDelete = cache.classifications(snapshot)
        assertFalse(afterDelete.containsKey(first))
        assertEquals("personal-spending", afterDelete[second])
        assertFalse(afterDelete.containsKey(BankTransactionKey(account.id, unreviewedMatch.id)))
        assertEquals("transport", afterDelete[linked])
        assertEquals(mapOf(second to "manual-second", linked to "manual-linked"), cache.manualLinks())
    }

    @Test fun orphanedHashOnlyRulesStayUnnamedAndStaleRuleChangesFailSafely() {
        val snapshot = BankSnapshot(listOf(connection), listOf(account), listOf(transaction))
        cache.replace(snapshot)
        cache.classify(BankTransactionKey(account.id, transaction.id), "food", applyToSimilar = true)
        cache.replace(snapshot.copy(transactions = emptyList()))

        val categories = listOf(Category("food", "Alimentação", group = "everyday"), Category("home", "Moradia", group = "everyday"))
        val orphan = cache.categoryRules(cache.read(), categories).single()
        assertEquals(0, orphan.matchCount)
        assertTrue(orphan.examples.isEmpty())
        assertEquals(BankCategoryDirection.DEBIT, orphan.direction)
        expectFailure { cache.updateCategoryRule(orphan.id, "", categories) }
        expectFailure { cache.updateCategoryRule("unknown", "home", categories) }
        expectFailure { cache.updateCategoryRule(orphan.id, "bank-salary", categories) }
        cache.updateCategoryRule(orphan.id, "home", categories)
        cache.deleteCategoryRule(orphan.id)
        assertTrue(cache.categoryRules(cache.read(), categories).isEmpty())
    }

    @Test fun accountListWithoutAValidVersionCannotReadTransactionsOrReplaceCache() = runBlocking {
        val original = BankSnapshot(listOf(connection), listOf(account), listOf(transaction), Instant.now().toString())
        cache.replace(original)
        val base = transport()
        for (malformedVersion in listOf(null, "invalid")) {
            val incompatible = object : OpenFinanceTransport {
                override fun request(method: String, path: String, body: JSONObject?, token: String?, snapshotVersion: String?): JSONObject {
                    assertFalse(path.contains("/transactions"))
                    val response = base.request(method, path, body, token, snapshotVersion)
                    if (path.endsWith("/accounts")) response.put("snapshotVersion", malformedVersion)
                    return response
                }
            }
            val result = runCatching { PluggyPlugin(sessions, cache, incompatible).sync() }
            assertTrue(result.exceptionOrNull() is IllegalArgumentException || result.exceptionOrNull() is java.time.format.DateTimeParseException)
            assertEquals(original, cache.read())
        }
    }

    @Test fun wrongAccountCannotReplaceCache() = runBlocking {
        val original = BankSnapshot(listOf(connection),listOf(account),listOf(transaction),"2026-11-13T00:00:00Z")
        cache.replace(original)
        expectFailure { runBlocking { PluggyPlugin(sessions,cache,transport(listOf(transaction.copy(accountId="another-account")))).sync() } }
        assertEquals(original,cache.read())
    }
    @Test fun workerLabelsAreAcceptedAndNormalizedForTheLocalSnapshot() = runBlocking {
        val longLabel = "x".repeat(1_019) + "\tA\r\nB"
        val bankAccount = account.copy(name = "Conta\tCorrente")
        val bankTransaction = transaction.copy(description = longLabel)
        PluggyPlugin(sessions, cache, transport(listOf(bankTransaction), suppliedAccount = bankAccount)).sync()
        assertEquals("Conta Corrente", cache.read().accounts.single().name)
        assertEquals("x".repeat(1_019) + " A B", cache.read().transactions.single().description)

        expectFailure { BankJson.transaction(BankJson.transactionJson(bankTransaction.copy(description = longLabel + "x"))) }
        expectFailure { BankJson.transaction(BankJson.transactionJson(bankTransaction.copy(description = "Compra\u0001 inválida"))) }
        expectFailure { BankJson.transaction(BankJson.transactionJson(bankTransaction).put("status", "\nPOSTED")) }
    }

    @Test fun cachedBankDateComesFromVerifiedSnapshotAndSurvivesRefreshFailure() = runBlocking {
        PluggyPlugin(sessions, cache, transport(listOf(transaction))).sync()
        val before = cache.read()
        assertEquals(mapOf(connection.institutionName to bankVersion), confirmedBankDates(before))
        assertNotEquals(before.syncedAt, before.connections.single().dataUpdatedAt)
        expectFailure { runBlocking { PluggyPlugin(sessions, cache, transport(listOf(transaction.copy(accountId = "invalid")))).sync() } }
        assertEquals(before, cache.read())
    }

    @Test fun completeConnectionListFromTheWorkerCanBeCached() = runBlocking {
        val listed = (1..BankJson.MAX_CONNECTIONS).map { connection.copy(id = "connection-$it") }
        val fullList = object : OpenFinanceTransport {
            override fun request(method: String, path: String, body: JSONObject?, token: String?, snapshotVersion: String?): JSONObject =
                if (path == "/api/open-finance/connections") {
                    JSONObject().put("connections", org.json.JSONArray(listed.map(BankJson::connectionJson)))
                } else {
                    assertTrue(path.endsWith("/accounts"))
                    JSONObject().put("accounts", org.json.JSONArray()).put("snapshotVersion", bankVersion)
                }
        }
        PluggyPlugin(sessions, cache, fullList).sync()
        assertEquals(listed.toSet(), cache.read().connections.toSet())
    }

    @Test fun foreignCurrencyPurchaseKeepsItsOwnCurrencyInBrlAccount() = runBlocking {
        val purchase = transaction.copy(currency="USD",amountMinor=1234)
        PluggyPlugin(sessions,cache,transport(listOf(purchase),suppliedAccount=account.copy(type="CREDIT"))).sync()
        assertEquals("BRL",cache.read().accounts.single().currency)
        assertEquals("USD",cache.read().transactions.single().currency)
        assertEquals(1234L,cache.read().transactions.single().amountMinor)
    }
    @Test fun cursorLoopCannotPublishAnIncompleteSnapshot() {
        val original = BankSnapshot(listOf(connection),listOf(account),listOf(transaction),"2026-11-13T00:00:00Z")
        cache.replace(original)
        expectFailure { runBlocking { PluggyPlugin(sessions,cache,transport(next="repeated")).sync() } }
        assertEquals(original,cache.read())
    }
    @Test fun bankCacheNeverChangesManualFinanceOrItsBackup() = runBlocking {
        val manual = FinanceStore(context)
        try {
            manual.saveEntry(Entry(id="manual",title="Salário manual",amount=100_000,kind="income",date="2026-11-14",category="income",paid=true))
            val original = manual.read(); val backup = manual.exportBackup()
            PluggyPlugin(sessions,cache,transport()).sync()
            assertEquals(original,manual.read())
            assertEquals(backup,manual.exportBackup())
            assertFalse(backup.contains("accessToken"));assertFalse(backup.contains("account-1"))
        } finally { manual.close() }
    }
    @Test fun newAuthorizationClearsPreviousOwnerBankCache() = runBlocking {
        cache.replace(BankSnapshot(listOf(connection),listOf(account),listOf(transaction),Instant.now().toString()))
        val pair = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject {
                assertEquals("/api/devices/pair",path);assertNull(token)
                return JSONObject().put("accessToken","C".repeat(43)).put("deviceId","new-device").put("expiresAt","2100-01-01T00:00:00Z")
            }
        }
        PluggyPlugin(sessions,cache,pair).pair("one-time-code-of-the-test","Test device")
        assertTrue(cache.read().accounts.isEmpty())
        assertEquals("new-device",sessions.read()?.deviceId)
    }
    @Test fun unauthorizedResponseRemovesGrantButRetainsOfflineCopy() {
        cache.replace(BankSnapshot(listOf(connection),listOf(account),listOf(transaction),Instant.now().toString()))
        val rejected = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject = throw OpenFinanceException(401,"Sessão expirada")
        }
        expectFailure { runBlocking { PluggyPlugin(sessions,cache,rejected).connections() } }
        assertNull(sessions.read());assertEquals(1,cache.read().accounts.size)
    }
    @Test fun foreignBrowserLaunchIsNotSavedAsPending() {
        val forged = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject = JSONObject().put("id","session-1").put("expiresAt","2100-01-01T00:00:00Z").put("url","https://example.com/#ticket")
        }
        expectFailure { runBlocking { PluggyPlugin(sessions,cache,forged).createConnection() } }
        assertNull(sessions.pending())
    }
    @Test fun disconnectOnlyRemovesItsOwnCachedConnection() = runBlocking {
        val second = connection.copy(id="connection-2")
        val account2 = account.copy(id="account-2",connectionId=second.id)
        cache.replace(BankSnapshot(
            listOf(connection, second), listOf(account, account2), listOf(transaction), Instant.now().toString(),
            failedConnectionIds = setOf(connection.id, second.id),
        ))
        val remove = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject { assertEquals("DELETE",method);assertEquals("/api/open-finance/connections/connection-1",path);return JSONObject().put("disconnected",true) }
        }
        PluggyPlugin(sessions,cache,remove).disconnect(connection.id)
        val stored = cache.read()
        assertEquals(listOf(account2), stored.accounts)
        assertTrue(stored.transactions.isEmpty())
        assertEquals(setOf(second.id), stored.failedConnectionIds)
    }
    private fun pairResponse(token: String, device: String) = JSONObject().put("accessToken",token).put("deviceId",device).put("expiresAt","2100-01-01T00:00:00Z")
    @Test fun expiredGrantCanEraseItsOfflineCopyWithoutPairingAgain() = runBlocking {
        sessions.value = DeviceSession("A".repeat(43),"device-1","2020-01-01T00:00:00Z")
        cache.replace(BankSnapshot(listOf(connection),listOf(account),listOf(transaction),Instant.now().toString()))
        val unavailable = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject = error("Local erase must not use the network")
        }
        PluggyPlugin(sessions,cache,unavailable).clearLocal()
        assertNull(sessions.read());assertEquals(BankSnapshot(),cache.read())
    }
    @Test fun alreadyRevokedGrantStillRemovesItsLocalCopy() = runBlocking {
        cache.replace(BankSnapshot(listOf(connection),listOf(account),listOf(transaction),Instant.now().toString()))
        val revoked = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject = throw OpenFinanceException(401,"Revogada")
        }
        PluggyPlugin(sessions,cache,revoked).revokeDevice()
        assertNull(sessions.read());assertEquals(BankSnapshot(),cache.read())
    }
    @Test fun cancelledPairResponseCannotOverwriteTheNewDevice() = runBlocking {
        val entered = CountDownLatch(1);val release = CountDownLatch(1)
        val old = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject {
                entered.countDown();check(release.await(5,TimeUnit.SECONDS));return pairResponse("A".repeat(43),"old-device")
            }
        }
        val fresh = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject = pairResponse("B".repeat(43),"new-device")
        }
        val waiting = launch(kotlinx.coroutines.Dispatchers.Default) { PluggyPlugin(sessions,cache,old).pair("code-of-the-old-device","Old") }
        try {
            assertTrue(entered.await(5,TimeUnit.SECONDS))
            waiting.cancel()
            PluggyPlugin(sessions,cache,fresh).pair("code-of-the-new-device","New")
        } finally { release.countDown() }
        waiting.join()
        assertEquals("new-device",sessions.read()?.deviceId)
        assertEquals("B".repeat(43),sessions.read()?.accessToken)
    }
    @Test fun oldUnauthorizedResponseCannotEraseANewerGrant() = runBlocking {
        val entered = CountDownLatch(1);val release = CountDownLatch(1)
        val old = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject {
                entered.countDown();check(release.await(5,TimeUnit.SECONDS));throw OpenFinanceException(401,"Revogada")
            }
        }
        val fresh = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject = pairResponse("B".repeat(43),"new-device")
        }
        val waiting = launch(kotlinx.coroutines.Dispatchers.Default) { try { PluggyPlugin(sessions,cache,old).connections() } catch (_: OpenFinanceException) { } }
        try {
            assertTrue(entered.await(5,TimeUnit.SECONDS))
            PluggyPlugin(sessions,cache,fresh).pair("code-of-the-new-device","New")
        } finally { release.countDown() }
        waiting.join()
        assertEquals("new-device",sessions.read()?.deviceId)
    }
    @Test fun oldRevokeResponseCannotDeleteNewAuthorizationOrItsCache() = runBlocking {
        val entered = CountDownLatch(1);val release = CountDownLatch(1)
        val old = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject {
                entered.countDown();check(release.await(5,TimeUnit.SECONDS));return JSONObject()
            }
        }
        val fresh = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject = pairResponse("B".repeat(43),"new-device")
        }
        val waiting = launch(kotlinx.coroutines.Dispatchers.Default) { try { PluggyPlugin(sessions,cache,old).revokeDevice() } catch (_: OpenFinanceException) { } }
        val original = BankSnapshot(listOf(connection),listOf(account),listOf(transaction),"2026-11-14T00:00:00Z")
        try {
            assertTrue(entered.await(5,TimeUnit.SECONDS))
            PluggyPlugin(sessions,cache,fresh).pair("code-of-the-new-device","New")
            cache.replace(original)
        } finally { release.countDown() }
        waiting.join()
        assertEquals("new-device",sessions.read()?.deviceId)
        assertEquals(original,cache.read())
    }

    private fun loginTransport(): OpenFinanceTransport = object : OpenFinanceTransport {
        override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject {
            assertEquals("POST",method);assertEquals("/api/auth/login-sessions",path);assertNull(token)
            assertNotNull(body);assertFalse(body!!.has("codeVerifier"))
            val state = body.getString("state")
            assertEquals(43,body.getString("codeChallenge").length)
            return JSONObject().put("id","login-request").put("url",PluggyPlugin.ORIGIN+"/login/email?request=login-request&state="+state).put("expiresAt","2100-01-01T00:00:00Z")
        }
    }
    @Test fun loginUsesS256AndStoresVerifierOnlyLocally() = runBlocking {
        var sentChallenge: String? = null
        val base = loginTransport()
        val capture = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject {
                sentChallenge = body!!.getString("codeChallenge")
                return base.request(method,path,body,token,snapshotVersion)
            }
        }
        val launch = PluggyPlugin(sessions,cache,capture).beginLogin("Test device")
        val saved = sessions.pendingLogin()!!
        val expected = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(saved.verifier.toByteArray(Charsets.US_ASCII)))
        assertEquals(43,saved.verifier.length)
        assertEquals(launch.id,saved.id)
        assertTrue(NativeLogin.validUrl(launch.url,saved.id,saved.state))
        assertFalse(launch.url.contains(saved.verifier))
        assertEquals(expected,sentChallenge)
        assertTrue(NativeLogin.opaque(expected).isNotEmpty())
    }
    @Test fun emailLoginUrlBindsTheRequestAndStateToTheFixedOrigin() {
        val state = "S".repeat(43)
        assertTrue(NativeLogin.validUrl(PluggyPlugin.ORIGIN+"/login/email?request=login-1&state=$state","login-1",state))
        assertFalse(NativeLogin.validUrl("https://example.com/login/email?request=login-1&state=$state","login-1",state))
        assertFalse(NativeLogin.validUrl(PluggyPlugin.ORIGIN+"/login/email?request=other&state=$state","login-1",state))
        assertFalse(NativeLogin.validUrl(PluggyPlugin.ORIGIN+"/login/email?request=login-1&state=$state&state=$state","login-1",state))
        assertFalse(NativeLogin.validUrl(PluggyPlugin.ORIGIN+"/login/email?request=login-1&state=$state#secret","login-1",state))
    }
    @Test fun callbackRequiresExactlyTheNativeRequestStateAndOneUseCode() {
        val state="S".repeat(43);val code="C".repeat(43)
        val value="katto://open-finance/login?request=login-1&state=$state&code=$code"
        assertEquals(LoginCallback("login-1",state,code),NativeLogin.callback(value))
        assertNull(NativeLogin.callback("katto://open-finance/login?request=login-1&code=$code"))
        assertNull(NativeLogin.callback(value+"&state=$state"))
        assertNull(NativeLogin.callback(value+"&accessToken=unexpected"))
        assertNull(NativeLogin.callback(value.replace("katto://","https://")))
        assertNull(NativeLogin.callback(value.replace("open-finance/","attacker@open-finance/")))
    }
    @Test fun mismatchedLoginReturnCannotExchangeOrEraseCurrentPendingRequest() = runBlocking {
        val waiting = PendingLogin("login-1","S".repeat(43),"V".repeat(43),"2100-01-01T00:00:00Z")
        sessions.login=waiting
        val never = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject = error("Forged callback must not call server")
        }
        assertFalse(PluggyPlugin(sessions,cache,never).finishLogin(LoginCallback("other","S".repeat(43),"C".repeat(43))))
        assertFalse(PluggyPlugin(sessions,cache,never).finishLogin(LoginCallback("login-1","X".repeat(43),"C".repeat(43))))
        assertEquals(waiting,sessions.pendingLogin())
        assertEquals("device-1",sessions.read()?.deviceId)
    }
    @Test fun successfulEmailCodeExchangeUsesVerifierAndClearsPreviousOwnerCache() = runBlocking {
        cache.replace(BankSnapshot(listOf(connection),listOf(account),listOf(transaction),Instant.now().toString()))
        sessions.login=PendingLogin("login-1","S".repeat(43),"V".repeat(43),"2100-01-01T00:00:00Z")
        val exchange = object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject {
                assertEquals("POST",method);assertEquals("/api/auth/login-sessions/exchange",path);assertNull(token)
                assertEquals("login-1",body!!.getString("id"));assertEquals("C".repeat(43),body.getString("code"));assertEquals("V".repeat(43),body.getString("codeVerifier"))
                return pairResponse("B".repeat(43),"email-device")
            }
        }
        assertTrue(PluggyPlugin(sessions,cache,exchange).finishLogin(LoginCallback("login-1","S".repeat(43),"C".repeat(43))))
        assertEquals("email-device",sessions.read()?.deviceId)
        assertNull(sessions.pendingLogin());assertEquals(BankSnapshot(),cache.read())
    }
    @Test fun expiredLoginReturnCannotExchangeOrEraseOfflineBankHistory() {
        val original=BankSnapshot(listOf(connection),listOf(account),listOf(transaction),Instant.now().toString())
        cache.replace(original)
        sessions.login=PendingLogin("login-1","S".repeat(43),"V".repeat(43),"2020-01-01T00:00:00Z")
        val never=object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject = error("Expired callback must not call server")
        }
        expectFailure { runBlocking { PluggyPlugin(sessions,cache,never).finishLogin(LoginCallback("login-1","S".repeat(43),"C".repeat(43))) } }
        assertNull(sessions.pendingLogin());assertEquals(original,cache.read())
    }
    @Test fun aNewLoginAttemptInvalidatesThePreviousBrowserCallback() = runBlocking {
        val old=PendingLogin("older-login","S".repeat(43),"V".repeat(43),"2100-01-01T00:00:00Z")
        sessions.login=old
        val base=loginTransport()
        val checkOld=object : OpenFinanceTransport {
            override fun request(method:String,path:String,body:JSONObject?,token:String?,snapshotVersion:String?):JSONObject {
                assertNull(sessions.pendingLogin())
                return base.request(method,path,body,token,snapshotVersion)
            }
        }
        val plugin=PluggyPlugin(sessions,cache,checkOld)
        plugin.beginLogin("Test")
        val fresh=sessions.pendingLogin()
        assertFalse(plugin.finishLogin(LoginCallback(old.id,old.state,"C".repeat(43))))
        assertEquals(fresh,sessions.pendingLogin())
    }

    @Test fun bankReturnSignalsNavigationWithoutAnEmailExchange() {
        val state = FinanceReturnState(RuntimeEnvironment.getApplication())
        val bankReturn = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("katto://open-finance/complete"))
        state.receive(bankReturn)
        assertEquals(1, state.count)
        assertNull(state.loginStatus)
        assertNull(bankReturn.data)
        val malformed = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("katto://open-finance/login?code=invalid"))
        state.receive(malformed)
        assertEquals(1, state.count)
        assertNull(state.loginStatus)
        assertNull(malformed.data)
    }

    @Test fun simultaneousDuplicateCallbackOnlyExchangesOnce() = runBlocking {
        val pending = PendingLogin("login-1", "S".repeat(43), "V".repeat(43), "2100-01-01T00:00:00Z")
        sessions.login = pending
        val callback = LoginCallback(pending.id, pending.state, "C".repeat(43))
        val requested = CountDownLatch(1)
        val release = CountDownLatch(1)
        val requests = java.util.concurrent.atomic.AtomicInteger()
        val exchange = object : OpenFinanceTransport {
            override fun request(method: String, path: String, body: JSONObject?, token: String?, snapshotVersion: String?): JSONObject {
                assertEquals(1, requests.incrementAndGet())
                requested.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                return pairResponse("B".repeat(43), "email-device")
            }
        }
        val plugin = PluggyPlugin(sessions, cache, exchange)
        val first = launch(kotlinx.coroutines.Dispatchers.Default) { assertTrue(plugin.finishLogin(callback)) }
        try {
            assertTrue(requested.await(5, TimeUnit.SECONDS))
            assertFalse(plugin.finishLogin(callback))
        } finally {
            release.countDown()
        }
        first.join()
        assertEquals("email-device", sessions.read()?.deviceId)
        assertNull(sessions.pendingLogin())
    }

    @Test fun cancelledExchangeCannotReplaceGrantOrClearBankCopy() = runBlocking {
        val original = BankSnapshot(listOf(connection), listOf(account), listOf(transaction), Instant.now().toString())
        cache.replace(original)
        val pending = PendingLogin("login-1", "S".repeat(43), "V".repeat(43), "2100-01-01T00:00:00Z")
        sessions.login = pending
        val callback = LoginCallback(pending.id, pending.state, "C".repeat(43))
        val requested = CountDownLatch(1)
        val release = CountDownLatch(1)
        val exchange = object : OpenFinanceTransport {
            override fun request(method: String, path: String, body: JSONObject?, token: String?, snapshotVersion: String?): JSONObject {
                requested.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                return pairResponse("B".repeat(43), "obsolete-device")
            }
        }
        val plugin = PluggyPlugin(sessions, cache, exchange)
        val first = launch(kotlinx.coroutines.Dispatchers.Default) {
            val error = runCatching { plugin.finishLogin(callback) }.exceptionOrNull() as? OpenFinanceException
            assertEquals(409, error?.status)
        }
        try {
            assertTrue(requested.await(5, TimeUnit.SECONDS))
            plugin.cancelLogin()
            PluggyPlugin(sessions, cache, loginTransport()).beginLogin("Test device")
        } finally {
            release.countDown()
        }
        first.join()
        assertNotEquals(pending, sessions.pendingLogin())
        assertNotNull(sessions.pendingLogin())
        assertEquals("device-1", sessions.read()?.deviceId)
        assertEquals(original, cache.read())
    }

    @Test fun unavailableEmailProviderDoesNotAuthorizeTheDeviceOrEraseItsBankCopy() = runBlocking {
        val original = BankSnapshot(listOf(connection), listOf(account), listOf(transaction), Instant.now().toString())
        cache.replace(original)
        val unavailable = object : OpenFinanceTransport {
            override fun request(method: String, path: String, body: JSONObject?, token: String?, snapshotVersion: String?): JSONObject =
                throw OpenFinanceException(503, "Service unavailable")
        }
        val error = runCatching { PluggyPlugin(sessions, cache, unavailable).beginLogin("Test device") }.exceptionOrNull() as? OpenFinanceException
        assertEquals(503, error?.status)
        assertTrue(error?.message.orEmpty().contains("login por e-mail"))
        assertEquals("device-1", sessions.read()?.deviceId)
        assertNull(sessions.pendingLogin())
        assertEquals(original, cache.read())
    }

}
