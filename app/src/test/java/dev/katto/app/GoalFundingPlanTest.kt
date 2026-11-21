package dev.katto.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class GoalFundingPlanTest {
    private val today = LocalDate.of(2027, 12, 31)
    private val original = Goal("trip", "Viagem", target = 1000, saved = 99)

    @Test fun dividesRemainingCentsAcrossInclusiveMonthsAndRoundsUp() {
        val result = GoalFundingPlan.calculate(original.copy(targetDate = "2028-02-29"), today)
        assertEquals(GoalPlan(901, 3, 301, GoalPlanStatus.ACTIVE), result)
    }

    @Test fun sameDayIsActiveAndRequiresOneContribution() {
        assertEquals(GoalPlan(901, 1, 901, GoalPlanStatus.ACTIVE), GoalFundingPlan.calculate(original.copy(targetDate = "2027-12-31"), today))
    }

    @Test fun olderDeadlineInSameMonthIsOverdue() {
        assertEquals(GoalPlan(901, 0, null, GoalPlanStatus.OVERDUE), GoalFundingPlan.calculate(original.copy(targetDate = "2027-12-30"), today))
    }

    @Test fun noDeadlineShowsRemainingWithoutMonthlyAmount() {
        assertEquals(GoalPlan(901, 0, null, GoalPlanStatus.NO_DEADLINE), GoalFundingPlan.calculate(original, today))
    }

    @Test fun completedGoalWithPastDeadlineOrAboveTargetHasNothingLeftToSave() {
        for (saved in listOf(1000L, 2000L)) {
            assertEquals(GoalPlan(0, 0, 0, GoalPlanStatus.COMPLETED), GoalFundingPlan.calculate(original.copy(saved = saved, targetDate = "2027-07-01"), today))
        }
    }

    @Test fun acceptsMaxAmountAndVeryDistantDeadlineWithoutOverflow() {
        val result = GoalFundingPlan.calculate(original.copy(target = Finance.MAX_AMOUNT, saved = 0, targetDate = "9999-12-31"), today)
        assertEquals(95_665, result.months)
        assertEquals(Finance.MAX_AMOUNT, result.remaining)
        assertEquals(94_078_295L, result.monthly)
    }

    @Test fun rejectsInvalidCalendarDatesAndNonIsoInput() {
        for (invalid in listOf("2027-02-29", "2027-1-02", " 2028-01-02", "0000-01-01", "2028-13-01")) {
            assertThrows(IllegalArgumentException::class.java) { Finance.validate(original.copy(targetDate = invalid)) }
        }
    }
}
