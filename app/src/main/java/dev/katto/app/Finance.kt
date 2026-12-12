package dev.katto.app

import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

private fun identifier() = UUID.randomUUID().toString()

data class Entry(
    val id: String = identifier(),
    val title: String,
    val amount: Long,
    val kind: String,
    val date: String,
    val category: String,
    val paid: Boolean = false,
    val cardId: String = "",
    val purchaseId: String = "",
    val installment: Int = 0,
    val installmentCount: Int = 0,
    val assetId: String = "",
    val transferIn: Boolean = false,
    val invoiceMonth: String = "",
    val settledOn: String = "",
    val bankAccountId: String = "",
    val bankCurrency: String = "BRL",
    val bankStatus: String = "",
    val bankNeedsReview: Boolean = false,
    val bankManualEntryId: String = "",
    val bankCategoryDirection: BankCategoryDirection? = null,
    val purchaseDate: String = "",
    val bankIsCard: Boolean = false,
    val bankInstallment: BankInstallment? = null,
    val recurringTag: RecurringTag? = null,
    val subscriptionPayment: SubscriptionPayment? = null,
)

data class Category(
    val id: String = identifier(), val name: String, val color: String = AppearanceTone.TINTED.key, val position: Int = 0,
    val icon: String = CategoryStyles.defaultIcon(id), val group: String = CategoryStyles.defaultGroup(id),
)
data class Card(
    val id: String = identifier(), val name: String, val limit: Long, val closingDay: Int, val dueDay: Int,
    val color: String = AppearanceTone.INVERSE.key, val texture: CardTexture = CardTexture.PLAIN, val archived: Boolean = false,
)

enum class CardTexture(val key: String, val label: String) {
    PLAIN("plain", "Lisa"),
    RINGS("rings", "Círculos"),
    DIAGONAL("diagonal", "Diagonais"),
    DOTS("dots", "Pontos"),
}

object CategoryStyles {
    val icons: Set<String> = setOf("shopping-cart", "home", "bus", "health", "gamepad", "shopping-bag", "restaurant", "repeat", "banknote", "plane", "school", "pets", "coffee", "category", "personal")
    val groups: Set<String> = setOf("everyday", "lifestyle", "income")
    fun defaultIcon(id: String): String = when (id) {
        "food" -> "shopping-cart"
        "home" -> "home"
        "transport" -> "bus"
        "health" -> "health"
        "leisure" -> "gamepad"
        "subscriptions" -> "repeat"
        "income" -> "banknote"
        "personal-spending" -> "personal"
        else -> "category"
    }
    fun defaultGroup(id: String): String = when (id) {
        "income" -> "income"
        "leisure", "subscriptions", "personal-spending" -> "lifestyle"
        else -> "everyday"
    }
}

data class DashboardLayout(
    val order: List<String> = DEFAULT,
    val hidden: Set<String> = emptySet(),
) {
    fun validate() {
        require(order.size == DEFAULT.size && order.toSet() == DEFAULT.toSet()) { "A ordem do resumo deve conter cada bloco exatamente uma vez." }
        require(hidden.all { it in DEFAULT }) { "Bloco oculto do resumo desconhecido." }
    }
    fun moved(widget: String, delta: Int): DashboardLayout {
        validate()
        val from = order.indexOf(widget)
        require(from >= 0) { "Bloco do resumo desconhecido." }
        val next = order.toMutableList()
        val item = next.removeAt(from)
        next.add((from + delta.coerceIn(-1, 1)).coerceIn(0, order.lastIndex), item)
        return copy(order = next)
    }
    fun toggled(widget: String): DashboardLayout {
        validate()
        require(widget in DEFAULT) { "Bloco do resumo desconhecido." }
        return copy(hidden = if (widget in hidden) hidden - widget else hidden + widget)
    }
    companion object {
        val DEFAULT: List<String> = listOf("evolution", "accounts", "upcoming", "categories")
    }
}
enum class SubscriptionPayment(val label: String, val section: String) {
    CARD("Cartão", "Cobranças recorrentes no cartão"),
    PIX("Pix", "Pagas por Pix"),
}

data class Recurring(
    val id: String = identifier(), val title: String, val amount: Long, val kind: String,
    val category: String, val day: Int, val subscription: Boolean = false,
    val startMonth: String = YearMonth.now().toString(),
    val tag: RecurringTag? = null,
    val annual: Boolean = false,
    val payment: SubscriptionPayment? = null,
) {
    val annualCost: Long get() = if (annual) amount else amount * 12
}
data class Goal(
    val id: String = identifier(),
    val name: String,
    val target: Long,
    val saved: Long = 0,
    val targetDate: String = "",
    val archived: Boolean = false,
)
data class Investment(val id: String = identifier(), val name: String, val contributed: Long, val current: Long, val archived: Boolean = false)
data class Snapshot(
    val entries: List<Entry> = emptyList(), val categories: List<Category> = emptyList(),
    val cards: List<Card> = emptyList(), val recurring: List<Recurring> = emptyList(),
    val goals: List<Goal> = emptyList(), val investments: List<Investment> = emptyList(),
    val dashboard: DashboardLayout = DashboardLayout(),
    val bankBalance: Long? = null,
    val duplicateReviews: List<DuplicateReview> = emptyList(),
    val deletedRecurringOccurrences: Set<String> = emptySet(),
)

/** Valores em centavos de BRL. Nenhuma função depende de saldo ou cotação remotos. */
object Finance {
    const val MAX_AMOUNT = 9_000_000_000_000L
    fun validate(e: Entry) {
        require(e.bankAccountId.isEmpty()) { "Movimentações bancárias são atualizadas pela sincronização." }
        text(e.id); text(e.title); text(e.category)
        require(e.amount in 1..MAX_AMOUNT) { "Informe um valor positivo em centavos." }
        require(e.kind in setOf("income", "expense", "transfer")) { "Tipo de lançamento inválido." }
        LocalDate.parse(e.date)
        require(e.subscriptionPayment == null || e.id.startsWith("recurring:") && e.kind == "expense") {
            "Forma de pagamento exige uma despesa recorrente."
        }
        require(e.settledOn.isEmpty() || e.paid) { "Lançamento pendente não possui data de liquidação." }
        if (e.settledOn.isNotEmpty()) LocalDate.parse(e.settledOn)
        if (e.purchaseDate.isNotEmpty()) {
            require(e.kind == "expense" && e.cardId.isNotEmpty()) { "Data da compra exige uma despesa no cartão." }
            require(runCatching { LocalDate.parse(e.purchaseDate) }.isSuccess) { "Data da compra inválida." }
        }
        require(e.cardId.length <= 160 && e.purchaseId.length <= 160 && e.assetId.length <= 165) { "Identificador muito longo." }
        require(e.installmentCount in 0..360 && e.installment in 0..e.installmentCount) { "Parcelamento inválido." }
        require((e.installmentCount == 0) == (e.installment == 0)) { "Número da parcela inválido." }
        require(e.cardId.isEmpty() || e.kind != "income") { "Receitas devem entrar na conta." }
        require(e.kind != "transfer" || (e.cardId.isNotEmpty() xor e.assetId.isNotEmpty())) { "Transferência exige um cartão ou um destino patrimonial." }
        require(e.assetId.isEmpty() || (e.kind == "transfer" && (e.assetId.startsWith("goal:") || e.assetId.startsWith("investment:")))) { "Destino patrimonial inválido." }
        require(!e.transferIn || (e.kind == "transfer" && e.cardId.isEmpty())) { "Entrada por transferência inválida." }
        require(e.invoiceMonth.isEmpty() || (e.kind == "transfer" && e.cardId.isNotEmpty())) { "Competência de fatura inválida." }
        if (e.kind == "transfer" && e.cardId.isNotEmpty()) YearMonth.parse(e.invoiceMonth)
    }
    fun validate(c: Category) {
        text(c.id); text(c.name)
        require(AppearanceTone.isStoredValue(c.color)) { "Cor inválida." }
        require(c.position in 0..100_000) { "Posição inválida." }
        require(c.icon in CategoryStyles.icons) { "Ícone de categoria inválido." }
        require(c.group in CategoryStyles.groups) { "Grupo de categoria inválido." }
    }
    fun validate(c: Card) {
        text(c.id); text(c.name)
        require(c.limit in 0..MAX_AMOUNT) { "Limite inválido." }
        require(c.closingDay in 1..31 && c.dueDay in 1..31) { "Dia deve estar entre 1 e 31." }
        require(AppearanceTone.isStoredValue(c.color)) { "Cor do cartão inválida." }
    }
    fun validate(r: Recurring) {
        text(r.id); text(r.title); text(r.category)
        require(r.id.length <= 140) { "Identificador de recorrência muito longo." }
        require(r.amount in 1..MAX_AMOUNT && r.day in 1..31) { "Valor ou dia inválido." }
        require(r.kind in setOf("income", "expense")) { "Tipo de recorrência inválido." }
        require(!r.annual || r.subscription) { "A frequência anual está disponível para assinaturas." }
        require(r.payment == null || r.subscription) { "A forma de pagamento é exclusiva de assinaturas." }
        require(!r.subscription || r.kind == "expense") { "Assinatura deve ser uma despesa." }
        require(r.tag == null || r.tag.accepts(r.kind)) { "Etiqueta incompatível com o tipo de recorrência." }
        YearMonth.parse(r.startMonth)
    }
    fun validate(g: Goal) {
        text(g.id); text(g.name)
        require(g.target in 1..MAX_AMOUNT && g.saved in 0..MAX_AMOUNT) { "Valor do cofrinho inválido." }
        require(!g.archived || g.saved == 0L) { "Cofrinho excluído não pode ter saldo guardado." }
        GoalFundingPlan.parseDeadline(g.targetDate)
    }
    fun validate(i: Investment) {
        text(i.id); text(i.name)
        require(i.contributed in 0..MAX_AMOUNT && i.current in 0..MAX_AMOUNT) { "Valor de investimento inválido." }
    }
    private fun text(value: String) {
        require(value.isNotBlank() && value.length <= 160) { "Preencha o campo (até 160 caracteres)." }
    }

    /** Caixa realizado até a data: cartão só afeta caixa no pagamento da fatura. */
    fun balance(entries: List<Entry>, asOf: LocalDate = LocalDate.now()): Long = entries
        .filter { it.bankAccountId.isEmpty() && it.paid && !cashDate(it).isAfter(asOf) }
        .sumOf { when {
            it.kind == "income" -> it.amount
            it.kind == "expense" && it.cardId.isEmpty() -> -it.amount
            it.kind == "transfer" -> if (it.transferIn) it.amount else -it.amount
            else -> 0L
        } }

    data class Projection(
        val cashDate: LocalDate,
        val cash: Long,
        val incoming: List<Entry>,
        val outgoing: List<Entry>,
        val invoices: Map<Pair<String, YearMonth>, Long>,
    ) {
        val incomingTotal: Long get() = incoming.sumOf(Entry::amount)
        val outgoingTotal: Long get() = outgoing.sumOf(Entry::amount) + invoices.values.sum()
        val total: Long get() = cash + incomingTotal - outgoingTotal
    }

    fun projection(entries: List<Entry>, through: LocalDate, today: LocalDate = LocalDate.now()): Projection {
        val cutoff = minOf(today, through)
        val forecast = entries.filter { entry ->
            entry.bankAccountId.isEmpty() && when {
                entry.paid && !cashDate(entry).isAfter(through) ->
                    cashDate(entry).isAfter(cutoff) && (entry.kind != "expense" || entry.cardId.isEmpty())
                entry.cardId.isEmpty() -> !LocalDate.parse(entry.date).isAfter(through)
                else -> false
            }
        }
        val (incoming, outgoing) = forecast.partition { it.kind == "income" || it.kind == "transfer" && it.transferIn }
        return Projection(cutoff, balance(entries, cutoff), incoming, outgoing, outstandingBills(entries, through))
    }

    fun projected(entries: List<Entry>, through: LocalDate = YearMonth.now().atEndOfMonth()): Long =
        projection(entries, through).total

    /** Gastos por competência do lançamento/parcela; pagamentos de fatura são transferências. */
    fun spendingByCategory(entries: List<Entry>, month: YearMonth): Map<String, Long> =
        spendingEntries(entries, month).groupBy { it.category }.mapValues { (_, rows) -> rows.sumOf { it.amount } }
        .toList().sortedByDescending { it.second }.toMap()

    internal fun spendingEntries(entries: List<Entry>, month: YearMonth, category: String? = null): List<Entry> =
        entries.filter {
            it.kind == "expense" && (category == null || it.category == category) &&
                (it.bankAccountId.isEmpty() || it.bankStatus == "POSTED" && it.bankCurrency == "BRL" && it.bankManualEntryId.isEmpty()) &&
                YearMonth.from(LocalDate.parse(it.date)) == month
        }

    internal fun ofxInvoicePayments(entries: List<Entry>, amount: Long, today: LocalDate = LocalDate.now()): List<Entry> =
        if (amount <= 0) emptyList() else entries.filter { entry ->
            entry.id.startsWith("ofx:") && entry.kind == "expense" && entry.paid &&
                entry.cardId.isEmpty() && entry.amount == amount &&
                cashDate(entry) in today.minusDays(7)..today
        }

    fun billTotal(entries: List<Entry>, cardId: String, month: YearMonth): Long = entries
        .filter { it.cardId == cardId && it.kind == "expense" && YearMonth.from(LocalDate.parse(it.date)) == month }.sumOf { it.amount }

    fun billDue(entries: List<Entry>, cardId: String, month: YearMonth): Long {
        val payments = entries.filter { it.cardId == cardId && it.kind == "transfer" && it.paid && it.invoiceMonth == month.toString() }.sumOf { it.amount }
        return (billTotal(entries, cardId, month) - payments).coerceAtLeast(0)
    }

    private fun cashDate(entry: Entry): LocalDate = LocalDate.parse(entry.settledOn.ifEmpty { entry.date })

    internal fun hasInvoicePayment(entries: List<Entry>, entry: Entry): Boolean =
        entries.any { it.cardId == entry.cardId && it.kind == "transfer" && it.paid && it.invoiceMonth == entry.date.take(7) }

    internal data class CardInvoice(val purchases: List<Entry>, val due: Long, val paidOn: LocalDate?) {
        val total = purchases.sumOf { it.amount }
        val status = when {
            due > 0 -> InvoiceStatus.OPEN
            total > 0 && paidOn != null -> InvoiceStatus.PAID
            else -> null
        }
    }

    internal fun cardInvoices(
        entries: List<Entry>,
        month: YearMonth,
        outstanding: Map<Pair<String, YearMonth>, Long>,
    ): Map<String, CardInvoice> {
        val purchases = mutableMapOf<String, MutableList<Entry>>()
        val payments = mutableMapOf<String, LocalDate>()
        val invoiceMonth = month.toString()
        for (entry in entries) {
            if (entry.cardId.isEmpty() || entry.bankAccountId.isNotEmpty()) continue
            when {
                entry.kind == "expense" && YearMonth.from(LocalDate.parse(entry.date)) == month ->
                    purchases.getOrPut(entry.cardId) { mutableListOf() }.add(entry)
                entry.kind == "transfer" && entry.paid && entry.invoiceMonth == invoiceMonth -> {
                    val date = cashDate(entry)
                    payments[entry.cardId] = maxOf(date, payments[entry.cardId] ?: date)
                }
            }
        }
        return purchases.mapValues { (cardId, rows) ->
            val due = outstanding[cardId to month] ?: 0L
            CardInvoice(rows, due, payments[cardId].takeIf { due == 0L })
        }
    }

    /** Aggregate each invoice once, including payments made before the report horizon. */
    internal fun outstandingBills(entries: List<Entry>, through: LocalDate? = null): Map<Pair<String, YearMonth>, Long> {
        val balances = mutableMapOf<Pair<String, YearMonth>, Long>()
        for (entry in entries) {
            if (entry.cardId.isEmpty() || entry.bankAccountId.isNotEmpty()) continue
            val (month, amount) = when {
                entry.kind == "expense" -> {
                    val due = LocalDate.parse(entry.date)
                    if (through != null && due.isAfter(through)) continue
                    YearMonth.from(due) to entry.amount
                }
                entry.kind == "transfer" && entry.paid -> {
                    if (through != null && cashDate(entry).isAfter(through)) continue
                    YearMonth.parse(entry.invoiceMonth) to -entry.amount
                }
                else -> continue
            }
            val key = entry.cardId to month
            balances[key] = balances.getOrDefault(key, 0) + amount
        }
        return balances.filterValues { it > 0 }
    }

    fun cardOutstanding(entries: List<Entry>, cardId: String): Long = outstandingBills(entries.filter { it.cardId == cardId }).values.sum()

    /** Compras a partir do dia de fechamento entram no próximo ciclo. */
    fun invoiceDueDate(purchaseDate: LocalDate, card: Card): LocalDate {
        validate(card)
        var closingMonth = YearMonth.from(purchaseDate)
        val close = dayInMonth(closingMonth, card.closingDay)
        if (!purchaseDate.isBefore(close)) closingMonth = closingMonth.plusMonths(1)
        val dueMonth = if (card.dueDay <= card.closingDay) closingMonth.plusMonths(1) else closingMonth
        return dayInMonth(dueMonth, card.dueDay)
    }

    fun dayInMonth(month: YearMonth, day: Int): LocalDate {
        require(day in 1..31) { "Dia inválido." }
        return month.atDay(day.coerceAtMost(month.lengthOfMonth()))
    }

    fun splitInstallments(total: Long, count: Int): List<Long> {
        require(total in 1..MAX_AMOUNT && count in 1..360 && total >= count) { "Parcelas devem ter ao menos um centavo." }
        val base = total / count
        val remainder = total % count
        return List(count) { base + if (it < remainder) 1 else 0 }
    }

    fun installmentEntries(title: String, total: Long, count: Int, purchaseDate: LocalDate, card: Card, category: String): List<Entry> {
        val firstDue = invoiceDueDate(purchaseDate, card)
        val purchaseId = identifier()
        return splitInstallments(total, count).mapIndexed { index, amount ->
            val dueDate = dayInMonth(YearMonth.from(firstDue).plusMonths(index.toLong()), card.dueDay)
            Entry(
                title = title,
                amount = amount,
                kind = "expense",
                date = dueDate.toString(),
                category = category,
                cardId = card.id,
                purchaseId = purchaseId,
                installment = index + 1,
                installmentCount = count,
                purchaseDate = purchaseDate.toString(),
            ).also(::validate)
        }
    }

    /**
     * Move only purchases whose stored dates match the old closing-day rule.
     * Preserve an entire series if any affected invoice has a recorded payment.
     */
    internal fun closingDayCorrections(entries: List<Entry>, cards: List<Card>): List<Entry> {
        val cardsById = cards.associateBy(Card::id)
        val paidMonths = entries.asSequence()
            .filter { it.cardId.isNotEmpty() && it.kind == "transfer" && it.paid }
            .map { it.cardId to it.invoiceMonth }
            .toHashSet()
        return entries.asSequence()
            .filter { it.cardId.isNotEmpty() && it.kind == "expense" && it.purchaseId.isNotEmpty() }
            .groupBy { it.cardId to it.purchaseId }
            .values.flatMap { series ->
                val first = series.first()
                val card = cardsById[first.cardId] ?: return@flatMap emptyList()
                if (first.purchaseDate.isEmpty() || series.any {
                    it.paid || it.purchaseDate != first.purchaseDate ||
                        it.installmentCount != first.installmentCount || it.installment <= 0
                } || series.distinctBy(Entry::installment).size != series.size) return@flatMap emptyList()
                val purchase = LocalDate.parse(first.purchaseDate)
                if (purchase != dayInMonth(YearMonth.from(purchase), card.closingDay)) return@flatMap emptyList()
                try {
                    val firstCorrectDueMonth = YearMonth.from(invoiceDueDate(purchase, card))
                    series.map { entry ->
                        val next = firstCorrectDueMonth.plusMonths((entry.installment - 1).toLong())
                        val previous = next.minusMonths(1)
                        if (entry.date != dayInMonth(previous, card.dueDay).toString() ||
                            (card.id to previous.toString()) in paidMonths || (card.id to next.toString()) in paidMonths
                        ) return@flatMap emptyList()
                        entry.copy(date = dayInMonth(next, card.dueDay).toString())
                    }
                } catch (_: java.time.DateTimeException) {
                    emptyList()
                }
            }
    }

    internal fun pendingInstallments(
        entries: List<Entry>,
        outstanding: Map<Pair<String, YearMonth>, Long>,
    ): Map<String, Int> = buildMap {
        for (entry in entries) {
            if (entry.purchaseId.isEmpty() || entry.kind != "expense" || entry.cardId.isEmpty()) continue
            if ((entry.cardId to YearMonth.from(LocalDate.parse(entry.date))) !in outstanding) continue
            put(entry.purchaseId, getOrDefault(entry.purchaseId, 0) + 1)
        }
    }

    fun remainingInstallments(entries: List<Entry>, purchaseId: String): Int {
        val outstanding = outstandingBills(entries)
        return entries.count { entry -> entry.purchaseId == purchaseId && entry.kind == "expense" && entry.cardId.isNotEmpty() &&
            (entry.cardId to YearMonth.from(LocalDate.parse(entry.date))) in outstanding }
    }

    fun recurringEntry(rule: Recurring, month: YearMonth): Entry? {
        validate(rule)
        val start = YearMonth.parse(rule.startMonth)
        if (month < start || rule.annual && month.month != start.month) return null
        return Entry(id = "recurring:${rule.id}:$month", title = rule.title, amount = rule.amount, kind = rule.kind, date = dayInMonth(month, rule.day).toString(), category = rule.category, subscriptionPayment = rule.payment).also(::validate)
    }
}
