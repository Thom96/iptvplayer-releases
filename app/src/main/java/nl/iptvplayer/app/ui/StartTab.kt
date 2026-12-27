package nl.iptvplayer.app.ui

import nl.iptvplayer.app.i18n.S
import nl.iptvplayer.app.i18n.appLocale
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import nl.iptvplayer.app.AppViewModel
import nl.iptvplayer.app.data.Kind
import nl.iptvplayer.app.data.Library
import nl.iptvplayer.app.data.MediaItem
import nl.iptvplayer.app.data.Progress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import nl.iptvplayer.app.i18n.formatRating
import nl.iptvplayer.app.i18n.META_SEPARATOR

internal val REMOVE_HINT: String get() = S.removeHint

/** Something the user wants to remove from a list; confirmed first. */
internal class Removal(val title: String, val remove: () -> Unit)

/**
 * Home, as on the large streaming apps: a big picture at the top with what you were last watching (or, on a fresh
 * install, the newest movie), and below it rows for continue watching, recent channels, new series and new movies.
 */
@Composable
fun StartTab(vm: AppViewModel, library: Library) {
    val context = LocalContext.current
    val progress by vm.storage.progress.collectAsState()
    val recentKeys by vm.storage.recentLive.collectAsState()
    val favorites by vm.storage.favorites.collectAsState()
    val restorer = rememberFocusRestorer()
    var removal by remember { mutableStateOf<Removal?>(null) }

    // Recently watched and continue watching come from the full library, separate from the language filter.
    val all = vm.library ?: library
    val recentLive = remember(recentKeys, all) { recentKeys.mapNotNull { all.byKey[it] } }
    val now = rememberMinuteClock()
    LaunchedEffect(recentLive) { recentLive.take(12).forEach { vm.loadEpg(it.id) } }
    val continueRow = remember(progress) { progress.sortedByDescending { it.updatedAt } }
    val newMovies = library.newestMovies
    val newSeries = library.newestSeries

    // After watching, the last watched channel is at the front; the focus moves along instead of staying in the old place.
    val recentRow = rememberLazyListState()
    val firstRecentFocus = remember { FocusRequester() }
    val firstRecent = recentLive.firstOrNull()?.key
    var seenFirstRecent by remember { mutableStateOf(firstRecent) }
    LaunchedEffect(firstRecent) {
        if (firstRecent == seenFirstRecent) return@LaunchedEffect
        seenFirstRecent = firstRecent
        if (firstRecent == null) return@LaunchedEffect
        recentRow.scrollToItem(0)
        firstRecentFocus.requestSafely()
    }

    val latest = continueRow.firstOrNull()
    val featured = if (latest == null) newMovies.firstOrNull() else null

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        if (latest != null) {
            item(key = "hero") {
                ContinueHero(vm, all, latest, onPlay = { vm.resume(context, latest) }, buttonModifier = Modifier.restoreFocus(restorer, "hero"))
            }
        } else if (featured != null) {
            item(key = "hero") {
                FeaturedHero(
                    vm, featured,
                    onPlay = { vm.playMovie(context, featured, featured.ext, fromStart = true) },
                    onDetails = { vm.open(featured, context) },
                    buttonModifier = Modifier.restoreFocus(restorer, "hero"),
                )
            }
        }

        section(S.continueWatching, continueRow, { it.key }, hint = REMOVE_HINT, id = "continue") { _, p ->
            ProgressCard(
                p,
                onClick = { vm.resume(context, p) },
                onLongClick = { removal = Removal(p.title) { vm.storage.removeProgress(p.key) } },
                modifier = Modifier.restoreFocus(restorer, "cw:${p.key}"),
            )
        }

        section(S.channels, recentLive, { it.key }, hint = REMOVE_HINT, id = "live-recent", rowState = recentRow) { i, ch ->
            ChannelCard(
                ch,
                onClick = { vm.playLive(context, recentLive, i) },
                onLongClick = { removal = Removal(ch.title) { vm.storage.removeRecentLive(ch.key) } },
                isFavorite = ch.key in favorites,
                nowShowing = vm.epg[ch.id]?.firstOrNull { it.isNow(now) },
                now = now,
                modifier = Modifier.width(300.dp)
                    .then(if (i == 0) Modifier.focusRequester(firstRecentFocus) else Modifier)
                    .restoreFocus(restorer, "rl:${ch.key}"),
            )
        }

        expandingSection(vm, S.newSeries, "series-new", newSeries, restorer)
        expandingSection(vm, S.newMovies, "movies-new", newMovies, restorer)

        item(key = "status") { StatusLine(vm) }
    }

    removal?.let { r ->
        ConfirmRemoval(r.title, onConfirm = { r.remove(); removal = null }, onDismiss = { removal = null })
    }
}

/** Height of the picture at the top of Home; the first row peeks in below it. */
private val HeroHeight = 318.dp

/**
 * The picture at the top of Home: wide artwork that runs to the right edge and fades into the ground on the left
 * and at the bottom, with the title, a line of facts and the buttons on top of it.
 */
@Composable
private fun Hero(
    image: String?,
    wide: Boolean,
    title: String,
    facts: String?,
    overview: String?,
    buttons: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(HeroHeight)) {
        AsyncImage(
            model = image,
            contentDescription = null,
            contentScale = if (wide) ContentScale.Crop else ContentScale.Fit,
            alignment = Alignment.TopEnd,
            modifier = Modifier.fillMaxHeight().fillMaxWidth(0.8f).align(Alignment.TopEnd),
        )
        // Fade into the ground: fully covered where the picture starts, open towards the right, and towards the
        // rows below, so the picture has no visible edge.
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0.22f to Palette.background,
                    0.46f to Palette.background.copy(alpha = 0.75f),
                    0.78f to Color.Transparent,
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.4f to Color.Transparent, 0.98f to Palette.background),
            ),
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 56.dp, bottom = 22.dp).width(460.dp),
        ) {
            Text(title, style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (facts != null) {
                Spacer(Modifier.height(8.dp))
                Text(facts, style = MaterialTheme.typography.titleMedium, color = Palette.textSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!overview.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(overview, style = MaterialTheme.typography.bodyMedium, color = Palette.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(18.dp))
            buttons()
        }
    }
}

/** Top of Home with the last watched film or episode. Wide artwork from TMDB first, else the provider's. */
@Composable
private fun ContinueHero(vm: AppViewModel, library: Library, p: Progress, onPlay: () -> Unit, buttonModifier: Modifier = Modifier) {
    val context = LocalContext.current
    val item = remember(p.key, library) {
        p.seriesId?.let { library.byKey[MediaItem.keyOf(Kind.SERIES, it)] } ?: library.byKey[p.key]
    }
    var backdrop by remember(p.key) { mutableStateOf(item?.backdrop) }
    var overview by remember(p.key) { mutableStateOf(item?.plot) }
    LaunchedEffect(p.key) {
        if (item == null) return@LaunchedEffect
        fetchTmdb(context, vm.client, series = p.seriesId != null, tmdbId = null, title = item.title, year = item.year)?.let { meta ->
            meta.backdrop?.let { backdrop = it }
            meta.overview?.let { overview = it }
        }
    }
    val facts = when {
        p.durationMs == 0L -> S.nextUp(p.subtitle.orEmpty())
        p.subtitle != null -> "${p.subtitle} · ${S.timeLeft(formatRemaining(p))}"
        else -> S.timeLeft(formatRemaining(p)).replaceFirstChar { it.uppercase(appLocale) }
    }
    Hero(backdrop ?: p.image, wide = backdrop != null, title = p.title, facts = facts, overview = overview) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            ActionButton(S.continueWatching, Icons.Filled.PlayArrow, onClick = onPlay, modifier = buttonModifier, primary = true)
            if (p.durationMs > 0) ProgressBar(p.fraction, Modifier.width(160.dp))
        }
    }
}

/** Top of Home before anything has been watched: the newest movie. */
@Composable
private fun FeaturedHero(vm: AppViewModel, item: MediaItem, onPlay: () -> Unit, onDetails: () -> Unit, buttonModifier: Modifier = Modifier) {
    val context = LocalContext.current
    var backdrop by remember(item.key) { mutableStateOf(item.backdrop) }
    var overview by remember(item.key) { mutableStateOf(item.plot) }
    LaunchedEffect(item.key) {
        fetchTmdb(context, vm.client, series = false, tmdbId = null, title = item.title, year = item.year)?.let { meta ->
            meta.backdrop?.let { backdrop = it }
            meta.overview?.let { overview = it }
        }
    }
    val facts = listOfNotNull(
        item.year?.toString(),
        item.rating.takeIf { it > 0 }?.let { "★ " + formatRating(it) },
    ).joinToString(META_SEPARATOR).ifEmpty { null }
    Hero(backdrop ?: item.image, wide = backdrop != null, title = item.title, facts = facts, overview = overview) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ActionButton(S.play, Icons.Filled.PlayArrow, onClick = onPlay, modifier = buttonModifier, primary = true)
            ActionButton(S.details, Icons.Outlined.Info, onClick = onDetails)
        }
    }
}

@Composable
internal fun ConfirmRemoval(
    title: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    question: String = S.removeQuestion,
    confirmLabel: String = S.remove,
    confirmIcon: ImageVector = Icons.Outlined.Delete,
) {
    val removeButton = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(520.dp)
                .background(Palette.surface, RoundedCornerShape(24.dp))
                .padding(32.dp),
        ) {
            Text(question, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Palette.textMuted)
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ActionButton(confirmLabel, confirmIcon, onClick = onConfirm, modifier = Modifier.focusRequester(removeButton))
                ActionButton(S.cancel, null, onClick = onDismiss)
            }
        }
    }
    LaunchedEffect(Unit) { removeButton.requestSafely() }
}

@Composable
private fun StatusLine(vm: AppViewModel) {
    val account = vm.account
    val expires = account?.expiresAt?.let {
        " · " + S.subscriptionUntil(SimpleDateFormat("d MMMM yyyy", appLocale).format(Date(it * 1000)))
    } ?: ""
    Row(Modifier.padding(start = 56.dp, top = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(if (account != null) Palette.online else Palette.textMuted, CircleShape))
        Spacer(Modifier.width(10.dp))
        Text(
            (if (account != null) S.connected else S.offline) + expires,
            style = MaterialTheme.typography.bodySmall,
            color = Palette.textMuted,
        )
    }
}

@Composable
fun FavoritesTab(vm: AppViewModel, library: Library) {
    val context = LocalContext.current
    val favorites by vm.storage.favorites.collectAsState()
    val watched by vm.storage.watched.collectAsState()
    val restorer = rememberFocusRestorer()
    val items = remember(favorites, library) { favorites.mapNotNull { library.byKey[it] } }
    val live = items.filter { it.kind == Kind.LIVE }
    val movies = items.filter { it.kind == Kind.MOVIE }
    val series = items.filter { it.kind == Kind.SERIES }

    if (items.isEmpty()) {
        CenteredMessage(
            S.noFavorites,
            S.noFavoritesHint,
        )
        return
    }
    val now = rememberMinuteClock()
    LaunchedEffect(live) { live.take(12).forEach { vm.loadEpg(it.id) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        section(S.channels, live, { it.key }) { i, ch ->
            ChannelCard(
                ch, onClick = { vm.playLive(context, live, i) }, isFavorite = true,
                onLongClick = { vm.storage.toggleFavorite(ch.key) },
                nowShowing = vm.epg[ch.id]?.firstOrNull { it.isNow(now) },
                now = now,
                modifier = Modifier.width(300.dp).restoreFocus(restorer, ch.key),
            )
        }
        section(S.tabMovies, movies, { it.key }) { _, m ->
            PosterCard(
                m, onClick = { vm.open(m, context) }, isFavorite = true, isWatched = m.key in watched,
                onLongClick = { vm.storage.toggleFavorite(m.key) },
                modifier = Modifier.restoreFocus(restorer, m.key),
            )
        }
        section(S.tabSeries, series, { it.key }) { _, s ->
            PosterCard(
                s, onClick = { vm.open(s, context) }, isFavorite = true,
                onLongClick = { vm.storage.toggleFavorite(s.key) },
                modifier = Modifier.restoreFocus(restorer, s.key),
            )
        }
    }
}

/** The current time, refreshed every half minute, for "now showing" and its progress bar. */
@Composable
internal fun rememberMinuteClock(): Long {
    val now by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    return now
}
