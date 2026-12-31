package io.github.akrishna87.sievr.data

import android.content.Context
import io.github.akrishna87.sievr.core.alerts.PriceAlert
import io.github.akrishna87.sievr.core.mf.MfHolding
import io.github.akrishna87.sievr.core.portfolio.Holding
import io.github.akrishna87.sievr.core.screen.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import io.github.akrishna87.sievr.core.mf.Sip
import io.github.akrishna87.sievr.core.mf.SipEntry
import io.github.akrishna87.sievr.core.mf.Sips
import io.github.akrishna87.sievr.core.portfolio.DayWorth
import io.github.akrishna87.sievr.core.portfolio.WorthHistory
import java.io.File
import java.util.UUID

@Serializable
data class Watchlist(
    val id: String,
    val name: String,
    val symbols: List<String> = emptyList(),
    /** Mutual funds watched, by AMFI scheme code. */
    val funds: List<Int> = emptyList(),
)

/** A family member whose stocks and funds are tracked separately. */
@Serializable
data class Member(val id: String, val name: String, val group: String = DEFAULT_GROUP)

/** A folder of members whose portfolios are added up together, e.g. "Family" (me and my wife) or "Parents". */
@Serializable
data class Group(
    val id: String,
    val name: String,
    val color: Long = GROUP_COLORS.first(),
    /** How strongly the folder's colour tints the Portfolio page: 0 off, 1 light, 2 strong. */
    val tint: Int = 1,
)

const val DEFAULT_GROUP = "family"

/** Folder colours to choose from (ARGB). */
val GROUP_COLORS: List<Long> = listOf(
    0xFF2E7D32, 0xFF1565C0, 0xFF6A1B9A, 0xFFC62828, 0xFFEF6C00, 0xFF00838F, 0xFFAD1457, 0xFF5D4037, 0xFF455A64, 0xFFF9A825,
)

/** The Portfolio view that shows everyone together. */
const val FAMILY = "all"

@Serializable
data class UserData(
    val screens: List<Screen> = emptyList(),
    val watchlists: List<Watchlist> = listOf(Watchlist("default", "Watchlist")),
    val holdings: List<Holding> = emptyList(),
    val mfHoldings: List<MfHolding> = emptyList(),
    /** Family members; holdings belong to one by id. Starts with just "Me". */
    val members: List<Member> = listOf(Member(io.github.akrishna87.sievr.core.portfolio.DEFAULT_OWNER, "Me")),
    /** The Portfolio view last chosen: a member's id, or FAMILY for everyone together. */
    val portfolioView: String = FAMILY,
    /** Folders of members; everyone starts in "Family". */
    val groups: List<Group> = listOf(Group(DEFAULT_GROUP, "Family")),
    /** The folder shown on the Portfolio screen. */
    val portfolioGroup: String = DEFAULT_GROUP,
    val priceAlerts: List<PriceAlert> = emptyList(),
    /** Last results of each screen with alerts on, to find what entered and left. */
    val screenMatches: Map<String, Set<String>> = emptyMap(),
    val recentSymbols: List<String> = emptyList(),
    val watchColumns: List<String> = listOf("price", "chg1d", "pe", "roe", "sievrScore"),
    /** "system", "light" or "dark". */
    val theme: String = "system",
    /** App skin: accent colour (ARGB) for the whole app, 0 for Sievr's teal; tint 0 off, 1 light, 2 strong. */
    val skinColor: Long = 0L,
    val skinTint: Int = 1,
    /** Text size multiplier: 0.9 small, 1.0 default, 1.15 large, 1.3 extra large. */
    val fontScale: Float = 1f,
    /** "system", "serif", "condensed", "mono" or "handwritten". */
    val fontFamily: String = "system",
    /** Notify when a watchlist stock moves this much in a day, %; 0 = off. */
    val watchMoveAlert: Double = 5.0,
    val dailyDigest: Boolean = true,
    /** Send a notification when a new version of the app is released. */
    val updateAlerts: Boolean = true,
    /** Ask for the phone's fingerprint or PIN to open the app. */
    val appLock: Boolean = false,
    /** Monthly investments, and the instalments added from them (newest first). */
    val sips: List<Sip> = emptyList(),
    val sipEntries: List<SipEntry> = emptyList(),
    /** Each person's total on each market day, for the history chart. */
    val worthHistory: List<DayWorth> = emptyList(),
    val acceptedDisclaimer: Boolean = false,
    /** Snapshot (generatedAt) that alerts were last evaluated for. */
    val alertsCheckedFor: String = "",
)

/** A backup file. [app] and [data] have no defaults, so some other JSON file can't pass as an empty backup. */
@Serializable
data class Backup(val app: String, val data: UserData, val version: Int = 1)

/** The user's own data, saved as one JSON file on the phone. Android backup, if on, saves an encrypted copy to the user's Google account. */
class UserStore(context: Context) {
    private val file = File(context.filesDir, "user.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()
    private val _data = MutableStateFlow(read())
    val data: StateFlow<UserData> = _data.asStateFlow()

    private fun read(): UserData {
        if (!file.exists()) return UserData()
        return runCatching { json.decodeFromString(UserData.serializer(), file.readText()) }.getOrElse {
            // The next change overwrites user.json, so keep a copy of what couldn't be read.
            runCatching { file.copyTo(File(file.parentFile, "user.json.bad"), overwrite = true) }
            UserData()
        }
    }

    fun update(change: (UserData) -> UserData) {
        _data.update(change)
        scope.launch {
            writeLock.withLock {
                // Read the data here, under the lock, so an older change can't be written after a newer one.
                val tmp = File(file.parentFile, "user.json.tmp")
                tmp.writeText(json.encodeToString(UserData.serializer(), _data.value))
                if (!tmp.renameTo(file)) { tmp.copyTo(file, true); tmp.delete() }
            }
        }
    }

    // ---- backup

    /** Everything the user has entered, as the text of a backup file. */
    fun backupText(): String = json.encodeToString(Backup.serializer(), Backup("sievr", data.value))

    /** The data in a backup file, or null if it isn't one. Nothing changes until [restore]. */
    fun readBackup(text: String): UserData? =
        runCatching { json.decodeFromString(Backup.serializer(), text) }.getOrNull()?.takeIf { it.app == "sievr" }?.data

    /** Replaces everything on this phone with a backup's data. */
    fun restore(backup: UserData) = update { backup.copy(acceptedDisclaimer = true, alertsCheckedFor = "") }

    // ---- screens

    fun saveScreen(screen: Screen) = update { d ->
        val exists = d.screens.any { it.id == screen.id }
        d.copy(screens = if (exists) d.screens.map { if (it.id == screen.id) screen else it } else d.screens + screen)
    }

    fun deleteScreen(id: String) = update { d ->
        d.copy(screens = d.screens.filterNot { it.id == id }, screenMatches = d.screenMatches - id)
    }

    fun setMatches(id: String, symbols: Set<String>) = update { it.copy(screenMatches = it.screenMatches + (id to symbols)) }

    // ---- watchlists

    /** Takes a stock off every watchlist. */
    fun unwatch(symbol: String) = update { d -> d.copy(watchlists = d.watchlists.map { it.copy(symbols = it.symbols - symbol) }) }

    fun toggleWatch(symbol: String, listId: String = data.value.watchlists.first().id) = update { d ->
        d.copy(watchlists = d.watchlists.map { w ->
            if (w.id != listId) w
            else if (symbol in w.symbols) w.copy(symbols = w.symbols - symbol)
            else w.copy(symbols = w.symbols + symbol)
        })
    }

    fun toggleWatchFund(code: Int, listId: String) = update { d ->
        d.copy(watchlists = d.watchlists.map { w ->
            if (w.id != listId) w else if (code in w.funds) w.copy(funds = w.funds - code) else w.copy(funds = w.funds + code)
        })
    }

    fun addWatchlist(name: String): String {
        val id = UUID.randomUUID().toString()
        update { it.copy(watchlists = it.watchlists + Watchlist(id, name)) }
        return id
    }

    fun renameWatchlist(id: String, name: String) = update { d -> d.copy(watchlists = d.watchlists.map { if (it.id == id) it.copy(name = name) else it }) }

    fun deleteWatchlist(id: String) = update { d ->
        val rest = d.watchlists.filterNot { it.id == id }
        d.copy(watchlists = rest.ifEmpty { listOf(Watchlist("default", "Watchlist")) })
    }

    fun addRecent(symbol: String) = update { d -> d.copy(recentSymbols = (listOf(symbol) + d.recentSymbols.filterNot { it == symbol }).take(12)) }

    // ---- portfolio

    fun setHolding(holding: Holding) = update { d ->
        d.copy(holdings = d.holdings.filterNot { it.symbol == holding.symbol && it.owner == holding.owner } + holding)
    }

    fun removeHolding(symbol: String, owner: String) = update { d ->
        d.copy(holdings = d.holdings.filterNot { it.symbol == symbol && it.owner == owner })
    }

    /** Imports into one member's portfolio; "replace" clears only that member's stocks. */
    fun importHoldings(holdings: List<Holding>, replace: Boolean, owner: String) = update { d ->
        // A fresh statement has no buy dates, so keep the ones typed in before.
        val incoming = holdings.map { h -> h.copy(owner = owner, since = h.since ?: d.holdings.firstOrNull { it.owner == owner && it.symbol == h.symbol }?.since) }
        val others = d.holdings.filterNot { it.owner == owner }
        val mine = if (replace) emptyList() else d.holdings.filter { h -> h.owner == owner && incoming.none { it.symbol == h.symbol } }
        d.copy(holdings = others + mine + incoming)
    }

    // ---- mutual funds

    fun setMfHolding(holding: MfHolding) = update { d ->
        d.copy(mfHoldings = d.mfHoldings.filterNot { it.code == holding.code && it.owner == holding.owner } + holding)
    }

    fun removeMfHolding(code: Int, owner: String) = update { d ->
        d.copy(mfHoldings = d.mfHoldings.filterNot { it.code == code && it.owner == owner },
            sips = d.sips.filterNot { it.code == code && it.owner == owner })
    }

    /** Imports into one member's funds; "replace" clears only that member's funds. */
    fun importMfHoldings(holdings: List<MfHolding>, replace: Boolean, owner: String) = update { d ->
        val incoming = holdings.map { h -> h.copy(owner = owner, since = h.since ?: d.mfHoldings.firstOrNull { it.owner == owner && it.code == h.code }?.since) }
        val others = d.mfHoldings.filterNot { it.owner == owner }
        val mine = if (replace) emptyList() else d.mfHoldings.filter { h -> h.owner == owner && incoming.none { it.code == h.code } }
        // A statement already holds the instalments made so far, so SIPs into these funds move on to their next date.
        val codes = incoming.map { it.code }.toSet()
        val today = java.time.LocalDate.now()
        val sips = d.sips.map { s ->
            if (s.owner != owner || s.code !in codes || s.next > today.toString()) s
            else s.copy(next = Sips.nextDate(s.day, today).toString())
        }
        d.copy(mfHoldings = others + mine + incoming, sips = sips)
    }

    // ---- SIPs and history

    fun addSip(sip: Sip) = update { it.copy(sips = it.sips + sip) }

    fun removeSip(id: String) = update { d -> d.copy(sips = d.sips.filterNot { it.id == id }) }

    fun sipReminded(id: String, date: String) = update { d -> d.copy(sips = d.sips.map { if (it.id == id) it.copy(reminded = date) else it }) }

    /** Adds an instalment to its holding and moves the SIP on. False if it was already done or the SIP is gone. */
    fun addSipInstalment(sip: Sip, entry: SipEntry, next: String): Boolean {
        var added = false
        update { d ->
            added = d.sips.any { it.id == sip.id && it.next == sip.next }
            if (!added) return@update d
            val old = d.mfHoldings.firstOrNull { it.code == sip.code && it.owner == sip.owner }
            val holding = old?.copy(units = old.units + entry.units, invested = old.invested + entry.amount)
                ?: MfHolding(sip.code, entry.units, entry.amount, sip.name, sip.owner, entry.date)
            d.copy(
                mfHoldings = d.mfHoldings.filterNot { it.code == sip.code && it.owner == sip.owner } + holding,
                sips = d.sips.map { if (it.id == sip.id) it.copy(next = next) else it },
                sipEntries = (listOf(entry) + d.sipEntries).take(60),
            )
        }
        return added
    }

    /** Takes an instalment back out, e.g. when the bank debit failed. */
    fun undoSipInstalment(id: String) = update { d ->
        val e = d.sipEntries.firstOrNull { it.id == id } ?: return@update d
        val holdings = d.mfHoldings.mapNotNull { h ->
            if (h.code != e.code || h.owner != e.owner) h
            else h.copy(units = h.units - e.units, invested = (h.invested - e.amount).coerceAtLeast(0.0)).takeIf { it.units > 0.0005 }
        }
        d.copy(mfHoldings = holdings, sipEntries = d.sipEntries.filterNot { it.id == id })
    }

    fun recordWorth(today: List<DayWorth>) {
        val updated = WorthHistory.upsert(data.value.worthHistory, today)
        if (updated != data.value.worthHistory) update { it.copy(worthHistory = WorthHistory.upsert(it.worthHistory, today)) }
    }

    // ---- family members

    fun addMember(name: String, group: String = DEFAULT_GROUP): String {
        val id = UUID.randomUUID().toString()
        update { it.copy(members = it.members + Member(id, name, group), portfolioView = id, portfolioGroup = group) }
        return id
    }

    /** Moves a member (and their holdings with them) to another folder. */
    fun moveMember(id: String, group: String) = update { d ->
        d.copy(members = d.members.map { if (it.id == id) it.copy(group = group) else it }, portfolioGroup = group, portfolioView = FAMILY)
    }

    /** A new folder with its first member, e.g. "Parents" with "Appa". */
    fun addGroup(name: String, color: Long, firstMember: String, tint: Int = 1) {
        val gid = UUID.randomUUID().toString()
        val mid = UUID.randomUUID().toString()
        update { d ->
            d.copy(groups = groupsOf(d) + Group(gid, name, color, tint), members = d.members + Member(mid, firstMember, gid),
                portfolioGroup = gid, portfolioView = mid)
        }
    }

    fun editGroup(id: String, name: String, color: Long, tint: Int) = update { d ->
        d.copy(groups = groupsOf(d).map { if (it.id == id) it.copy(name = name, color = color, tint = tint) else it })
    }

    /** Removes a folder with its members and their holdings; the last folder can't be removed. */
    fun removeGroup(id: String) = update { d ->
        val groups = groupsOf(d)
        if (groups.size <= 1) return@update d
        val gone = d.members.filter { groupOf(it, groups) == id }.map { it.id }.toSet()
        d.copy(
            groups = groups.filterNot { it.id == id },
            members = d.members.filterNot { it.id in gone },
            holdings = d.holdings.filterNot { it.owner in gone },
            mfHoldings = d.mfHoldings.filterNot { it.owner in gone },
            sips = d.sips.filterNot { it.owner in gone },
            sipEntries = d.sipEntries.filterNot { it.owner in gone },
            portfolioGroup = groups.first { it.id != id }.id,
            portfolioView = FAMILY,
        )
    }

    fun setPortfolioGroup(id: String) = update { it.copy(portfolioGroup = id, portfolioView = FAMILY) }

    fun renameMember(id: String, name: String) = update { d -> d.copy(members = d.members.map { if (it.id == id) it.copy(name = name) else it }) }

    /** Removes a member and their holdings; the last member can't be removed. */
    fun removeMember(id: String) = update { d ->
        val groups = groupsOf(d)
        val group = d.members.firstOrNull { it.id == id }?.let { groupOf(it, groups) }
        if (d.members.count { groupOf(it, groups) == group } <= 1) d
        else d.copy(
            members = d.members.filterNot { it.id == id },
            holdings = d.holdings.filterNot { it.owner == id },
            mfHoldings = d.mfHoldings.filterNot { it.owner == id },
            sips = d.sips.filterNot { it.owner == id },
            sipEntries = d.sipEntries.filterNot { it.owner == id },
            portfolioView = FAMILY,
        )
    }

    fun setPortfolioView(view: String) = update { it.copy(portfolioView = view) }

    // ---- alerts

    fun addAlert(alert: PriceAlert) = update { it.copy(priceAlerts = it.priceAlerts + alert) }
    fun removeAlert(id: String) = update { d -> d.copy(priceAlerts = d.priceAlerts.filterNot { it.id == id }) }
    fun setAlertActive(id: String, active: Boolean) = update { d ->
        d.copy(priceAlerts = d.priceAlerts.map { if (it.id == id) it.copy(active = active) else it })
    }

    companion object {
        /** The folders, never empty. */
        fun groupsOf(d: UserData): List<Group> = d.groups.ifEmpty { listOf(Group(DEFAULT_GROUP, "Family")) }

        /** A member's folder, or the first folder if theirs no longer exists. */
        fun groupOf(m: Member, groups: List<Group>): String = m.group.takeIf { g -> groups.any { it.id == g } } ?: groups.first().id
    }
}
