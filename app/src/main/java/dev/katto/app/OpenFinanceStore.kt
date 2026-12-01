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
import java.util.Locale

/** Separate private bank cache; snapshots are committed only after every page. */
class OpenFinanceStore(context: Context) : SQLiteOpenHelper(context.applicationContext,"katto-open-finance.db",null,3) {
    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }
    companion object {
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
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        require(oldVersion in 1..2 && newVersion == 3)
        if (oldVersion == 1) createClassifications(db)
        createDuplicateDismissals(db)
    }
    @Synchronized fun read(): BankSnapshot {
        val db = readableDatabase
        db.beginTransaction()
        try {
            fun rows(table: String): List<JSONObject> = db.rawQuery("SELECT body FROM $table",null).use { c -> buildList { while(c.moveToNext())add(JSONObject(c.getString(0))) } }
            val syncedAt = db.rawQuery("SELECT value FROM metadata WHERE id='syncedAt'",null).use { if(it.moveToFirst()) it.getString(0) else null }
            return BankSnapshot(rows("connections").map(BankJson::connection),rows("accounts").map(BankJson::account),rows("transactions").map(BankJson::transaction),syncedAt).also { db.setTransactionSuccessful() }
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
            db.execSQL("DELETE FROM classifications WHERE NOT EXISTS (SELECT 1 FROM transactions t WHERE t.account_id=classifications.account_id AND t.id=classifications.transaction_id)")
            db.execSQL("DELETE FROM duplicate_dismissals WHERE NOT EXISTS (SELECT 1 FROM transactions t WHERE t.account_id=duplicate_dismissals.account_id AND t.id=duplicate_dismissals.transaction_id)")
            snapshot.syncedAt?.let { value -> db.insertOrThrow("metadata",null,ContentValues().apply { put("id","syncedAt");put("value",value) }) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        changed()
    }
    @Synchronized fun removeConnection(id: String) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM classifications WHERE account_id IN (SELECT id FROM accounts WHERE connection_id=?)",arrayOf(id))
            db.execSQL("DELETE FROM duplicate_dismissals WHERE account_id IN (SELECT id FROM accounts WHERE connection_id=?)",arrayOf(id))
            db.delete("connections","id = ?",arrayOf(id))
            if(db.rawQuery("SELECT 1 FROM accounts LIMIT 1",null).use { !it.moveToFirst() }) db.delete("category_rules",null,null)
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

    private fun saveClassification(db: SQLiteDatabase, key: BankTransactionKey, value: Classification?) {
        db.delete("classifications", "account_id=? AND transaction_id=?", arrayOf(key.accountId, key.transactionId))
        if (value != null) db.insertOrThrow("classifications", null, ContentValues().apply {
            put("account_id", key.accountId)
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
                db.execSQL("INSERT OR IGNORE INTO duplicate_dismissals(account_id,transaction_id,manual_id) VALUES(?,?,?)", args)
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
                bankEntry != null && manualEntry != null && BankLedgerIntegration.canLink(bankEntry, manualEntry) &&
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
                val invalid=links.filter { (key,id) -> val b=entries[key];val m=manuals[id]; b==null || m==null || !BankLedgerIntegration.canLink(b,m) }.keys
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
            saveClassification(db, key, Classification(categoryId, manualId))
            if(applyToSimilar) db.insertWithOnConflict("category_rules",null,ContentValues().apply { put("id",ruleKey(item,account));put("category_id",categoryId) },SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        changed()
    }
}
