package io.github.akrishna87.sievr.core

import io.github.akrishna87.sievr.core.portfolio.CapitalGains
import io.github.akrishna87.sievr.core.portfolio.Payouts
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TaxPayoutTest {
    private val today = LocalDate.parse("2026-12-26")
    private fun lot(gain: Double, since: String?, equity: Boolean = true) =
        CapitalGains.Lot("x", 100_000.0, 100_000.0 + gain, since?.let { LocalDate.parse(it) }, equity)

    @Test fun splitsByTermAndAppliesTheExemption() {
        val e = CapitalGains.estimate(listOf(lot(10_000.0, "2026-06-01"), lot(225_000.0, "2024-01-01"), lot(5_000.0, null),
            lot(7_000.0, "2024-01-01", equity = false)), today)
        assertEquals(10_000.0, e.shortGain)
        assertEquals(100_000.0, e.taxableLong)
        assertEquals((10_000 * 0.20 + 100_000 * 0.125) * 1.04, e.tax, 1e-6)
        assertEquals(5_000.0, e.undatedGain)
        assertEquals(7_000.0, e.otherGain)
    }

    @Test fun exactlyTwelveMonthsIsStillShort() {
        assertEquals(CapitalGains.Term.SHORT, lot(1.0, "2025-12-26").term(today))
        assertEquals(CapitalGains.Term.LONG, lot(1.0, "2025-12-25").term(today))
    }

    @Test fun aShortLossReducesLongGains() {
        val e = CapitalGains.estimate(listOf(lot(-50_000.0, "2026-06-01"), lot(200_000.0, "2024-01-01")), today)
        assertEquals(25_000.0, e.taxableLong)
    }

    @Test fun onlyClearEquityFundsAreTaxedAsEquity() {
        assertTrue(CapitalGains.equityFund("Equity", "Equity Scheme - Flexi Cap Fund", "Parag Parikh Flexi Cap"))
        assertTrue(CapitalGains.equityFund("Hybrid", "Hybrid Scheme - Arbitrage Fund", "X Arbitrage"))
        assertFalse(CapitalGains.equityFund("Equity", "Other Scheme - FoF Overseas", "X Nasdaq 100 FoF"))
        assertFalse(CapitalGains.equityFund("Gold & silver", "Other Scheme - Gold", "X Gold"))
    }

    @Test fun projectsLastYearsPayouts() {
        fun day(s: String) = LocalDate.parse(s).toEpochDay().toDouble()
        val held = listOf(Payouts.Held("A", "A Ltd", 10.0, listOf(listOf(day("2025-03-01"), 4.0), listOf(day("2026-03-01"), 5.0), listOf(day("2026-09-01"), 3.0))))
        assertEquals(80.0, Payouts.lastYear(held, today).sumOf { it.amount })
        assertEquals(listOf(LocalDate.parse("2027-03-01"), LocalDate.parse("2027-09-01")), Payouts.upcoming(held, today).map { it.date })
    }
}
