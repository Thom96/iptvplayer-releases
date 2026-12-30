package nl.iptvplayer.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local storage: login details, favourites and watch progress (the latter per profile, see [useProfile]). The password is stored encrypted
 * (see [SecretCipher]); an old password stored in plain text is converted when it is read.
 */
class Storage(private val context: Context, private val cipher: SecretCipher = KeystoreCipher()) {
    private val prefs = context.getSharedPreferences("iptv", Context.MODE_PRIVATE)

    /**
     * Storage of the active profile: favourites, watched, continue watching and recent channels.
     * The first profile uses the same file as before profiles existed, so an update keeps everything.
     */
    private var profilePrefs = prefs

    /** Switches to the data of another profile; the flows below then show that profile's lists. */
    fun useProfile(id: String) {
        profilePrefs = if (id == Profile.MAIN) prefs else context.getSharedPreferences("iptv_profile_$id", Context.MODE_PRIVATE)
        _favorites.value = profilePrefs.getStringSet("favorites", emptySet())!!.toSet()
        _watched.value = profilePrefs.getStringSet("watched", emptySet())!!.toSet()
        _progress.value = loadProgress()
        _recentLive.value = loadRecentLive()
        takeOverProfileSettings()
    }

    /**
     * The app language and the language filter used to be per profile; now they hold for all. Once, on the
     * first start after that change, the choice of the profile in use is kept for everyone.
     */
    private fun takeOverProfileSettings() {
        if (prefs.getBoolean("sharedSettings", false)) return
        if (profilePrefs !== prefs) {
            profilePrefs.getString("appLanguage", null)?.let { prefs.edit().putString("appLanguage", it).apply() }
            profilePrefs.getStringSet("languages", null)?.let { tags ->
                _languages.value = tags.toSet()
                prefs.edit().putStringSet("languages", tags).apply()
            }
        }
        prefs.edit().putBoolean("sharedSettings", true).apply()
    }

    /** Removes everything a deleted profile had stored. */
    fun deleteProfileData(id: String) {
        if (id == Profile.MAIN) return
        context.getSharedPreferences("iptv_profile_$id", Context.MODE_PRIVATE).edit().clear().apply()
    }

    var credentials: Credentials?
        get() {
            val server = prefs.getString("server", null) ?: return null
            val user = prefs.getString("username", null) ?: return null
            val pass = prefs.getString("passwordEnc", null)?.let { enc ->
                // Can't be decrypted (key gone): log in again, server and name are already filled in.
                cipher.decrypt(enc) ?: return null
            } ?: prefs.getString("password", null)?.also(::savePassword) ?: return null
            return Credentials(server, user, pass)
        }
        set(value) {
            if (value == null) {
                prefs.edit().remove("password").remove("passwordEnc").apply()
            } else {
                prefs.edit().putString("server", value.server).putString("username", value.username).apply()
                savePassword(value.password)
            }
        }

    /** Store encrypted; if that doesn't work on this device, store as before, so login keeps working. */
    private fun savePassword(password: String) {
        val enc = runCatching { cipher.encrypt(password) }.getOrNull()
        prefs.edit().apply {
            if (enc != null) putString("passwordEnc", enc).remove("password")
            else putString("password", password).remove("passwordEnc")
        }.apply()
    }

    /** Last used server and username, to prefill the login screen. */
    val lastServer: String get() = prefs.getString("server", "") ?: ""
    val lastUsername: String get() = prefs.getString("username", "") ?: ""

    // ---------- Favourites ----------

    private val _favorites = MutableStateFlow(profilePrefs.getStringSet("favorites", emptySet())!!.toSet())
    val favorites: StateFlow<Set<String>> = _favorites

    fun toggleFavorite(key: String) {
        val next = _favorites.value.let { if (key in it) it - key else it + key }
        _favorites.value = next
        profilePrefs.edit().putStringSet("favorites", next).apply()
    }

    // ---------- Watched ----------

    private val _watched = MutableStateFlow(profilePrefs.getStringSet("watched", emptySet())!!.toSet())
    val watched: StateFlow<Set<String>> = _watched

    // ---------- Continue watching ----------

    private val _progress = MutableStateFlow(loadProgress())
    /** Newest first. */
    val progress: StateFlow<List<Progress>> = _progress

    fun progressFor(key: String): Progress? = _progress.value.firstOrNull { it.key == key }

    /** Saves the position; almost finished counts as watched and drops out of "Continue watching". */
    fun saveProgress(p: Progress) {
        val finished = p.durationMs > 0 && p.positionMs >= p.durationMs * 0.93
        if (finished) {
            markWatched(p.key)
            setProgress(_progress.value.filterNot { it.key == p.key })
            return
        }
        if (p.positionMs < 30_000) return
        // A series has only one entry in "Continue watching": the last watched episode.
        val rest = _progress.value.filterNot { it.key == p.key || (p.seriesId != null && it.seriesId == p.seriesId) }
        setProgress((listOf(p) + rest).take(MAX_PROGRESS))
    }

    fun removeProgress(key: String) = setProgress(_progress.value.filterNot { it.key == key })

    /** Queue the next episode in "Continue watching" for series, even though it hasn't started yet. */
    fun saveNextUp(p: Progress) {
        val rest = _progress.value.filterNot { it.key == p.key || (p.seriesId != null && it.seriesId == p.seriesId) }
        setProgress((listOf(p) + rest).take(MAX_PROGRESS))
    }

    /** Finished: mark as watched and remove from "continue watching". */
    fun markFinished(key: String) {
        markWatched(key)
        setProgress(_progress.value.filterNot { it.key == key })
    }

    // ---------- Recently watched channels ----------

    private val _recentLive = MutableStateFlow(loadRecentLive())
    /** Last watched channels, newest first (max. 10). */
    val recentLive: StateFlow<List<String>> = _recentLive

    fun addRecentLive(key: String) = setRecentLive((listOf(key) + _recentLive.value.filterNot { it == key }).take(10))

    fun removeRecentLive(key: String) = setRecentLive(_recentLive.value.filterNot { it == key })

    private fun loadRecentLive() = (profilePrefs.getString("recentLive", "") ?: "").split(',').filter { it.isNotEmpty() }

    private fun setRecentLive(list: List<String>) {
        _recentLive.value = list
        profilePrefs.edit().putString("recentLive", list.joinToString(",")).apply()
    }

    // ---------- Stream format ----------

    private val _liveFormat = MutableStateFlow(prefs.getString("liveFormat", "auto") ?: "auto")
    /** "auto" (what the server recommends), "ts" or "m3u8". */
    val liveFormat: StateFlow<String> = _liveFormat

    fun setLiveFormat(format: String) {
        _liveFormat.value = format
        prefs.edit().putString("liveFormat", format).apply()
    }

    // ---------- Playback ----------

    private val _autoNextSeconds = MutableStateFlow(prefs.getInt("autoNextSeconds", 10))
    /** Countdown before the next episode starts by itself; 0 = never automatically. */
    val autoNextSeconds: StateFlow<Int> = _autoNextSeconds

    fun setAutoNextSeconds(seconds: Int) {
        _autoNextSeconds.value = seconds
        prefs.edit().putInt("autoNextSeconds", seconds).apply()
    }

    private val _timeshiftMinutes = MutableStateFlow(prefs.getInt("timeshiftMinutes", 30))
    /** How much of live TV the box keeps for pause and rewind; 0 = off (live plays directly). */
    val timeshiftMinutes: StateFlow<Int> = _timeshiftMinutes

    fun setTimeshiftMinutes(minutes: Int) {
        _timeshiftMinutes.value = minutes
        prefs.edit().putInt("timeshiftMinutes", minutes).apply()
    }

    private val _surroundPassthrough = MutableStateFlow(prefs.getBoolean("surroundPassthrough", true))
    /**
     * Pass Dolby/DTS sound on to the TV or soundbar when the TV says it can play it. Off = the box
     * always makes stereo itself (for TVs that claim support but stay silent).
     */
    val surroundPassthrough: StateFlow<Boolean> = _surroundPassthrough

    fun setSurroundPassthrough(on: Boolean) {
        _surroundPassthrough.value = on
        prefs.edit().putBoolean("surroundPassthrough", on).apply()
    }

    private val _matchFrameRate = MutableStateFlow(prefs.getBoolean("matchFrameRate", false))
    /** Switch the TV to the video's frame rate while playing (see FrameRateMatcher). Off by default: some TVs blank. */
    val matchFrameRate: StateFlow<Boolean> = _matchFrameRate

    fun setMatchFrameRate(on: Boolean) {
        _matchFrameRate.value = on
        prefs.edit().putBoolean("matchFrameRate", on).apply()
    }

    /** Where the intro of a series is, learned from the viewer's seeking: start and end in ms. */
    fun learnedIntro(seriesId: Int): Pair<Long, Long>? =
        learnedIntros().optJSONArray(seriesId.toString())?.let { it.optLong(0) to it.optLong(1) }

    fun saveLearnedIntro(seriesId: Int, startMs: Long, endMs: Long) {
        val all = learnedIntros()
        all.put(seriesId.toString(), JSONArray().put(startMs).put(endMs))
        // Keep the 200 most recent series; the JSON object keeps the insertion order.
        while (all.length() > 200) all.remove(all.keys().next())
        prefs.edit().putString("learnedIntros", all.toString()).apply()
    }

    private fun learnedIntros(): JSONObject =
        runCatching { JSONObject(prefs.getString("learnedIntros", "{}") ?: "{}") }.getOrElse { JSONObject() }

    /** Live format the server recommended last time ("ts" or "m3u8"), so zapping starts right away. */
    var serverLiveFormat: String?
        get() = prefs.getString("serverLiveFormat", null)
        set(value) { prefs.edit().putString("serverLiveFormat", value).apply() }

    // ---------- App language ----------

    /** Code of the chosen app language (e.g. "en"); null as long as nothing was chosen on first start. */
    var appLanguage: String?
        // One for all profiles (and, via WatchSync, all TVs of the account). Before, each profile had its own;
        // the first profile's choice is kept.
        get() = prefs.getString("appLanguage", null)
        set(value) { prefs.edit().putString("appLanguage", value).apply() }

    // ---------- Languages of the catalogue ----------

    // One choice for all profiles (and all TVs of the account), like the app language.
    private val _languages = MutableStateFlow(prefs.getStringSet("languages", emptySet())!!.toSet())
    /** Chosen language labels (e.g. "NL", "MULTI"); empty = show all languages. */
    val languages: StateFlow<Set<String>> = _languages

    fun toggleLanguage(tag: String) = setLanguages(_languages.value.let { if (tag in it) it - tag else it + tag })

    /** All chosen languages at once; empty = show all languages. */
    fun setLanguages(tags: Set<String>) {
        _languages.value = tags
        prefs.edit().putStringSet("languages", tags).apply()
    }

    private fun markWatched(key: String) {
        val next = _watched.value + key
        _watched.value = next
        profilePrefs.edit().putStringSet("watched", next).apply()
    }

    private fun setProgress(list: List<Progress>) {
        _progress.value = list
        profilePrefs.edit().putString("progress", JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()).apply()
    }

    private fun loadProgress(): List<Progress> = readProgress(profilePrefs)

    private fun readProgress(p: android.content.SharedPreferences): List<Progress> =
        runCatching { JSONArray(p.getString("progress", "[]")) }.getOrNull().objects().mapNotNull(::progressFromJson)

    private fun prefsOf(id: String) =
        if (id == Profile.MAIN) prefs else context.getSharedPreferences("iptv_profile_$id", Context.MODE_PRIVATE)

    // ---------- Sharing between TVs (see WatchSync) ----------

    /** What profile [id] has watched and kept, also when it isn't the active profile. */
    fun profileData(id: String): ProfileData {
        val p = prefsOf(id)
        return ProfileData(
            progress = readProgress(p),
            favorites = p.getStringSet("favorites", emptySet())!!.toSet(),
            watched = p.getStringSet("watched", emptySet())!!.toSet(),
            recentLive = (p.getString("recentLive", "") ?: "").split(',').filter { it.isNotEmpty() },
        )
    }

    /** Replaces what profile [id] has watched and kept (from another TV); [refresh] shows it for the active profile. */
    fun writeProfileData(id: String, data: ProfileData) {
        prefsOf(id).edit()
            .putString("progress", JSONArray().apply { data.progress.forEach { put(it.toJson()) } }.toString())
            .putStringSet("favorites", data.favorites)
            .putStringSet("watched", data.watched)
            .putString("recentLive", data.recentLive.joinToString(","))
            .apply()
    }

    /** The settings shared by the whole account (see [SharedSettings]). */
    fun sharedSettings(): SharedSettings = SharedSettings(
        appLanguage = appLanguage,
        languages = _languages.value,
        liveFormat = _liveFormat.value,
        autoNextSeconds = _autoNextSeconds.value,
        timeshiftMinutes = _timeshiftMinutes.value,
    )

    /** Takes over the account's settings (from another TV). */
    fun writeSharedSettings(s: SharedSettings) {
        if (s.appLanguage != null) appLanguage = s.appLanguage
        if (s.languages != _languages.value) setLanguages(s.languages)
        if (s.liveFormat != _liveFormat.value) setLiveFormat(s.liveFormat)
        if (s.autoNextSeconds != _autoNextSeconds.value) setAutoNextSeconds(s.autoNextSeconds)
        if (s.timeshiftMinutes != _timeshiftMinutes.value) setTimeshiftMinutes(s.timeshiftMinutes)
    }

    /** Reloads the lists of the active profile after [writeProfileData]. */
    fun refresh(activeId: String) = useProfile(activeId)

    private companion object {
        const val MAX_PROGRESS = 40
    }
}
