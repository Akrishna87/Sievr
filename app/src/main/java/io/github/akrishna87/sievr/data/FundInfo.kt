package io.github.akrishna87.sievr.data

import io.github.akrishna87.sievr.core.mf.FundDetails
import io.github.akrishna87.sievr.core.mf.FundPortfolio
import io.github.akrishna87.sievr.core.mf.MfScheme
import io.github.akrishna87.sievr.core.mf.NavHistory
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Details and NAV history for one fund, fetched when its page is opened and kept while the app runs. */
object FundInfo {
    private val details = ConcurrentHashMap<Int, FundDetails>()
    private val histories = ConcurrentHashMap<Int, NavHistory>()

    /** Null when the source has nothing for this fund. Throws if it couldn't be reached. */
    suspend fun details(s: MfScheme): FundDetails? = details[s.code] ?: withContext(Dispatchers.IO) {
        var found: FundDetails? = null
        var failure: Exception? = null
        for (isin in s.isin) {
            try {
                found = FundDetails.parse(String(Http.get("https://mf.captnemo.in/kuvera/$isin")))
            } catch (e: Exception) {
                failure = e
            }
            if (found != null) break
        }
        if (found == null) failure?.let { throw it }
        found?.also { details[s.code] = it }
    }

    private const val HOLDINGS = "https://jagadeeshkmanne.github.io/capital-friends-india-mf-data/v1/"
    private val portfolios = ConcurrentHashMap<Int, FundPortfolio>()

    /** Null when no holdings are published for this fund. Throws if the source couldn't be reached. */
    suspend fun portfolio(code: Int): FundPortfolio? = portfolios[code] ?: withContext(Dispatchers.IO) {
        try {
            val path = FundPortfolio.schemePath(String(Http.get(HOLDINGS + "latest/funds/$code.json"))) ?: return@withContext null
            FundPortfolio.parse(String(Http.get(HOLDINGS + path)))?.also { portfolios[code] = it }
        } catch (e: java.io.IOException) {
            if (e.message?.startsWith("HTTP 404") == true) null else throw e
        }
    }

    suspend fun history(code: Int): NavHistory = histories[code] ?: withContext(Dispatchers.IO) {
        NavHistory.parse(String(Http.get("https://api.mfapi.in/mf/$code"))).also { if (it.navs.isNotEmpty()) histories[code] = it }
    }
}
