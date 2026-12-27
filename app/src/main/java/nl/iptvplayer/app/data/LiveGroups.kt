package nl.iptvplayer.app.data

import java.util.Locale

/**
 * One entry in the first column of the live categories: either a country with its own categories
 * ("NL | Sport" and "NL | News" become "Netherlands" with "Sport" and "News"), or a single category.
 */
data class LiveGroup(
    val key: String,
    /** Country code for a group ("NL"), null for a single category. */
    val code: String?,
    /** Provider name of a single category; for a group the shown name comes from [code]. */
    val name: String,
    val categories: List<LiveSub>,
) {
    val isGroup: Boolean get() = code != null
}

/** A provider category inside a group, with the label without the country prefix. */
data class LiveSub(val category: Category, val label: String)

object LiveGroups {
    private const val BAR = "|┃│｜"

    // "NL | Sport", "|NL| Sport", "┃NL┃ Sport", "[NL] Sport", "NL: Sport", "NL - Sport", "UK▸Sport".
    private val prefix = Regex("""^\s*[\[(${BAR}]?\s*([A-Za-z]{2,3})\s*[\])${BAR}:\-–▸›»]+\s*(.+)$""")

    // Common labels that are not countries, even if they look like one (TV is also Tuvalu).
    private val notCountries = setOf("TV", "HD", "SD", "FHD", "UHD", "VIP", "PPV", "VOD", "ALL", "NEW", "TOP")
    private val aliases = mapOf("UK" to "GB", "EN" to "GB")
    private val isoCountries = Locale.getISOCountries().toSet()

    /** Country code of a category name, or null without a recognisable country prefix. */
    fun countryOf(name: String): Pair<String, String>? {
        val m = prefix.find(name) ?: return null
        val code = m.groupValues[1].uppercase(Locale.ROOT)
        val rest = m.groupValues[2].trim()
        if (code in notCountries || rest.isEmpty()) return null
        val iso = aliases[code] ?: code
        return if (iso in isoCountries) iso to rest else null
    }

    /**
     * Groups [categories] (in provider order) by country prefix. A country with only one category stays a
     * single entry, as does every category without a prefix.
     */
    fun group(categories: List<Category>): List<LiveGroup> {
        val parsed = categories.map { it to countryOf(it.name) }
        val perCountry = parsed.mapNotNull { (c, p) -> p?.let { it.first to LiveSub(c, it.second) } }
            .groupBy({ it.first }, { it.second })
        val seen = HashSet<String>()
        return parsed.mapNotNull { (cat, p) ->
            val code = p?.first
            val subs = code?.let { perCountry[it] }
            when {
                code == null || subs == null || subs.size < 2 -> LiveGroup(cat.id, null, cat.name, listOf(LiveSub(cat, cat.name)))
                seen.add(code) -> LiveGroup("country:$code", code, code, subs)
                else -> null // already added with the country's first category
            }
        }
    }

    /** Name of a country code in the app language, e.g. "Nederland" for NL. */
    fun countryName(code: String, locale: Locale): String =
        Locale("", code).getDisplayCountry(locale).ifBlank { code }
}
