package nl.iptvplayer.app.ui

import nl.iptvplayer.app.i18n.S
import nl.iptvplayer.app.i18n.appLocale
import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import nl.iptvplayer.app.data.EpgEntry
import nl.iptvplayer.app.data.MediaItem
import nl.iptvplayer.app.data.Progress
import nl.iptvplayer.app.i18n.formatRating

internal val CardShape = RoundedCornerShape(10.dp)
private val SELECT_KEYS = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)
private const val LONG_PRESS_MS = 600L

/**
 * Mouse/touch: tap = focus + click, long press = long click. The TV components only respond
 * to the remote control; this makes the app usable with the mouse in the emulator too.
 */
@Composable
fun Modifier.tapToClick(onClick: () -> Unit, onLongClick: (() -> Unit)? = null): Modifier {
    val requester = remember { FocusRequester() }
    val click by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    val pressedAt = remember { longArrayOf(0) }
    val longPress = remember { booleanArrayOf(false) }
    return this
        .focusRequester(requester)
        .onPreviewKeyEvent { e ->
            // Handle a long OK press ourselves: many remote controls don't send the signal
            // by which the TV components recognize a long click, so the item just opened.
            // Only react on release, so the release doesn't end up in an opened pop-up.
            if (longClick == null || e.key !in SELECT_KEYS) return@onPreviewKeyEvent false
            val native = e.nativeKeyEvent
            when (e.type) {
                KeyEventType.KeyDown -> when {
                    native.repeatCount == 0 -> {
                        pressedAt[0] = SystemClock.uptimeMillis()
                        longPress[0] = false
                    }
                    native.isLongPress -> longPress[0] = true
                }
                KeyEventType.KeyUp -> {
                    // Only if the press started here (not the release after OK in a pop-up).
                    if (pressedAt[0] > 0) {
                        val held = SystemClock.uptimeMillis() - pressedAt[0]
                        pressedAt[0] = 0
                        if (longPress[0] || held >= LONG_PRESS_MS) longClick?.invoke() else click()
                    }
                }
            }
            true
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = {
                    runCatching { requester.requestFocus() }
                    click()
                },
                onLongPress = { longClick?.invoke() },
            )
        }
}

@Composable
internal fun focusBorder() = CardDefaults.border(
    focusedBorder = Border(BorderStroke(3.dp, Palette.focus), shape = CardShape),
)

/** Poster for a movie or series (2:3). Long press = favourite on/off. */
@Composable
fun PosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** null = full width (for grids). */
    width: Dp? = 128.dp,
    isFavorite: Boolean = false,
    isWatched: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    /** "4 languages": this card stands for the same title in several versions. */
    versions: String? = null,
) {
    Column(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()) {
        Card(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier.tapToClick(onClick, onLongClick).fillMaxWidth().aspectRatio(2f / 3f),
            shape = CardDefaults.shape(CardShape),
            scale = CardDefaults.scale(focusedScale = 1.05f),
            border = focusBorder(),
            colors = CardDefaults.colors(containerColor = Palette.surface),
        ) {
            Box(Modifier.fillMaxSize()) {
                TitleFallback(item.title)
                AsyncImage(
                    model = item.image,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (versions != null) {
                    Text(
                        versions,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Palette.text,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .background(Palette.badge, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Row(
                    Modifier.align(Alignment.TopEnd).padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isWatched) Badge(Icons.Filled.CheckCircle, Palette.accent)
                    if (isFavorite) Badge(Icons.Filled.Favorite, Palette.favorite)
                }
                if (item.rating > 0) {
                    Row(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .background(Palette.badge, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Star, null, Modifier.size(12.dp), tint = Palette.gold)
                        Spacer(Modifier.width(3.dp))
                        Text(formatRating(item.rating), fontSize = 12.sp, color = Palette.text)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            item.title,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        item.year?.let {
            Text(it.toString(), style = MaterialTheme.typography.bodySmall, color = Palette.textMuted)
        }
    }
}

@Composable
private fun Badge(icon: ImageVector, tint: Color) {
    Box(
        Modifier.background(Palette.badge, RoundedCornerShape(50)).padding(4.dp),
    ) {
        Icon(icon, null, Modifier.size(14.dp), tint = tint)
    }
}

@Composable
private fun TitleFallback(name: String) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Palette.surfaceFocused, Palette.surface)))
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(name, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, maxLines = 4)
    }
}

/** Channel card with logo (wide). */
@Composable
fun ChannelCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    nowShowing: EpgEntry? = null,
    now: Long = 0L,
) {
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.tapToClick(onClick, onLongClick).fillMaxWidth().height(88.dp),
        shape = CardDefaults.shape(CardShape),
        scale = CardDefaults.scale(focusedScale = 1.05f),
        border = focusBorder(),
        colors = CardDefaults.colors(containerColor = Palette.surface, focusedContainerColor = Palette.surfaceFocused),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(item, Modifier.size(width = 72.dp, height = 48.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (nowShowing != null) {
                    Text(
                        nowShowing.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(5.dp))
                    ThinProgress(nowShowing.fraction(now))
                }
            }
            if (isFavorite) Icon(Icons.Filled.Favorite, null, Modifier.padding(start = 8.dp).size(16.dp), tint = Palette.favorite)
        }
    }
}

/** Short mark for a channel without a logo: the first letter of each word, "NPO 1" → "N1", "Studio Sport" → "SS". */
internal fun channelMonogram(title: String): String {
    val words = nl.iptvplayer.app.data.TextMatch.displayTitle(title).split(' ', '-', '_').filter { w -> w.any(Char::isLetterOrDigit) }
    val mark = if (words.size == 1) words[0].filter(Char::isLetterOrDigit).take(2)
    else words.take(3).joinToString("") { w -> w.first { c -> c.isLetterOrDigit() }.toString() }
    return mark.uppercase()
}

/** A channel's logo; until it has loaded (or when there is none) a small tile with its initials, so there is no hole. */
@Composable
fun ChannelLogo(channel: MediaItem, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        var logoShown by remember(channel.image) { mutableStateOf(false) }
        if (!logoShown) {
            Box(
                Modifier.fillMaxSize().background(Palette.text.copy(alpha = 0.08f), RoundedCornerShape(6.dp)).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                // The name is already next to the logo; repeating it here reads double.
                Text(
                    channelMonogram(channel.title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Palette.textSoft,
                    maxLines = 1,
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
}

/** Card for "Continue watching" with a progress bar. */
@Composable
fun ProgressCard(progress: Progress, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    Column(Modifier.width(260.dp)) {
        Card(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier.tapToClick(onClick, onLongClick).fillMaxWidth().aspectRatio(16f / 9f),
            shape = CardDefaults.shape(CardShape),
            scale = CardDefaults.scale(focusedScale = 1.06f),
            border = focusBorder(),
            colors = CardDefaults.colors(containerColor = Palette.surface),
        ) {
            Box(Modifier.fillMaxSize()) {
                TitleFallback(progress.title)
                AsyncImage(
                    model = progress.image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // A queued next episode (not started yet) has no progress bar.
                if (progress.durationMs > 0) {
                    // Inset bar over a soft shade, so it reads on light artwork too.
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(36.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Palette.scrim))),
                    )
                    ProgressBar(progress.fraction, Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 10.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(progress.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val subtitle = when {
            progress.durationMs == 0L -> S.nextUp(progress.subtitle.orEmpty())
            progress.subtitle != null -> "${progress.subtitle} · ${S.timeLeft(formatRemaining(progress))}"
            else -> S.timeLeft(formatRemaining(progress)).replaceFirstChar { it.uppercase(appLocale) }
        }
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Box(modifier.fillMaxWidth().height(4.dp).clip(shape).background(Palette.track)) {
        Box(Modifier.fillMaxWidth(fraction).height(4.dp).clip(shape).background(Palette.accent))
    }
}

/** Selectable button for categories, sort orders and seasons: active = white text on a light layer, focus = warm white surface. */
@Composable
fun ChipButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    fill: Boolean = false,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.tapToClick(onClick),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Palette.surfaceFocused else Color.Transparent,
            contentColor = if (selected) Palette.text else Palette.textMuted,
            focusedContainerColor = Palette.focus,
            focusedContentColor = Palette.background,
        ),
        // A thin outline shows that an unselected choice in a row is a button too, not loose text.
        // Lists (fill) do without: there the rows already read as a list.
        border = ClickableSurfaceDefaults.border(
            border = if (selected || fill) Border.None
            else Border(BorderStroke(1.dp, Palette.text.copy(alpha = 0.16f)), shape = RoundedCornerShape(12.dp)),
            focusedBorder = Border.None,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Row(
            Modifier
                .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (fill) Modifier.weight(1f) else Modifier,
            )
            if (trailing != null) {
                Spacer(Modifier.width(10.dp))
                Text(trailing, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun ActionButton(text: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
    // Pill; primary = warm white, secondary = light layer; focus = warm white and a little larger.
    Button(
        onClick = onClick,
        modifier = modifier.tapToClick(onClick),
        colors = ButtonDefaults.colors(
            containerColor = if (primary) Palette.text.copy(alpha = 0.92f) else Palette.surfaceFocused,
            contentColor = if (primary) Palette.background else Palette.text,
            focusedContainerColor = Palette.focus,
            focusedContentColor = Palette.background,
        ),
        scale = ButtonDefaults.scale(focusedScale = 1.08f),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text)
    }
}

/** Text field for the remote control: OK opens the keyboard. */
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
    leading: ImageVector? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(color = Palette.text, fontSize = 20.sp),
        cursorBrush = SolidColor(Palette.accent),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (password) KeyboardType.Password else keyboardType,
            imeAction = imeAction,
            autoCorrectEnabled = false,
        ),
        keyboardActions = KeyboardActions(onAny = { onImeAction() }),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            // The text field captures the arrow keys; without this you can't get out of it with the remote control.
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                    Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                    else -> false
                }
            },
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (focused) Palette.surfaceFocused else Palette.surface)
                    .border(3.dp, if (focused) Palette.focus else Color.Transparent, RoundedCornerShape(10.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leading != null) {
                    Icon(leading, null, tint = Palette.textMuted)
                    Spacer(Modifier.width(12.dp))
                }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, color = Palette.textMuted, fontSize = 20.sp)
                    inner()
                }
            }
        },
    )
}

/** Title + horizontal row; empty = show nothing. */
fun <T> LazyListScope.section(
    title: String,
    allItems: List<T>,
    key: (T) -> String,
    hint: String? = null,
    /** Unique key if the same title occurs more than once (e.g. "Continue watching" for both series and movies). */
    id: String = title,
    /** Row within a group (see [groupHeader]): smaller, grey title. */
    subRow: Boolean = false,
    /** Own scroll state, if the row must be scrollable from outside. */
    rowState: LazyListState? = null,
    /** Around the row, e.g. to restore the scroll behaviour of the surrounding list (see CategoryRowsTab). */
    rowWrapper: (@Composable (@Composable () -> Unit) -> Unit)? = null,
    /** The row gets focus. */
    onRowFocused: (() -> Unit)? = null,
    content: @Composable (index: Int, item: T) -> Unit,
) {
    // Providers list some titles twice (the same series in two categories); two cards with one key make the row
    // crash, so each key is shown once.
    val items = allItems.distinctBy(key)
    if (items.isEmpty()) return
    item(key = "title:$id") {
        Row(
            Modifier.padding(start = 56.dp, end = 56.dp, top = if (subRow) 12.dp else 24.dp, bottom = if (subRow) 4.dp else 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                title,
                style = if (subRow) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                color = if (subRow) Palette.textMuted else Palette.text,
            )
            if (hint != null) {
                // Only while the row has focus: shown on every row it is noise. The space stays, so nothing moves.
                val shown by animateFloatAsState(if (FocusedRow.id == id) 1f else 0f, label = "hint")
                Spacer(Modifier.width(16.dp))
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textMuted,
                    modifier = Modifier.padding(bottom = 4.dp).alpha(shown),
                )
            }
        }
    }
    item(key = "row:$id") {
        val ownState = rememberLazyListState()
        val state = rowState ?: ownState
        var focused by remember { mutableStateOf(false) }
        // Coming from the row above or below lands on the card you last had in this row, or else on the first
        // card in view: not on whichever card happens to be straight below the focus.
        val memory = rememberKeyedFocusMemory()
        val row: @Composable () -> Unit = {
            LazyRow(
                state = state,
                modifier = Modifier.rowEntry(memory) { items.getOrNull(state.firstVisibleItemIndex)?.let(key) }.onFocusChanged {
                    if (it.hasFocus && !focused) onRowFocused?.invoke()
                    if (hint != null) {
                        if (it.hasFocus) FocusedRow.id = id else if (FocusedRow.id == id) FocusedRow.id = null
                    }
                    focused = it.hasFocus
                },
                contentPadding = PaddingValues(horizontal = 56.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(items, key = { _, it -> key(it) }) { i, it ->
                    Box(Modifier.keyedFocusTarget(memory, key(it))) { content(i, it) }
                }
            }
        }
        if (rowWrapper != null) rowWrapper(row) else row()
    }
}

/**
 * Stand-in while rows are being prepared: grey title bars and poster shapes that breathe slowly, so the
 * screen is never empty and the layout doesn't jump when the real rows arrive.
 */
@Composable
fun RowsPlaceholder(rows: Int = 3, modifier: Modifier = Modifier) {
    val pulse by rememberInfiniteTransition(label = "placeholder").animateFloat(
        initialValue = 0.05f,
        targetValue = 0.10f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse",
    )
    val shade = Palette.text.copy(alpha = pulse)
    Column(modifier.fillMaxSize().padding(start = 56.dp, top = 24.dp)) {
        repeat(rows) {
            Box(Modifier.size(width = 180.dp, height = 18.dp).background(shade, RoundedCornerShape(6.dp)))
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                repeat(8) {
                    Box(Modifier.width(128.dp).aspectRatio(2f / 3f).background(shade, CardShape))
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

/** The row (by section id) that has focus, for its hint. Only one row has focus at a time. */
private object FocusedRow {
    var id by mutableStateOf<String?>(null)
}

/** Header above a group of rows, e.g. "Series" with "Continue watching" and "New series" below it. */
fun LazyListScope.groupHeader(title: String) {
    item(key = "group:$title") {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 56.dp, top = 32.dp, bottom = 4.dp),
        )
    }
}

@Composable
fun CenteredMessage(title: String, body: String? = null, content: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.height(10.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge, color = Palette.textMuted, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(24.dp))
        content()
    }
}
