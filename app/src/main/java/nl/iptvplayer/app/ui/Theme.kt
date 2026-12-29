package nl.iptvplayer.app.ui

import androidx.compose.ui.unit.sp
import nl.iptvplayer.app.i18n.S
import nl.iptvplayer.app.i18n.I18n
import nl.iptvplayer.app.i18n.AppLanguage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import nl.iptvplayer.app.R

/**
 * Gallo, palette "Evening": a deep blue-grey ground (not black) that the artwork of the chosen film or series
 * tints, warm white text, a warm white ring for focus, gold for progress and stars, and comb red only for LIVE
 * and the comb in the logo. Depth comes from lighter layers and from the artwork itself, not from shadows.
 */
object Palette {
    // Surfaces, from dark to light.
    val rail = Color(0xFF0C1018)
    val background = Color(0xFF121722)
    val backgroundTop = Color(0xFF161C29)
    val surface = Color(0xFF212A3B) // cards and fields: a clear step above the ground, also on dim screens
    val surfaceFocused = Color(0xFF2C3649)
    val outline = Color(0x1FF4F1EA)

    // Text (contrast on background).
    val text = Color(0xFFF4F1EA) // warm white, 16:1
    val textSoft = Color(0xFFD8D5CE) // 12.5:1
    val textMuted = Color(0xFFA9B0BD) // 8.4:1
    val textDisabled = Color(0xFF7E8696) // 4.7:1

    // Focus, accent and signals.
    val focus = Color(0xFFF4F1EA) // 3 dp ring around whatever has focus
    val accent = Color(0xFFE8C48A) // gold, 11:1: progress, stars, the beak in the logo
    val gold = accent
    val live = Color(0xFFC8392B) // only as a surface (white on it 5.1:1), never as a text colour
    val comb = Color(0xFFE04A3A) // the comb in the logo
    val online = Color(0xFF8FD1A6) // only as a small status dot (connected)
    val favorite = Color(0xFFF4F1EA) // warm white heart: red stays for LIVE and the comb
    val error = Color(0xFFF08C7A) // short error messages, e.g. a wrong PIN

    // Over video and images: the ground colour instead of black, warm white text on top.
    val video = Color(0xFF000000) // behind the picture itself (black bars stay black)
    val scrim = Color(0xE60C1018) // gradient under text over the picture
    val scrimLight = Color(0x990C1018) // behind a side panel
    val badge = Color(0xCC0C1018) // small label on a poster or in the seek bar
    val glass = Color(0x990C1018) // button over the picture without focus (dark, readable on bright scenes)
    val track = Color(0x40F4F1EA) // background of a seek bar
    val trackBuffered = Color(0x66F4F1EA) // already loaded part
}

/** The only typeface: Figtree, from regular for running text to extra bold for titles and the wordmark. */
val Figtree = FontFamily(
    Font(R.font.figtree_400, FontWeight.Normal),
    Font(R.font.figtree_500, FontWeight.Medium),
    Font(R.font.figtree_600, FontWeight.SemiBold),
    Font(R.font.figtree_700, FontWeight.Bold),
    Font(R.font.figtree_800, FontWeight.ExtraBold),
)

private fun TextStyle.figtree(weight: FontWeight, tracking: Float = 0f) =
    copy(fontFamily = Figtree, fontWeight = weight, letterSpacing = if (tracking != 0f) tracking.em else letterSpacing)

private val AppTypography = Typography().let { t ->
    Typography(
        // Titles: bold and slightly tightened, as on the large streaming apps.
        displayLarge = t.displayLarge.figtree(FontWeight.ExtraBold, -0.02f),
        displayMedium = t.displayMedium.figtree(FontWeight.ExtraBold, -0.02f),
        displaySmall = t.displaySmall.figtree(FontWeight.ExtraBold, -0.02f),
        headlineLarge = t.headlineLarge.figtree(FontWeight.Bold, -0.01f),
        headlineMedium = t.headlineMedium.figtree(FontWeight.Bold, -0.01f),
        headlineSmall = t.headlineSmall.figtree(FontWeight.Bold, -0.01f),
        titleLarge = t.titleLarge.figtree(FontWeight.SemiBold),
        titleMedium = t.titleMedium.figtree(FontWeight.SemiBold),
        titleSmall = t.titleSmall.figtree(FontWeight.SemiBold),
        bodyLarge = t.bodyLarge.figtree(FontWeight.Normal),
        bodyMedium = t.bodyMedium.figtree(FontWeight.Normal),
        bodySmall = t.bodySmall.figtree(FontWeight.Normal),
        labelLarge = t.labelLarge.figtree(FontWeight.SemiBold),
        labelMedium = t.labelMedium.figtree(FontWeight.SemiBold),
        // 12 sp at the least: smaller is hard to read from the couch.
        labelSmall = t.labelSmall.figtree(FontWeight.SemiBold).copy(fontSize = 12.sp, lineHeight = 16.sp),
    )
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.accent,
            onPrimary = Color.Black,
            background = Palette.background,
            onBackground = Palette.text,
            surface = Palette.surface,
            onSurface = Palette.text,
            surfaceVariant = Palette.surfaceFocused,
            onSurfaceVariant = Palette.textMuted,
        ),
        typography = AppTypography,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            colors = SurfaceDefaults.colors(containerColor = Color.Transparent, contentColor = Palette.text),
        ) {
            // One even ground: artwork on top of it (such as Home's picture) fades into it without seams.
            Box(Modifier.fillMaxSize().background(Palette.background))
            content()
        }
    }
}

fun formatTime(ms: Long): String {
    if (ms < 0) return "--:--"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatDuration(secs: Int): String {
    val h = secs / 3600
    val m = (secs % 3600) / 60
    return if (h > 0) S.hoursMinutes(h, m) else S.minutes(m)
}

fun formatRemaining(p: nl.iptvplayer.app.data.Progress): String {
    val mins = ((p.durationMs - p.positionMs).coerceAtLeast(0) / 60_000).toInt()
    return if (mins >= 60) S.hoursMinutes(mins / 60, mins % 60) else S.minutes(mins)
}

/** Thousands with a dot, in English with a comma. */
fun formatCount(n: Int): String = "%,d".format(n).let { if (I18n.language == AppLanguage.EN) it else it.replace(',', '.') }
