package nl.iptvplayer.app.data

import java.util.Locale

/**
 * The same film or series is often on offer several times, once per language ("┃NL┃ The Truman Show",
 * "FR - The Truman Show"). These helpers recognise such versions, so search shows one card per title and the
 * detail screen lets you pick the language.
 */
object Versions {
    /** "NL" from "NL - Title", "[FR] Title", "DE 4K | Title"; upper case only, so "It: Chapter Two" stays a title. */
    private val codePrefix = Regex("""^\s*[\[(|┃│｜]?\s*([A-Z]{2,3})(?:[\s-][A-Z0-9]{1,4})?\s*[\])|┃│｜:\-–]""")
    private val notLanguages = setOf("HD", "SD", "FHD", "UHD", "VIP", "PPV", "VOD", "ALL", "NEW", "TOP", "TV")

    /** Language or country label of a title, from its name or else from its category's name; null if none. */
    fun label(name: String, categoryName: String?): String? = code(name) ?: categoryName?.let(::code)

    /**
     * Language or country code at the start of a title or category name ("|NL| Sport", "NL | Sport", "[FR] Films",
     * "EN: Movies"); null if there is none. Also used for the catalogue language filter.
     */
    fun code(s: String): String? =
        (TextMatch.languageTag(s) ?: codePrefix.find(s)?.groupValues?.get(1))?.takeIf { it !in notLanguages }

    /** Titles with the same key are versions of each other: same kind, same clean title, same year. */
    fun key(item: MediaItem): String? {
        val title = item.title.lowercase(Locale.ROOT).filter(Char::isLetterOrDigit)
        if (title.isEmpty()) return null
        return "${item.kind}|$title|${item.year ?: ""}"
    }

    /**
     * One title per group of versions, in the order of [items], each with the number of versions it stands for.
     * The version shown is the one in [preferred] (the app's language) when there is one, else the first.
     */
    fun collapse(items: List<MediaItem>, library: Library, preferred: Set<String>): List<MediaItem> {
        val seen = HashSet<String>()
        val out = ArrayList<MediaItem>(items.size)
        for (item in items) {
            val key = key(item)
            if (key == null) {
                out += item
                continue
            }
            if (!seen.add(key)) continue
            val versions = library.versionsOf(item)
            out += versions.firstOrNull { library.versionLabel(it) in preferred } ?: item
        }
        return out
    }

    /**
     * What to choose between for [item]: one version per language label (null = no label), the [preferred]
     * languages first. [item] itself stands for its own label; for other labels the first version found. Several
     * versions in one language (the same film in "NL Films" and "NL Netflix") are one choice.
     */
    fun choices(library: Library, item: MediaItem, preferred: Set<String>): List<Pair<MediaItem, String?>> {
        val versions = library.versionsOf(item)
        if (versions.size < 2) return emptyList()
        val byLabel = LinkedHashMap<String?, MediaItem>()
        for (v in versions) byLabel.putIfAbsent(library.versionLabel(v), v)
        byLabel[library.versionLabel(item)] = item
        if (byLabel.size < 2) return emptyList()
        return byLabel.entries
            .sortedBy { (label, _) -> if (label in preferred) 0 else if (label == null) 2 else 1 }
            .map { (label, v) -> v to label }
    }

    /** Labels that stand for [language] (an app language code like "nl" or "en"). */
    fun labelsFor(language: String): Set<String> = when (language.lowercase(Locale.ROOT)) {
        "en" -> setOf("EN", "UK", "GB", "US", "ENG")
        "nl" -> setOf("NL", "NED", "DUT", "BE")
        "de" -> setOf("DE", "GER", "AT", "CH")
        "fr" -> setOf("FR", "FRE", "FRA")
        "es" -> setOf("ES", "ESP", "SPA", "LAT")
        else -> setOf(language.uppercase(Locale.ROOT))
    }
}
