package io.github.akrishna87.sievr.core

import io.github.akrishna87.sievr.core.mf.Exposure
import io.github.akrishna87.sievr.core.mf.FundPortfolio
import kotlin.test.Test
import kotlin.test.assertEquals

class ExposureTest {
    private fun item(isin: String, weight: Double, asset: String = "Equity", hedged: Boolean = false) =
        FundPortfolio.Item("Co $isin", null, asset, weight, isin, hedged)

    private fun fund(name: String, value: Double, vararg items: FundPortfolio.Item) =
        Exposure.Fund(name, value, FundPortfolio("2026-11", emptyList(), emptyList(), emptyList(), items.toList(), false))

    private val a = fund("A", 1000.0, item("X", 10.0), item("Y", 5.0), item("BOND", 20.0, "Debt"), item("H", 8.0, hedged = true))
    private val b = fund("B", 2000.0, item("X", 4.0), item("Z", 6.0), item("H", 3.0))

    @Test fun addsDirectAndThroughFunds() {
        val c = Exposure.companies(listOf(Exposure.Direct("X", "X Ltd", 500.0)), listOf(a, b))
        val x = c.first()
        assertEquals("Co X", x.name)
        assertEquals(500.0, x.direct)
        assertEquals(180.0, x.viaFunds, 1e-9)   // 10% of 1000 + 4% of 2000
        assertEquals(2, x.funds)
        assertEquals(setOf("Co X", "Co Y", "Co Z", "Co H"), c.map { it.name }.toSet())   // the bond isn't a company stake
        assertEquals(60.0, c.single { it.name == "Co H" }.viaFunds, 1e-9)   // only B's unhedged position
    }

    @Test fun overlapTakesTheSmallerWeight() {
        val o = Exposure.overlaps(listOf(a, b)).single()
        assertEquals(4.0, o.percent, 1e-9)
        assertEquals(1, o.common)
    }
}
