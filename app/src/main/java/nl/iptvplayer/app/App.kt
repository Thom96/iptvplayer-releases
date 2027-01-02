package nl.iptvplayer.app

import nl.iptvplayer.app.data.CrashLog

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import nl.iptvplayer.app.data.ProfileStore
import nl.iptvplayer.app.data.WatchSync
import nl.iptvplayer.app.data.IntroDb
import nl.iptvplayer.app.data.MetadataClient
import nl.iptvplayer.app.data.Storage
import nl.iptvplayer.app.i18n.AppLanguage
import nl.iptvplayer.app.i18n.I18n
import nl.iptvplayer.app.player.PlaybackQueue
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class App : Application(), ImageLoaderFactory {

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
            }
            .build()
    }

    val profiles: ProfileStore by lazy { ProfileStore(this) }

    /** Opens on the profile that was used last; the profile picker can switch at start. */
    val storage: Storage by lazy { Storage(this).also { it.useProfile(profiles.activeId) } }

    /** Shares profiles and what was watched between the TVs of one account, through the Gallo server. */
    val watchSync: WatchSync by lazy { WatchSync(this, http, storage, profiles) }

    /** Intro and credits times for the skip buttons. */
    val introDb: IntroDb by lazy { IntroDb(http) }

    /** TMDB details for the detail screens, through the Gallo server. */
    val metadata: MetadataClient by lazy { MetadataClient(http) }

    /** Queue for the player; passed through memory because channel lists are too big for an Intent. */
    var pendingQueue: PlaybackQueue? = null

    /** Series whose episode list should open after the player closes ("Episodes and more"). */
    var pendingSeriesDetail: String? = null

    override fun onCreate() {
        super.onCreate()
        // A crash is kept on the TV and sent to the Gallo server at the next start, without the login.
        CrashLog.install(this, BuildConfig.VERSION_NAME) {
            storage.credentials?.let { listOf(CrashLog.hostOf(it.server), it.username, it.password) }.orEmpty()
        }
        Thread { CrashLog.sendPending(this, http) }.apply { isDaemon = true }.start()
        I18n.language = AppLanguage.fromCode(storage.appLanguage) ?: AppLanguage.DEFAULT
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(http)
            .crossfade(false) // crossfading costs drawing work while scrolling
            .respectCacheHeaders(false)
            .components { add(TmdbSizeInterceptor()) }
            .build()

    companion object {
        // Many IPTV servers refuse unknown players; a VLC user agent is accepted almost everywhere.
        const val USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"
    }
}
