package dev.katto.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.MessageDigest
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Private bank cache. Only verified connection copies and their refresh state enter the snapshot. */
class OpenFinanceStore(
    context: Context,
    private val now: () -> Instant = Instant::now,
) : SQLiteOpenHelper(context.applicationContext, "katto-open-finance.db", null, 4) {
    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }
    companion object {
        private const val FAILED_CONNECTION_PREFIX = "failedConnection:"
        private val decisionTables = listOf("classifications", "duplicate_dismissals")
        private const val MISSING_DECISION_RETENTION_DAYS = 30L
        private val revisions = MutableStateFlow(0L)
        val changes = revisions.asStateFlow()
        private fun changed() { revisions.update { it + 1 } }
    }
    private fun createClassifications(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE classifications (account_id TEXT NOT NULL, transaction_id TEXT NOT NULL, category_id TEXT NOT NULL, manual_id TEXT, PRIMARY KEY(account_id,transaction_id))")
        db.execSQL("CREATE UNIQUE INDEX one_manual_link ON classifications(manual_id) WHERE manual_id IS NOT NULL")
        db.execSQL("CREATE TABLE category_rules (id TEXT PRIMARY KEY NOT NULL, category_id TEXT NOT NULL)")
    }
    private fun createDuplicateDismissals(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE duplicate_dismissals (account_id TEXT NOT NULL, transaction_id TEXT NOT NULL, manual_id TEXT NOT NULL, PRIMARY KEY(account_id,transaction_id,manual_id))")
    }
    override fun onCreate(db: SQLiteDatabase) {
        createClassifications(db)
        createDuplicateDismissals(db)
        db.execSQL("CREATE TABLE connections (id TEXT PRIMARY KEY NOT NULL, body TEXT NOT NULL)")
        db.execSQL("CREATE TABLE accounts (id TEXT PRIMARY KEY NOT NULL, connection_id TEXT NOT NULL REFERENCES connections(id) ON DELETE CASCADE, body TEXT NOT NULL)")
        db.execSQL("CREATE TABLE transactions (id TEXT NOT NULL, account_id TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE, body TEXT NOT NULL, PRIMARY KEY(account_id,id))")
        db.execSQL("CREATE TABLE metadata (id TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)")
        addDecisionRetention(db)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        require(oldVersion in 1..3 && newVersion == 4)
        if (oldVersion == 1) createClassifications(db)
        if (oldVersion <= 2) createDuplicateDismissals(db)
        addDecisionRetention(db)
    }

    private fun addDecisionRetention(db: SQLiteDatabase) {
        for (table in decisionTables) {
            db.execSQL("ALTER TABLE $table ADD COLUMN connection_id TEXT")
            db.execSQL("ALTER TABLE $table ADD COLUMN missing_since INTEGER")
            db.execSQL("UPDATE $table SET connection_id=(SELECT a.connection_id FROM accounts a WHERE a.id=$table.account_id)")
            db.delete(table, "connection_id IS NULL", null)
        }
    }

    private fun refreshDecisions(db: SQLiteDatabase, connections: List<BankConnection>) {
        val instant = now()
        val cutoff = instant.minus(MISSING_DECISION_RETENTION_DAYS, ChronoUnit.DAYS).epochSecond.toString()
        val pendingDisconnects = connections.filter { it.status == "DISCONNECT_PENDING" }
        for (table in decisionTables) {
            db.execSQL("DELETE FROM $table WHERE NOT EXISTS (SELECT 1 FROM connections c WHERE c.id=$table.connection_id)")
            pendingDisconnects.forEach { db.delete(table, "connection_id=?", arrayOf(it.id)) }
            db.execSQL("DELETE FROM $table WHERE EXISTS (SELECT 1 FROM accounts a WHERE a.id=$table.account_id AND a.connection_id!=$table.connection_id)")
            db.delete(table, "missing_since<=?", arrayOf(cutoff))
            val exists = "EXISTS (SELECT 1 FROM transactions t WHERE t.account_id=$table.account_id AND t.id=$table.transaction_id)"
            db.execSQL("UPDATE $table SET missing_since=NULL WHERE missing_since IS NOT NULL AND $exists")
            db.execSQL(
                "UPDATE $table SET missing_since=? WHERE missing_since IS NULL AND NOT $exists",
                arrayOf(instant.epochSecond),
            )
        }
        if (connections.none { it.status != "DISCONNECT_PENDING" }) db.delete("category_rules", null, null)
    }
    @Synchronized fun read(): BankSnapshot {
        val db = readableDatabase
        db.beginTransaction()
        try {
            fun rows(table: String): List<JSONObject> = db.rawQuery("SELECT body FROM $table",null).use { c -> buildList { while(c.moveToNext())add(JSONObject(c.getString(0))) } }
            val metadata = db.rawQuery("SELECT id,value FROM metadata", null).use { cursor ->
                buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1)) }
            }
            return BankSnapshot(
                rows("connections").map(BankJson::connection),
                rows("accounts").map(BankJson::account),
                rows("transactions").map(BankJson::transaction),
                syncedAt = metadata["syncedAt"],
                failedConnectionIds = metadata.filterKeys { it.startsWith(FAILED_CONNECTION_PREFIX) }.values.toSet(),
                syncAttemptedAt = metadata["syncAttemptedAt"],
            ).also { db.setTransactionSuccessful() }
        } finally { db.endTransaction() }
    }
    @Synchronized fun replace(snapshot: BankSnapshot) {
        BankJson.validate(snapshot)
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("transactions",null,null);db.delete("accounts",null,null);db.delete("connections",null,null);db.delete("metadata",null,null)
            snapshot.connections.forEach { item -> db.insertOrThrow("connections",null,ContentValues().apply { put("id",item.id);put("body",BankJson.connectionJson(item).toString()) }) }
            snapshot.accounts.forEach { item -> db.insertOrThrow("accounts",null,ContentValues().apply { put("id",item.id);put("connection_id",item.connectionId);put("body",BankJson.accountJson(item).toString()) }) }
            snapshot.transactions.forEach { item -> db.insertOrThrow("transactions",null,ContentValues().apply { put("id",item.id);put("account_id",item.accountId);put("body",BankJson.transactionJson(item).toString()) }) }
            refreshDecisions(db, snapshot.connections)
            snapshot.syncedAt?.let { writeMetadata(db, "syncedAt", it) }
            snapshot.syncAttemptedAt?.let { writeMetadata(db, "syncAttemptedAt", it) }
            snapshot.failedConnectionIds.forEach { writeMetadata(db, FAILED_CONNECTION_PREFIX + it, it) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        changed()
    }
    private fun writeMetadata(db: SQLiteDatabase, key: String, value: String) {
        db.insertOrThrow("metadata", null, ContentValues().apply {
            put("id", key)
            put("value", value)
        })
    }

    @Synchronized fun removeConnection(id: String) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            decisionTables.forEach { db.delete(it, "connection_id=?", arrayOf(id)) }
            db.delete("connections", "id=?", arrayOf(id))
            db.delete("metadata", "id=?", arrayOf(FAILED_CONNECTION_PREFIX + id))
            if (db.rawQuery("SELECT 1 FROM connections LIMIT 1", null).use { !it.moveToFirst() }) db.delete("category_rules", null, null)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        changed()
    }
    @Synchronized fun clear() {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("classifications",null,null)
            writableDatabase.delete("category_rules",null,null)
            writableDatabase.delete("duplicate_dismissals",null,null)
            replace(BankSnapshot())
            writableDatabase.setTransactionSuccessful()
        } finally { writableDatabase.endTransaction() }
        changed()
    }
    private fun ruleKey(transaction: BankTransaction, account: BankAccount): String {
        val description = transaction.description.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
        val text = "${account.type}|${transaction.direction}|$description"
        val digest=MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        val hex="0123456789abcdef"
        return buildString(64) { digest.forEach { byte -> val value=byte.toInt() and 255;append(hex[value ushr 4]);append(hex[value and 15]) } }
    }
    data class CategoryRuleExample(
        val transaction: BankTransaction,
        val accountName: String,
        val explicitCategoryId: String?,
        val manualEntryLinked: Boolean,
    )
    data class CategoryRuleSummary(
        val id: String,
        val categoryId: String,
        val matchCount: Int,
        val examples: List<CategoryRuleExample>,
        val direction: BankCategoryDirection?,
    )

    /** Resolves legacy hash-only rules from current bank rows without persisting merchant labels. */
    @Synchronized fun categoryRules(snapshot: BankSnapshot, categories: List<Category> = emptyList()): List<CategoryRuleSummary> {
        val rules = readableDatabase.rawQuery("SELECT id,category_id FROM category_rules", null).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0) to cursor.getString(1)) }
        }
        if (rules.isEmpty()) return emptyList()
        val explicit = readableDatabase.rawQuery(
            "SELECT account_id,transaction_id,category_id,manual_id FROM classifications", null,
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) put(
                    BankTransactionKey(cursor.getString(0), cursor.getString(1)),
                    (cursor.getString(2) to !cursor.isNull(3)),
                )
            }
        }
        val accounts = snapshot.accounts.associateBy(BankAccount::id)
        val ruleIds = rules.mapTo(HashSet()) { it.first }
        val matches = HashMap<String, MutableList<CategoryRuleExample>>()
        val matchedTransactions = ArrayList<BankTransaction>()
        snapshot.transactions.forEach { transaction ->
            val account = accounts[transaction.accountId] ?: return@forEach
            val id = ruleKey(transaction, account)
            if (id !in ruleIds) return@forEach
            val decision = explicit[BankTransactionKey(transaction.accountId, transaction.id)]
            matches.getOrPut(id) { mutableListOf() }.add(
                CategoryRuleExample(transaction, account.name, decision?.first, decision?.second == true),
            )
            matchedTransactions += transaction
        }
        val effectiveDirections = BankLedger.project(
            snapshot.copy(transactions = matchedTransactions),
            categories + BankLedger.categories,
            emptyMap(),
        ).mapNotNull { entry ->
            BankLedger.transactionKey(entry)?.let { it to entry.bankCategoryDirection }
        }.toMap()
        return rules.map { (id, categoryId) ->
            val examples = matches[id].orEmpty()
            val directions = examples.mapNotNull { example ->
                effectiveDirections[BankTransactionKey(example.transaction.accountId, example.transaction.id)]
            }.toSet()
            val direction = when {
                examples.isNotEmpty() && directions.size == 1 -> directions.single()
                examples.isNotEmpty() -> null
                else -> BankLedger.inferRuleDirection(categoryId, categories)
            }
            CategoryRuleSummary(id, categoryId, examples.size, examples.take(3), direction)
        }.sortedWith(compareBy<CategoryRuleSummary> { it.examples.firstOrNull()?.transaction?.description?.lowercase(Locale.ROOT) ?: "" }.thenBy { it.id })
    }

    private fun requireRuleId(id: String) {
        require(id.matches(Regex("[0-9a-f]{64}"))) { "A regra de categoria não é válida." }
    }

    @Synchronized fun updateCategoryRule(id: String, categoryId: String, categories: List<Category> = emptyList()) {
        requireRuleId(id)
        require(categoryId.isNotBlank() && categoryId.length <= 160)
        val rule = categoryRules(read(), categories).firstOrNull { it.id == id }
            ?: error("Esta regra não está mais disponível. Atualize a lista e tente novamente.")
        val direction = rule.direction
            ?: error("Não é possível editar esta regra com segurança sem identificar o tipo de movimento.")
        val available = (categories + BankLedger.categories).associateBy(Category::id)
        val category = available[categoryId]
            ?: error("A categoria escolhida não está mais disponível.")
        require(BankLedger.isAllowed(category, direction)) { "Esta categoria não pode ser usada neste tipo de movimento." }
        val db = writableDatabase
        db.beginTransaction()
        try {
            check(db.update("category_rules", ContentValues().apply { put("category_id", categoryId) }, "id=?", arrayOf(id)) == 1) {
                "Esta regra não está mais disponível. Atualize a lista e tente novamente."
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        changed()
    }

    @Synchronized fun deleteCategoryRule(id: String) {
        requireRuleId(id)
        val db = writableDatabase
        db.beginTransaction()
        try {
            check(db.delete("category_rules", "id=?", arrayOf(id)) == 1) {
                "Esta regra não está mais disponível. Atualize a lista e tente novamente."
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        changed()
    }

    @Synchronized fun classifications(snapshot: BankSnapshot): Map<BankTransactionKey,String> {
        val rules = readableDatabase.rawQuery("SELECT id,category_id FROM category_rules",null).use { c -> buildMap { while(c.moveToNext())put(c.getString(0),c.getString(1)) } }
        val accounts = snapshot.accounts.associateBy { it.id }
        val result = (if(rules.isEmpty()) emptyList() else snapshot.transactions.mapNotNull { t -> accounts[t.accountId]?.let { a -> rules[ruleKey(t,a)]?.let { BankTransactionKey(t.accountId,t.id) to it } } }).toMap().toMutableMap()
        readableDatabase.rawQuery("SELECT account_id,transaction_id,category_id FROM classifications",null).use { c -> while(c.moveToNext())result[BankTransactionKey(c.getString(0),c.getString(1))]=c.getString(2) }
        return result
    }
    @Synchronized fun manualLinks(): Map<BankTransactionKey,String> = readableDatabase.rawQuery("SELECT account_id,transaction_id,manual_id FROM classifications WHERE manual_id IS NOT NULL",null).use { c -> buildMap { while(c.moveToNext())put(BankTransactionKey(c.getString(0),c.getString(1)),c.getString(2)) } }
    data class LedgerState(
        val bank: BankSnapshot,
        val overrides: Map<BankTransactionKey, String>,
        val links: Map<BankTransactionKey, String>,
        val dismissed: Set<DuplicatePair>,
    )

    private fun dismissedDuplicates(): Set<DuplicatePair> =
        readableDatabase.rawQuery("SELECT account_id,transaction_id,manual_id FROM duplicate_dismissals", null).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(DuplicatePair(BankTransactionKey(cursor.getString(0),cursor.getString(1)),cursor.getString(2)))
            }
        }

    @Synchronized fun ledgerState(): LedgerState {
        val db=readableDatabase
        db.beginTransaction()
        try {
            val snapshot=read()
            return LedgerState(snapshot,classifications(snapshot),manualLinks(),dismissedDuplicates()).also { db.setTransactionSuccessful() }
        } finally { db.endTransaction() }
    }
    internal data class Classification(val category: String, val manualId: String?)

    internal data class DuplicateUndo(
        val pair: DuplicatePair,
        val before: Classification?,
        val after: Classification?,
        val duplicate: Boolean,
    )

    private fun classification(db: SQLiteDatabase, key: BankTransactionKey): Classification? =
        db.rawQuery(
            "SELECT category_id,manual_id FROM classifications WHERE account_id=? AND transaction_id=?",
            arrayOf(key.accountId, key.transactionId),
        ).use { cursor ->
            if (cursor.moveToFirst()) Classification(cursor.getString(0), cursor.getString(1)) else null
        }

    private fun connectionId(db: SQLiteDatabase, accountId: String): String =
        db.rawQuery("SELECT connection_id FROM accounts WHERE id=?", arrayOf(accountId)).use {
            check(it.moveToFirst()) { "A conta bancária não está disponível." }
            it.getString(0)
        }

    private fun saveClassification(db: SQLiteDatabase, key: BankTransactionKey, value: Classification?) {
        db.delete("classifications", "account_id=? AND transaction_id=?", arrayOf(key.accountId, key.transactionId))
        if (value != null) db.insertOrThrow("classifications", null, ContentValues().apply {
            put("account_id", key.accountId)
            put("connection_id", connectionId(db, key.accountId))
            put("transaction_id", key.transactionId)
            put("category_id", value.category)
            put("manual_id", value.manualId)
        })
    }

    @Synchronized internal fun reviewDuplicate(manual: Snapshot, pair: DuplicatePair, duplicate: Boolean): DuplicateUndo {
        val db = writableDatabase
        db.beginTransaction()
        val undo = try {
            val state = ledgerState()
            val review = BankLedgerIntegration.combine(manual, state.bank, state.overrides, state.links, state.dismissed)
                .duplicateReviews.firstOrNull { it.pair == pair }
            require(review != null || !duplicate && state.links[pair.bank] == pair.manualId && pair !in state.dismissed) {
                "Os lançamentos mudaram. Confira as notificações novamente."
            }
            val before = classification(db, pair.bank)
            if (duplicate) {
                require(state.links.none { (key, id) -> key != pair.bank && id == pair.manualId }) {
                    "Este registro manual já está vinculado a outro movimento."
                }
                saveClassification(db, pair.bank, Classification(requireNotNull(review).manual.category, pair.manualId))
            } else {
                val args = arrayOf(pair.bank.accountId, pair.bank.transactionId, pair.manualId)
                db.execSQL("UPDATE classifications SET manual_id=NULL WHERE account_id=? AND transaction_id=? AND manual_id=?", args)
                db.execSQL(
                    "INSERT OR IGNORE INTO duplicate_dismissals(account_id,transaction_id,manual_id,connection_id) VALUES(?,?,?,?)",
                    args + connectionId(db, pair.bank.accountId),
                )
            }
            DuplicateUndo(pair, before, classification(db, pair.bank), duplicate).also { db.setTransactionSuccessful() }
        } finally { db.endTransaction() }
        changed()
        return undo
    }

    @Synchronized internal fun undoDuplicate(manual: Snapshot, undo: DuplicateUndo) {
        val pair = undo.pair
        val db = writableDatabase
        db.beginTransaction()
        try {
            val state = ledgerState()
            val bankEntry = BankLedger.project(state.bank, manual.categories + BankLedger.categories, state.overrides)
                .firstOrNull { BankLedger.transactionKey(it) == pair.bank }
            val manualEntry = manual.entries.firstOrNull { it.id == pair.manualId }
            require(
                bankEntry != null && manualEntry != null &&
                    BankLedgerIntegration.canLink(bankEntry, manualEntry, manual.recurring.associateBy { it.id }) &&
                    classification(db, pair.bank) == undo.after && (pair in state.dismissed) != undo.duplicate &&
                    (undo.before?.manualId == null || state.links.none { (key, id) -> key != pair.bank && id == undo.before.manualId })
            ) { "Os lançamentos mudaram. Confira o Extrato antes de revisar novamente." }

            if (undo.before != undo.after) saveClassification(db, pair.bank, undo.before)
            if (!undo.duplicate) db.delete(
                "duplicate_dismissals", "account_id=? AND transaction_id=? AND manual_id=?",
                arrayOf(pair.bank.accountId, pair.bank.transactionId, pair.manualId),
            )
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        changed()
    }

    @Synchronized fun pruneInvalidLinks(manual: Snapshot) {
        val db=writableDatabase
        var altered=false
        db.beginTransaction()
        try {
            val links=manualLinks()
            if(links.isNotEmpty()) {
                val bank=read()
                val entries=BankLedger.project(bank,manual.categories+BankLedger.categories,classifications(bank)).associateBy { BankLedger.transactionKey(it) }
                val manuals=manual.entries.associateBy { it.id }
                val rules = manual.recurring.associateBy { it.id }
                val presentKeys = bank.transactions.asSequence()
                    .map { BankTransactionKey(it.accountId, it.id) }
                    .filter { it in links }
                    .toHashSet()
                val invalid = links.filter { (key, id) ->
                    val bankEntry = entries[key]
                    val manualEntry = manuals[id]
                    manualEntry == null ||
                        key in presentKeys && (bankEntry == null || !BankLedgerIntegration.canLink(bankEntry, manualEntry, rules))
                }.keys
                invalid.forEach { key -> db.execSQL("UPDATE classifications SET manual_id=NULL WHERE account_id=? AND transaction_id=?",arrayOf(key.accountId,key.transactionId)) }
                altered=invalid.isNotEmpty()
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        if(altered) changed()
    }
    @Synchronized fun classify(key: BankTransactionKey, categoryId: String, applyToSimilar: Boolean = false, manualId: String? = null) {
        require(categoryId.isNotBlank() && categoryId.length <= 160)
        val db = writableDatabase
        db.beginTransaction()
        try {
            val snapshot = read()
            val item = snapshot.transactions.firstOrNull { it.accountId == key.accountId && it.id == key.transactionId } ?: error("Movimentação não está mais disponível. Atualize o extrato.")
            val account = snapshot.accounts.first { it.id == item.accountId }
            if(manualId!=null) {
                require(manualId.isNotBlank() && manualId.length<=160)
                val linked=db.rawQuery("SELECT account_id,transaction_id FROM classifications WHERE manual_id=?",arrayOf(manualId)).use { c -> if(c.moveToFirst()) BankTransactionKey(c.getString(0),c.getString(1)) else null }
                require(linked==null || linked==key) { "Este registro manual já está vinculado a outro movimento." }
            }
            if (applyToSimilar) {
                check(db.insertWithOnConflict("category_rules", null, ContentValues().apply {
                    put("id", ruleKey(item, account))
                    put("category_id", categoryId)
                }, SQLiteDatabase.CONFLICT_REPLACE) != -1L) { "Não foi possível salvar a regra." }
            }
            if (applyToSimilar && manualId == null) {
                // Let the shared rule control this row too; keep every other explicit review intact.
                if (classification(db, key)?.manualId == null) {
                    db.delete("classifications", "account_id=? AND transaction_id=?", arrayOf(key.accountId, key.transactionId))
                }
            } else {
                saveClassification(db, key, Classification(categoryId, manualId))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        changed()
    }
}
