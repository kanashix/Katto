package dev.katto.app

import java.time.DateTimeException
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class DuplicatePair(val bank: BankTransactionKey, val manualId: String)

data class DuplicateReview(val pair: DuplicatePair, val bank: Entry, val manual: Entry, val automatic: Boolean)

object BankLedgerIntegration {
    private fun matchDate(entry: Entry): LocalDate {
        val originalDate = entry.purchaseDate.takeIf { entry.cardId.isNotEmpty() && it.isNotEmpty() }
            ?: entry.bankInstallment?.purchaseDate
        return LocalDate.parse(originalDate ?: entry.settledOn.ifEmpty { entry.date })
    }

    fun canLink(bank: Entry, manual: Entry, rules: Map<String, Recurring> = emptyMap()): Boolean {
        when (manual.subscriptionPayment ?: ruleFor(manual, rules)?.payment) {
            SubscriptionPayment.CARD -> if (!bank.bankIsCard) return false
            SubscriptionPayment.PIX -> if (bank.bankIsCard) return false
            null -> Unit
        }
        if (bank.bankAccountId.isEmpty() || bank.bankCurrency != "BRL" || bank.bankStatus !in setOf("POSTED", "PENDING") ||
            bank.bankStatus == "PENDING" && manual.paid ||
            bank.kind !in setOf("income", "expense") || manual.bankAccountId.isNotEmpty() ||
            manual.assetId.isNotEmpty() || bank.kind != manual.kind || bank.amount != manual.amount
        ) return false
        if (manual.cardId.isNotEmpty()) {
            if (!bank.bankIsCard) return false
            val installment = bank.bankInstallment
            if (manual.installmentCount > 1 || installment != null) {
                return installment?.number != null && installment.total == manual.installmentCount &&
                    installment.number == manual.installment && installment.purchaseDate != null &&
                    installment.purchaseDate == manual.purchaseDate
            }
        }
        return abs(ChronoUnit.DAYS.between(matchDate(bank), matchDate(manual))) <= 3
    }

    private fun ruleFor(entry: Entry, rules: Map<String, Recurring>): Recurring? =
        if (entry.id.startsWith("recurring:")) rules[entry.id.removePrefix("recurring:").substringBeforeLast(':')]
        else null

    private val genericNames = setOf("pix", "ted", "debito", "credito", "transferencia", "pagamento", "compra")

    private fun canAutoLink(bank: Entry, manual: Entry, rule: Recurring?): Boolean {
        if (manual.id.startsWith("ofx:")) return false
        if (bank.bankIsCard && manual.cardId.isEmpty() &&
            (bank.bankInstallment != null || (manual.subscriptionPayment ?: rule?.payment) != SubscriptionPayment.CARD)
        ) return false
        val name = movementName(bank.title)
        if (name.length >= 4 && name !in genericNames && name == movementName(manual.title)) return true
        val manualTag = rule?.tag ?: RecurringTag.detect(manual.kind, manual.title)
        if (manualTag != null && manualTag == bank.recurringTag && (rule != null || manualTag == RecurringTag.SALARY)) return true
        if (rule?.subscription != true) return false
        val service = subscriptionFor(manual.title, manual.category, manual.kind, knownSubscription = true)
        return service != null && service.id == subscriptionFor(bank.title, bank.category, bank.kind, knownSubscription = true)?.id
    }

    private data class MatchKey(val kind: String, val amount: Long, val date: LocalDate)
    private fun matchKey(entry: Entry, date: LocalDate = matchDate(entry)) = MatchKey(entry.kind, entry.amount, date)

    fun combine(
        manual: Snapshot,
        bank: BankSnapshot,
        overrides: Map<BankTransactionKey, String>,
        links: Map<BankTransactionKey, String>,
        dismissed: Set<DuplicatePair> = emptySet(),
    ): Snapshot {
        val categories = (manual.categories + BankLedger.categories).distinctBy { it.id }
        val manualById = manual.entries.associateBy { it.id }
        val rules = manual.recurring.associateBy { it.id }
        val used = HashSet<String>()
        val assigned = HashMap<String, Entry>()
        val projected = BankLedger.project(bank, categories, overrides)
        projected.forEach { bankEntry ->
            val linked = BankLedger.transactionKey(bankEntry)?.let(links::get)?.let(manualById::get)
            if (linked != null && canLink(bankEntry, linked, rules) && used.add(linked.id)) assigned[bankEntry.id] = linked
        }
        val reserved = links.values.toSet()
        val eligible = manual.entries.filter { it.id !in reserved && it.kind in setOf("income", "expense") }.groupBy { matchKey(it) }
        val pairs = projected.asSequence().filter { it.id !in assigned }.mapNotNull { entry ->
            val key = BankLedger.transactionKey(entry) ?: return@mapNotNull null
            val date = matchDate(entry)
            val dates = (-3L..3L).mapNotNull { shift ->
                try { date.plusDays(shift) } catch (_: DateTimeException) { null }
            }
            val candidates = dates.flatMap { eligible[matchKey(entry, it)].orEmpty() }
                .filter { canLink(entry, it, rules) && DuplicatePair(key, it.id) !in dismissed }
            if (candidates.isEmpty()) null else Triple(entry, key, candidates)
        }.toList()
        val automaticCandidates = pairs.filter { it.second !in overrides }.associate { (entry, _, candidates) ->
            entry.id to candidates.filter { canAutoLink(entry, it, ruleFor(it, rules)) }
        }
        val occurrences = automaticCandidates.values.asSequence().flatten().groupingBy { it.id }.eachCount()
        val automatic = HashSet<String>()
        automaticCandidates.forEach { (id, options) ->
            options.singleOrNull()?.takeIf { occurrences[it.id] == 1 }?.let {
                assigned[id] = it
                automatic.add(id)
                used.add(it.id)
            }
        }
        val reviews = pairs.flatMap { (entry, key, candidates) ->
            if (entry.id in automatic) {
                val match = assigned.getValue(entry.id)
                listOf(DuplicateReview(DuplicatePair(key, match.id), entry, match, automatic = true))
            } else {
                candidates.filter { it.id !in used }.map {
                    DuplicateReview(DuplicatePair(key, it.id), entry, it, automatic = false)
                }
            }
        }.sortedWith(compareBy<DuplicateReview> { it.automatic }.thenByDescending { it.bank.date }
            .thenBy { it.bank.id }.thenBy { it.manual.id })
        val matchedManual = HashMap<String, Entry>()
        val imported = projected.map { entry ->
            val linked = assigned[entry.id] ?: return@map entry
            matchedManual[linked.id] = if (linked.paid || entry.bankIsCard || entry.bankStatus != "POSTED") linked
            else linked.copy(paid = true, settledOn = entry.date)
            entry.copy(
                bankManualEntryId = linked.id,
                category = if (entry.recurringTag == RecurringTag.SALARY && linked.category == "income") entry.category else linked.category,
                bankNeedsReview = false,
                recurringTag = entry.recurringTag ?: ruleFor(linked, rules)?.tag,
            )
        }
        return manual.copy(
            entries = (manual.entries.map { matchedManual[it.id] ?: it } + imported)
                .sortedWith(compareByDescending<Entry> { it.date }.thenBy { it.id }),
            categories = categories,
            bankBalance = bank.accounts.filter { it.type == "BANK" && it.currency == "BRL" }
                .takeIf { it.isNotEmpty() }?.sumOf { it.balanceMinor },
            duplicateReviews = reviews,
        )
    }

    fun visibleEntries(entries: List<Entry>): List<Entry> {
        val linked = entries.mapNotNullTo(HashSet()) { it.bankManualEntryId.ifEmpty { null } }
        return entries.filter { it.id !in linked }
    }

    fun agendaEntries(entries: List<Entry>): List<Entry> {
        val postedDates = entries.filter { it.bankManualEntryId.isNotEmpty() && it.bankStatus == "POSTED" }
            .associate { it.bankManualEntryId to it.date }
        return entries.filterNot { it.cardId.isEmpty() && it.paid && postedDates[it.id] == it.date }
    }

    fun detectedSalaries(entries: List<Entry>, month: YearMonth): List<Entry> =
        entries.filter { it.bankStatus == "POSTED" && it.kind == "income" && it.recurringTag == RecurringTag.SALARY &&
            it.bankManualEntryId.isEmpty() && YearMonth.from(LocalDate.parse(it.date)) == month }
}
