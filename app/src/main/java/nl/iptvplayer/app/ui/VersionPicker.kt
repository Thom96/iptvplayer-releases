package nl.iptvplayer.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.iptvplayer.app.AppViewModel
import nl.iptvplayer.app.data.Library
import nl.iptvplayer.app.data.MediaItem
import nl.iptvplayer.app.data.Versions
import nl.iptvplayer.app.i18n.I18n
import nl.iptvplayer.app.i18n.S

/**
 * Next to the buttons of a detail screen: one chip per language this film or series is on offer in
 * ("NL", "FR", "DE"). Choosing one shows that version in place of this one. Nothing when there is only one.
 */
@Composable
internal fun RowScope.VersionPicker(vm: AppViewModel, item: MediaItem) {
    val library = vm.library ?: return
    val versions by produceState(emptyList<Pair<MediaItem, String>>(), library, item.key) {
        value = withContext(Dispatchers.Default) { versionChoices(library, item) }
    }
    if (versions.isEmpty()) return
    Row(Modifier.align(Alignment.CenterVertically), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        versions.forEach { (version, label) ->
            ChipButton(
                text = label,
                selected = version.key == item.key,
                onClick = { if (version.key != item.key) vm.switchVersion(version) },
            )
        }
    }
}

/** The versions of [item] to choose from, with the text for their chip; empty when there is nothing to choose. */
internal fun versionChoices(library: Library, item: MediaItem): List<Pair<MediaItem, String>> =
    Versions.choices(library, item, Versions.labelsFor(I18n.language.code)).map { (v, label) -> v to (label ?: S.versionOther) }
