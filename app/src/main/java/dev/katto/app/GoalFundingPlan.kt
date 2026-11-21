package dev.katto.app

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/** Suggested contributions in cents, without interest or fees. */
data class GoalPlan(val remaining: Long, val months: Int, val monthly: Long?, val status: GoalPlanStatus)

enum class GoalPlanStatus { NO_DEADLINE, ACTIVE, COMPLETED, OVERDUE }

object GoalFundingPlan {
    private val isoDate = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")

    internal fun parseDeadline(value: String): LocalDate? {
        if (value.isEmpty()) return null
        require(isoDate.matches(value)) { "Informe o prazo no formato AAAA-MM-DD." }
        val date = try {
            LocalDate.parse(value)
        } catch (_: DateTimeParseException) {
            throw IllegalArgumentException("Informe uma data válida para o prazo.")
        }
        require(date.year in 1..9999) { "Informe um ano entre 0001 e 9999." }
        return date
    }

    fun calculate(goal: Goal, today: LocalDate = LocalDate.now()): GoalPlan {
        require(goal.target in 1..Finance.MAX_AMOUNT && goal.saved in 0..Finance.MAX_AMOUNT) { "Valor do cofrinho inválido." }
        val deadline = parseDeadline(goal.targetDate)
        val remaining = (goal.target - goal.saved).coerceAtLeast(0L)
        if (remaining == 0L) return GoalPlan(0, 0, 0, GoalPlanStatus.COMPLETED)
        if (deadline == null) return GoalPlan(remaining, 0, null, GoalPlanStatus.NO_DEADLINE)
        if (deadline < today) return GoalPlan(remaining, 0, null, GoalPlanStatus.OVERDUE)

        // One contribution in the current month and one in each remaining month up to the deadline.
        val months = Math.toIntExact(ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(deadline)) + 1)
        val monthly = remaining / months + if (remaining % months == 0L) 0 else 1
        return GoalPlan(remaining, months, monthly, GoalPlanStatus.ACTIVE)
    }
}
