package nl.iptvplayer.app.ui

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import nl.iptvplayer.app.AppViewModel
import nl.iptvplayer.app.data.Library
import nl.iptvplayer.app.i18n.AppLanguage
import nl.iptvplayer.app.i18n.I18n
import nl.iptvplayer.app.i18n.S
import nl.iptvplayer.app.i18n.appLocale
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun SettingsTab(vm: AppViewModel, library: Library) {
    val creds = vm.client?.creds
    val account = vm.account
    val languages by vm.storage.languages.collectAsState()
    val visible = vm.visibleLibrary ?: library
    val dateTime = SimpleDateFormat("d MMM yyyy, HH:mm", appLocale)
    val date = SimpleDateFormat("d MMMM yyyy", appLocale)
    var confirmLogout by remember { mutableStateOf(false) }

    // Three groups instead of one long page: the group list on the left, its settings on the right. Focus on a
    // group shows it; Right goes into its settings.
    var section by rememberSaveable { mutableStateOf(SettingsSection.GENERAL) }
    val sectionFocus = rememberListFocusMemory()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(section) { listState.scrollToItem(0) }
    // Coming in from the menu lands on the chosen group, not on whatever setting happens to be nearest.
    Row(
        Modifier.fillMaxSize().focusProperties {
            enter = { if (it == FocusDirection.Enter) FocusRequester.Default else sectionFocus.target ?: FocusRequester.Default }
        }.focusGroup(),
    ) {
        Column(
            Modifier.width(232.dp).padding(start = 40.dp, top = 36.dp).enterFocusAt(sectionFocus),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SettingsSection.entries.forEach { sec ->
                ChipButton(
                    text = sec.label,
                    selected = sec == section,
                    onClick = { section = sec },
                    fill = true,
                    modifier = Modifier
                        .onFocusChanged {
                            if (it.isFocused) {
                                section = sec
                                // Back in the group list: the settings start at the top again.
                                scope.launch { listState.scrollToItem(0) }
                            }
                        }
                        .listFocusTarget(sectionFocus, sec == section),
                )
            }
        }
        LazyColumn(
            // Left from a setting goes to the group list, also from a button further right in a row.
            Modifier.weight(1f).fillMaxHeight().focusProperties {
                exit = { if (it == FocusDirection.Left) sectionFocus.target ?: FocusRequester.Default else FocusRequester.Default }
            }.focusGroup(),
            state = listState,
            contentPadding = PaddingValues(start = 32.dp, end = 56.dp, top = 16.dp, bottom = 48.dp),
        ) {
            when (section) {
                SettingsSection.GENERAL -> {
                item { ProfileSettings(vm) }
                // Right under the profiles: the first thing to look for after a new version.
                item {
                    Heading(S.updates)
                    UpdateSection(vm)
                }
                item {
                    Heading(S.appLanguage)
                    Text(S.appLanguageHint, style = MaterialTheme.typography.bodyMedium, color = Palette.textMuted)
                    Spacer(Modifier.height(14.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            ChipButton(text = lang.nativeName, selected = lang == I18n.language, onClick = { vm.setAppLanguage(lang) })
                        }
                    }
                }
                item {
                    Heading(S.contentLanguages)
                    Text(
                        S.contentLanguagesHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.textMuted,
                    )
                    Spacer(Modifier.height(14.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChipButton(
                            text = S.allLanguages,
                            selected = languages.isEmpty(),
                            onClick = vm::showAllLanguages,
                        )
                        library.languageCounts.forEach { (tag, count) ->
                            ChipButton(
                                text = tag,
                                selected = tag in languages,
                                onClick = { vm.toggleLanguage(tag) },
                                trailing = formatCount(count),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        S.visible(S.libraryCounts(formatCount(visible.movies.size), formatCount(visible.series.size), formatCount(visible.live.size))),
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.textMuted,
                    )
                }
                }
                SettingsSection.PLAYBACK -> {
                item {
                    val format by vm.storage.liveFormat.collectAsState()
                    Heading(S.streamFormat)
                    Text(
                        S.playbackHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.textMuted,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("auto" to S.formatAuto, "ts" to S.formatFast, "m3u8" to S.formatStable).forEach { (value, label) ->
                            ChipButton(text = label, selected = format == value, onClick = { vm.storage.setLiveFormat(value) })
                        }
                    }
                }
                item {
                    val autoNext by vm.storage.autoNextSeconds.collectAsState()
                    Heading(S.autoNext)
                    Text(S.autoNextHint, style = MaterialTheme.typography.bodyMedium, color = Palette.textMuted)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 5, 10, 15).forEach { seconds ->
                            ChipButton(
                                text = if (seconds == 0) S.autoNextOff else S.seconds(seconds),
                                selected = autoNext == seconds,
                                onClick = { vm.storage.setAutoNextSeconds(seconds) },
                            )
                        }
                    }
                }
                item {
                    val timeshift by vm.storage.timeshiftMinutes.collectAsState()
                    Heading(S.timeshift)
                    Text(S.timeshiftHint, style = MaterialTheme.typography.bodyMedium, color = Palette.textMuted)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 15, 30, 60).forEach { minutes ->
                            ChipButton(
                                text = if (minutes == 0) S.autoNextOff else S.minutes(minutes),
                                selected = timeshift == minutes,
                                onClick = { vm.storage.setTimeshiftMinutes(minutes) },
                            )
                        }
                    }
                }
                item {
                    val passthrough by vm.storage.surroundPassthrough.collectAsState()
                    Heading(S.surroundSound)
                    Text(S.surroundSoundHint, style = MaterialTheme.typography.bodyMedium, color = Palette.textMuted)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChipButton(text = S.surroundPassthrough, selected = passthrough, onClick = { vm.storage.setSurroundPassthrough(true) })
                        ChipButton(text = S.surroundStereo, selected = !passthrough, onClick = { vm.storage.setSurroundPassthrough(false) })
                    }
                }
                item {
                    val matchFrameRate by vm.storage.matchFrameRate.collectAsState()
                    Heading(S.frameRate)
                    Text(S.frameRateHint, style = MaterialTheme.typography.bodyMedium, color = Palette.textMuted)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChipButton(text = S.frameRateMatch, selected = matchFrameRate, onClick = { vm.storage.setMatchFrameRate(true) })
                        ChipButton(text = S.frameRateFixed, selected = !matchFrameRate, onClick = { vm.storage.setMatchFrameRate(false) })
                    }
                }
                }
                SettingsSection.ACCOUNT -> {
                item {
                    Heading(S.account)
                    InfoLine(S.server, creds?.server ?: "-")
                    InfoLine(S.user, creds?.username ?: "-")
                    if (account != null) {
                        InfoLine(S.status, S.accountStatus(account.status))
                        InfoLine(S.expiresOn, account.expiresAt?.let { date.format(Date(it * 1000)) } ?: S.unlimited)
                        if (account.maxConnections != null) {
                            InfoLine(S.connections, S.connectionsInUse(account.activeConnections ?: 0, account.maxConnections))
                        }
                    }
                }
                item {
                    Heading(S.library)
                    InfoLine(S.total, S.libraryCounts(formatCount(library.movies.size), formatCount(library.series.size), formatCount(library.live.size)))
                    InfoLine(S.updated, if (vm.refreshing) S.refreshing else dateTime.format(Date(library.updatedAt)))
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ActionButton(S.refreshLists, Icons.Filled.Refresh, onClick = vm::refreshInBackground)
                        ActionButton(S.logout, Icons.AutoMirrored.Filled.Logout, onClick = { confirmLogout = true })
                    }
                    if (confirmLogout) {
                        ConfirmRemoval(
                            title = S.logoutWarning,
                            question = S.logoutQuestion,
                            confirmLabel = S.logout,
                            confirmIcon = Icons.AutoMirrored.Filled.Logout,
                            onConfirm = { confirmLogout = false; vm.logout() },
                            onDismiss = { confirmLogout = false },
                        )
                    }
                    Heading(S.settingsHelp)
                    Text(
                        S.settingsFooter,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.textMuted,
                    )
                    Spacer(Modifier.height(10.dp))
                    TmdbBadge(text = S.tmdbNotice)
                }
                }
            }
        }
    }
}

private enum class SettingsSection {
    GENERAL, PLAYBACK, ACCOUNT;

    val label: String get() = when (this) {
        GENERAL -> S.settingsGeneral
        PLAYBACK -> S.playback
        ACCOUNT -> S.account
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(label, color = Palette.textMuted, modifier = Modifier.width(180.dp))
        Text(value)
    }
}
