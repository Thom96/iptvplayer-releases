package nl.iptvplayer.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.TextUnit
import nl.iptvplayer.app.R

/** Size of the wordmark drawable (tools/logo/make.py), in font units of 1/1000 em. */
private const val WORDMARK_WIDTH = 2392.2f
private const val WORDMARK_HEIGHT = 827.4f

/**
 * Wordmark: "Gallo" in Figtree ExtraBold, where the o is the rooster's head with a red comb and a gold beak.
 * [size] works like a font size: the letters are as large as text set at that size.
 */
@Composable
fun GalloWordmark(size: TextUnit, modifier: Modifier = Modifier) {
    val em = with(LocalDensity.current) { size.toDp() }
    Image(
        painterResource(R.drawable.gallo_wordmark),
        contentDescription = "Gallo",
        modifier = modifier.size(width = em * (WORDMARK_WIDTH / 1000f), height = em * (WORDMARK_HEIGHT / 1000f)),
    )
}

/** Wordmark for the login, language and loading screens. */
@Composable
fun GalloLogo(size: TextUnit, modifier: Modifier = Modifier) = GalloWordmark(size, modifier)
