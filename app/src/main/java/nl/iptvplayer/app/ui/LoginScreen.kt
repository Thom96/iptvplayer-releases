package nl.iptvplayer.app.ui

import nl.iptvplayer.app.i18n.S
import androidx.compose.foundation.Image
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import nl.iptvplayer.app.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import nl.iptvplayer.app.AppState
import nl.iptvplayer.app.AppViewModel
import nl.iptvplayer.app.data.PhoneLoginServer
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.tv.material3.Icon
import nl.iptvplayer.app.data.LoadStep
import nl.iptvplayer.app.i18n.appLocale

@Composable
fun LoginScreen(vm: AppViewModel, state: AppState.Login) {
    var server by rememberSaveable { mutableStateOf(vm.storage.lastServer) }
    var username by rememberSaveable { mutableStateOf(vm.storage.lastUsername) }
    var password by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val first = remember { FocusRequester() }
    val loginButton = remember { FocusRequester() }

    val submit = {
        if (server.isNotBlank() && username.isNotBlank() && !state.busy) vm.login(server, username, password)
    }

    LaunchedEffect(Unit) {
        if (server.isNotEmpty() && username.isNotEmpty()) loginButton.requestSafely() else first.requestSafely()
    }

    // Sign in from a phone on the same Wi-Fi: the details are filled in here and sent right away.
    val currentState by rememberUpdatedState(state)
    val scope = rememberCoroutineScope()
    var phoneUrl by remember { mutableStateOf<String?>(null) }
    val phoneServer = remember {
        PhoneLoginServer { s, u, p ->
            scope.launch {
                server = s
                username = u
                password = p
                if (!currentState.busy) vm.login(s, u, p)
            }
        }
    }
    LaunchedEffect(phoneServer) {
        if (!withContext(Dispatchers.IO) { phoneServer.start() }) return@LaunchedEffect
        while (true) {
            phoneUrl = phoneServer.newCode()
            delay(PhoneLoginServer.CODE_VALID_MS)
        }
    }
    DisposableEffect(phoneServer) { onDispose { phoneServer.stop() } }

    Row(Modifier.fillMaxSize().padding(horizontal = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            GalloLogo(size = 72.sp)
            Spacer(Modifier.height(24.dp))
            Text(
                S.loginIntro,
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.textMuted,
            )
        }
        Spacer(Modifier.width(40.dp))
        Column(Modifier.weight(1.15f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TvTextField(
                value = server,
                onValueChange = { server = it },
                placeholder = S.serverPlaceholder,
                keyboardType = KeyboardType.Uri,
                onImeAction = { focus.moveFocus(FocusDirection.Down) },
                modifier = Modifier.fillMaxWidth().focusRequester(first),
            )
            TvTextField(
                value = username,
                onValueChange = { username = it },
                placeholder = S.username,
                onImeAction = { focus.moveFocus(FocusDirection.Down) },
                modifier = Modifier.fillMaxWidth(),
            )
            TvTextField(
                value = password,
                onValueChange = { password = it },
                placeholder = S.password,
                password = true,
                imeAction = ImeAction.Done,
                onImeAction = submit,
                modifier = Modifier.fillMaxWidth(),
            )
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            ActionButton(
                text = if (state.busy) S.loggingIn else S.login,
                icon = if (state.busy) Icons.Filled.Refresh else Icons.AutoMirrored.Filled.Login,
                onClick = submit,
                modifier = Modifier.focusRequester(loginButton),
            )
        }
        phoneUrl?.let { url ->
            Spacer(Modifier.width(40.dp))
            Column(Modifier.width(196.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                QrCode(url, Modifier.size(168.dp))
                Spacer(Modifier.height(14.dp))
                Text(S.phoneLoginTitle, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(
                    S.phoneLoginHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Loading screen. When downloading the lists ([AppState.Loading.quick] = false) the rooster with a progress
 * bar and an explanation; on a quick start from the saved lists only the rooster, who nods once.
 */
@Composable
fun LoadingScreen(state: AppState.Loading, onRoosterDone: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (state.quick) {
            LoadingRooster(state.progress, quick = true, finished = state.finished, onFinished = onRoosterDone)
        } else {
            LoadingRooster(state.progress, finished = state.finished, onFinished = onRoosterDone)
            Spacer(Modifier.height(30.dp))
            LoadSteps(state.stepsDone.orEmpty(), started = state.stepsDone != null)
            Spacer(Modifier.height(16.dp))
            // While fetching, a counter that keeps going up; before that what is happening ("Connecting…").
            Text(
                if (state.bytes > 0) S.fetchedMegabytes(formatMegabytes(state.bytes)) else state.message,
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.textMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            Text(
                S.firstLoadHint,
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 560.dp),
            )
        }
    }
}

/** "18.4" for the megabyte counter, with the app language's decimal separator. */
internal fun formatMegabytes(bytes: Long): String = String.format(appLocale, "%.1f", bytes / (1024.0 * 1024.0))

/**
 * Channels · Movies · Series · Preparing: a tick when a step is done, a turning ring on the steps being fetched
 * (the lists download side by side), an empty ring for what comes later.
 */
@Composable
private fun LoadSteps(done: Set<LoadStep>, started: Boolean) {
    val downloadsDone = LoadStep.entries.filter { it != LoadStep.PREPARE }.all { it in done }
    Row(horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
        for (step in LoadStep.entries) {
            val busy = started && step !in done && (step != LoadStep.PREPARE || downloadsDone)
            val label = when (step) {
                LoadStep.CHANNELS -> S.channels
                LoadStep.MOVIES -> S.tabMovies
                LoadStep.SERIES -> S.tabSeries
                LoadStep.PREPARE -> S.loadStepPrepare
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepMark(done = step in done, busy = busy)
                Spacer(Modifier.width(8.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (busy) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (step in done || busy) Palette.text else Palette.textMuted,
                )
            }
        }
    }
}

@Composable
private fun StepMark(done: Boolean, busy: Boolean) {
    val turn by rememberInfiniteTransition(label = "step").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "turn",
    )
    Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
        if (done) {
            Box(Modifier.fillMaxSize().background(Palette.accent, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, null, Modifier.size(12.dp), tint = Palette.background)
            }
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 2.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                if (busy) {
                    drawArc(Palette.accent, turn, 270f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                } else {
                    drawArc(Palette.textMuted.copy(alpha = 0.6f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                }
            }
        }
    }
}

@Composable
fun FailedScreen(message: String, onRetry: () -> Unit, onLogout: () -> Unit) {
    val retry = remember { FocusRequester() }
    LaunchedEffect(Unit) { retry.requestSafely() }
    CenteredMessage(S.cannotConnect, message) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ActionButton(S.retry, Icons.Filled.Refresh, onRetry, Modifier.focusRequester(retry))
            ActionButton(S.otherLogin, Icons.AutoMirrored.Filled.Login, onLogout)
        }
    }
}
