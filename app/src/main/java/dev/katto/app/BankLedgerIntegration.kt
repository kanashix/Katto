package dev.katto.app

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Reconciliation is explicit: equal amounts alone never hide a movement. */
object BankLedgerIntegration {
    fun canLink(bank: Entry, manual: Entry): Boolean = bank.bankAccountId.isNotEmpty() && bank.bankCurrency == "BRL" && bank.bankStatus == "POSTED" &&
        bank.kind in setOf("income","expense") && manual.bankAccountId.isEmpty() && manual.paid && manual.cardId.isEmpty() && manual.assetId.isEmpty() &&
        bank.kind == manual.kind && bank.amount == manual.amount && kotlin.math.abs(ChronoUnit.DAYS.between(LocalDate.parse(bank.date),LocalDate.parse(manual.settledOn.ifEmpty { manual.date }))) <= 3

    fun combine(manual: Snapshot, bank: BankSnapshot, overrides: Map<BankTransactionKey,String>, links: Map<BankTransactionKey,String>): Snapshot {
        val categories = (manual.categories + BankLedger.categories).distinctBy { it.id }
        val manualById = manual.entries.associateBy { it.id }
        val used = HashSet<String>()
        val projected = BankLedger.project(bank,categories,overrides).map { entry ->
            val linked = BankLedger.transactionKey(entry)?.let(links::get)?.let(manualById::get)
            if(linked != null && canLink(entry,linked) && used.add(linked.id)) entry.copy(bankManualEntryId=linked.id,category=linked.category,bankNeedsReview=false) else entry
        }
        return manual.copy(entries=(manual.entries+projected).sortedWith(compareByDescending<Entry> { it.date }.thenBy { it.id }),categories=categories,
            bankBalance=bank.accounts.filter { it.type == "BANK" && it.currency == "BRL" }.takeIf { it.isNotEmpty() }?.sumOf { it.balanceMinor },bankSyncedAt=bank.syncedAt)
    }
}
