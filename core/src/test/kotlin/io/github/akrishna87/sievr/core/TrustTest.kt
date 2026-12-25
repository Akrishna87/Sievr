package io.github.akrishna87.sievr.core

import io.github.akrishna87.sievr.core.metrics.Enricher
import io.github.akrishna87.sievr.core.portfolio.Holding
import io.github.akrishna87.sievr.core.portfolio.PortfolioAnalyzer
import io.github.akrishna87.sievr.core.portfolio.ShareStatement
import io.github.akrishna87.sievr.core.screen.Screen
import io.github.akrishna87.sievr.core.screen.ScreenEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrustTest {
    private val market = Enricher.enrich(TestData.snapshot().let { s ->
        val reit = s.stocks.first().copy(symbol = "EMBASSY", name = "Embassy Office Parks REIT", isin = "INE041025011",
            type = "REIT", sector = "REIT", industry = "REIT", f = emptyMap(), fin = emptyList())
        s.copy(stocks = listOf(reit) + s.stocks)
    })

    @Test fun screensLeaveOutTrusts() {
        assertTrue(market["EMBASSY"]!!.isTrust)
        assertFalse(ScreenEngine.run(Screen("all", "All"), market.stocks).any { it.isTrust })
    }

    @Test fun statementImportsTrustUnits() {
        val r = ShareStatement.parse(
            """
            CDSL Holding Statement
            ISIN Code Company Name Current Bal Free Bal Lock-in Bal Pledged Bal Rate Value
            INE041025011 EMBASSY OFFICE PARKS REIT 30 30 0 0 400.00 12000.00
            """.trimIndent(), market,
        )
        assertEquals(30.0, r.holdings.single { it.symbol == "EMBASSY" }.quantity, 1e-9)
    }

    @Test fun trustsAreNotCountedAsAMarketCapSize() {
        val report = PortfolioAnalyzer.analyze(listOf(Holding("EMBASSY", 10.0, 100.0)), market)
        assertTrue(report.capMix.isEmpty())
    }
}
