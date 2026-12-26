package io.github.akrishna87.sievr.core.portfolio

import io.github.akrishna87.sievr.core.mf.MfHolding
import io.github.akrishna87.sievr.core.mf.MfScheme
import io.github.akrishna87.sievr.core.mf.MutualFunds
import io.github.akrishna87.sievr.core.model.Market

/** Everything invested, added up by kind. */
object NetWorth {

    data class Part(val label: String, val value: Double, val invested: Double, val dayChange: Double) {
        val gain: Double get() = value - invested
        val gainPercent: Double? get() = if (invested > 0) (value / invested - 1) * 100 else null
        val dayPercent: Double? get() = if (value - dayChange > 0) dayChange / (value - dayChange) * 100 else null
    }

    fun total(parts: List<Part>) = Part("Total", parts.sumOf { it.value }, parts.sumOf { it.invested }, parts.sumOf { it.dayChange })

    /** Shares, ETFs, REITs & InvITs and mutual funds; kinds with nothing in them are left out. */
    fun parts(holdings: List<Holding>, funds: List<MfHolding>, market: Market, schemes: Map<Int, MfScheme>): List<Part> {
        val positions = PortfolioAnalyzer.analyze(holdings, market).positions
        fun part(label: String, list: List<PortfolioAnalyzer.Position>) =
            if (list.isEmpty()) null else Part(label, list.sumOf { it.value }, list.sumOf { it.cost }, list.sumOf { it.dayChange })
        val trusts = positions.filter { it.stock?.isTrust == true }
        val etfs = positions.filter { it.stock?.isEtf == true }
        val shares = positions.filter { it.stock?.isTrust != true && it.stock?.isEtf != true }
        val mf = if (funds.isEmpty()) null else MutualFunds.analyze(funds, schemes)
            .let { Part("Mutual funds", it.value, it.invested, it.dayChange) }
        return listOfNotNull(part("Shares", shares), part("ETFs", etfs), part("REITs & InvITs", trusts), mf)
    }
}
