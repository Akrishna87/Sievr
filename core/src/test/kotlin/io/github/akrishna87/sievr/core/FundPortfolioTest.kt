package io.github.akrishna87.sievr.core

import io.github.akrishna87.sievr.core.mf.FundPortfolio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FundPortfolioTest {
    @Test fun schemePathIsCheckedBeforeUse() {
        assertEquals("latest/ppfas/x.json", FundPortfolio.schemePath("""{"scheme":{"path":"latest/ppfas/x.json"}}"""))
        assertNull(FundPortfolio.schemePath("""{"scheme":{"path":"latest/../../x.json"}}"""))
        assertNull(FundPortfolio.schemePath("""{"scheme":{"path":"https://elsewhere/x.json"}}"""))
    }

    @Test fun readsSplitSectorsAndHoldings() {
        val p = FundPortfolio.parse(
            """{"month":"2026-11","assets":{"equityIndia":77.8,"cash":2.7,"debt":0},"marketCap":{"large":69.9},
            "holdings":[{"name":"B","industry":"Banks","asset":"Equity","weight":6},
            {"name":"A","industry":"Banks","asset":"Equity","weight":8.5},
            {"name":"Treasury bill","asset":"Money Market","weight":3},
            {"name":"Abroad","industry":"Software ##","asset":"Foreign Equity","weight":2}]}""",
        )!!
        assertEquals(listOf("Indian shares", "Cash"), p.assets.map { it.first })
        assertEquals("A", p.holdings.first().name)
        assertEquals("Banks" to 14.5, p.sectors.first())
        assertEquals("Software", p.sectors.last().first)
        assertTrue(!p.lookThrough)
    }

    @Test fun fundOfFundsUsesWhatTheFundsHold() {
        val p = FundPortfolio.parse(
            """{"month":"2026-11","assets":{"fundUnits":99},"lookThrough":{"assets":{"gold":98.5}},
            "holdings":[{"name":"Gold ETF","asset":"Fund Units","weight":99}]}""",
        )!!
        assertTrue(p.lookThrough)
        assertEquals(listOf("Gold" to 98.5), p.assets)
    }

    @Test fun nonsenseIsNull() {
        assertNull(FundPortfolio.parse("<html>"))
        assertNull(FundPortfolio.parse("""{"month":"2026-11"}"""))
    }
}
