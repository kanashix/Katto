package dev.katto.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.StringReader
import java.time.YearMonth

/** Banco privado do aplicativo. Toda restauração é validada antes da transação destrutiva. */
class FinanceStore(context: Context) : SQLiteOpenHelper(context.applicationContext, "katto.db", null, 4) {
    override fun onCreate(db: SQLiteDatabase) {
        TABLES.forEach { db.execSQL("CREATE TABLE $it (id TEXT PRIMARY KEY NOT NULL, body TEXT NOT NULL)") }
        defaultCategories().forEach { insert(db, "categories", it.id, Json.category(it)) }
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        require(oldVersion in 1..3 && newVersion == 4) { "Migração de banco não implementada para $oldVersion → $newVersion." }
        if (oldVersion == 1) db.execSQL("CREATE TABLE preferences (id TEXT PRIMARY KEY NOT NULL, body TEXT NOT NULL)")
        if (oldVersion < 3) ensurePersonalCategory(db)
        correctClosingDayPurchases(db)
    }

    private fun ensurePersonalCategory(db: SQLiteDatabase) {
        val categories = rows("categories", db).map(Json::category)
        if (categories.any { it.id == personalCategory.id }) return
        val position = ((categories.maxOfOrNull(Category::position) ?: -1) + 1).coerceAtMost(100_000)
        insert(db, "categories", personalCategory.id, Json.category(personalCategory.copy(position = position)))
    }

    private fun correctClosingDayPurchases(db: SQLiteDatabase) {
        val cards = rows("cards", db).map(Json::card)
        if (cards.isEmpty()) return
        val entries = rows("entries", db).map(Json::entry)
        Finance.closingDayCorrections(entries, cards).forEach { entry ->
            insert(db, "entries", entry.id, Json.entry(entry))
        }
    }

    @Synchronized fun read(): Snapshot = transaction {
        Snapshot(
            rows("entries").map(Json::entry).sortedWith(compareByDescending<Entry> { it.date }.thenBy { it.id }),
            rows("categories").map(Json::category).sortedBy { it.position },
            rows("cards").map(Json::card), rows("recurring").map(Json::recurring),
            rows("goals").map(Json::goal), rows("investments").map(Json::investment),
            rows("preferences").firstOrNull { it.getString("id") == "dashboard" }?.let(Json::dashboard) ?: DashboardLayout(),
            deletedRecurringOccurrences = readableDatabase.rawQuery(
                "SELECT id FROM deleted_occurrences WHERE id GLOB 'recurring:*'", null,
            ).use { cursor -> buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) } },
        )
    }

    @Synchronized fun saveDashboardLayout(layout: DashboardLayout) {
        layout.validate()
        insert(writableDatabase, "preferences", "dashboard", Json.dashboard(layout))
    }

    @Synchronized fun saveEntry(entry: Entry) = saveEntries(listOf(entry))
    @Synchronized fun saveEntries(entries: List<Entry>) = transaction { db ->
        val before = read()
        val previousEntries = before.entries.associateBy(Entry::id)
        val normalized = entries.map { entry ->
            val previous = previousEntries[entry.id]
            when {
                !entry.paid -> entry.copy(settledOn = "")
                previous != null && !previous.paid -> entry.copy(settledOn = java.time.LocalDate.now().toString())
                else -> entry
            }
        }
        normalized.forEach {
            Finance.validate(it)
        }
        validateReferences(normalized, emptyList(), before)
        val archivedCards = before.cards.filter(Card::archived).mapTo(HashSet(), Card::id)
        require(normalized.none { it.kind == "expense" && it.cardId in archivedCards && previousEntries[it.id]?.cardId != it.cardId }) {
            "Este cartão está arquivado."
        }
        normalized.forEach {
            insert(db, "entries", it.id, Json.entry(it))
            db.delete("deleted_occurrences", "id = ?", arrayOf(it.id))
        }
    }

    @Synchronized internal fun importedOfxIds(): Set<String> = transaction { db ->
        buildSet {
            for (table in listOf("entries", "deleted_occurrences")) {
                db.rawQuery("SELECT id FROM $table WHERE id LIKE 'ofx:%'", null).use { cursor ->
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
            }
        }
    }

    @Synchronized internal fun importOfx(entries: List<Entry>): Int = transaction {
        require(entries.all { it.id.startsWith("ofx:") && it.paid && it.cardId.isEmpty() && it.kind in setOf("income", "expense") })
        val known = importedOfxIds()
        val newEntries = entries.distinctBy(Entry::id).filterNot { it.id in known }
        if (newEntries.isNotEmpty()) saveEntries(newEntries)
        newEntries.size
    }

    @Synchronized internal fun updateCardInstallment(id: String, title: String, amount: Long, category: String) = transaction {
        val snapshot = read()
        val installment = snapshot.entries.firstOrNull { it.id == id && it.cardId.isNotEmpty() && it.kind == "expense" }
            ?: error("Parcela não encontrada.")
        require(!Finance.hasInvoicePayment(snapshot.entries, installment)) { "A fatura desta parcela já tem pagamento registrado." }
        saveEntry(installment.copy(title = title, amount = amount, category = category))
    }

    @Synchronized fun deleteEntry(id: String) = transaction { db ->
        val snapshot = read()
        val entry = snapshot.entries.firstOrNull { it.id == id }
        require(entry == null || entry.assetId.isEmpty()) { "Use aporte ou resgate para ajustar transferências patrimoniais." }
        if (entry != null && entry.cardId.isNotEmpty() && entry.kind == "expense") {
            require(!Finance.hasInvoicePayment(snapshot.entries, entry)) { "A fatura desta parcela já tem pagamento registrado." }
        }
        db.delete("entries", "id = ?", arrayOf(id))
        if (id.startsWith("recurring:") || id.startsWith("ofx:")) insert(db, "deleted_occurrences", id, JSONObject().put("id", id))
    }
    @Synchronized fun saveCategory(category: Category) {
        Finance.validate(category)
        insert(writableDatabase, "categories", category.id, Json.category(category))
    }
    /** Categoria guarda identificador estável; renomear não reescreve o histórico. */
    @Synchronized fun moveCategory(id: String, direction: Int) {
        val categories = read().categories.toMutableList()
        val from = categories.indexOfFirst { it.id == id }
        require(from >= 0) { "Categoria não encontrada." }
        val to = (from + direction.coerceIn(-1, 1)).coerceIn(0, categories.lastIndex)
        val category = categories.removeAt(from)
        categories.add(to, category)
        transaction { db -> categories.forEachIndexed { index, c -> insert(db, "categories", c.id, Json.category(c.copy(position = index))) } }
    }
    @Synchronized fun saveCard(card: Card) {
        Finance.validate(card)
        insert(writableDatabase, "cards", card.id, Json.card(card))
    }
    @Synchronized fun updateCardAppearance(id: String, name: String, color: String, texture: CardTexture) = transaction { db ->
        val card = rows("cards").firstOrNull { it.getString("id") == id }?.let(Json::card)
            ?: error("Cartão não encontrado.")
        val updated = card.copy(name = name, color = color, texture = texture)
        Finance.validate(updated)
        insert(db, "cards", id, Json.card(updated))
    }
    @Synchronized internal fun removeCard(id: String) = transaction { db ->
        val snapshot = read()
        val card = snapshot.cards.firstOrNull { it.id == id } ?: error("Cartão não encontrado.")
        if (snapshot.entries.any { it.cardId == id }) {
            insert(db, "cards", id, Json.card(card.copy(archived = true)))
        } else {
            db.delete("cards", "id = ?", arrayOf(id))
        }
    }

    @Synchronized fun saveRecurring(recurring: Recurring, generateThrough: YearMonth? = null) = transaction { db ->
        Finance.validate(recurring)
        validateReferences(emptyList(), listOf(recurring), read())
        insert(db, "recurring", recurring.id, Json.recurring(recurring))
        if (generateThrough != null) generateMonth(generateThrough)
    }
    @Synchronized internal fun updateSubscriptionPayment(id: String, payment: SubscriptionPayment) = transaction { db ->
        val rule = rows("recurring").firstOrNull { it.getString("id") == id }?.let(Json::recurring)
            ?: error("Assinatura não encontrada.")
        val updated = rule.copy(payment = payment)
        Finance.validate(updated)
        if (rule.payment != null && rule.payment != payment) {
            val occurrenceKey = "recurring:$id"
            read().entries.filter { it.id.substringBeforeLast(':') == occurrenceKey && it.subscriptionPayment == null }
                .forEach { entry -> insert(db, "entries", entry.id, Json.entry(entry.copy(subscriptionPayment = rule.payment))) }
        }
        insert(db, "recurring", id, Json.recurring(updated))
    }

    /** Encerra gerações futuras. Ocorrências já geradas são preservadas para manter histórico. */
    @Synchronized fun deleteRecurring(id: String) { writableDatabase.delete("recurring", "id = ?", arrayOf(id)) }
    @Synchronized fun generateMonth(month: YearMonth) = transaction { db ->
        val snapshot = read()
        val existing = snapshot.entries.map { it.id }.toSet() + snapshot.deletedRecurringOccurrences
        val generated = mutableListOf<Entry>()
        snapshot.recurring.forEach { rule ->
            Finance.validate(rule)
            val first = YearMonth.parse(rule.startMonth)
            if (month < first) return@forEach
            val interval = if (rule.annual) 12L else 1L
            val count = java.time.temporal.ChronoUnit.MONTHS.between(first, month) / interval + 1
            val prefix = "recurring:${rule.id}:"
            val known = existing.count { id ->
                if (!id.startsWith(prefix)) false else {
                    val occurrence = runCatching { YearMonth.parse(id.removePrefix(prefix)) }.getOrNull()
                    occurrence != null && occurrence >= first && occurrence <= month && (!rule.annual || occurrence.month == first.month)
                }
            }
            require(count - known <= MAX_CATCH_UP_MONTHS / interval) { "Há mais de $MAX_CATCH_UP_MONTHS meses sem registros em ${rule.title}. Revise a recorrência antes de avançar para $month." }
            // O limite considera meses faltantes; regras antigas já geradas continuam funcionando.
            // Uma lacuna exagerada falha antes de qualquer escrita, sem truncar silenciosamente.
            for (offset in 0 until count) {
                val occurrenceMonth = first.plusMonths(offset * interval)
                val id = "recurring:${rule.id}:$occurrenceMonth"
                if (id !in existing) generated += Finance.recurringEntry(rule, occurrenceMonth)!!
            }
        }
        generated.forEach { insert(db, "entries", it.id, Json.entry(it)) }
    }
    @Synchronized fun saveGoal(goal: Goal) = transaction { db ->
        Finance.validate(goal)
        require(goalById(db, goal.id) == null) { "O cofrinho já existe. Edite sua meta para atualizar os dados." }
        insert(db, "goals", goal.id, Json.goal(goal))
    }

    @Synchronized fun updateGoalPlan(id: String, name: String, target: Long, targetDate: String) = transaction { db ->
        val existing = goalById(db, id) ?: error("Cofrinho não encontrado.")
        require(!existing.archived) { "Este cofrinho já foi excluído." }
        val updated = existing.copy(name = name, target = target, targetDate = targetDate)
        Finance.validate(updated)
        insert(db, "goals", id, Json.goal(updated))
    }

    private fun goalById(db: SQLiteDatabase, id: String): Goal? =
        db.query("goals", arrayOf("body"), "id = ?", arrayOf(id), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) Json.goal(JSONObject(cursor.getString(0))) else null
        }

    /** Devolve o saldo ao caixa e mantém o vínculo dos lançamentos anteriores. */
    @Synchronized fun deleteGoal(id: String): Unit = transaction { db ->
        val goal = goalById(db, id) ?: return@transaction
        if (goal.archived) return@transaction
        val archived = goal.copy(saved = 0L, archived = true)
        Finance.validate(archived)
        if (goal.saved > 0) recordGoalTransfer(db, goal, goal.saved, withdrawal = true)
        insert(db, "goals", id, Json.goal(archived))
    }
    @Synchronized fun addGoalFunds(goalId: String, amount: Long) = changeGoalFunds(goalId, amount, false)
    @Synchronized fun withdrawGoalFunds(goalId: String, amount: Long) = changeGoalFunds(goalId, amount, true)
    private fun changeGoalFunds(goalId: String, amount: Long, withdrawal: Boolean) = transaction { db ->
        require(amount in 1..Finance.MAX_AMOUNT) { "Informe um valor positivo." }
        val goal = goalById(db, goalId) ?: error("Cofrinho não encontrado.")
        require(!goal.archived) { "Este cofrinho já foi excluído." }
        val updated = goal.copy(saved = if (withdrawal) goal.saved - amount else goal.saved + amount)
        Finance.validate(updated)
        recordGoalTransfer(db, goal, amount, withdrawal)
        insert(db, "goals", goal.id, Json.goal(updated))
    }

    private fun recordGoalTransfer(db: SQLiteDatabase, goal: Goal, amount: Long, withdrawal: Boolean) {
        val entry = Entry(
            title = transferTitle(if (withdrawal) "Resgate" else "Guardar", goal.name),
            amount = amount,
            kind = "transfer",
            date = java.time.LocalDate.now().toString(),
            category = "goal-transfer",
            paid = true,
            assetId = "goal:${goal.id}",
            transferIn = withdrawal,
        )
        Finance.validate(entry)
        insert(db, "entries", entry.id, Json.entry(entry))
    }
    private fun transferTitle(action: String, name: String): String =
        "$action • $name".take(160).trimEnd { it.isHighSurrogate() }

    @Synchronized fun saveInvestment(investment: Investment) {
        Finance.validate(investment); insert(writableDatabase, "investments", investment.id, Json.investment(investment))
    }
    @Synchronized fun deleteInvestment(id: String) = transaction { db ->
        require(read().entries.none { it.assetId == "investment:$id" }) { "Investimento com movimentações não pode ser excluído; preserve o histórico." }
        db.delete("investments", "id = ?", arrayOf(id))
        Unit
    }
    @Synchronized fun setInvestmentArchived(id: String, archived: Boolean) = transaction { db ->
        val investment = read().investments.firstOrNull { it.id == id }
            ?: error("Investimento não encontrado.")
        insert(db, "investments", id, Json.investment(investment.copy(archived = archived)))
    }
    @Synchronized fun contributeInvestment(id: String, amount: Long) = transaction { db ->
        require(amount in 1..Finance.MAX_AMOUNT) { "Informe um aporte positivo." }
        val investment = read().investments.firstOrNull { it.id == id } ?: error("Investimento não encontrado.")
        require(!investment.archived) { "Reative o investimento antes de registrar um aporte." }
        val updated = investment.copy(contributed = investment.contributed + amount, current = investment.current + amount)
        Finance.validate(updated)
        val entry = Entry(title = transferTitle("Aporte", investment.name), amount = amount, kind = "transfer", date = java.time.LocalDate.now().toString(), category = "investment-transfer", paid = true, assetId = "investment:$id")
        Finance.validate(entry)
        insert(db, "investments", id, Json.investment(updated))
        insert(db, "entries", entry.id, Json.entry(entry))
    }

    /** Quitação atômica. Chamar duas vezes não cria um segundo pagamento. */
    @Synchronized fun saveCardPayment(cardId: String, month: YearMonth, amount: Long? = null, ofxId: String? = null) = transaction {
        val snapshot = read()
        val card = snapshot.cards.firstOrNull { it.id == cardId } ?: error("Cartão não encontrado.")
        val outstanding = Finance.billDue(snapshot.entries, cardId, month)
        if (outstanding == 0L) return@transaction
        val payment = amount ?: outstanding
        require(payment in 1..outstanding) { "Pagamento deve ser positivo e não exceder a fatura." }
        val entry = if (ofxId == null) {
            Entry(title = transferTitle("Pagamento", card.name), amount = payment, kind = "transfer",
                date = java.time.LocalDate.now().toString(), category = "card-payment", paid = true)
        } else {
            requireNotNull(Finance.ofxInvoicePayments(snapshot.entries, payment).firstOrNull { it.id == ofxId }) {
                "O lançamento OFX mudou. Confira o Extrato e tente novamente."
            }.copy(kind = "transfer", category = "card-payment")
        }
        saveEntry(entry.copy(cardId = cardId, invoiceMonth = month.toString()))
    }

    @Synchronized fun exportBackup(): String = transaction {
        var recordCount = 0L
        var bodyBytes = 0L
        TABLES.forEach { table ->
            readableDatabase.rawQuery("SELECT COUNT(*), COALESCE(SUM(length(CAST(body AS BLOB))), 0) FROM $table", null).use { cursor ->
                cursor.moveToFirst()
                recordCount += cursor.getLong(0)
                bodyBytes += cursor.getLong(1)
            }
        }
        if (recordCount > MAX_ROWS) throw BackupProblem(R.string.backup_export_too_many_records)
        if (bodyBytes > MAX_BACKUP_BYTES) throw BackupProblem(R.string.backup_export_too_large)
        val json = JSONObject().put("format", "katto-backup").put("version", BACKUP_VERSION).put("currency", "BRL")
        TABLES.forEach { table ->
            // Explicita os campos opcionais inferidos de um banco legado, sem reescrevê-lo.
            val values = rows(table).map { row -> when (table) {
                "categories" -> Json.category(Json.category(row)).withCompatibleAppearance()
                "cards" -> Json.card(Json.card(row)).withCompatibleAppearance()
                "goals" -> Json.goal(Json.goal(row))
                else -> row
            } }
            val exported = if (table == "preferences" && values.isEmpty()) listOf(Json.dashboard(DashboardLayout())) else values
            json.put(table, JSONArray(exported))
        }
        val content = json.toString(2)
        // A mesma validação de tipos, datas, IDs, referências e limites vale nos dois sentidos.
        if (content.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
            throw BackupProblem(R.string.backup_export_too_large)
        }
        validateBackup(content)
        content
    }

    @Synchronized fun importBackup(content: String) {
        val (version, decoded) = try {
            validateBackup(content)
        } catch (problem: BackupProblem) {
            throw problem
        } catch (invalid: org.json.JSONException) {
            throw BackupProblem(R.string.backup_invalid_file, invalid)
        } catch (invalid: IllegalArgumentException) {
            throw BackupProblem(R.string.backup_invalid_file, invalid)
        } catch (invalid: java.time.DateTimeException) {
            throw BackupProblem(R.string.backup_invalid_file, invalid)
        }
        // Nada é excluído até que todas as coleções tenham passado pela validação.
        transaction { db ->
            TABLES.forEach { table ->
                db.delete(table, null, null)
                decoded.getValue(table).forEach { insert(db, table, it.getString("id"), it) }
            }
            ensurePersonalCategory(db)
            if (version < CLOSING_DAY_BACKUP_VERSION) correctClosingDayPurchases(db)
        }
    }

    private data class ValidatedBackup(val version: Int, val tables: Map<String, List<JSONObject>>)

    private fun validateBackup(content: String): ValidatedBackup {
        if (content.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) throw BackupProblem(R.string.backup_read_too_large)
        // Check the object with a streaming reader before materializing it.
        // The standard JSON grammar keeps container depth independent of text.
        checkBackupStructure(content)
        val json = JSONObject(content)
        val version = json.get("version")
        if (json.getString("format") != "katto-backup" || version !is Int || version !in 1..BACKUP_VERSION || json.getString("currency") != "BRL") {
            throw BackupProblem(R.string.backup_incompatible)
        }
        require(version != 1 || !json.has("preferences")) { "Backup versão 1 não pode conter preferências da versão 2." }
        val decoded = TABLES.associateWith { table ->
            val array = if (table == "preferences" && version == 1) JSONArray() else json.getJSONArray(table)
            require(array.length() <= MAX_ROWS) { "Backup contém registros demais." }
            (0 until array.length()).map { array.getJSONObject(it) }.also { values ->
                val ids = values.map { it.getString("id") }
                require(ids.all { it.isNotBlank() && it.length <= 160 } && ids.toSet().size == ids.size) { "Identificadores duplicados ou inválidos." }
            }
        }
        require(decoded.values.sumOf { it.size } <= MAX_ROWS) { "Backup contém registros demais." }
        val entries = decoded.getValue("entries").map(Json::entry).onEach(Finance::validate)
        val categories = decoded.getValue("categories").map(Json::category).onEach(Finance::validate)
        val cards = decoded.getValue("cards").map(Json::card).onEach(Finance::validate)
        val rules = decoded.getValue("recurring").map(Json::recurring).onEach(Finance::validate)
        val goals = decoded.getValue("goals").map(Json::goal).onEach(Finance::validate)
        val investments = decoded.getValue("investments").map(Json::investment).onEach(Finance::validate)
        require(categories.isNotEmpty()) { "Backup deve conter ao menos uma categoria." }
        validateReferences(entries, rules, Snapshot(categories = categories, cards = cards, goals = goals, investments = investments))
        decoded.getValue("deleted_occurrences").forEach { require(it.getString("id").let { id -> id.startsWith("recurring:") || version >= 5 && id.startsWith("ofx:") }) { "Ocorrência excluída inválida." } }
        decoded.getValue("preferences").forEach { Json.dashboard(it) }
        return ValidatedBackup(version, decoded)
    }

    private fun checkBackupStructure(content: String) {
        try {
            JsonReader(StringReader(content)).use { reader ->
                reader.beginObject()
                var depth = 1
                while (true) {
                    when (reader.peek()) {
                        JsonToken.BEGIN_OBJECT -> {
                            require(++depth <= MAX_BACKUP_DEPTH) { "Backup contém uma estrutura muito profunda." }
                            reader.beginObject()
                        }
                        JsonToken.BEGIN_ARRAY -> {
                            require(++depth <= MAX_BACKUP_DEPTH) { "Backup contém uma estrutura muito profunda." }
                            reader.beginArray()
                        }
                        JsonToken.END_OBJECT -> { reader.endObject(); depth-- }
                        JsonToken.END_ARRAY -> { reader.endArray(); depth-- }
                        JsonToken.END_DOCUMENT -> {
                            require(depth == 0) { "Estrutura de backup inválida." }
                            return
                        }
                        JsonToken.NAME -> reader.nextName()
                        JsonToken.STRING, JsonToken.NUMBER, JsonToken.BOOLEAN, JsonToken.NULL -> reader.skipValue()
                    }
                }
            }
        } catch (_: IOException) {
            throw IllegalArgumentException("Formato de backup inválido.")
        } catch (_: IllegalStateException) {
            throw IllegalArgumentException("Formato de backup inválido.")
        }
    }

    private fun validateReferences(entries: List<Entry>, rules: List<Recurring>, snapshot: Snapshot) {
        val categoryIds = snapshot.categories.map { it.id }.toHashSet()
        val cardIds = snapshot.cards.map { it.id }.toHashSet()
        val assetIds = snapshot.goals.map { "goal:${it.id}" }.toHashSet().apply {
            addAll(snapshot.investments.map { "investment:${it.id}" })
        }
        require(entries.all { it.cardId.isEmpty() || it.cardId in cardIds }) { "Cartão referenciado não encontrado." }
        require(entries.all { it.kind == "transfer" || it.category in categoryIds } && rules.all { it.category in categoryIds }) { "Categoria referenciada não encontrada." }
        require(entries.all { it.assetId.isEmpty() || it.assetId in assetIds }) { "Cofrinho ou investimento referenciado não encontrado." }
    }

    private fun rows(table: String, db: SQLiteDatabase = readableDatabase): List<JSONObject> = db.query(table, arrayOf("body"), null, null, null, null, "id").use { cursor ->
        buildList { while (cursor.moveToNext()) add(JSONObject(cursor.getString(0))) }
    }
    private fun <T> transaction(action: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try {
            return action(db).also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
    }
    companion object {
        private const val CLOSING_DAY_BACKUP_VERSION = 6
        private const val BACKUP_VERSION = CLOSING_DAY_BACKUP_VERSION
        const val MAX_BACKUP_BYTES = 10 * 1024 * 1024
        private const val MAX_ROWS = 100_000
        private const val MAX_BACKUP_DEPTH = 16
        private const val MAX_CATCH_UP_MONTHS = 120
        private val TABLES = listOf("entries", "categories", "cards", "recurring", "goals", "investments", "deleted_occurrences", "preferences")
        private fun insert(db: SQLiteDatabase, table: String, id: String, body: JSONObject) {
            val values = ContentValues().apply { put("id", id); put("body", body.toString()) }
            check(db.insertWithOnConflict(table, null, values, SQLiteDatabase.CONFLICT_REPLACE) != -1L) { "Não foi possível salvar o registro." }
        }
        private val personalCategory = Category("personal-spending", "Gastos pessoais", AppearanceTone.NEUTRAL.key, 8)
        fun defaultCategories(): List<Category> = listOf(
            Category("food", "Alimentação", AppearanceTone.ELEVATED.key, 0),
            Category("home", "Moradia", AppearanceTone.NEUTRAL.key, 1),
            Category("transport", "Transporte", AppearanceTone.NEUTRAL.key, 2),
            Category("health", "Saúde", AppearanceTone.TINTED.key, 3),
            Category("leisure", "Lazer", AppearanceTone.TINTED.key, 4),
            Category("subscriptions", "Assinaturas", AppearanceTone.TINTED.key, 5),
            Category("income", "Recebimentos", AppearanceTone.TINTED.key, 6),
            Category("other", "Outros", AppearanceTone.NEUTRAL.key, 7),
            personalCategory,
        )
    }
}

/** Codificação explícita evita reflection, serialização de classes arbitrárias ou código executável. */
private object Json {
    fun entry(e: Entry) = JSONObject().put("id", e.id).put("title", e.title).put("amount", e.amount).put("kind", e.kind).put("date", e.date).put("category", e.category).put("paid", e.paid).put("cardId", e.cardId).put("purchaseId", e.purchaseId).put("installment", e.installment).put("installmentCount", e.installmentCount).put("assetId", e.assetId).put("transferIn", e.transferIn).put("invoiceMonth", e.invoiceMonth).put("settledOn", e.settledOn)
        .apply {
            if (e.purchaseDate.isNotEmpty()) put("purchaseDate", e.purchaseDate)
            e.subscriptionPayment?.let { put("subscriptionPayment", it.name) }
        }
    fun entry(j: JSONObject) = Entry(j.getString("id"), j.getString("title"), long(j, "amount"), j.getString("kind"), j.getString("date"), j.getString("category"), bool(j, "paid"), j.getString("cardId"), j.getString("purchaseId"), integer(j, "installment"), integer(j, "installmentCount"), j.getString("assetId"), bool(j, "transferIn"), j.getString("invoiceMonth"), j.getString("settledOn"),
        purchaseDate = optionalString(j, "purchaseDate", ""),
        subscriptionPayment = optionalString(j, "subscriptionPayment", "").takeIf(String::isNotEmpty)?.let(SubscriptionPayment::valueOf),
    )
    fun category(c: Category) = JSONObject().put("id", c.id).put("name", c.name).put("color", c.color).put("position", c.position).put("icon", c.icon).put("group", c.group)
    fun category(j: JSONObject): Category {
        val id = j.getString("id")
        return Category(id, j.getString("name"), j.storedAppearance(j.getString("color")), integer(j, "position"), optionalString(j, "icon", CategoryStyles.defaultIcon(id)), optionalString(j, "group", CategoryStyles.defaultGroup(id)))
    }
    fun card(c: Card) = JSONObject().put("id", c.id).put("name", c.name).put("limit", c.limit).put("closingDay", c.closingDay).put("dueDay", c.dueDay).put("color", c.color).put("texture", c.texture.key).put("archived", c.archived)
    fun card(j: JSONObject): Card {
        val texture = optionalString(j, "texture", CardTexture.PLAIN.key)
        return Card(
            j.getString("id"), j.getString("name"), long(j, "limit"), integer(j, "closingDay"), integer(j, "dueDay"),
            j.storedAppearance(optionalString(j, "color", AppearanceTone.MISSING_BACKUP_CARD_COLOR)),
            CardTexture.entries.firstOrNull { it.key == texture } ?: CardTexture.PLAIN,
            archived = j.has("archived") && bool(j, "archived"),
        )
    }
    fun dashboard(layout: DashboardLayout): JSONObject = JSONObject().put("id", "dashboard").put("order", JSONArray(layout.order)).put("hidden", JSONArray(layout.hidden.sorted()))
    fun dashboard(j: JSONObject): DashboardLayout {
        require(j.get("id") == "dashboard") { "Preferência desconhecida no backup." }
        fun strings(key: String): List<String> {
            val array = j.getJSONArray(key)
            return (0 until array.length()).map { index ->
                val value = array.get(index)
                require(value is String) { "Campo $key deve conter somente nomes de blocos." }
                value
            }
        }
        val order = strings("order")
        val hidden = strings("hidden")
        require(hidden.size == hidden.toSet().size) { "Blocos ocultos duplicados no resumo." }
        return DashboardLayout(order, hidden.toSet()).also { it.validate() }
    }
    private fun optionalString(j: JSONObject, key: String, fallback: String): String {
        if (!j.has(key)) return fallback
        val value = j.get(key)
        require(value is String) { "Campo $key deve ser texto." }
        return value
    }
    fun recurring(r: Recurring) = JSONObject().put("id", r.id).put("title", r.title).put("amount", r.amount)
        .put("kind", r.kind).put("category", r.category).put("day", r.day).put("subscription", r.subscription)
        .put("startMonth", r.startMonth).put("tag", r.tag?.name).apply {
            if (r.annual) put("annual", true)
            r.payment?.let { put("subscriptionPayment", it.name) }
        }

    fun recurring(j: JSONObject) = Recurring(
        j.getString("id"), j.getString("title"), long(j, "amount"), j.getString("kind"), j.getString("category"),
        integer(j, "day"), bool(j, "subscription"), j.getString("startMonth"), RecurringTag.fromKey(j.optString("tag")),
        annual = j.has("annual") && bool(j, "annual"),
        payment = if (j.has("subscriptionPayment")) {
            val value = optionalString(j, "subscriptionPayment", "")
            requireNotNull(SubscriptionPayment.entries.find { it.name == value }) { "Forma de pagamento inválida." }
        } else null,
    )
    fun goal(g: Goal) = JSONObject()
        .put("id", g.id).put("name", g.name).put("target", g.target).put("saved", g.saved)
        .put("targetDate", g.targetDate).put("archived", g.archived)
    fun goal(j: JSONObject) = Goal(
        id = j.getString("id"),
        name = j.getString("name"),
        target = long(j, "target"),
        saved = long(j, "saved"),
        targetDate = optionalString(j, "targetDate", ""),
        archived = j.has("archived") && bool(j, "archived"),
    )
    fun investment(i: Investment) = JSONObject().put("id", i.id).put("name", i.name)
        .put("contributed", i.contributed).put("current", i.current).apply {
            if (i.archived) put("archived", true)
        }
    fun investment(j: JSONObject) = Investment(
        j.getString("id"), j.getString("name"), long(j, "contributed"), long(j, "current"),
        archived = j.has("archived") && bool(j, "archived"),
    )
    private fun long(j: JSONObject, key: String): Long {
        val value = j.get(key)
        require(value is Int || value is Long) { "Campo $key deve ser um inteiro em centavos." }
        return (value as Number).toLong()
    }
    private fun integer(j: JSONObject, key: String): Int {
        val value = long(j, key)
        require(value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) { "Campo $key fora do intervalo." }
        return value.toInt()
    }
    private fun bool(j: JSONObject, key: String): Boolean {
        val value = j.get(key)
        require(value is Boolean) { "Campo $key deve ser booleano." }
        return value
    }
}

// Version 6 readers require a hex in "color". The companion field preserves the new key on restore.
private fun JSONObject.withCompatibleAppearance(): JSONObject {
    val value = getString("color")
    val tone = AppearanceTone.entries.firstOrNull { it.key == value } ?: return this
    return put("color", tone.backupHex).put("appearanceTone", tone.key)
}

private fun JSONObject.storedAppearance(color: String): String {
    val key = opt("appearanceTone")
    return AppearanceTone.entries.firstOrNull { it.key == key && it.backupHex == color }?.key ?: color
}
