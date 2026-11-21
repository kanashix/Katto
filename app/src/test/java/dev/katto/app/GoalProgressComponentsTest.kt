package dev.katto.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class GoalProgressComponentsTest {
    private val today=LocalDate.of(2026,11,20)
    @Test fun progressIsBoundedAndKeepsOverfundingVisibleInAmounts() {
        assertEquals(0f,goalProgress(Goal(name="Reserva",target=1000,saved=0)),0.001f)
        assertEquals(.5f,goalProgress(Goal(name="Reserva",target=1000,saved=500)),0.001f)
        assertEquals(1f,goalProgress(Goal(name="Reserva",target=1000,saved=1500)),0.001f)
    }
    @Test fun percentageNeverClaimsCompletionBeforeLastCent() {
        assertEquals(99,goalProgressPercent(Goal(name="Meta",target=1000,saved=999)))
        assertEquals(100,goalProgressPercent(Goal(name="Meta",target=1000,saved=1000)))
        assertEquals(100,goalProgressPercent(Goal(name="Meta",target=1000,saved=1500)))
        assertEquals(99,goalProgressPercent(Goal(name="Meta",target=Finance.MAX_AMOUNT,saved=Finance.MAX_AMOUNT-1)))
    }
    @Test fun statesDescribeThePlanWithoutPretendingToTransferMoney() {
        assertTrue(goalPlanDescription(Goal(name="Reserva",target=1000),today).contains("Sem prazo"))
        assertTrue(goalPlanDescription(Goal(name="Meta",target=1000,saved=1000,targetDate="2027-01-31"),today).contains("alcançado"))
        assertTrue(goalPlanDescription(Goal(name="Meta",target=1000,targetDate="2026-11-19"),today).contains("encerrado"))
        val active=goalPlanDescription(Goal(name="Meta",target=1001,targetDate="2027-01-31"),today)
        assertTrue(active.contains("3 meses"))
        assertTrue(active.contains(money(334)))
    }
}
