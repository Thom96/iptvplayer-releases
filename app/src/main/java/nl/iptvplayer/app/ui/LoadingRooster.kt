package nl.iptvplayer.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import nl.iptvplayer.app.R

/**
 * Loading indicator with the Gallo wordmark, whose o is a rooster's head, above a thin bar that follows [progress]
 * (0..1). Once everything is in, the bar fills up and the o (the rooster) gives one short nod.
 *
 * With [quick] (fast start from the saved lists) the o nods right away, and the bar only fades in when the start
 * takes longer than [QUICK_BAR_AFTER_MS], so a fast start stays calm. [onFinished] fires once as soon
 * as loading is done ([finished]) and the nod is over; then the loading screen may go away.
 */
@Composable
fun LoadingRooster(
    progress: Float,
    modifier: Modifier = Modifier,
    quick: Boolean = false,
    finished: Boolean = false,
    onFinished: () -> Unit = {},
) {
    val done by rememberUpdatedState(finished)
    val notifyFinished by rememberUpdatedState(onFinished)
    // The bar follows the loading at a calm pace and fills the rest once it is done.
    val barTarget = if (finished) 1f else progress.coerceIn(0f, 1f)
    val bar = remember { Animatable(0f) }
    LaunchedEffect(barTarget) {
        bar.animateTo(
            barTarget,
            if (barTarget >= 1f) tween(BAR_FINISH_MS, easing = LinearEasing) else tween(BAR_STEP_MS, easing = FastOutSlowInEasing),
        )
    }
    val nod = remember { Animatable(0f) } // 0 = rest, 1 = head fully down

    LaunchedEffect(quick) {
        if (quick) delay(QUICK_PAUSE_MS) else snapshotFlow { done && bar.value >= 0.999f }.first { it }
        nod.animateTo(1f, tween(NOD_MS / 2, easing = FastOutSlowInEasing))
        nod.animateTo(0f, tween(NOD_MS / 2, easing = FastOutSlowInEasing))
        snapshotFlow { done }.first { it }
        notifyFinished()
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
        // The whole word "Gallo"; only the o (the rooster's head) nods.
        Box(Modifier.width(WORDMARK_WIDTH.dp).aspectRatio(WORDMARK_ASPECT)) {
            Image(painterResource(R.drawable.gallo_letters), contentDescription = "Gallo", modifier = Modifier.fillMaxSize())
            Image(
                painterResource(R.drawable.gallo_mark),
                contentDescription = null,
                modifier = Modifier
                    .offset(x = (WORDMARK_WIDTH * MARK_LEFT).dp, y = (WORDMARK_WIDTH / WORDMARK_ASPECT * MARK_TOP).dp)
                    .size((WORDMARK_WIDTH * MARK_SIZE).dp)
                    .graphicsLayer {
                        // A nod: tip forward around the bottom of the head.
                        rotationZ = 14f * nod.value
                        translationY = 4.dp.toPx() * nod.value
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.9f)
                    },
            )
        }
        // Quick start: the bar keeps its place (so the logo doesn't jump) and fades in only if the start takes a while.
        val barAlpha = remember { Animatable(if (quick) 0f else 1f) }
        if (quick) LaunchedEffect(Unit) {
            delay(QUICK_BAR_AFTER_MS)
            if (!done) barAlpha.animateTo(1f, tween(BAR_FADE_MS))
        }
        run {
            // A soft light runs over the filled part while loading, so the bar never looks frozen. On a quick start
            // it runs over the whole bar: reading the saved lists reports little progress.
            val glint by rememberInfiniteTransition(label = "glint").animateFloat(
                initialValue = -0.3f,
                targetValue = 1.3f,
                animationSpec = infiniteRepeatable(tween(GLINT_MS, easing = LinearEasing)),
                label = "glint",
            )
            Canvas(Modifier.width(BAR_WIDTH.dp).height(5.dp).graphicsLayer { alpha = barAlpha.value }) {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(Palette.surfaceFocused, cornerRadius = r)
                val filled = size.width * bar.value
                if (filled > 0f) drawRoundRect(Palette.accent, Offset.Zero, Size(filled, size.height), r)
                val glintWidth = if (quick) size.width else filled
                if (glintWidth > 0f) {
                    if (!finished) {
                        val x = glintWidth * glint
                        drawRoundRect(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                                startX = x - 40.dp.toPx(),
                                endX = x + 40.dp.toPx(),
                            ),
                            Offset.Zero,
                            Size(glintWidth, size.height),
                            r,
                        )
                    }
                }
            }
        }
    }
}

private const val BAR_WIDTH = 300
private const val GLINT_MS = 1600
private const val WORDMARK_WIDTH = 220f
private const val BAR_STEP_MS = 400
private const val BAR_FINISH_MS = 700
private const val NOD_MS = 600
private const val QUICK_PAUSE_MS = 250L
/** A quick start that takes longer than this shows the bar after all. */
private const val QUICK_BAR_AFTER_MS = 1_500L
private const val BAR_FADE_MS = 400
