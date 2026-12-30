package nl.iptvplayer.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest

/**
 * Shares profiles, continue watching, favourites, recent channels and settings between the TVs of one IPTV account, via
 * the Gallo server (`web/app/api/sync`). Each TV keeps what it last agreed with the server (the base); a sync
 * fetches the server's version, merges three ways ([SyncMerge]), applies the result here and stores it there.
 * A TV that shares for the first time while the account already has data takes that data over as it is.
 * If another TV stored in between, the server says so and this TV merges again.
 *
 * The account is recognised by a key derived from server, name and password with SHA-256: the login itself
 * never leaves the TV, and without the login nobody can read or write this data.
 */
class WatchSync(
    context: Context,
    private val http: OkHttpClient,
    private val storage: Storage,
    private val profiles: ProfileStore,
    private val baseUrl: String = MetadataClient.SERVER,
    /** Where the stores are read and changed: the main thread in the app. */
    private val main: CoroutineDispatcher = Dispatchers.Main,
) {
    private val prefs = context.getSharedPreferences("iptv_sync", Context.MODE_PRIVATE)
    private val lock = Mutex()

    /** What this TV has now, for all profiles. Main thread: the stores are changed there. */
    fun snapshot(): SyncDoc = SyncDoc(
        profiles = profiles.profiles,
        pin = profiles.pin,
        data = profiles.profiles.associate { it.id to storage.profileData(it.id) },
        settings = storage.sharedSettings(),
    )

    /** Something changed here since the last sync with [creds]. */
    fun hasChanges(creds: Credentials): Boolean = snapshot() != base(accountKey(creds))

    /**
     * Brings this TV and the server in line. Returns true when something from another TV was applied here (the
     * screens then reload their lists). Network errors are thrown; the next sync simply tries again.
     */
    suspend fun sync(creds: Credentials): Boolean = lock.withLock {
        val key = accountKey(creds)
        val base = base(key)
        var changedHere = false
        repeat(MAX_ATTEMPTS) {
            var (version, remote) = withContext(Dispatchers.IO) { fetch(key) }
            while (true) {
                val merged = withContext(main) {
                    val local = snapshot()
                    // A TV that joins (first share, or a new login) takes over what the account already has: the
                    // TV that shared first leads, so an older TV doesn't bring back what was already changed.
                    val next = if (base == null && remote != null) remote else SyncMerge.merge(base, local, remote)
                    next.also { if (it != local) { apply(local, it); changedHere = true } }
                }
                if (merged == remote) {
                    saveBase(key, merged)
                    return changedHere
                }
                val answer = withContext(Dispatchers.IO) { store(key, version, merged) }
                if (answer.saved) {
                    saveBase(key, merged)
                    return changedHere
                }
                // Another TV was first: merge with what it stored and try again.
                version = answer.version
                remote = answer.data
                break
            }
        }
        throw IOException("sync: too many conflicts")
    }

    private fun apply(local: SyncDoc, doc: SyncDoc) {
        if (doc.profiles != local.profiles || doc.pin != local.pin) profiles.replaceAll(doc.profiles, doc.pin)
        local.profiles.map { it.id }.filter { id -> doc.profiles.none { it.id == id } }.forEach(storage::deleteProfileData)
        doc.data.forEach { (id, data) -> if (local.data[id] != data) storage.writeProfileData(id, data) }
        doc.settings?.let { if (it != local.settings) storage.writeSharedSettings(it) }
        storage.refresh(profiles.activeId)
    }

    // ---------- Base: what this TV and the server last agreed on ----------

    private fun base(key: String): SyncDoc? {
        if (prefs.getString("account", null) != key) return null
        return prefs.getString("base", null)?.let { runCatching { SyncDoc.fromJson(JSONObject(it)) }.getOrNull() }
    }

    private fun saveBase(key: String, doc: SyncDoc) {
        prefs.edit().putString("account", key).putString("base", doc.toJson().toString()).apply()
    }

    // ---------- Server ----------

    private class Answer(val saved: Boolean, val version: Int, val data: SyncDoc?)

    private fun fetch(key: String): Pair<Int, SyncDoc?> {
        val req = Request.Builder().url("$baseUrl/api/sync").header(HEADER, key).build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("sync: ${resp.code}")
            val o = JSONObject(resp.body?.string().orEmpty())
            return o.optInt("version") to o.optJSONObject("data")?.let(SyncDoc::fromJson)
        }
    }

    private fun store(key: String, version: Int, doc: SyncDoc): Answer {
        val body = JSONObject().put("version", version).put("data", doc.toJson()).toString()
            .toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url("$baseUrl/api/sync").header(HEADER, key).put(body).build()
        http.newCall(req).execute().use { resp ->
            val o = runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrElse { JSONObject() }
            return when {
                resp.isSuccessful -> Answer(true, o.optInt("version"), doc)
                resp.code == 409 -> Answer(false, o.optInt("version"), o.optJSONObject("data")?.let(SyncDoc::fromJson))
                else -> throw IOException("sync: ${resp.code}")
            }
        }
    }

    companion object {
        private const val HEADER = "X-Gallo-Account"
        private const val MAX_ATTEMPTS = 4

        /** The account's key: SHA-256 of the login, so the login itself is never sent. */
        fun accountKey(creds: Credentials): String =
            MessageDigest.getInstance("SHA-256")
                .digest("gallo-sync-1|${creds.server}|${creds.username}|${creds.password}".toByteArray())
                .joinToString("") { "%02x".format(it) }
    }
}
