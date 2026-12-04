package tv.scenichome.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import java.util.Locale

internal data class SubtitleOption(val preference: String?, val label: String, val track: TextTrack? = null)

internal val subtitleOptionOrder = compareBy<SubtitleOption> {
    when (it.preference) {
        null -> 0
        "en" -> 1
        "fa" -> 2
        BILINGUAL_SUBTITLES -> 3
        else -> 4
    }
}.thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }

private val TextTrack.pickerLabel: String
    get() = when (preference) {
        "en" -> "English"
        "fa" -> "Persian"
        else -> {
            val language = subtitleDisplayName(group.getTrackFormat(index).language, null)
            if (language == null || name.startsWith(language, ignoreCase = true)) name else "$language · $name"
        }
    }

internal fun subtitleOptions(tracks: List<TextTrack>): List<SubtitleOption> = buildList {
    add(SubtitleOption(null, "Off"))
    for (track in tracks) add(SubtitleOption(track.preference, track.pickerLabel, track))
    if (tracks.bilingualTracks().isNotEmpty()) add(SubtitleOption(BILINGUAL_SUBTITLES, "English + Persian"))
}.sortedWith(subtitleOptionOrder)

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun SubtitlePicker(
    tracks: List<TextTrack>,
    active: List<TextTrack>,
    close: () -> Unit,
    openSettings: () -> Unit,
    select: (SubtitleOption) -> Unit,
) {
    val options = remember(tracks) { subtitleOptions(tracks) }
    val current = when (active.size) {
        0 -> 0
        1 -> options.indexOfFirst { it.track == active.first() }
        else -> options.indexOfFirst { it.preference == BILINGUAL_SUBTITLES }
    }.coerceAtLeast(0)
    val initial = remember { FocusMove("language/$current", 0) }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = if (current < 4) 0 else current)
    val settingsFocus = remember { FocusRequester() }
    var focused by remember { mutableStateOf<String?>(null) }
    var focusOnOpen by remember { mutableStateOf(true) }
    val onFocus: (String) -> Unit = {
        focused = it
        if (it == initial.id) focusOnOpen = false
    }
    BanamaDialog(close) {
        Column(
            Modifier.widthIn(max = 384.dp).fillMaxWidth().heightIn(max = 368.dp)
                .background(panel, tileShape).border(1.dp, edge, tileShape).padding(16.dp)
                .guardDialogSelection { focused }, verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Subtitles", Modifier.weight(1f).semantics { heading() }, color = foreground,
                    fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                MediaIconButton("Subtitle settings", R.drawable.media_settings, "subtitle/settings", null, onFocus,
                    modifier = Modifier.size(48.dp).focusRequester(settingsFocus), click = openSettings)
            }
            if (tracks.isEmpty()) Text("No subtitles available", color = secondary, fontSize = 16.sp)
            // Keep Off and the preferred languages visible when the active row already fits.
            CompositionLocalProvider(LocalBringIntoViewSpec provides remember { object : BringIntoViewSpec {} }) {
                LazyColumn(Modifier.selectableGroup(), state = list, contentPadding = PaddingValues(4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(options) { index, option ->
                        Action(option.label, { select(option) }, "language/$index", initial.takeIf { focusOnOpen }, onFocus,
                            Modifier.fillMaxWidth().focusProperties { right = settingsFocus }.semantics {
                                role = Role.RadioButton
                                selected = current == index
                            },
                            icon = R.drawable.media_check.takeIf { current == index })
                    }
                }
            }
        }
    }
}

@Composable
internal fun SubtitleSettings(
    active: List<TextTrack>,
    delays: Map<String, Long>,
    style: SubtitleStyle,
    playbackLabel: String,
    playing: Boolean,
    ready: Boolean,
    togglePlayback: () -> Unit,
    close: () -> Unit,
    adjust: (String, Long) -> Unit,
    applyStyle: (SubtitleStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf<String?>(null) }
    val onFocus: (String) -> Unit = { focused = it }
    val initial = remember { FocusMove(if (ready) "subtitle/play" else "subtitle/close", 0) }
    Column(
        modifier.background(panel, tileShape).border(1.dp, edge, tileShape).padding(16.dp)
            .semantics { paneTitle = "Subtitle settings" }.guardDialogSelection { focused },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Subtitle settings", Modifier.weight(1f).semantics { heading() }, color = foreground,
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            MediaIconButton(playbackLabel, if (playing) R.drawable.media_pause else R.drawable.media_play,
                "subtitle/play", initial, onFocus, enabled = ready, click = togglePlayback)
            MediaIconButton("Close subtitle settings", R.drawable.media_close, "subtitle/close", initial, onFocus, click = close)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 4.dp, horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (active.isNotEmpty()) {
                SettingsHeading("Timing")
                for (track in active) {
                    val name = track.pickerLabel
                    val delay = delays[track.preference] ?: 0L
                    val value = if (delay == 0L) "0.0 s" else String.format(Locale.getDefault(), "%+.1f s", delay / 1000.0)
                    AdjustmentRow(name, value) {
                        MediaIconButton("Show $name half a second earlier", R.drawable.media_minus, "earlier/${track.preference}",
                            null, onFocus, modifier = Modifier.size(48.dp).semantics { stateDescription = value }) {
                            adjust(track.preference, -500L)
                        }
                        MediaIconButton("Show $name half a second later", R.drawable.media_plus, "later/${track.preference}",
                            null, onFocus, modifier = Modifier.size(48.dp).semantics { stateDescription = value }) {
                            adjust(track.preference, 500L)
                        }
                    }
                }
            }
            SettingsHeading("Appearance", Modifier.padding(top = if (active.isEmpty()) 0.dp else 8.dp))
            StyleSetting("Text size", SubtitleSize.entries, style.size, onFocus) { applyStyle(style.copy(size = it)) }
            StyleSetting("Text color", SubtitleColor.entries, style.color, onFocus) { applyStyle(style.copy(color = it)) }
            StyleSetting("Background", SubtitleBackground.entries, style.background, onFocus) { applyStyle(style.copy(background = it)) }
            StyleSetting("Bottom margin", SubtitleMargin.entries, style.margin, onFocus) { applyStyle(style.copy(margin = it)) }
        }
    }
}

@Composable
private fun SettingsHeading(label: String, modifier: Modifier = Modifier) {
    Text(label, modifier.semantics { heading() }, color = secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun AdjustmentRow(label: String, value: String, swatch: SubtitleColor? = null, buttons: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, color = foreground, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (swatch != null) Box(Modifier.size(10.dp).background(Color(swatch.argb), CircleShape))
                Text(value, color = secondary, fontSize = 15.sp)
            }
        }
        buttons()
    }
}

@Composable
private fun <T : Enum<T>> StyleSetting(label: String, choices: List<T>, current: T, onFocus: (String) -> Unit, select: (T) -> Unit) {
    fun name(choice: T) = choice.name.lowercase(Locale.ROOT).replaceFirstChar(Char::uppercaseChar)
    val previous = choices[(current.ordinal + choices.size - 1) % choices.size]
    val next = choices[(current.ordinal + 1) % choices.size]
    val value = name(current)
    AdjustmentRow(label, value, current as? SubtitleColor) {
        MediaIconButton("$label, previous: ${name(previous)}", R.drawable.media_previous, "$label/previous", null, onFocus,
            modifier = Modifier.size(48.dp).semantics { stateDescription = value }) { select(previous) }
        MediaIconButton("$label, next: ${name(next)}", R.drawable.media_next, "$label/next", null, onFocus,
            modifier = Modifier.size(48.dp).semantics { stateDescription = value }) { select(next) }
    }
}
