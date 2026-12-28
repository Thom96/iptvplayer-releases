package nl.iptvplayer.app.player

import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.tv.material3.LocalContentColor
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import nl.iptvplayer.app.i18n.S
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import nl.iptvplayer.app.ui.Palette
import nl.iptvplayer.app.ui.requestSafely
import nl.iptvplayer.app.ui.tapToClick

// Layers over the player's picture: zap info, series intro and "next episode".

// ---------- Zapping ----------

internal const val ZAP_INFO_MS = 4_000L

/** At the bottom after zapping: number and name of the channel, in the style of the Live tab full screen. */
@Composable
internal fun ZapInfo(item: PlayItem, number: Int, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Palette.scrim)))
            .padding(start = 56.dp, end = 56.dp, top = 64.dp, bottom = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(number.toString(), style = MaterialTheme.typography.displaySmall, color = Palette.textSoft)
        Spacer(Modifier.width(28.dp))
        Text(
            item.title,
            style = MaterialTheme.typography.headlineSmall,
            color = Palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

// ---------- Series intro ----------

internal const val INTRO_MS = 10_000L

/** On the left a dark panel with title, info and buttons; on the right the episode is already playing. */
@Composable
internal fun SeriesIntroOverlay(
    intro: SeriesIntro,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onEpisodes: () -> Unit,
    onTracks: () -> Unit,
    onFavorite: () -> Unit,
) {
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { playFocus.requestSafely() }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    0f to Palette.background.copy(alpha = 0.96f),
                    0.42f to Palette.background.copy(alpha = 0.85f),
                    0.72f to Color.Transparent,
                ),
            ),
    ) {
        Column(
            Modifier.fillMaxHeight().width(640.dp).padding(start = 64.dp, top = 48.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(intro.title, style = MaterialTheme.typography.displaySmall, color = Palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Text(intro.meta, style = MaterialTheme.typography.titleSmall, color = Palette.textMuted)
            intro.plot?.let {
                Spacer(Modifier.height(14.dp))
                Text(it, style = MaterialTheme.typography.bodyLarge, color = Palette.text, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            intro.cast?.let {
                Spacer(Modifier.height(8.dp))
                Text(S.cast(it), style = MaterialTheme.typography.bodySmall, color = Palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(26.dp))
            IntroButton(Icons.Filled.PlayArrow, intro.playLabel, onPlay, Modifier.focusRequester(playFocus))
            IntroButton(Icons.Outlined.VideoLibrary, S.episodesAndMore, onEpisodes)
            IntroButton(Icons.Outlined.Subtitles, S.audioAndSubtitles, onTracks)
            IntroButton(
                if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                if (isFavorite) S.inFavorites else S.addToFavorites,
                onFavorite,
            )
        }
    }
}

@Composable
private fun IntroButton(icon: ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.padding(vertical = 3.dp).tapToClick(onClick),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Palette.text,
            focusedContainerColor = Palette.text,
            focusedContentColor = Palette.background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

// ---------- Next episode ----------

/**
 * Button at the bottom right at the start of the credits. The button fills up in [countdownMs] and then
 * starts the next episode by itself (only while playing). "Watch credits" cancels. With [countdownMs] 0
 * (set in Settings) nothing starts by itself.
 */
@Composable
internal fun NextEpisodePrompt(
    next: PlayItem,
    counting: Boolean,
    countdownMs: Long,
    onPlay: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val auto = countdownMs > 0
    // 0 → 1 over the countdown, every frame; paused playback (or buffering) holds it.
    val fill = remember { Animatable(0f) }
    var fired by remember { mutableStateOf(false) }
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { playFocus.requestSafely() }
    LaunchedEffect(counting) {
        if (!auto || !counting) return@LaunchedEffect
        fill.animateTo(1f, tween(((1f - fill.value) * countdownMs).toInt(), easing = LinearEasing))
        // Only once: a restart of this effect (buffering) must not skip another episode.
        if (!fired) {
            fired = true
            onPlay()
        }
    }
    // Changes once a second, so only the number is redrawn; the fill itself runs in the drawing.
    val seconds by remember { derivedStateOf { kotlin.math.ceil((1f - fill.value) * countdownMs / 1000f).toInt().coerceAtLeast(0) } }
    val label = listOfNotNull(S.nextEpisode, next.subtitle).joinToString(" · ")

    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FillPill(
            icon = Icons.Filled.PlayArrow,
            text = label,
            trailing = if (auto && counting) S.seconds(seconds) else null,
            // Without a countdown nothing fills; the pill is then a normal button.
            progress = { if (auto) fill.value else 0f },
            onClick = onPlay,
            keepFillWhenFocused = auto,
            modifier = Modifier.focusRequester(playFocus),
        )
        Pill(S.watchCredits, onClick = onDismiss)
    }
}

// ---------- Skip intro / recap ----------

/**
 * "Skip intro" at the bottom right, during the intro or recap: a small dark pill that fills with warm white from
 * left to right as [progress] goes 0 → 1 (the time it stays). OK presses it while the controls are hidden.
 */
@Composable
internal fun SkipButton(text: String, progress: () -> Float, onClick: () -> Unit, modifier: Modifier = Modifier) =
    FillPill(Icons.Filled.SkipNext, text, trailing = null, progress = progress, onClick = onClick, modifier = modifier)

/**
 * Dark glass pill that fills with warm white from the left as [progress] goes 0 → 1, with dark text over the
 * filled part. Focused it turns fully warm white, unless [keepFillWhenFocused]: then the fill keeps showing the
 * time and the pill grows a little to show the focus.
 */
@Composable
internal fun FillPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    trailing: String?,
    /** Read while drawing only, so the fill runs smoothly without rebuilding the screen every frame. */
    progress: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    keepFillWhenFocused: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    var focused by remember { mutableStateOf(false) }
    val showFill = !focused || keepFillWhenFocused
    Surface(
        onClick = onClick,
        modifier = modifier.onFocusChanged { focused = it.isFocused }.tapToClick(onClick),
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Palette.glass,
            contentColor = Palette.text,
            focusedContainerColor = if (keepFillWhenFocused) Palette.glass else Palette.text,
            focusedContentColor = if (keepFillWhenFocused) Palette.text else Palette.background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (keepFillWhenFocused) 1.06f else 1.03f),
    ) {
        Box {
            FillPillLabel(icon, text, trailing, Modifier)
            if (showFill) {
                // The filled part, growing from the left: warm white with dark text over the glass.
                Box(
                    Modifier.matchParentSize().drawWithContent {
                        clipRect(right = size.width * progress().coerceIn(0f, 1f)) {
                            drawRect(Palette.text)
                            this@drawWithContent.drawContent()
                        }
                    },
                ) { FillPillLabel(icon, text, trailing, Modifier, color = Palette.background) }
            }
        }
    }
}

@Composable
private fun FillPillLabel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    trailing: String?,
    modifier: Modifier,
    color: Color = Color.Unspecified,
) {
    Row(modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (color == Color.Unspecified) LocalContentColor.current else color)
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 320.dp),
        )
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            Text(trailing, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
        }
    }
}
