package io.github.akrishna87.sievr.core.portfolio

import java.time.LocalDate

/**
 * A rough "if I sold everything today" for one person, using the FY 2026-27 rates for listed shares and equity
 * funds: 20% on gains held 12 months or less, 12.5% on longer ones above ₹1.25 lakh a year, plus 4% cess.
 * Anything taxed differently is left out of the tax figure.
 */
object CapitalGains {
    const val EXEMPTION = 125_000.0
    private const val SHORT_RATE = 0.20
    private const val LONG_RATE = 0.125
    private const val CESS = 1.04

    enum class Term { SHORT, LONG, UNKNOWN }

    /** Part of a holding bought on one date. [equity] says whether the rates above apply to it. */
    data class Lot(val name: String, val cost: Double, val value: Double, val since: LocalDate?, val equity: Boolean) {
        val gain: Double get() = value - cost
        fun term(today: LocalDate): Term = when {
            since == null -> Term.UNKNOWN
            since.isBefore(today.minusMonths(12)) -> Term.LONG
            else -> Term.SHORT
        }
    }

    data class Estimate(
        val shortGain: Double,
        val longGain: Double,
        /** Long-term gains left after the yearly exemption. */
        val taxableLong: Double,
        val tax: Double,
        /** Gains on equity with no purchase date: in none of the figures above. */
        val undatedGain: Double,
        /** Gains on things taxed under other rules. */
        val otherGain: Double,
    )

    fun estimate(lots: List<Lot>, today: LocalDate): Estimate {
        val equity = lots.filter { it.equity }
        fun sum(t: Term) = equity.filter { it.term(today) == t }.sumOf { it.gain }
        val short = sum(Term.SHORT)
        val long = sum(Term.LONG)
        // A short-term loss can be set against long-term gains; a long-term loss can't be set against short-term ones.
        val netLong = if (short < 0) long + short else long
        val taxableShort = maxOf(0.0, short)
        val taxableLong = maxOf(0.0, netLong - EXEMPTION)
        val tax = (taxableShort * SHORT_RATE + taxableLong * LONG_RATE) * CESS
        return Estimate(short, long, taxableLong, tax, sum(Term.UNKNOWN), lots.filterNot { it.equity }.sumOf { it.gain })
    }

    /** Whether a fund is taxed like shares. When it isn't clear (gold, debt, overseas, mixed), it says no. */
    fun equityFund(assetClass: String, category: String, name: String): Boolean {
        val text = "$category $name".lowercase()
        if (listOf("arbitrage", "aggressive hybrid", "equity savings").any { it in text }) return true
        if (assetClass != "Equity") return false
        return listOf("fof", "fund of fund", "overseas", "global", "international", "nasdaq", "s&p 500", "hang seng",
            "emerging", "world", "china", "japan", "us equity", "u.s.").none { it in text }
    }
}
