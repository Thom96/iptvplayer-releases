package nl.iptvplayer.app.player

import nl.iptvplayer.app.i18n.AppLanguage
import nl.iptvplayer.app.i18n.I18n
import nl.iptvplayer.app.i18n.S
import android.graphics.Color
import android.os.Bundle
import nl.iptvplayer.app.player.timeshift.LiveTimeshift
import nl.iptvplayer.app.player.timeshift.liveMediaItem
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import nl.iptvplayer.app.App
import nl.iptvplayer.app.R
import nl.iptvplayer.app.data.Kind
import nl.iptvplayer.app.data.Progress
import nl.iptvplayer.app.data.SegmentType
import nl.iptvplayer.app.data.SkipSegment
import nl.iptvplayer.app.ui.AppTheme

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private lateinit var app: App
    private lateinit var queue: PlaybackQueue
    private lateinit var playerView: PlayerView
    /** The player; Compose draws the controls as soon as it exists. */
    private var player by mutableStateOf<ExoPlayer?>(null)
    /** Pause and rewind for live TV (recording on the device); null for movies, series and when turned off. */
    private var timeshift by mutableStateOf<LiveTimeshift?>(null)
    /** Screen on and media session while something is playing. */
    private var session: PlaybackSession? = null

    /** Try another format or restart after an error (same rules as the preview in Live). */
    private val recovery = StreamRecovery()
    private var resumeIndex = 0
    private var resumePosition = 0L

    private val handler = Handler(Looper.getMainLooper())
    private val saveTicker = object : Runnable {
        override fun run() {
            saveProgress()
            handler.postDelayed(this, 10_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as App
        // After Android closed the app, memory is empty: then restore the saved queue.
        queue = app.pendingQueue
            ?: savedInstanceState?.let { restoreQueue() }?.also { app.pendingQueue = it }
            ?: run { finish(); return }
        resumeIndex = savedInstanceState?.getInt("index") ?: queue.startIndex
        resumePosition = savedInstanceState?.getLong("position")
            ?: if (queue.isLive) C.TIME_UNSET else queue.startPositionMs

        // Only the picture and the subtitles; the controls are our own Compose code (PlayerControls).
        playerView = PlayerView(this).apply {
            useController = false
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setShutterBackgroundColor(Color.BLACK)
            subtitleView?.let(::styleSubtitles)
        }

        setContent {
            AppTheme {
                val favorites by app.storage.favorites.collectAsState()
                val autoNextSeconds by app.storage.autoNextSeconds.collectAsState()
                AndroidView(factory = { playerView }, modifier = Modifier.fillMaxSize())
                player?.let { exo ->
                    PlayerControls(
                        player = exo,
                        queue = queue,
                        onExit = { finish() },
                        // Subtitles move up when the controls are on screen, so they don't touch.
                        onControlsVisible = { visible -> playerView.subtitleView?.setBottomPaddingFraction(if (visible) 0.26f else 0.08f) },
                        onNextEpisode = { nextEpisode() },
                        onMoreEpisodes = {
                            app.pendingSeriesDetail = queue.intro?.seriesKey
                            finish()
                        },
                        isFavorite = queue.intro?.seriesKey?.let { it in favorites } == true,
                        onToggleFavorite = { queue.intro?.seriesKey?.let(app.storage::toggleFavorite) },
                        loadSegments = ::loadSegments,
                        learnedIntro = { item ->
                            item.seriesId?.let(app.storage::learnedIntro)?.let { (start, end) -> SkipSegment(SegmentType.INTRO, start, end) }
                        },
                        autoNextMs = autoNextSeconds * 1000L,
                        timeshift = timeshift,
                    )
                }
            }
        }
    }

    /** White subtitles with a shadow, without a black bar, in the app's font. */
    private fun styleSubtitles(view: SubtitleView) {
        view.setApplyEmbeddedStyles(false)
        view.setApplyEmbeddedFontSizes(false)
        view.setStyle(
            CaptionStyleCompat(
                Color.WHITE, Color.TRANSPARENT, Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW, Color.BLACK,
                ResourcesCompat.getFont(this, R.font.figtree_500),
            ),
        )
        view.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * 1.2f)
        view.setBottomPaddingFraction(0.08f)
    }

    override fun onStart() {
        super.onStart()
        if (::queue.isInitialized) initPlayer()
    }

    override fun onStop() {
        super.onStop()
        releasePlayer()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("index", resumeIndex)
        outState.putLong("position", resumePosition)
        if (::queue.isInitialized) runCatching { queueFile().writeText(queue.toJson()) }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Closed normally: the saved queue is no longer needed (it also contains the stream URLs).
        if (isFinishing) queueFile().delete()
    }

    private fun queueFile() = java.io.File(cacheDir, "player-queue.json")

    private fun restoreQueue(): PlaybackQueue? =
        runCatching { playbackQueueFromJson(queueFile().readText()) }.getOrNull()

    private suspend fun loadSegments(item: PlayItem): List<SkipSegment> {
        val tmdb = item.tmdbId ?: return emptyList()
        return app.introDb.episode(tmdb, item.season ?: return emptyList(), item.episode ?: return emptyList())
    }

    /** Learns the intro of a series from seeking forward at the start of an episode. */
    private val introLearner = IntroLearner { start, end ->
        currentItem()?.takeIf { it.kind == Kind.EPISODE }?.seriesId?.let { app.storage.saveLearnedIntro(it, start, end) }
    }

    private var frameRate: FrameRateMatcher? = null

    /** Media item for which the "can't play this sound" notice was already shown. */
    private var audioNoticeFor: String? = null

    private fun initPlayer() {
        val dataSource = OkHttpDataSource.Factory(app.http).setUserAgent(App.USER_AGENT)
        val minutes = app.storage.timeshiftMinutes.value
        val shift = if (queue.isLive && minutes > 0) LiveTimeshift(this, app.http, App.USER_AGENT, minutes * 60_000L) else null
        timeshift = shift
        val exo = ExoPlayer.Builder(this, playerRenderersFactory(this, app.storage.surroundPassthrough.value))
            .setMediaSourceFactory(DefaultMediaSourceFactory(shift?.dataSourceFactory(dataSource) ?: dataSource))
            .setLoadControl(fastStartLoadControl())
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(30_000)
            .setAudioAttributes(mediaAudioAttributes, /* handleAudioFocus = */ true)
            .build()
        // Turn on subtitles in the app's language automatically if available (not for English: the
        // audio is usually English already); audio in the original language.
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setPreferredTextLanguage(I18n.language.takeIf { it != AppLanguage.EN }?.code)
            .build()
        playerView.player = exo
        // TV refresh rate to the video's frame rate (Settings).
        if (app.storage.matchFrameRate.value) {
            frameRate = FrameRateMatcher(this).also(exo::setVideoFrameMetadataListener)
        }

        exo.setMediaItems(queue.items.map { toMediaItem(it, it.url) }, resumeIndex, resumePosition)
        exo.repeatMode = if (queue.isLive) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        exo.addListener(object : Player.Listener {
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (reason != Player.DISCONTINUITY_REASON_SEEK || queue.isLive) return
                if (oldPosition.mediaItemIndex != newPosition.mediaItemIndex) return
                introLearner.onSeek(oldPosition.positionMs, newPosition.positionMs, android.os.SystemClock.elapsedRealtime())
            }

            override fun onTracksChanged(tracks: Tracks) {
                // No audio track this device can play (often Dolby or DTS on cheap boxes): say so, once per video.
                val name = unsupportedAudioName(tracks) ?: return
                val key = exo.currentMediaItem?.mediaId
                if (key == audioNoticeFor) return
                audioNoticeFor = key
                Toast.makeText(this@PlayerActivity, S.audioUnsupported(name), Toast.LENGTH_LONG).show()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                introLearner.reset()
                frameRate?.reset()
                // Only reset the attempts; which channels already got the other format is kept
                // (a replaced item also causes a transition, and must not fall back again then).
                recovery.onPlaying()
                // Automatically on to the next episode: the previous one is finished.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && !queue.isLive) {
                    finishItem(exo.currentMediaItemIndex - 1)
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) recovery.onPlaying()
                if (state == Player.STATE_ENDED && !queue.isLive) {
                    saveProgress()
                    finish()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                // The stream dropped out and came back: the recording plays on from there.
                if (timeshift?.handleError(exo, error) == true) return
                val item = queue.items.getOrNull(exo.currentMediaItemIndex) ?: return
                when (val action = recovery.onError(item.key, item.fallbackUrl, queue.isLive, error.errorCode)) {
                    is StreamRecovery.Action.UseFallback -> {
                        exo.replaceMediaItem(exo.currentMediaItemIndex, toMediaItem(item, action.url))
                        exo.prepare()
                        exo.play()
                        return
                    }
                    // Network stall: wait a moment and try again; a movie continues where it was.
                    is StreamRecovery.Action.Retry -> {
                        handler.postDelayed({
                            if (player === exo) {
                                if (action.toLiveEdge) exo.seekToDefaultPosition()
                                exo.prepare()
                                exo.play()
                            }
                        }, action.delayMs)
                        return
                    }
                    StreamRecovery.Action.GiveUp -> Unit
                }
                Toast.makeText(
                    this@PlayerActivity,
                    S.playbackFailed(error.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ')),
                    Toast.LENGTH_LONG,
                ).show()
            }
        })
        exo.playWhenReady = true
        exo.prepare()
        player = exo
        session = PlaybackSession(this, exo)
        handler.postDelayed(saveTicker, 10_000)
    }

    private fun releasePlayer() {
        handler.removeCallbacks(saveTicker)
        val exo = player ?: return
        frameRate?.let {
            exo.clearVideoFrameMetadataListener(it)
            it.restore()
        }
        frameRate = null
        saveProgress()
        // Only update when leaving: otherwise "Recently watched" shifts while zapping.
        currentItem()?.takeIf { it.kind == Kind.LIVE }?.let { app.storage.addRecentLive(it.key) }
        resumeIndex = exo.currentMediaItemIndex
        resumePosition = if (queue.isLive) C.TIME_UNSET else exo.currentPosition.coerceAtLeast(0)
        player = null
        session?.release()
        session = null
        playerView.player = null
        exo.release()
        timeshift?.release()
        timeshift = null
    }

    private fun toMediaItem(item: PlayItem, url: String): MediaItem {
        val builder = MediaItem.Builder()
            .setMediaId(item.key)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setSubtitle(item.subtitle).build())
        if (item.kind == Kind.LIVE) timeshift.liveMediaItem(builder, url) else builder.setUri(url)
        if (url.endsWith(".m3u8")) builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        return builder.build()
    }

    private fun currentItem(): PlayItem? = player?.let { queue.items.getOrNull(it.currentMediaItemIndex) }

    private fun saveProgress() {
        val exo = player ?: return
        val item = currentItem() ?: return
        if (item.kind != Kind.MOVIE && item.kind != Kind.EPISODE) return
        val duration = exo.duration
        if (duration == C.TIME_UNSET || duration <= 0) return
        val position = exo.currentPosition
        app.storage.saveProgress(
            Progress(
                key = item.key,
                title = item.title,
                subtitle = item.subtitle,
                image = item.image,
                ext = item.ext,
                seriesId = item.seriesId,
                positionMs = position,
                durationMs = duration,
                updatedAt = System.currentTimeMillis(),
            )
        )
        if (position >= duration * 0.93) queueNextUp(exo.currentMediaItemIndex)
    }

    /** To the next episode (also in the next season); the current one counts as finished. */
    private fun nextEpisode() {
        val exo = player ?: return
        val index = exo.currentMediaItemIndex
        if (index >= queue.items.size - 1) return
        // Skipping halfway is not "finished": then only save the position.
        if (exo.duration > 0 && exo.currentPosition >= exo.duration * 0.93) finishItem(index) else saveProgress()
        exo.seekToNextMediaItem()
        exo.play()
    }

    private fun finishItem(index: Int) {
        val item = queue.items.getOrNull(index) ?: return
        app.storage.markFinished(item.key)
        queueNextUp(index)
    }

    /** Queues the next episode in "Continue watching" for series. */
    private fun queueNextUp(index: Int) {
        if (queue.items.getOrNull(index)?.kind != Kind.EPISODE) return
        val next = queue.items.getOrNull(index + 1)?.takeIf { it.kind == Kind.EPISODE } ?: return
        if (app.storage.progressFor(next.key) != null) return
        app.storage.saveNextUp(
            Progress(next.key, next.title, next.subtitle, next.image, next.ext, next.seriesId, 0, 0, System.currentTimeMillis()),
        )
    }

}
