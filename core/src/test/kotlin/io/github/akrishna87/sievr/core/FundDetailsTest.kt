package io.github.akrishna87.sievr.core

import io.github.akrishna87.sievr.core.mf.FundDetails
import io.github.akrishna87.sievr.core.mf.NavHistory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FundDetailsTest {
    @Test fun readsTheSourceShape() {
        val d = FundDetails.parse(
            """[{"name":"X Flexi Cap","aum":1615620,"expense_ratio":"0.68","fund_rating":5,"portfolio_turnover":"0.4238",
            "lock_in_period":0,"volatility":11.86,"detail_info":"https://example.com/docs","fund_manager":"A; B",
            "comparison":[{"name":"Peer Growth","short_name":"Peer","1y":18.8,"3y":17.1,"5y":0.0}]}]""",
        )!!
        assertEquals(161562.0, d.aumCrore!!, 1e-6)
        assertEquals(0.68, d.expenseRatio)
        assertEquals(42.38, d.turnover!!, 1e-6)
        assertNull(d.lockInYears)
        assertEquals("Peer", d.peers.single().name)
    }

    @Test fun unknownSchemeIsNull() {
        assertNull(FundDetails.parse("[]"))
        assertNull(FundDetails.parse(""))
        assertNull(FundDetails.parse("<html>"))
    }

    @Test fun returnsFromNavHistory() {
        val h = NavHistory.parse(
            """{"meta":{},"data":[{"date":"24-12-2026","nav":"121.0"},{"date":"24-12-2025","nav":"110.0"},
            {"date":"24-12-2024","nav":"100.0"},{"date":"bad","nav":"1"}]}""",
        )
        assertEquals(3, h.navs.size)
        assertEquals(10.0, h.returnOver(12)!!, 1e-9)
        assertEquals(10.0, h.returnOver(24)!!, 1e-9)   // 21% over two years is 10% a year
        assertNull(h.returnOver(36))
        assertEquals(1, h.startIndex(12))
    }

    @Test fun sharpeFromMonthlyReturns() {
        // Alternating +3% and -1% months: mean 1%, sample deviation 2.0284% for 36 returns.
        val start = java.time.LocalDate.parse("2023-01-15")
        val navs = mutableListOf(100.0)
        repeat(36) { navs += navs.last() * if (it % 2 == 0) 1.03 else 0.99 }
        val h = NavHistory(List(37) { start.plusMonths(it.toLong()) }, navs)
        val r = h.risk(36, riskFree = 6.0)!!
        assertEquals(7.0273, r.deviation, 0.001)
        assertEquals((0.01 - 0.005) / 0.020284 * kotlin.math.sqrt(12.0), r.sharpe, 0.001)
        assertNull(h.risk(60))
        assertNull(NavHistory(h.dates, List(37) { 10.0 }).risk(36))
    }
}
