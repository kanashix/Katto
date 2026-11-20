package dev.katto.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject

/** Separate private bank cache; snapshots are committed only after every page. */
class OpenFinanceStore(context: Context) : SQLiteOpenHelper(context.applicationContext,"katto-open-finance.db",null,1) {
    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE connections (id TEXT PRIMARY KEY NOT NULL, body TEXT NOT NULL)")
        db.execSQL("CREATE TABLE accounts (id TEXT PRIMARY KEY NOT NULL, connection_id TEXT NOT NULL REFERENCES connections(id) ON DELETE CASCADE, body TEXT NOT NULL)")
        db.execSQL("CREATE TABLE transactions (id TEXT NOT NULL, account_id TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE, body TEXT NOT NULL, PRIMARY KEY(account_id,id))")
        db.execSQL("CREATE TABLE metadata (id TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { error("Migração bancária não disponível.") }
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
            snapshot.syncedAt?.let { value -> db.insertOrThrow("metadata",null,ContentValues().apply { put("id","syncedAt");put("value",value) }) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    @Synchronized fun removeConnection(id: String) {
        writableDatabase.delete("connections","id = ?",arrayOf(id))
    }
    @Synchronized fun clear() = replace(BankSnapshot())
}
