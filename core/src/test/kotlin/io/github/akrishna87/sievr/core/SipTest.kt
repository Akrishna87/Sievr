package io.github.akrishna87.sievr.core

import io.github.akrishna87.sievr.core.mf.NavHistory
import io.github.akrishna87.sievr.core.mf.Sip
import io.github.akrishna87.sievr.core.mf.Sips
import io.github.akrishna87.sievr.core.portfolio.DayWorth
import io.github.akrishna87.sievr.core.portfolio.WorthHistory
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SipTest {
    private fun d(s: String) = LocalDate.parse(s)
    private val history = NavHistory(listOf(d("2026-12-31"), d("2027-01-04"), d("2027-01-05")), listOf(10.0, 20.0, 25.0))
    private val sip = Sip("1", 7, "F", "me", 10_000.0, 2, "2027-01-02")

    @Test fun nextDateStaysInTheMonth() {
        assertEquals(d("2027-01-05"), Sips.nextDate(5, d("2027-01-01")))
        assertEquals(d("2027-02-05"), Sips.nextDate(5, d("2027-01-05")))
        assertEquals(d("2027-02-28"), Sips.nextDate(31, d("2027-01-31")))
        assertEquals(d("2027-03-31"), Sips.nextDate(31, d("2027-02-28")))
    }

    @Test fun buysAtTheFirstNavOnOrAfterTheDate() {
        val b = Sips.due(sip, history, d("2027-01-06"))!!
        assertEquals(d("2027-01-04"), b.date)
        assertEquals(499.975, b.units, 1e-9)   // 10,000 less stamp duty, at 20
        assertEquals(d("2027-02-02"), b.nextAfter)
    }

    @Test fun waitsForTheDateAndItsNav() {
        assertNull(Sips.due(sip, history, d("2027-01-01")))
        assertNull(Sips.due(sip, history, d("2027-01-03")))   // due, but Monday's NAV isn't out
        assertNull(Sips.due(sip.copy(next = "2026-11-02"), history, d("2027-01-06")))   // long gap: no guessing
    }

    @Test fun historyCarriesAMissingPersonForward() {
        var h = WorthHistory.upsert(emptyList(), listOf(DayWorth("2027-01-04", "me", 100.0, 90.0), DayWorth("2027-01-04", "w", 50.0, 50.0)))
        h = WorthHistory.upsert(h, listOf(DayWorth("2027-01-05", "me", 110.0, 90.0)))
        h = WorthHistory.upsert(h, listOf(DayWorth("2027-01-05", "me", 120.0, 90.0)))   // same day again replaces
        val s = WorthHistory.series(h, setOf("me", "w"))
        assertEquals(listOf(150.0, 170.0), s.map { it.value })
        assertEquals(140.0, s.last().invested)
    }
}
