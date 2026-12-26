package io.github.akrishna87.sievr.core.portfolio

import java.time.LocalDate
import kotlin.math.roundToLong

/** Dividends and distributions for what you hold, projected from the last year's. */
object Payouts {

    /** One holding, with its past payouts as [epochDay, ₹ per share]. */
    data class Held(val symbol: String, val name: String, val quantity: Double, val past: List<List<Double>>)

    data class Item(
        /** The ex-date; for [upcoming] items, last year's date moved a year on. */
        val date: LocalDate,
        val symbol: String,
        val name: String,
        val perUnit: Double,
        val amount: Double,
    )

    private fun items(held: List<Held>, after: LocalDate, until: LocalDate): List<Item> = held.flatMap { h ->
        h.past.mapNotNull { p ->
            if (p.size < 2 || p[1] <= 0 || h.quantity <= 0) return@mapNotNull null
            val date = LocalDate.ofEpochDay(p[0].roundToLong())
            if (date.isAfter(after) && !date.isAfter(until)) Item(date, h.symbol, h.name, p[1], p[1] * h.quantity) else null
        }
    }

    /** The last 12 months' payouts on today's quantities, newest first. */
    fun lastYear(held: List<Held>, today: LocalDate): List<Item> =
        items(held, today.minusYears(1), today).sortedByDescending { it.date }

    /** Those same payouts a year later: what to expect if nothing changes. */
    fun upcoming(held: List<Held>, today: LocalDate): List<Item> =
        lastYear(held, today).map { it.copy(date = it.date.plusYears(1)) }.sortedBy { it.date }
}
