package io.github.akrishna87.sievr.core.mf

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.floor
import kotlinx.serialization.Serializable

/** A monthly investment into one fund. [next] is the first instalment not yet added, "yyyy-MM-dd". */
@Serializable
data class Sip(
    val id: String,
    val code: Int,
    val name: String,
    val owner: String,
    val amount: Double,
    /** Day of the month, 1–31; shorter months use their last day. */
    val day: Int,
    val next: String,
    /** The instalment date a reminder has been sent for. */
    val reminded: String = "",
)

/** An instalment that was added to a holding, kept so it can be undone. */
@Serializable
data class SipEntry(
    val id: String,
    val sipId: String,
    val code: Int,
    val name: String,
    val owner: String,
    /** The date of the NAV it was bought at. */
    val date: String,
    val units: Double,
    val amount: Double,
    val nav: Double,
)

object Sips {
    /** Stamp duty on buying fund units. */
    private const val STAMP_DUTY = 0.00005

    /** The first instalment date strictly after [after]. */
    fun nextDate(day: Int, after: LocalDate): LocalDate {
        fun inMonth(m: YearMonth) = m.atDay(day.coerceIn(1, m.lengthOfMonth()))
        val this_ = inMonth(YearMonth.from(after))
        return if (this_.isAfter(after)) this_ else inMonth(YearMonth.from(after).plusMonths(1))
    }

    /** Units bought for [amount] at [nav], to 3 decimals as fund statements do. */
    fun units(amount: Double, nav: Double): Double = floor(amount * (1 - STAMP_DUTY) / nav * 1000) / 1000

    data class Bought(val date: LocalDate, val nav: Double, val units: Double, val nextAfter: LocalDate)

    /**
     * The instalment due on [sip]'s next date, priced at the first NAV on or after it. Null while that date is
     * in the future or its NAV isn't published yet.
     */
    fun due(sip: Sip, history: NavHistory, today: LocalDate): Bought? {
        val date = runCatching { LocalDate.parse(sip.next) }.getOrNull() ?: return null
        if (date.isAfter(today) || sip.amount <= 0 || history.dates.isEmpty()) return null
        val found = history.dates.binarySearch(date)
        val i = if (found >= 0) found else -found - 1
        if (i >= history.dates.size || history.dates[i].isAfter(today)) return null
        // A gap of weeks means the history doesn't cover this date (a new or wound-up fund): don't guess a price.
        if (history.dates[i].isAfter(date.plusDays(10))) return null
        val nav = history.navs[i]
        return Bought(history.dates[i], nav, units(sip.amount, nav), nextDate(sip.day, date))
    }
}
