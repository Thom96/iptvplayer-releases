package nl.iptvplayer.app.data

import org.json.JSONArray
import org.json.JSONObject

/** What one profile has watched and kept, as it travels between TVs. */
data class ProfileData(
    val progress: List<Progress> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val watched: Set<String> = emptySet(),
    val recentLive: List<String> = emptyList(),
)

/**
 * Settings that hold for the whole account: every profile on every TV. Sound and picture (surround, frame rate)
 * stay per TV, because they depend on the TV and the sound bar.
 */
data class SharedSettings(
    val appLanguage: String? = null,
    val languages: Set<String> = emptySet(),
    val liveFormat: String = "auto",
    val autoNextSeconds: Int = 10,
    val timeshiftMinutes: Int = 30,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        appLanguage?.let { put("appLanguage", it) }
        put("languages", JSONArray(languages.toList()))
        put("liveFormat", liveFormat)
        put("autoNextSeconds", autoNextSeconds)
        put("timeshiftMinutes", timeshiftMinutes)
    }

    companion object {
        fun fromJson(o: JSONObject): SharedSettings = SharedSettings(
            appLanguage = o.optString("appLanguage").ifEmpty { null },
            languages = o.optJSONArray("languages").strings().toSet(),
            liveFormat = o.optString("liveFormat").ifEmpty { "auto" },
            autoNextSeconds = o.optInt("autoNextSeconds", 10),
            timeshiftMinutes = o.optInt("timeshiftMinutes", 30),
        )
    }
}

/** The PIN as stored (salted hash), so it works the same on every TV. */
data class PinData(val salt: String, val hash: String)

/** Everything the TVs of one account share: the profiles, the PIN and per profile its [ProfileData]. */
data class SyncDoc(
    val profiles: List<Profile>,
    val pin: PinData?,
    val data: Map<String, ProfileData>,
    /** Null in documents from before settings were shared. */
    val settings: SharedSettings? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("v", 1)
        put("profiles", JSONArray().apply { profiles.forEach { put(it.toJson()) } })
        pin?.let { put("pin", JSONObject().put("salt", it.salt).put("hash", it.hash)) }
        settings?.let { put("settings", it.toJson()) }
        put("data", JSONObject().apply {
            data.forEach { (id, d) ->
                put(id, JSONObject().apply {
                    put("progress", JSONArray().apply { d.progress.forEach { put(it.toJson()) } })
                    put("favorites", JSONArray(d.favorites.toList()))
                    put("watched", JSONArray(d.watched.toList()))
                    put("recentLive", JSONArray(d.recentLive))
                })
            }
        })
    }

    companion object {
        fun fromJson(o: JSONObject): SyncDoc {
            val profiles = o.optJSONArray("profiles").objects().mapNotNull(::profileFromJson)
            val pin = o.optJSONObject("pin")?.let { p ->
                val salt = p.optString("salt"); val hash = p.optString("hash")
                if (salt.isNotEmpty() && hash.isNotEmpty()) PinData(salt, hash) else null
            }
            val dataObj = o.optJSONObject("data") ?: JSONObject()
            val data = dataObj.keys().asSequence().associateWith { id ->
                val d = dataObj.optJSONObject(id) ?: JSONObject()
                ProfileData(
                    progress = d.optJSONArray("progress").objects().mapNotNull(::progressFromJson),
                    favorites = d.optJSONArray("favorites").strings().toSet(),
                    watched = d.optJSONArray("watched").strings().toSet(),
                    recentLive = d.optJSONArray("recentLive").strings(),
                )
            }
            return SyncDoc(profiles, pin, data, o.optJSONObject("settings")?.let(SharedSettings::fromJson))
        }
    }
}

internal fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
internal fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotEmpty() } }

internal fun Progress.toJson(): JSONObject = JSONObject().apply {
    put("key", key)
    put("title", title)
    subtitle?.let { put("subtitle", it) }
    image?.let { put("image", it) }
    ext?.let { put("ext", it) }
    seriesId?.let { put("seriesId", it) }
    put("position", positionMs)
    put("duration", durationMs)
    put("updated", updatedAt)
}

internal fun progressFromJson(o: JSONObject): Progress? = Progress(
    key = o.optString("key").ifEmpty { return null },
    title = o.optString("title"),
    subtitle = o.optString("subtitle").ifEmpty { null },
    image = o.optString("image").ifEmpty { null },
    ext = o.optString("ext").ifEmpty { null },
    seriesId = if (o.has("seriesId")) o.optInt("seriesId") else null,
    positionMs = o.optLong("position"),
    durationMs = o.optLong("duration"),
    updatedAt = o.optLong("updated"),
)

internal fun Profile.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("color", color)
    put("kid", kid)
    put("locked", locked)
    put("hidden", JSONArray(hidden.toList()))
    put("shown", JSONArray(shown.toList()))
}

internal fun profileFromJson(o: JSONObject): Profile? = Profile(
    id = o.optString("id").ifEmpty { return null },
    name = o.optString("name"),
    color = o.optInt("color"),
    kid = o.optBoolean("kid"),
    locked = o.optBoolean("locked"),
    hidden = o.optJSONArray("hidden").strings().toSet(),
    shown = o.optJSONArray("shown").strings().toSet(),
)

/**
 * Three-way merge of what two TVs have, against [base]: what both had at the last sync. Something changed or
 * added on one side counts; something removed on one side (and not changed on the other) goes. When both
 * changed the same thing: for watch progress the newest position wins, for anything else this TV.
 * Without a base (first sync of a TV) nothing counts as removed: both TVs keep everything.
 */
object SyncMerge {
    private val EMPTY = SyncDoc(emptyList(), null, emptyMap())

    fun merge(base: SyncDoc?, local: SyncDoc, remote: SyncDoc?): SyncDoc {
        if (remote == null) return local
        val b = base ?: EMPTY
        val profiles = threeWay(
            b.profiles.associateBy { it.id }, local.profiles.associateBy { it.id }, remote.profiles.associateBy { it.id },
        ) { l, _ -> l }
        val order = (local.profiles.map { it.id } + remote.profiles.map { it.id }).distinct().filter { it in profiles }
        val mergedProfiles = order.map { profiles.getValue(it) }.let { list ->
            // The first profile can't go: it holds the data from before profiles existed.
            val main = list.firstOrNull { it.id == Profile.MAIN } ?: local.profiles.firstOrNull { it.id == Profile.MAIN }
            (listOfNotNull(main) + list.filter { it.id != Profile.MAIN }).take(Profile.MAX)
        }
        val pin = if (local.pin != b.pin) local.pin else remote.pin
        val data = mergedProfiles.associate { p ->
            p.id to mergeProfileData(b.data[p.id], local.data[p.id] ?: ProfileData(), remote.data[p.id] ?: ProfileData())
        }
        // Settings: changed here since the last sync → this TV's; otherwise the account's. A TV that never shared
        // settings yet takes over what the account already has (the TV that shared first leads).
        val settings = when {
            b.settings == null -> remote.settings ?: local.settings
            local.settings != b.settings -> local.settings
            else -> remote.settings ?: local.settings
        }
        return SyncDoc(mergedProfiles, pin, data, settings)
    }

    fun mergeProfileData(base: ProfileData?, local: ProfileData, remote: ProfileData): ProfileData {
        val b = base ?: ProfileData()
        val progress = threeWay(
            b.progress.associateBy { it.key }, local.progress.associateBy { it.key }, remote.progress.associateBy { it.key },
        ) { l, r -> if (r.updatedAt > l.updatedAt) r else l }.values
            .sortedByDescending { it.updatedAt }
            // A series has one entry in "Continue watching": its newest episode.
            .let { list -> val seen = HashSet<Int>(); list.filter { it.seriesId == null || seen.add(it.seriesId) } }
            .take(MAX_PROGRESS)
        val watched = threeWaySet(b.watched, local.watched, remote.watched)
        val favorites = threeWaySet(b.favorites, local.favorites, remote.favorites)
        val recent = threeWaySet(b.recentLive.toSet(), local.recentLive.toSet(), remote.recentLive.toSet())
        // This TV's own recent channels first, then what was watched elsewhere.
        val recentLive = (local.recentLive + remote.recentLive).distinct().filter { it in recent }.take(MAX_RECENT)
        // Finished on one TV since the last sync: out of "Continue watching" everywhere.
        val newlyWatched = watched - b.watched
        return ProfileData(progress.filter { it.key !in newlyWatched }, favorites, watched, recentLive)
    }

    private fun threeWaySet(b: Set<String>, l: Set<String>, r: Set<String>): Set<String> =
        threeWay(b.associateWith { }, l.associateWith { }, r.associateWith { }) { _, _ -> }.keys

    /**
     * Per key: on both sides → [both] (or the side that changed); on one side only → kept when it is new or
     * changed there, dropped when the other side removed it unchanged.
     */
    private fun <V> threeWay(b: Map<String, V>, l: Map<String, V>, r: Map<String, V>, both: (V, V) -> V): Map<String, V> {
        val out = LinkedHashMap<String, V>()
        for (key in (l.keys + r.keys)) {
            val lv = l[key]; val rv = r[key]; val bv = b[key]
            val v = when {
                lv != null && rv != null -> when {
                    lv == rv -> lv
                    lv == bv -> rv
                    rv == bv -> lv
                    else -> both(lv, rv)
                }
                lv != null -> if (bv == null || lv != bv) lv else null
                else -> if (bv == null || rv != bv) rv else null
            }
            if (v != null) out[key] = v
        }
        return out
    }

    const val MAX_PROGRESS = 40
    const val MAX_RECENT = 10
}
