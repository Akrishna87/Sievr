package io.github.akrishna87.sievr.core.mf

import io.github.akrishna87.sievr.core.model.SnapshotIO
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What a scheme held at the end of [month], from the fund house's monthly disclosure as published by
 * Capital Friends (CC BY 4.0, credit required). Shares are % of the fund.
 */
data class FundPortfolio(
    /** "yyyy-MM". */
    val month: String,
    val assets: List<Pair<String, Double>>,
    val companySizes: List<Pair<String, Double>>,
    val sectors: List<Pair<String, Double>>,
    /** Largest first. */
    val holdings: List<Item>,
    /** True when the split looks through to what the funds it invests in hold. */
    val lookThrough: Boolean,
    /** The source's id for the scheme, to find it in another month's file. */
    val schemeId: String? = null,
) {
    data class Item(val name: String, val industry: String?, val asset: String?, val weight: Double, val isin: String? = null,
        /** Offset by futures (arbitrage), so not a real stake in the company. */
        val hedged: Boolean = false)

    companion object {
        private val ASSET_NAMES = listOf(
            "equityIndia" to "Indian shares", "equityAbroad" to "Foreign shares", "arbitrage" to "Arbitrage (hedged shares)",
            "debt" to "Debt", "moneyMarket" to "Money market", "cash" to "Cash", "reit" to "REITs & InvITs",
            "gold" to "Gold", "silver" to "Silver", "fundUnits" to "Other funds", "other" to "Other",
        )
        private val SIZE_NAMES = listOf("large" to "Large companies", "mid" to "Mid-size", "small" to "Small", "others" to "Others, incl. foreign")

        /** The scheme file's path, from the small per-fund file looked up by AMFI code. */
        fun schemePath(fundJson: String): String? =
            ((obj(fundJson)?.get("scheme") as? JsonObject)?.text("path"))
                ?.takeIf { it.startsWith("latest/") && it.endsWith(".json") && ".." !in it }

        fun parse(json: String): FundPortfolio? {
            val o = obj(json) ?: return null
            val month = o.text("month") ?: return null
            val holdings = (o["holdings"] as? JsonArray).orEmpty().mapNotNull { e ->
                val h = e as? JsonObject ?: return@mapNotNull null
                Item(
                    h.text("name") ?: return@mapNotNull null,
                    h.text("industry")?.trimEnd('#', '*', ' ')?.takeIf { it.isNotEmpty() },
                    h.text("asset"),
                    h.number("weight") ?: return@mapNotNull null,
                    h.text("isin"),
                    h.text("hedged").let { it == "true" || it == "1" },
                )
            }.sortedByDescending { it.weight }
            // A fund of funds lists only the funds; its "lookThrough" says what those hold.
            val through = (o["lookThrough"] as? JsonObject)?.takeIf { ((o["assets"] as? JsonObject)?.number("fundUnits") ?: 0.0) > 50 }
            val source = through ?: o
            val assets = split(source["assets"] as? JsonObject, ASSET_NAMES)
            if (assets.isEmpty() && holdings.isEmpty()) return null
            val sectors = holdings.filter { it.industry != null && it.asset?.contains("Equity") == true }
                .groupBy { it.industry!! }.map { (name, list) -> name to list.sumOf { it.weight } }
                .filter { it.second > 0 }.sortedByDescending { it.second }
            return FundPortfolio(month, assets, split(source["marketCap"] as? JsonObject, SIZE_NAMES), sectors, holdings, through != null, o.text("id"))
        }

        private fun split(o: JsonObject?, names: List<Pair<String, String>>): List<Pair<String, Double>> =
            names.mapNotNull { (key, label) -> o?.number(key)?.takeIf { it >= 0.005 }?.let { label to it } }

        private fun obj(json: String): JsonObject? = runCatching { SnapshotIO.json.parseToJsonElement(json) as? JsonObject }.getOrNull()

        private fun JsonObject.text(key: String): String? =
            (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim()?.takeIf { it.isNotEmpty() }

        private fun JsonObject.number(key: String): Double? = text(key)?.toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}
