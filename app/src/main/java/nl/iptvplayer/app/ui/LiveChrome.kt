package nl.iptvplayer.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import nl.iptvplayer.app.i18n.S

// The frame around the channel list in the Live tab: shading over the picture, where you are, the ◀ hint.

/** Shading over the playing picture: dark on the left for the lists (further when the categories are open), and a soft corner bottom right for the info. */
@Composable
internal fun LiveBackdrop(catOpen: Boolean) {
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
}

/** "Netherlands › Sport  ·  12 channels". */
@Composable
internal fun LiveBreadcrumb(place: String, channelCount: Int) {
    Row(Modifier.padding(start = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(place, style = MaterialTheme.typography.titleSmall, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "  ·  ${S.channelCount(formatCount(channelCount))}",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.textMuted,
            maxLines = 1,
        )
    }
}

/** "◀ Categories" under the channel list: a key cap like on the remote, so it reads as "press ◀". */
@Composable
internal fun CategoriesKeyHint() {
    Row(
        Modifier.padding(start = 14.dp, top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(26.dp).background(Palette.text.copy(alpha = 0.12f), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("◀", style = MaterialTheme.typography.labelMedium, color = Palette.text)
        }
        Spacer(Modifier.width(10.dp))
        Text(S.categories, style = MaterialTheme.typography.titleSmall, color = Palette.textSoft)
    }
}
