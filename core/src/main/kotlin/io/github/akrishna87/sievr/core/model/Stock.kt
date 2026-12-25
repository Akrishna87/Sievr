package io.github.akrishna87.sievr.core.model

/** A stock with every metric worked out, ready to screen, sort and show. */
class Stock(
    val data: StockData,
    /** Metric id → value. Missing or meaningless metrics are absent, never NaN. */
    val metrics: Map<String, Double>,
    /** Candlestick patterns on the last bar, by [io.github.akrishna87.sievr.core.technical.CandlePattern] id. */
    val patterns: List<String>,
) {
    val symbol: String get() = data.symbol
    val name: String get() = data.name
    val sector: String get() = data.sector ?: "Other"
    val industry: String get() = data.industry ?: sector
    val exchanges: List<String> get() = data.exchanges.ifEmpty { listOf("NSE") }
    /** True for companies listed on BSE but not NSE. */
    val bseOnly: Boolean get() = "NSE" !in exchanges
    /** Exchange traded funds: held and tracked like shares, but left out of company screens. */
    val isEtf: Boolean get() = data.type == "ETF"
    /** Real estate and infrastructure investment trusts. */
    val isTrust: Boolean get() = data.type == "REIT" || data.type == "InvIT"
    /** A company's shares: only these take part in screens and company rankings. */
    val isCompany: Boolean get() = !isEtf && !isTrust

    operator fun get(metricId: String): Double? = metrics[metricId]

    override fun toString(): String = "Stock($symbol)"
}

/** The whole market after enrichment: stocks plus lookups the screens and screens' UI need. */
class Market(
    val snapshot: Snapshot,
    val stocks: List<Stock>,
) {
    private val bySymbol = stocks.associateBy { it.symbol }

    operator fun get(symbol: String): Stock? = bySymbol[symbol]

    val sectors: List<String> by lazy { stocks.map { it.sector }.distinct().sorted() }
    val industries: List<String> by lazy { stocks.map { it.industry }.distinct().sorted() }
    val indexNames: List<String> by lazy { stocks.flatMap { it.data.indices }.distinct().sorted() }
    val hasBse: Boolean by lazy { stocks.any { "BSE" in it.exchanges } }

    fun peers(stock: Stock, limit: Int = 10): List<Stock> =
        stocks.filter { it.industry == stock.industry && it.symbol != stock.symbol }
            .sortedByDescending { it["mcap"] ?: 0.0 }
            .take(limit)
}
