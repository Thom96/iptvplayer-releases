package nl.iptvplayer.app.data

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.LooperMode

/** Two TVs on one account share profiles, continue watching and favourites through the Gallo server. */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
class WatchSyncTest {
    private val creds = Credentials("http://iptv.example", "thom", "secret")

    private fun progress(key: String, pos: Long, at: Long, series: Int? = null) =
        Progress(key, key, null, null, null, series, pos, 3_600_000, at)

    // ---------- Merging ----------

    @Test
    fun firstSyncKeepsEverythingFromBothTvs() {
        val living = ProfileData(listOf(progress("S:1", 600_000, 10, series = 7)), favorites = setOf("M:1"))
        val attic = ProfileData(listOf(progress("M:9", 900_000, 20)), favorites = setOf("L:3"))
        val merged = SyncMerge.mergeProfileData(null, attic, living)
        assertEquals(listOf("M:9", "S:1"), merged.progress.map { it.key }) // newest first
        assertEquals(setOf("M:1", "L:3"), merged.favorites)
    }

    @Test
    fun newestPositionWinsAndOneEntryPerSeries() {
        val base = ProfileData(listOf(progress("E:1", 300_000, 10, series = 7)))
        val here = ProfileData(listOf(progress("E:1", 500_000, 20, series = 7)))
        val there = ProfileData(listOf(progress("E:2", 100_000, 30, series = 7), progress("E:1", 400_000, 15, series = 7)))
        val merged = SyncMerge.mergeProfileData(base, here, there)
        // Episode 2 was started on the other TV after episode 1 here: that is what continues.
        assertEquals(listOf("E:2"), merged.progress.map { it.key })
    }

    @Test
    fun removalOnOneTvRemovesEverywhere() {
        val base = ProfileData(listOf(progress("M:1", 600_000, 10)), favorites = setOf("M:1", "M:2"))
        val here = base.copy(favorites = setOf("M:1")) // unfavourited M:2 here
        val there = base.copy(progress = emptyList(), watched = setOf("M:1")) // finished M:1 there
        val merged = SyncMerge.mergeProfileData(base, here, there)
        assertEquals(setOf("M:1"), merged.favorites)
        assertTrue(merged.progress.isEmpty())
        assertEquals(setOf("M:1"), merged.watched)
    }

    @Test
    fun profilesFromBothTvsAndMainStaysFirst() {
        val main = Profile(Profile.MAIN, "", 0)
        val here = SyncDoc(listOf(main, Profile("pA", "Anna", 1)), null, emptyMap())
        val there = SyncDoc(listOf(main.copy(name = "Thom"), Profile("pK", "Kids", 2, kid = true)), PinData("s", "h"), emptyMap())
        val merged = SyncMerge.merge(null, here, there)
        assertEquals(listOf(Profile.MAIN, "pA", "pK"), merged.profiles.map { it.id })
        assertEquals(PinData("s", "h"), merged.pin)
    }

    @Test
    fun jsonRoundTrip() {
        val doc = SyncDoc(
            listOf(Profile(Profile.MAIN, "Thom", 3, hidden = setOf("LIVE:1"))),
            PinData("salt", "hash"),
            mapOf(Profile.MAIN to ProfileData(listOf(progress("S:1", 1, 2, series = 5)), setOf("M:1"), setOf("M:2"), listOf("L:1", "L:2"))),
        )
        assertEquals(doc, SyncDoc.fromJson(JSONObject(doc.toJson().toString())))
    }

    // ---------- Two TVs through a fake server ----------

    @Test
    fun livingRoomProgressShowsUpInTheAttic() = runBlocking {
        val server = FakeSyncServer()
        val living = Tv("living", server)
        val attic = Tv("attic", server)

        living.storage.saveProgress(progress("E:1", 1_200_000, 100, series = 7))
        living.storage.toggleFavorite("S:7")
        assertFalse(living.sync.sync(creds)) // nothing came from elsewhere

        assertTrue(attic.sync.sync(creds))
        assertEquals(listOf("E:1"), attic.storage.progress.value.map { it.key })
        assertEquals(1_200_000, attic.storage.progress.value.single().positionMs)
        assertEquals(setOf("S:7"), attic.storage.favorites.value)

        // Watch further in the attic; the living room picks it up.
        attic.storage.saveProgress(progress("E:1", 2_000_000, 200, series = 7))
        attic.sync.sync(creds)
        assertTrue(living.sync.sync(creds))
        assertEquals(2_000_000, living.storage.progress.value.single().positionMs)
        assertFalse(living.sync.hasChanges(creds))
    }

    @Test
    fun theFirstTvToShareLeads() = runBlocking {
        val server = FakeSyncServer()
        val living = Tv("living3", server)
        val attic = Tv("attic3", server)
        living.storage.saveProgress(progress("E:5", 900_000, 500, series = 7))
        living.storage.toggleFavorite("S:7")
        attic.storage.saveProgress(progress("M:1", 900_000, 900)) // older data on the attic TV
        attic.storage.toggleFavorite("M:1")
        attic.profiles.save(Profile("pX", "Old", 1))

        living.sync.sync(creds) // the living room is updated first
        assertTrue(attic.sync.sync(creds))
        assertEquals(listOf("E:5"), attic.storage.progress.value.map { it.key })
        assertEquals(setOf("S:7"), attic.storage.favorites.value)
        assertEquals(listOf(Profile.MAIN), attic.profiles.profiles.map { it.id })
        assertFalse(living.sync.sync(creds)) // and the living room keeps what it had
    }

    @Test
    fun profilesTravelAndAConflictIsMerged() = runBlocking {
        val server = FakeSyncServer()
        val living = Tv("living2", server)
        val attic = Tv("attic2", server)
        living.profiles.save(Profile("pK", "Kids", 2, kid = true))
        living.sync.sync(creds)
        attic.sync.sync(creds)
        assertEquals(listOf(Profile.MAIN, "pK"), attic.profiles.profiles.map { it.id })

        // Both change something before syncing: neither is lost.
        living.storage.toggleFavorite("M:1")
        attic.storage.toggleFavorite("M:2")
        living.sync.sync(creds)
        attic.sync.sync(creds) // the server says another TV was first; it merges and stores
        living.sync.sync(creds)
        assertEquals(setOf("M:1", "M:2"), living.storage.favorites.value)
        assertEquals(setOf("M:1", "M:2"), attic.storage.favorites.value)
    }

    @Test
    fun theLoginItselfIsNeverSent() = runBlocking {
        val server = FakeSyncServer()
        Tv("privacy", server).sync.sync(creds)
        assertTrue(server.seen.isNotEmpty())
        server.seen.forEach { assertFalse(it.contains("secret") || it.contains("thom") || it.contains("iptv.example")) }
        assertNull(server.seen.firstOrNull { !it.contains(WatchSync.accountKey(creds)) })
    }

    @Test
    fun settingsHoldForTheWholeAccount() = runBlocking {
        val server = FakeSyncServer()
        val living = Tv("living4", server)
        val attic = Tv("attic4", server)
        living.storage.setLanguages(setOf("NL", "EN"))
        living.storage.appLanguage = "nl"
        living.storage.setAutoNextSeconds(5)
        living.storage.setSurroundPassthrough(false)
        living.sync.sync(creds)

        assertTrue(attic.sync.sync(creds))
        assertEquals(setOf("NL", "EN"), attic.storage.languages.value)
        assertEquals("nl", attic.storage.appLanguage)
        assertEquals(5, attic.storage.autoNextSeconds.value)
        assertTrue(attic.storage.surroundPassthrough.value) // sound stays per TV

        // Changed in the attic: the living room follows, also for another profile.
        attic.storage.setLanguages(setOf("NL"))
        attic.sync.sync(creds)
        living.profiles.save(Profile("pK", "Kids", 2))
        living.storage.useProfile("pK")
        living.sync.sync(creds)
        assertEquals(setOf("NL"), living.storage.languages.value)
    }

    @Test
    fun theLanguageChoiceOfTheProfileInUseIsKeptOnUpgrade() {
        val tv = Tv("upgrade", FakeSyncServer())
        tv.profiles.save(Profile("pT", "Thom", 1))
        // As stored by an older version: the choice in the profile's own file.
        tv.context.getSharedPreferences("iptv_profile_pT", Context.MODE_PRIVATE).edit()
            .putStringSet("languages", setOf("NL", "EN")).putString("appLanguage", "nl").commit()
        tv.context.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit().remove("sharedSettings").commit()
        tv.storage.useProfile("pT")
        assertEquals(setOf("NL", "EN"), tv.storage.languages.value)
        tv.storage.useProfile(Profile.MAIN)
        assertEquals(setOf("NL", "EN"), tv.storage.languages.value) // the same for every profile
        assertEquals("nl", tv.storage.appLanguage)
    }

    @Test
    fun aTvThatNeverSharedSettingsTakesTheAccountsOver() {
        val main = listOf(Profile(Profile.MAIN, "", 0))
        val base = SyncDoc(main, null, emptyMap()) // last sync was before settings were shared
        val attic = base.copy(settings = SharedSettings(languages = setOf("FR")))
        val living = base.copy(settings = SharedSettings(languages = setOf("NL")))
        assertEquals(setOf("NL"), SyncMerge.merge(base, attic, living).settings?.languages)
        // Once shared, a change on this TV wins.
        val shared = living
        val changedHere = shared.copy(settings = SharedSettings(languages = setOf("EN")))
        assertEquals(setOf("EN"), SyncMerge.merge(shared, changedHere, shared).settings?.languages)
        assertEquals(setOf("DE"), SyncMerge.merge(shared, shared, shared.copy(settings = SharedSettings(languages = setOf("DE")))).settings?.languages)
    }

    // ---------- Fakes ----------

    /** A TV: its own storage files, as on a separate device. */
    private class Tv(name: String, server: FakeSyncServer) {
        val context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
            override fun getSharedPreferences(n: String, mode: Int): SharedPreferences = super.getSharedPreferences("$name-$n", mode)
        }
        val profiles = ProfileStore(context)
        val storage = Storage(context, object : SecretCipher {
            override fun encrypt(plain: String) = plain
            override fun decrypt(encrypted: String): String? = encrypted
        }).also { it.useProfile(profiles.activeId) }
        val sync = WatchSync(context, server.client, storage, profiles, "https://gallo.test", Dispatchers.Unconfined)
    }

    /** The server route in memory: same versions and 409 on a conflict. */
    private class FakeSyncServer {
        private val rows = HashMap<String, Pair<Int, String>>()
        val seen = mutableListOf<String>()
        val client: OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val account = req.header("X-Gallo-Account")!!
            val body = req.body?.let { b -> Buffer().also(b::writeTo).readUtf8() }
            seen += "${req.url} $account ${body.orEmpty()}"
            val row = rows[account]
            fun answer(code: Int, json: JSONObject) = Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code)
                .message("").body(json.toString().toResponseBody("application/json".toMediaType())).build()
            fun current() = JSONObject().put("version", row?.first ?: 0).put("data", row?.second?.let(::JSONObject) ?: JSONObject.NULL)
            if (req.method == "GET") return@addInterceptor answer(200, current())
            val o = JSONObject(body!!)
            val version = o.getInt("version")
            if (version != (row?.first ?: 0)) return@addInterceptor answer(409, current())
            rows[account] = (version + 1) to o.getJSONObject("data").toString()
            answer(200, JSONObject().put("version", version + 1))
        }.build()
    }
}
