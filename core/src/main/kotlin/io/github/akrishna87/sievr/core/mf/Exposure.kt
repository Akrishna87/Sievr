package io.github.akrishna87.sievr.core.mf

import kotlin.math.min

/** How much of the same companies your funds hold, and what you really own of each once funds are opened up. */
object Exposure {

    /** A company's shares held directly, worth [value]. */
    data class Direct(val isin: String, val name: String, val value: Double)

    /** One of your funds: what your units are worth, and what the fund holds. */
    data class Fund(val name: String, val value: Double, val portfolio: FundPortfolio)

    data class Company(val name: String, val direct: Double, val viaFunds: Double, val funds: Int) {
        val total: Double get() = direct + viaFunds
    }

    data class Pair(val first: String, val second: String, /** % of the two funds that's the same. */ val percent: Double, val common: Int)

    /** A fund's company shares, % of the fund by ISIN. Hedged (arbitrage) positions aren't a real stake, so they're left out. */
    private fun shares(p: FundPortfolio): Map<String, kotlin.Pair<String, Double>> =
        p.holdings.filter { !it.hedged && it.isin != null && it.asset?.contains("Equity") == true && it.weight > 0 }
            .groupBy { it.isin!! }
            .mapValues { (_, rows) -> rows.first().name to rows.sumOf { it.weight } }

    /** Every company you have money in, largest first. */
    fun companies(direct: List<Direct>, funds: List<Fund>): List<Company> {
        val names = HashMap<String, String>()
        val own = HashMap<String, Double>()
        val through = HashMap<String, Double>()
        val count = HashMap<String, Int>()
        for (f in funds) for ((isin, held) in shares(f.portfolio)) {
            names.putIfAbsent(isin, held.first)
            through.merge(isin, f.value * held.second / 100, Double::plus)
            count.merge(isin, 1, Int::plus)
        }
        for (d in direct) {
            names.putIfAbsent(d.isin, d.name)
            own.merge(d.isin, d.value, Double::plus)
        }
        return names.map { (isin, name) -> Company(name, own[isin] ?: 0.0, through[isin] ?: 0.0, count[isin] ?: 0) }
            .filter { it.total > 0 }
            .sortedByDescending { it.total }
    }

    /**
     * Overlap of every two funds: for each company both hold, the smaller of the two weights, added up.
     * 0% = nothing in common, 100% = the same portfolio.
     */
    fun overlaps(funds: List<Fund>): List<Pair> {
        val held = funds.map { it.name to shares(it.portfolio) }.filter { it.second.isNotEmpty() }
        val out = mutableListOf<Pair>()
        for (i in held.indices) for (j in i + 1 until held.size) {
            val (a, sa) = held[i]
            val (b, sb) = held[j]
            val common = sa.keys intersect sb.keys
            out += Pair(a, b, common.sumOf { min(sa.getValue(it).second, sb.getValue(it).second) }.coerceAtMost(100.0), common.size)
        }
        return out.sortedByDescending { it.percent }
    }
}
