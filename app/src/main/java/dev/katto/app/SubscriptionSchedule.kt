package dev.katto.app

import java.time.LocalDate
import java.time.YearMonth

internal data class UpcomingSubscriptionCharge(
    val entry: Entry,
    val rule: Recurring,
    val payment: SubscriptionPayment?,
    val persisted: Boolean,
)

/** Reads a persisted occurrence when available; otherwise returns a read-only schedule estimate. */
internal fun upcomingSubscriptionCharges(
    snapshot: Snapshot,
    month: YearMonth,
    today: LocalDate,
): List<UpcomingSubscriptionCharge> {
    val linkedOccurrences = snapshot.entries.asSequence()
        .filter { it.bankAccountId.isNotEmpty() && it.bankManualEntryId.isNotEmpty() }
        .mapTo(HashSet()) { it.bankManualEntryId }
    val unavailable = snapshot.entries.mapTo(snapshot.deletedRecurringOccurrences.toHashSet(), Entry::id)
    val firstDate = maxOf(month.atDay(1), today)
    val firstMonth = YearMonth.from(firstDate)
    val pending = snapshot.entries.asSequence().filter {
        it.id.startsWith("recurring:") && it.kind == "expense" && it.bankAccountId.isEmpty() &&
            !it.paid && LocalDate.parse(it.date) >= firstDate &&
            it.id !in linkedOccurrences
    }.groupBy { it.id.substringBeforeLast(':') }
    return snapshot.recurring.asSequence().filter(Recurring::subscription).mapNotNull { rule ->
        val start = YearMonth.parse(rule.startMonth)
        val earliest = maxOf(start, firstMonth)
        var occurrenceMonth = earliest
        if (rule.annual) {
            occurrenceMonth = YearMonth.of(occurrenceMonth.year, start.month)
                .let { if (it < earliest) it.plusYears(1) else it }
        }
        val interval = if (rule.annual) 12L else 1L
        val stored = pending["recurring:${rule.id}"]?.minByOrNull(Entry::date)
        val upcoming = generateSequence(occurrenceMonth) { it.plusMonths(interval) }
            .mapNotNull { Finance.recurringEntry(rule, it) }
            .takeWhile { stored == null || it.date < stored.date }
            .firstOrNull { LocalDate.parse(it.date) >= firstDate && it.id !in unavailable && it.id !in linkedOccurrences }
        when {
            upcoming != null -> UpcomingSubscriptionCharge(upcoming, rule, rule.payment, persisted = false)
            stored != null -> UpcomingSubscriptionCharge(stored, rule, stored.subscriptionPayment ?: rule.payment, persisted = true)
            else -> null
        }
    }.sortedWith(compareBy<UpcomingSubscriptionCharge> { it.entry.date }.thenBy { it.rule.title.lowercase() })
        .toList()
}
