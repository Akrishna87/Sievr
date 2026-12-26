package io.github.akrishna87.sievr.work

import io.github.akrishna87.sievr.SievrApp
import io.github.akrishna87.sievr.core.mf.SipEntry
import io.github.akrishna87.sievr.core.mf.Sips
import io.github.akrishna87.sievr.core.portfolio.DayWorth
import io.github.akrishna87.sievr.core.portfolio.NetWorth
import io.github.akrishna87.sievr.data.FundInfo
import io.github.akrishna87.sievr.ui.components.Fmt
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The things that happen by themselves: SIP instalments, their reminders, and the daily net worth figure. */
object DailyRecorder {
    private val mutex = Mutex()

    /** Runs off the screen's thread: it can be called as the app opens. */
    suspend fun run(app: SievrApp) = withContext(Dispatchers.Default) {
        mutex.withLock {
            applySips(app)
            remindSips(app)
            recordWorth(app)
        }
    }

    private suspend fun applySips(app: SievrApp) {
        val today = LocalDate.now()
        for (id in app.user.data.value.sips.map { it.id }) {
            try {
                // Several months can be waiting if the app hasn't run for a while.
                for (turn in 0 until 24) {
                    val sip = app.user.data.value.sips.firstOrNull { it.id == id } ?: break
                    if (sip.next > today.toString()) break
                    val bought = Sips.due(sip, FundInfo.history(sip.code, fresh = turn == 0), today) ?: break
                    val entry = SipEntry(UUID.randomUUID().toString(), sip.id, sip.code, sip.name, sip.owner,
                        bought.date.toString(), bought.units, sip.amount, bought.nav)
                    if (!app.user.addSipInstalment(sip, entry, bought.nextAfter.toString())) break
                    Notifier.show(app, Notifier.SIPS, "sip-${sip.id}", "SIP added: ${Fmt.price(sip.amount)}",
                        "${Fmt.units(bought.units)} units of ${sip.name} at ${Fmt.nav(bought.nav)}. Undo it under SIPs if it didn't go through.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline or the NAV source is down: try again next time.
            }
        }
    }

    /** A note the day before (or on the day) so there's money in the account. */
    private fun remindSips(app: SievrApp) {
        val today = LocalDate.now()
        val soon = setOf(today.toString(), today.plusDays(1).toString())
        for (sip in app.user.data.value.sips) {
            if (sip.next !in soon || sip.reminded == sip.next || !Notifier.canNotify(app)) continue
            Notifier.show(app, Notifier.SIPS, "sip-due-${sip.id}",
                "SIP ${if (sip.next == today.toString()) "due today" else "due tomorrow"}: ${Fmt.price(sip.amount)}", sip.name)
            app.user.sipReminded(sip.id, sip.next)
        }
    }

    /** Each person's total for the latest market day. */
    private suspend fun recordWorth(app: SievrApp) {
        val market = app.market.market ?: return
        val data = app.user.data.value
        if (data.mfHoldings.isNotEmpty()) app.mf.start()
        val schemes = app.mf.state.value.byCode
        val date = market.snapshot.asOf
        val recorded = data.worthHistory.map { it.owner }.toSet()
        val today = data.members.mapNotNull { m ->
            val holdings = data.holdings.filter { it.owner == m.id }
            val funds = data.mfHoldings.filter { it.owner == m.id }
            // Without NAVs the funds would count at cost: skip rather than record a wrong figure.
            if (funds.isNotEmpty() && schemes.isEmpty()) return@mapNotNull null
            val total = NetWorth.total(NetWorth.parts(holdings, funds, market, schemes))
            // Nothing held and nothing ever recorded: nothing to chart.
            if (holdings.isEmpty() && funds.isEmpty() && m.id !in recorded) null
            else DayWorth(date, m.id, total.value, total.invested)
        }
        if (today.isNotEmpty()) app.user.recordWorth(today)
    }
}
