package nl.iptvplayer.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import nl.iptvplayer.app.i18n.S
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.tv.material3.Border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import nl.iptvplayer.app.AppViewModel
import nl.iptvplayer.app.data.EpgEntry
import nl.iptvplayer.app.data.MediaItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Parts of the Live tab: channel row, guide, full-screen info.

private val clock = SimpleDateFormat("HH:mm", Locale.ROOT)
internal fun hhmm(ms: Long) = clock.format(Date(ms))

@Composable
internal fun ChannelRow(
    channel: MediaItem,
    number: Int,
    nowShowing: EpgEntry?,
    now: Long,
    isPlaying: Boolean,
    isFavorite: Boolean,
    requestFocus: Boolean,
    onFocusRequested: () -> Unit,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            requester.requestSafely()
            onFocusRequested()
        }
    }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(requester)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .tapToClick(onClick, onLongClick),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isPlaying) Palette.surface else Color.Transparent,
            contentColor = Palette.text,
            focusedContainerColor = Palette.surfaceFocused,
            focusedContentColor = Palette.text,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Palette.focus), shape = RoundedCornerShape(12.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.width(36.dp).alpha(0.6f),
            )
            Box(Modifier.size(width = 64.dp, height = 40.dp), contentAlignment = Alignment.Center) {
                var logoShown by remember(channel.image) { mutableStateOf(false) }
                if (!logoShown) {
                    // No logo (yet): a small tile with the name, so the row doesn't get a hole.
                    Box(
                        Modifier.fillMaxSize().background(Palette.text.copy(alpha = 0.08f), RoundedCornerShape(6.dp)).padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            channel.title,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Palette.textSoft,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                if (channel.image != null) {
                    AsyncImage(
                        model = channel.image,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        onSuccess = { logoShown = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(channel.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (nowShowing != null) {
                    Text(
                        nowShowing.title,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.alpha(0.7f),
                    )
                    Spacer(Modifier.height(4.dp))
                    ThinProgress(nowShowing.fraction(now))
                }
            }
            // Fixed space for the heart and the dot: otherwise the bar gets shorter as soon as the channel plays,
            // and the progress seems to jump.
            Row(
                Modifier.padding(start = 10.dp).width(36.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isFavorite) Icon(Icons.Filled.Favorite, null, Modifier.size(16.dp), tint = Palette.favorite)
                if (isPlaying) Box(Modifier.size(10.dp).background(Palette.live, RoundedCornerShape(50)))
            }
        }
    }
}

@Composable
internal fun ThinProgress(fraction: Float) {
    Box(Modifier.fillMaxWidth().height(3.dp).background(Palette.track, RoundedCornerShape(2.dp))) {
        Box(Modifier.fillMaxWidth(fraction).height(3.dp).background(Palette.accent, RoundedCornerShape(2.dp)))
    }
}

/** Guide under the preview: now and next. */
@Composable
internal fun EpgPanel(vm: AppViewModel, channel: MediaItem, now: Long) {
    LaunchedEffect(channel.id) { vm.loadEpg(channel.id) }
    val entries = vm.epg[channel.id]
    Column(Modifier.padding(top = 16.dp)) {
        Text(channel.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        val upcoming = entries?.filter { it.end > now }?.take(3)
        when {
            entries == null -> Text(S.loadingGuide, color = Palette.textMuted, style = MaterialTheme.typography.bodyMedium)
            upcoming.isNullOrEmpty() -> Text(S.noGuide, color = Palette.textMuted, style = MaterialTheme.typography.bodyMedium)
            else -> upcoming.forEach { e ->
                val current = e.isNow(now)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .background(if (current) Palette.surface else Color.Transparent, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (current) {
                            Text(
                                S.now,
                                style = MaterialTheme.typography.labelSmall,
                                color = Palette.background,
                                modifier = Modifier.background(Palette.accent, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("${hhmm(e.start)} – ${hhmm(e.end)}", style = MaterialTheme.typography.labelMedium, color = Palette.textMuted)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (current) {
                        e.description?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.textMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(8.dp))
                        ThinProgress(e.fraction(now))
                    }
                }
            }
        }
    }
}

/** Info bar at the bottom in full screen (after zapping or OK). */
@Composable
internal fun FullscreenInfo(
    channel: MediaItem,
    epg: List<EpgEntry>,
    now: Long,
    index: Int,
    hint: String = S.zapHint,
    /** Under the info, e.g. the bar for pause and rewind. */
    bottom: @Composable () -> Unit = {},
) {
    val current = epg.firstOrNull { it.isNow(now) }
    val next = epg.firstOrNull { it.start >= (current?.end ?: now) }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Palette.scrim)))
                .padding(start = 56.dp, end = 56.dp, top = 64.dp, bottom = 40.dp),
        ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                (if (channel.num > 0) channel.num else index + 1).toString(),
                style = MaterialTheme.typography.displaySmall,
                color = Palette.textSoft,
            )
            Spacer(Modifier.width(28.dp))
            Column(Modifier.weight(1f)) {
                Text(channel.title, style = MaterialTheme.typography.headlineSmall, color = Palette.text)
                if (current != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${current.title}  ·  ${hhmm(current.start)} – ${hhmm(current.end)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Palette.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.width(420.dp)) { ThinProgress(current.fraction(now)) }
                }
                if (next != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(S.laterAt(hhmm(next.start), next.title), style = MaterialTheme.typography.bodyMedium, color = Palette.textSoft)
                }
            }
            Text(hint, style = MaterialTheme.typography.labelMedium, color = Palette.textMuted)
        }
        bottom()
        }
    }
}

@Composable
internal fun CenterNote(text: String) {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.textMuted, textAlign = TextAlign.Center)
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}



/**
 * Bottom right over the picture in the channel list: the channel you are on, what's on now and next.
 * [isLive] = this is the channel that is playing behind the lists.
 */
@Composable
internal fun NowInfo(vm: AppViewModel, channel: MediaItem, isLive: Boolean, now: Long, modifier: Modifier = Modifier) {
    LaunchedEffect(channel.id) { vm.loadEpg(channel.id) }
    val epg = vm.epg[channel.id].orEmpty()
    val current = epg.firstOrNull { it.isNow(now) }
    val next = epg.firstOrNull { it.start >= (current?.end ?: now) }
    Box(
        modifier
            .fillMaxWidth(0.5f)
            .padding(start = 24.dp, end = 32.dp, top = 48.dp, bottom = 28.dp),
        contentAlignment = Alignment.BottomEnd,
    ) {
        Column(horizontalAlignment = Alignment.End) {
            if (isLive) {
                Text(
                    "LIVE",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Palette.text,
                    modifier = Modifier.background(Palette.live, RoundedCornerShape(5.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Spacer(Modifier.height(6.dp))
            }
            Text(channel.title, style = MaterialTheme.typography.headlineMedium, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (current != null) {
                Text(
                    "${current.title}  ·  ${hhmm(current.start)} – ${hhmm(current.end)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = Palette.textSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (next != null) {
                Spacer(Modifier.height(2.dp))
                Text(S.laterAt(hhmm(next.start), next.title), style = MaterialTheme.typography.bodySmall, color = Palette.textMuted, maxLines = 1)
            }
        }
    }
}
