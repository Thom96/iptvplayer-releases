package nl.iptvplayer.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import nl.iptvplayer.app.i18n.S
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem as ExoItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.iptvplayer.app.App
import nl.iptvplayer.app.AppViewModel
import nl.iptvplayer.app.data.Kind
import nl.iptvplayer.app.data.Library
import nl.iptvplayer.app.data.MediaItem
import nl.iptvplayer.app.data.TextMatch
import nl.iptvplayer.app.player.PlaybackSession
import nl.iptvplayer.app.player.StreamRecovery
import nl.iptvplayer.app.player.FrameRateMatcher
import nl.iptvplayer.app.player.fastStartLoadControl
import nl.iptvplayer.app.player.timeshift.LiveTimeshift
import nl.iptvplayer.app.player.timeshift.TimeshiftBar
import nl.iptvplayer.app.player.timeshift.liveMediaItem
import nl.iptvplayer.app.player.timeshift.rememberTimeshiftState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.withFrameNanos
import nl.iptvplayer.app.data.LiveGroups
import nl.iptvplayer.app.data.LiveGroup
import nl.iptvplayer.app.i18n.appLocale
import nl.iptvplayer.app.i18n.I18n
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import androidx.tv.material3.MaterialTheme



private const val CAT_FAV = "__fav__"
private const val CAT_RECENT = "__recent__"
private const val CAT_ALL = "__all__"
private const val PREVIEW_DELAY_MS = 500L

/** Height (fraction of the list) where the focused channel stays. */
private const val CHANNEL_PIVOT = 0.35f

private class ChannelListPosition(val index: Int, val offset: Int, val focusedKey: String?)

private val liveCategoryMemory = java.util.WeakHashMap<Library, HashMap<String, ChannelListPosition>>()
private val GROUP_WIDTH = 190.dp
private val SUB_WIDTH = 200.dp
private val CHANNEL_WIDTH = 380.dp

/** First column of the categories: a special list, a single category ([catId]) or a country ([group]). */
private class GroupEntry(val key: String, val label: String, val count: Int, val catId: String?, val group: LiveGroup? = null)
private val ARROWS = setOf(FocusDirection.Up, FocusDirection.Down, FocusDirection.Left, FocusDirection.Right)


/**
 * Live TV, with at the top a choice between the channel list and the TV guide ([LiveGuide]).
 * Channel list: the picture fills the tab, with the channels (and what's on now) on the left; Left opens the
 * categories, grouped per country.
 * OK = the same picture full screen; there you zap with up/down and Back takes you to the list again.
 * One player serves the preview in both views and full screen.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun LiveTab(vm: AppViewModel, library: Library) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val client = vm.client ?: return
    val scope = rememberCoroutineScope()
    val favorites by vm.storage.favorites.collectAsState()
    val recentKeys by vm.storage.recentLive.collectAsState()
    val all = vm.library ?: library
    val fullscreen = vm.liveFullscreen

    // ---------- Categories and channels ----------

    val counts = remember(library) { library.live.groupingBy { it.categoryId }.eachCount() }
    val providerCats = remember(library) { library.liveCategories.filter { (counts[it.id] ?: 0) > 0 } }
    val favChannels = remember(favorites, all) { favorites.mapNotNull { all.byKey[it] }.filter { it.kind == Kind.LIVE } }
    val recentChannels = remember(recentKeys, all) { recentKeys.mapNotNull { all.byKey[it] } }

    var selectedCat by rememberSaveable { mutableStateOf(CAT_ALL) }
    val catEntries = remember(favChannels, recentChannels, library, providerCats, counts) {
        buildList {
            if (favChannels.isNotEmpty()) add(Triple(CAT_FAV, S.tabFavorites, favChannels.size))
            if (recentChannels.isNotEmpty()) add(Triple(CAT_RECENT, S.recentlyWatched, recentChannels.size))
            add(Triple(CAT_ALL, S.allChannels, library.live.size))
            providerCats.forEach { add(Triple(it.id, TextMatch.displayTitle(it.name), counts[it.id] ?: 0)) }
        }
    }
    val channels = remember(selectedCat, library, favChannels, recentChannels) {
        when (selectedCat) {
            CAT_FAV -> favChannels
            CAT_RECENT -> recentChannels
            CAT_ALL -> library.live
            else -> library.live.filter { it.categoryId == selectedCat }
        }
    }
    val channelListState = rememberLazyListState()
    // Per category: scroll position and the channel you were on. Survives switching tabs.
    val catMemory = remember(library) { liveCategoryMemory.getOrPut(library) { HashMap() } }

    var focusedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var playingKey by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingFocusKey by remember { mutableStateOf<String?>(null) }
    /** Category in which [focusedKey] was focused. */
    var focusedCat by rememberSaveable { mutableStateOf<String?>(null) }
    val focused = focusedKey?.let { all.byKey[it] }
    val playing = playingKey?.let { all.byKey[it] }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            // Every 10 s, so the progress bars next to the channels stay current.
            delay(10_000)
            now = System.currentTimeMillis()
        }
    }

    // ---------- Player (one player for both preview and full screen) ----------

    // Pause and rewind: the channel is recorded on the device while it plays (off in Settings = direct).
    val timeshift = remember {
        val minutes = vm.storage.timeshiftMinutes.value
        if (minutes > 0) LiveTimeshift(context, app.http, App.USER_AGENT, minutes * 60_000L) else null
    }
    val player = remember {
        val dataSource = OkHttpDataSource.Factory(app.http).setUserAgent(App.USER_AGENT)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(timeshift?.dataSourceFactory(dataSource) ?: dataSource))
            .setLoadControl(fastStartLoadControl())
            .build()
    }
    // TV refresh rate to the channel's frame rate (Settings), only in full screen: switching blanks the screen.
    val matchFrameRate by vm.storage.matchFrameRate.collectAsState()
    val frameRate = remember(matchFrameRate) { if (matchFrameRate) context.findActivity()?.let(::FrameRateMatcher) else null }
    DisposableEffect(player, frameRate) {
        frameRate?.let(player::setVideoFrameMetadataListener)
        onDispose {
            frameRate?.let {
                player.clearVideoFrameMetadataListener(it)
                it.restore()
            }
        }
    }
    LaunchedEffect(frameRate, fullscreen) { frameRate?.active = fullscreen }
    var playError by remember { mutableStateOf(false) }
    val recovery = remember { StreamRecovery() }
    var retryJob by remember { mutableStateOf<Job?>(null) }
    val currentPlaying by rememberUpdatedState(playing)

    fun exoItem(url: String) = timeshift.liveMediaItem(ExoItem.Builder(), url)
        .apply { if (url.endsWith(".m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8) }
        .build()

    var startedAt by remember { mutableLongStateOf(0L) }

    fun play(ch: MediaItem) {
        if (playingKey == ch.key && player.playbackState != Player.STATE_IDLE && !playError) return
        playingKey = ch.key
        playError = false
        recovery.reset(ch.key)
        frameRate?.reset()
        startedAt = SystemClock.elapsedRealtime()
        player.setMediaItem(exoItem(vm.liveUrl(ch.id)))
        player.prepare()
        player.play()
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                Log.i("IPTV", "First frame after ${SystemClock.elapsedRealtime() - startedAt} ms (${vm.liveFormat})")
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) recovery.onPlaying()
            }

            override fun onPlayerError(error: PlaybackException) {
                // The stream dropped out and came back: the recording plays on from there.
                if (timeshift?.handleError(player, error) == true) return
                val ch = currentPlaying ?: return
                when (val action = recovery.onError(ch.key, vm.liveUrl(ch.id, alternative = true), live = true, error.errorCode)) {
                    // If the chosen format doesn't work, try the other one (ts <-> m3u8).
                    is StreamRecovery.Action.UseFallback -> {
                        player.setMediaItem(exoItem(action.url))
                        player.prepare()
                        player.play()
                    }
                    // Network stall: wait a moment and restart the same channel.
                    is StreamRecovery.Action.Retry -> {
                        val key = ch.key
                        retryJob = scope.launch {
                            delay(action.delayMs)
                            if (playingKey == key && !playError) {
                                if (action.toLiveEdge) player.seekToDefaultPosition()
                                player.prepare()
                                player.play()
                            }
                        }
                    }
                    StreamRecovery.Action.GiveUp -> playError = true
                }
            }
        }
        player.addListener(listener)
        val session = context.findActivity()?.let { PlaybackSession(it, player) }
        onDispose {
            player.removeListener(listener)
            session?.release()
            player.release()
            timeshift?.release()
            vm.liveFullscreen = false
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        // Left via the Home button during full screen: still save the zapped channel as recent.
        if (vm.liveFullscreen) playingKey?.let(vm.storage::addRecentLive)
        retryJob?.cancel() // otherwise a scheduled restart starts the channel in the background
        player.stop()
        timeshift?.stopRecording() // frees the connection; playing again starts a new recording
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (player.mediaItemCount > 0) {
            player.prepare()
            player.play()
        }
    }

    // Only start the preview when you stay on a channel for a moment.
    LaunchedEffect(focusedKey) {
        val ch = focused ?: return@LaunchedEffect
        if (vm.liveFullscreen) return@LaunchedEffect
        delay(PREVIEW_DELAY_MS)
        while (HeldKey.isHeld) delay(100) // only start the preview once you let go
        play(ch)
    }

    // ---------- Full screen ----------

    var infoTick by remember { mutableIntStateOf(0) }
    var infoVisible by remember { mutableStateOf(false) }
    LaunchedEffect(infoTick) {
        if (infoTick == 0) return@LaunchedEffect
        infoVisible = true
        delay(5_000)
        infoVisible = false
    }

    val shift by rememberTimeshiftState(timeshift, player)
    var paused by remember { mutableStateOf(false) }
    fun togglePause() {
        if (player.isPlaying) player.pause() else player.play()
        paused = !player.playWhenReady
        infoTick++
    }

    fun enterFullscreen(ch: MediaItem) {
        play(ch)
        vm.storage.addRecentLive(ch.key)
        vm.liveFullscreen = true
        infoTick++
    }

    fun zap(delta: Int) {
        if (channels.isEmpty()) return
        val idx = channels.indexOfFirst { it.key == playingKey }.coerceAtLeast(0)
        val next = channels[(idx + delta).mod(channels.size)]
        focusedKey = next.key
        paused = false
        play(next)
        infoTick++
    }

    BackHandler(enabled = fullscreen) {
        // Only update when leaving: otherwise "Recently watched" shifts while zapping.
        playingKey?.let(vm.storage::addRecentLive)
        vm.liveFullscreen = false
        player.play()
        paused = false
        pendingFocusKey = playingKey
        val idx = channels.indexOfFirst { it.key == playingKey }
        if (idx >= 0) scope.launch { channelListState.scrollToItem(idx) }
    }
    // Rewound: Back first returns to live (registered later, so it goes first).
    BackHandler(enabled = fullscreen && shift?.shiftedByUser == true) {
        timeshift?.goLive(player)
        player.play()
        paused = false
        infoTick++
    }

    // ---------- Layout ----------

    val catFocus = rememberListFocusMemory()
    val subFocus = rememberListFocusMemory()
    val channelFocus = rememberListFocusMemory()
    val guideCatFocus = rememberListFocusMemory()
    val channelListFocus = remember { FocusRequester() }
    val groupListFocus = remember { FocusRequester() }
    val subListFocus = remember { FocusRequester() }

    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var previewRect by remember { mutableStateOf<Rect?>(null) }
    /** Marks the box where the preview picture goes in the TV guide. */
    val previewBox = Modifier.onGloballyPositioned { c -> rootCoords?.let { previewRect = it.localBoundingBoxOf(c) } }

    var guideMode by rememberSaveable { mutableStateOf(false) }
    val listTabFocus = remember { FocusRequester() }
    val guideTabFocus = remember { FocusRequester() }

    // Categories: first column = Favourites, Recent, All and the provider's categories grouped per country
    // ("NL | Sport" and "NL | News" become "Netherlands" with "Sport" and "News"); second column = the
    // categories of the focused country. Hidden behind Left, so the picture gets the room.
    val groups = remember(providerCats) { LiveGroups.group(providerCats) }
    val groupEntries = remember(groups, favChannels, recentChannels, library, counts, I18n.language) {
        buildList {
            if (favChannels.isNotEmpty()) add(GroupEntry(CAT_FAV, S.tabFavorites, favChannels.size, CAT_FAV))
            if (recentChannels.isNotEmpty()) add(GroupEntry(CAT_RECENT, S.recentlyWatched, recentChannels.size, CAT_RECENT))
            add(GroupEntry(CAT_ALL, S.allChannels, library.live.size, CAT_ALL))
            groups.forEach { g ->
                val n = g.categories.sumOf { counts[it.category.id] ?: 0 }
                if (g.isGroup) add(GroupEntry(g.key, LiveGroups.countryName(g.code!!, appLocale), n, null, g))
                else {
                    // A country with just one category shows as the country ("United Kingdom", not a bare "General").
                    val label = LiveGroups.countryOf(g.name)?.let { (code, _) -> LiveGroups.countryName(code, appLocale) }
                        ?: TextMatch.displayTitle(g.name)
                    add(GroupEntry(g.key, label, n, g.categories.first().category.id))
                }
            }
        }
    }
    val selectedGroup = groupEntries.firstOrNull { it.catId == selectedCat || it.group?.categories?.any { s -> s.category.id == selectedCat } == true }
    var shownGroupKey by remember { mutableStateOf<String?>(null) }
    val shownGroup = groupEntries.firstOrNull { it.key == (shownGroupKey ?: selectedGroup?.key) }
    var catOpen by remember { mutableStateOf(false) }
    var groupsHaveFocus by remember { mutableStateOf(false) }

    fun selectCategory(id: String) {
        if (selectedCat == id) return
        catMemory[selectedCat] = ChannelListPosition(
            channelListState.firstVisibleItemIndex,
            channelListState.firstVisibleItemScrollOffset,
            if (focusedCat == selectedCat) focusedKey else catMemory[selectedCat]?.focusedKey,
        )
        selectedCat = id
        val saved = catMemory[id]
        scope.launch { channelListState.scrollToItem(saved?.index ?: 0, saved?.offset ?: 0) }
    }

    fun closeCategories() {
        catOpen = false
        shownGroupKey = null
        scope.launch { channelListFocus.requestSafely() }
    }

    // Opening: focus on the chosen category (in the second column if it belongs to a country).
    LaunchedEffect(catOpen) {
        if (!catOpen) return@LaunchedEffect
        shownGroupKey = null
        withFrameNanos { }
        if (selectedGroup?.group != null) subListFocus.requestSafely() else groupListFocus.requestSafely()
    }
    BackHandler(enabled = catOpen && !fullscreen) { closeCategories() }

    val breadcrumb = when {
        selectedGroup == null -> S.allChannels
        selectedGroup.group != null -> {
            val sub = selectedGroup.group.categories.firstOrNull { it.category.id == selectedCat }
            "${selectedGroup.label}  ›  ${sub?.let { TextMatch.displayTitle(it.label) }.orEmpty()}"
        }
        else -> selectedGroup.label
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoords = it }
            .onPreviewKeyEvent { e ->
                if (!vm.liveFullscreen || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionUp, Key.ChannelUp -> { zap(-1); true }
                    Key.DirectionDown, Key.ChannelDown -> { zap(1); true }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause ->
                        { if (shift != null) togglePause() else infoTick++; true }
                    Key.DirectionLeft, Key.MediaRewind -> { timeshift?.seekBy(player, -LiveTimeshift.STEP_MS); infoTick++; true }
                    Key.DirectionRight, Key.MediaFastForward -> { timeshift?.seekBy(player, LiveTimeshift.STEP_MS); infoTick++; true }
                    else -> false
                }
            },
    ) {
        if (!guideMode && !fullscreen) {
            // The picture fills the tab; a dark shade on the left keeps the lists readable.
            val reach by animateFloatAsState(if (catOpen) 0.9f else 0.62f, label = "shade")
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        0f to Palette.background.copy(alpha = 0.96f),
                        reach * 0.62f to Palette.background.copy(alpha = 0.9f),
                        reach to Color.Transparent,
                    ),
                ),
            )
            // A soft shade in the bottom right corner for the info over the picture.
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            listOf(Palette.background.copy(alpha = 0.85f), Color.Transparent),
                            center = Offset(size.width, size.height),
                            radius = size.width * 0.45f,
                        ),
                    )
                },
            )
            val info = focused ?: playing
            if (info != null && !catOpen) {
                NowInfo(vm, info, isLive = info.key == playingKey, now = now, modifier = Modifier.align(Alignment.BottomEnd))
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                // From the side rail straight into the channel list (where you were).
                .focusProperties { enter = { if (guideMode) FocusRequester.Default else channelFocus.target ?: channelListFocus } }
                .focusGroup()
                .alpha(if (fullscreen) 0f else 1f)
                .padding(start = if (guideMode) 32.dp else 24.dp, end = 32.dp, top = 4.dp),
        ) {
        // Channels or TV guide. Coming up from below always lands on the active one; focus = select.
        Row(
            Modifier
                .focusProperties { enter = { if (guideMode) guideTabFocus else listTabFocus } }
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChipButton(
                text = S.channels,
                selected = !guideMode,
                onClick = { guideMode = false },
                modifier = Modifier.focusRequester(listTabFocus).onFocusChanged { if (it.isFocused) { guideMode = false; catOpen = false } },
            )
            ChipButton(
                text = S.tabGuide,
                selected = guideMode,
                onClick = { guideMode = true },
                modifier = Modifier.focusRequester(guideTabFocus).onFocusChanged { if (it.isFocused) { guideMode = true; catOpen = false } },
            )
        }
        Spacer(Modifier.height(10.dp))

        if (guideMode) {
            LiveGuide(
                vm = vm,
                channels = channels,
                previewBox = previewBox,
                onPreview = { ch ->
                    focusedKey = ch.key
                    focusedCat = selectedCat
                    play(ch)
                },
                onWatchLive = ::enterFullscreen,
                categories = {
                    // Coming from above or below lands on the chosen category, not on whatever is nearest.
                    LazyRow(Modifier.enterFocusAt(guideCatFocus), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(catEntries, key = { it.first }) { (id, name, _) ->
                            ChipButton(
                                text = name,
                                selected = selectedCat == id,
                                onClick = { selectCategory(id) },
                                modifier = Modifier
                                    .onFocusChanged { if (it.isFocused) selectCategory(id) }
                                    .listFocusTarget(guideCatFocus, selectedCat == id),
                            )
                        }
                    }
                },
            )
        } else {
        // Where you are, e.g. "Netherlands › Sport · 12 channels".
        Row(Modifier.padding(start = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(breadcrumb, style = MaterialTheme.typography.titleSmall, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "  ·  ${S.channelCount(formatCount(channels.size))}",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.textMuted,
                maxLines = 1,
            )
        }
        Row(
            Modifier
                .weight(1f)
                // With the arrow keys the focus must not leave the lists to the side rail (you'd switch tabs by
                // accident); that goes with Back. Up goes to "Channels / TV guide"; left from the first category
                // column goes to the side rail (which puts focus on this tab).
                .focusProperties {
                    exit = {
                        val allowed = it == FocusDirection.Up || (it == FocusDirection.Left && groupsHaveFocus)
                        if (it in ARROWS && !allowed) FocusRequester.Cancel else FocusRequester.Default
                    }
                }
                .focusGroup(),
        ) {
            if (catOpen) {
                // Column 1: Favourites, Recent, All, countries and single categories.
                LazyColumn(
                    Modifier
                        .width(GROUP_WIDTH)
                        .fillMaxHeight()
                        .onFocusChanged { groupsHaveFocus = it.hasFocus }
                        .focusRequester(groupListFocus)
                        .enterFocusAt(catFocus),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(groupEntries, key = { it.key }) { entry ->
                        val chosen = entry.key == selectedGroup?.key
                        ChipButton(
                            text = entry.label,
                            selected = chosen,
                            onClick = { entry.catId?.let(::selectCategory); if (entry.catId != null) closeCategories() else scope.launch { subListFocus.requestSafely() } },
                            trailing = if (entry.group == null) formatCount(entry.count) else "›",
                            fill = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        shownGroupKey = entry.key
                                        entry.catId?.let(::selectCategory)
                                    }
                                }
                                .listFocusTarget(catFocus, chosen),
                        )
                    }
                }
                // Column 2: the categories of the focused country.
                val subs = shownGroup?.group?.categories
                if (subs != null) {
                    Spacer(Modifier.width(8.dp))
                    LazyColumn(
                        Modifier.width(SUB_WIDTH).fillMaxHeight().focusRequester(subListFocus).enterFocusAt(subFocus),
                        contentPadding = PaddingValues(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        // Entering a country you are not in starts at its first category, not at the nearest one.
                        val chosenInside = subs.any { it.category.id == selectedCat }
                        itemsIndexed(subs, key = { _, it -> it.category.id }) { i, sub ->
                            val id = sub.category.id
                            ChipButton(
                                text = TextMatch.displayTitle(sub.label),
                                selected = selectedCat == id,
                                onClick = { selectCategory(id); closeCategories() },
                                trailing = formatCount(counts[id] ?: 0),
                                fill = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { if (it.isFocused) selectCategory(id) }
                                    .listFocusTarget(subFocus, if (chosenInside) selectedCat == id else i == 0),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
            }

            // Channels. The focused channel stays at the same height and the list slides underneath; holding an
            // arrow key moves at a calm pace. Left opens the categories; entering the list closes them again.
            val channelTarget = if (focusedCat == selectedCat) focusedKey else catMemory[selectedCat]?.focusedKey ?: playingKey
            val pivot = remember(channelListState) {
                PivotBringIntoView(CHANNEL_PIVOT, { channelListState.canScrollBackward }, { channelListState.canScrollForward })
            }
            CompositionLocalProvider(LocalBringIntoViewSpec provides pivot) {
            LazyColumn(
                Modifier
                    .width(CHANNEL_WIDTH)
                    .fillMaxHeight()
                    .alpha(if (catOpen) 0.5f else 1f)
                    .onFocusChanged { if (it.hasFocus && catOpen) { catOpen = false; shownGroupKey = null } }
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft && !catOpen) {
                            catOpen = true
                            true
                        } else {
                            false
                        }
                    }
                    .calmHeldKeys()
                    .focusRequester(channelListFocus)
                    .enterFocusAt(channelFocus),
                state = channelListState,
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(channels, key = { _, ch -> ch.key }) { index, ch ->
                    ChannelRow(
                        channel = ch,
                        number = if (ch.num > 0) ch.num else index + 1,
                        nowShowing = vm.epg[ch.id]?.firstOrNull { it.isNow(now) },
                        now = now,
                        isPlaying = ch.key == playingKey,
                        isFavorite = ch.key in favorites,
                        requestFocus = pendingFocusKey == ch.key,
                        onFocusRequested = { pendingFocusKey = null },
                        onFocused = {
                            focusedKey = ch.key
                            focusedCat = selectedCat
                        },
                        onClick = { enterFullscreen(ch) },
                        onLongClick = { vm.storage.toggleFavorite(ch.key) },
                        modifier = Modifier.listFocusTarget(channelFocus, ch.key == channelTarget),
                    )
                    LaunchedEffect(ch.id) {
                        delay(250)
                        // While an arrow key is held the list flies past: only fetch the guide where you stop.
                        while (HeldKey.isHeld) delay(100)
                        vm.loadEpg(ch.id)
                    }
                }
            }
            }
        }
        if (!catOpen) {
            Text(
                "◀  ${S.categories}",
                style = MaterialTheme.typography.labelMedium,
                color = Palette.textMuted,
                modifier = Modifier.padding(start = 14.dp, top = 6.dp, bottom = 14.dp),
            )
        }
        }
        }

        // Player layer: lies over the preview box, or over the whole screen. Same view = no reloading.
        val rect = previewRect
        val density = LocalDensity.current
        val behindLists = !guideMode && !fullscreen
        val layer = when {
            fullscreen || behindLists -> Modifier.fillMaxSize()
            rect != null -> with(density) {
                Modifier
                    .offset { IntOffset(rect.left.toInt(), rect.top.toInt()) }
                    .size(rect.width.toDp(), rect.height.toDp())
            }
            else -> Modifier.size(0.dp)
        }
        Box(
            layer
                // Same view in every mode (no reloading); in the channel list it lies behind the lists.
                .zIndex(if (behindLists) -1f else 1f)
                .background(if (behindLists && playingKey == null) Palette.background else Palette.video)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        if (vm.liveFullscreen) infoTick++ else currentPlaying?.let(::enterFullscreen)
                    })
                },
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        this.player = player
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        isFocusable = false
                        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            when {
                playError -> CenterNote(S.channelUnavailable)
                playingKey == null && guideMode && !fullscreen -> CenterNote(S.previewHint)
            }
            val liveShift = shift
            // While paused or rewound the bar stays, so you can see how far behind live you are. Behind because
            // the stream stalled is caught up by itself and needs no bar.
            val keepInfo = liveShift != null && (paused || liveShift.shiftedByUser)
            if (fullscreen && (infoVisible || keepInfo) && playing != null) {
                FullscreenInfo(
                    playing, vm.epg[playing.id].orEmpty(), now, channels.indexOfFirst { it.key == playing.key },
                    hint = if (liveShift != null) S.timeshiftKeys else S.zapHint,
                ) {
                    if (liveShift != null) {
                        Spacer(Modifier.height(16.dp))
                        TimeshiftBar(liveShift)
                    }
                }
            }
        }
    }
}
