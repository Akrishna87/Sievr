package io.github.akrishna87.sievr.core.mf

import io.github.akrishna87.sievr.core.model.SnapshotIO
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.pow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Facts about one scheme from Kuvera's public data (served by mf.captnemo.in). Anything may be missing. */
data class FundDetails(
    /** Assets under management, ₹ crore. */
    val aumCrore: Double?,
    val expenseRatio: Double?,
    val expenseDate: String?,
    val manager: String?,
    /** Star rating out of 5. */
    val rating: Int?,
    val risk: String?,
    val volatility: Double?,
    /** Share of the portfolio replaced in a year, %. */
    val turnover: Double?,
    val minSip: Double?,
    val minLumpSum: Double?,
    val startDate: String?,
    val lockInYears: Double?,
    val objective: String?,
    /** The fund house's own page with factsheets and the full list of holdings. */
    val documentsUrl: String?,
    val peers: List<Peer>,
) {
    data class Peer(val name: String, val year1: Double?, val year3: Double?, val expenseRatio: Double?)

    companion object {
        /** Null when the source doesn't know the scheme. */
        fun parse(json: String): FundDetails? {
            val root: JsonElement = runCatching { SnapshotIO.json.parseToJsonElement(json) }.getOrNull() ?: return null
            val o = (if (root is JsonArray) root.firstOrNull() else root) as? JsonObject ?: return null
            if (o.text("name") == null) return null
            return FundDetails(
                aumCrore = o.number("aum")?.takeIf { it > 0 }?.let { it / 10 },   // the source counts in ₹ million
                expenseRatio = o.number("expense_ratio"),
                expenseDate = o.text("expense_ratio_date"),
                manager = o.text("fund_manager"),
                rating = o.number("fund_rating")?.toInt()?.takeIf { it in 1..5 },
                risk = o.text("crisil_rating"),
                volatility = o.number("volatility"),
                turnover = o.number("portfolio_turnover")?.let { it * 100 },
                minSip = o.number("sip_min"),
                minLumpSum = o.number("lump_min"),
                startDate = o.text("start_date"),
                lockInYears = o.number("lock_in_period")?.takeIf { it > 0 },
                objective = o.text("investment_objective"),
                documentsUrl = o.text("detail_info")?.takeIf { it.startsWith("https://") },
                peers = (o["comparison"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { p ->
                    Peer(p.text("short_name") ?: p.text("name") ?: return@mapNotNull null,
                        p.number("1y")?.takeIf { it != 0.0 }, p.number("3y")?.takeIf { it != 0.0 }, p.number("expense_ratio"))
                },
            )
        }

        private fun JsonObject.text(key: String): String? =
            (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim()?.takeIf { it.isNotEmpty() }

        private fun JsonObject.number(key: String): Double? = text(key)?.toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}

/** A scheme's past NAVs (AMFI's figures, served by api.mfapi.in), oldest first. */
data class NavHistory(val dates: List<LocalDate>, val navs: List<Double>) {

    /** Return over the last [months]: simple up to a year, per year beyond it. Null if the fund is younger. */
    fun returnOver(months: Int): Double? {
        val last = navs.lastOrNull() ?: return null
        val from = dates.last().minusMonths(months.toLong())
        if (dates.first().isAfter(from)) return null
        val start = navs[startIndex(months)]
        val growth = last / start
        return ((if (months > 12) growth.pow(12.0 / months) else growth) - 1) * 100
    }

    /** Index of the last NAV on or before [months] ago (0 when the history is shorter). */
    fun startIndex(months: Int): Int {
        val from = dates.lastOrNull()?.minusMonths(months.toLong()) ?: return 0
        val i = dates.binarySearch(from)
        return (if (i >= 0) i else -i - 2).coerceAtLeast(0)
    }

    /** Return against the risk taken: [sharpe] and the yearly swing ([deviation], %) it's based on. */
    data class Risk(val sharpe: Double, val deviation: Double)

    /**
     * From [months] month-on-month returns: the average above the risk-free rate, divided by how much the
     * returns vary, put on a yearly scale. Null if the fund is younger or its NAV never moves.
     */
    fun risk(months: Int = 36, riskFree: Double = RISK_FREE): Risk? {
        val end = dates.lastOrNull() ?: return null
        if (dates.first().isAfter(end.minusMonths(months.toLong()))) return null
        val monthEnds = (months downTo 0).map { navs[startIndex(it)] }
        return riskOf(monthEnds.zipWithNext { a, b -> b / a - 1 }, riskFree)
    }

    companion object {
        /** Sharpe ratio and yearly swing of a run of monthly returns (0.01 = 1%). */
        fun riskOf(returns: List<Double>, riskFree: Double = RISK_FREE): Risk? {
            if (returns.size < 2) return null
            val mean = returns.average()
            val sd = kotlin.math.sqrt(returns.sumOf { (it - mean) * (it - mean) } / (returns.size - 1))
            if (!sd.isFinite() || sd <= 1e-9) return null
            val yearly = kotlin.math.sqrt(12.0)
            return Risk((mean - riskFree / 100 / 12) / sd * yearly, sd * yearly * 100)
        }

        /** The 91-day Treasury bill yield, % a year (December 2026). */
        const val RISK_FREE = 6.1

        private val DMY = DateTimeFormatter.ofPattern("dd-MM-yyyy")

        fun parse(json: String): NavHistory {
            val root = runCatching { SnapshotIO.json.parseToJsonElement(json) as? JsonObject }.getOrNull()
            val points = (root?.get("data") as? JsonArray).orEmpty().mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                val date = runCatching { LocalDate.parse((o["date"] as JsonPrimitive).content, DMY) }.getOrNull() ?: return@mapNotNull null
                val nav = (o["nav"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                date to nav
            }.sortedBy { it.first }
            return NavHistory(points.map { it.first }, points.map { it.second })
        }
    }
}
