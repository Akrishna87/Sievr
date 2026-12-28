package io.github.akrishna87.sievr.core.portfolio

import io.github.akrishna87.sievr.core.mf.NavHistory
import java.time.LocalDate

/**
 * The Sharpe ratio of a whole portfolio: how today's mix of holdings would have moved month by month. Holdings
 * without enough history are left out, and [Result.covered] says how much of the value that leaves.
 */
object PortfolioRisk {

    /** One holding worth [value] now; [prices] are its month-end prices, oldest first, or null if too new. */
    data class Holding(val name: String, val value: Double, val prices: List<Double>?)

    data class Result(
        val risk: NavHistory.Risk,
        /** % of the portfolio's value the figure is based on. */
        val covered: Double,
        val leftOut: List<String>,
    )

    /** The price on or before each of the [months] + 1 month-ends up to [end]; null if the series starts later. */
    fun monthEnds(dates: List<LocalDate>, prices: List<Double?>, end: LocalDate, months: Int = 36): List<Double>? {
        val known = dates.indices.mapNotNull { i -> prices.getOrNull(i)?.takeIf { it > 0 }?.let { dates[i] to it } }
        if (known.isEmpty() || known.first().first.isAfter(end.minusMonths(months.toLong()))) return null
        val days = known.map { it.first }
        return (months downTo 0).map { back ->
            val i = days.binarySearch(end.minusMonths(back.toLong()))
            known[(if (i >= 0) i else -i - 2).coerceAtLeast(0)].second
        }
    }

    fun of(holdings: List<Holding>, riskFree: Double = NavHistory.RISK_FREE): Result? {
        val total = holdings.sumOf { it.value }
        val used = holdings.filter { it.prices != null && it.value > 0 }
        val base = used.sumOf { it.value }
        if (total <= 0 || base <= 0) return null
        val months = used.minOf { it.prices!!.size } - 1
        val returns = (0 until months).map { m ->
            used.sumOf { h -> h.value / base * (h.prices!![m + 1] / h.prices[m] - 1) }
        }
        val risk = NavHistory.riskOf(returns, riskFree) ?: return null
        return Result(risk, base / total * 100, holdings.filter { it.prices == null }.map { it.name })
    }
}
