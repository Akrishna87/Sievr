package io.github.akrishna87.sievr.core

import io.github.akrishna87.sievr.core.portfolio.PortfolioRisk
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PortfolioRiskTest {
    private fun series(up: Double, down: Double) = mutableListOf(100.0).also { l -> repeat(36) { l += l.last() * if (it % 2 == 0) up else down } }

    @Test fun holdingsThatMoveOppositeCancelOut() {
        val r = PortfolioRisk.of(listOf(
            PortfolioRisk.Holding("A", 100.0, series(1.03, 0.99)),
            PortfolioRisk.Holding("B", 100.0, series(1.01, 1.02)),
            PortfolioRisk.Holding("New", 50.0, null),
        ), riskFree = 6.0)!!
        // Monthly returns alternate 2% and 0.5%.
        assertEquals(80.0, r.covered, 1e-9)
        assertEquals(listOf("New"), r.leftOut)
        assertEquals(0.76064 * kotlin.math.sqrt(12.0), r.risk.deviation / 1.0, 0.001)
    }

    @Test fun nothingWithHistoryIsNull() {
        assertNull(PortfolioRisk.of(listOf(PortfolioRisk.Holding("New", 50.0, null))))
    }

    @Test fun monthEndsUseTheLastPriceOnOrBefore() {
        val start = LocalDate.parse("2026-01-10")
        val dates = listOf(start, start.plusMonths(1).plusDays(3), start.plusMonths(2))
        val p = PortfolioRisk.monthEnds(dates, listOf(1.0, 2.0, 3.0), start.plusMonths(2), months = 2)
        assertEquals(listOf(1.0, 1.0, 3.0), p)
        assertNull(PortfolioRisk.monthEnds(dates, listOf(1.0, 2.0, 3.0), start.plusMonths(2), months = 3))
    }
}
