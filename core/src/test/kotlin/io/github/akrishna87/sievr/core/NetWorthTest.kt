package io.github.akrishna87.sievr.core

import io.github.akrishna87.sievr.core.metrics.Enricher
import io.github.akrishna87.sievr.core.mf.MfHolding
import io.github.akrishna87.sievr.core.mf.MfScheme
import io.github.akrishna87.sievr.core.portfolio.Holding
import io.github.akrishna87.sievr.core.portfolio.NetWorth
import kotlin.test.Test
import kotlin.test.assertEquals

class NetWorthTest {
    private val market = Enricher.enrich(TestData.snapshot())

    @Test fun addsSharesAndFunds() {
        val schemes = mapOf(1 to MfScheme(1, "F", nav = 20.0, date = "2026-12-24", prevNav = 19.0))
        val symbol = market.stocks.first().symbol
        val price = market[symbol]!!["price"]!!
        val parts = NetWorth.parts(listOf(Holding(symbol, 2.0, 100.0)), listOf(MfHolding(1, 10.0, 150.0)), market, schemes)
        assertEquals(listOf("Shares", "Mutual funds"), parts.map { it.label })
        val total = NetWorth.total(parts)
        assertEquals(2 * price + 200.0, total.value, 1e-6)
        assertEquals(350.0, total.invested, 1e-6)
        assertEquals(10.0, parts.last().dayChange, 1e-9)
    }

    @Test fun nothingHeldIsEmpty() {
        assertEquals(emptyList(), NetWorth.parts(emptyList(), emptyList(), market, emptyMap()))
        assertEquals(0.0, NetWorth.total(emptyList()).value)
    }
}
