package io.github.akrishna87.sievr.core.portfolio

import kotlinx.serialization.Serializable

/** One person's total on one market day. */
@Serializable
data class DayWorth(val date: String, val owner: String, val value: Double, val invested: Double)

object WorthHistory {
    data class Point(val date: String, val value: Double, val invested: Double)

    /** About six years of market days. */
    private const val MAX_DAYS = 1500

    /** [history] with [today]'s totals put in (replacing any already there for that day and person). */
    fun upsert(history: List<DayWorth>, today: List<DayWorth>): List<DayWorth> {
        val keys = today.map { it.date to it.owner }.toSet()
        val all = history.filterNot { (it.date to it.owner) in keys } + today
        val keep = all.map { it.date }.distinct().sorted().takeLast(MAX_DAYS).toSet()
        return all.filter { it.date in keep }.sortedBy { it.date }
    }

    /**
     * The combined totals of [owners], one point per recorded day. Someone not recorded on a day counts with
     * their latest earlier figure, so a missing entry doesn't look like a crash.
     */
    fun series(history: List<DayWorth>, owners: Set<String>): List<Point> {
        val latest = HashMap<String, DayWorth>()
        return history.filter { it.owner in owners }.groupBy { it.date }.toSortedMap().map { (date, rows) ->
            rows.forEach { latest[it.owner] = it }
            Point(date, latest.values.sumOf { it.value }, latest.values.sumOf { it.invested })
        }
    }
}
