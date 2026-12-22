package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.data.CategoryRow
import kotlinx.coroutines.launch

// The sheets and questions of an entry's page (design/mockups/04-entry-detail: cat, which, name).

/**
 * [content] gets a way to answer: the sheet slides away first and then acts, so a double tap's second tap can't land on
 * the page. [foot] stays put under it, for Save and the pad, until there's too little room. [held] while something's
 * typed: only Back and Close shut it then, not a brush of the thumb. [leave] slides it away for good. It takes no taps
 * just after it opens, or after a [window] over it opens or closes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Sheet(
    onClose: () -> Unit, held: Boolean = false, leave: Boolean = false, window: Boolean = false, foot: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.(answer: (() -> Unit) -> Unit) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val fresh by justChanged(window)
    // Also when the phone turned halfway: the new sheet would cut the slide short and stand there again
    LaunchedEffect(leave) { if (leave) try { state.hide() } finally { onClose() } }
    val tight = foot != null && tightForPad()
    ModalBottomSheet(
        onClose, sheetState = state, sheetGesturesEnabled = !held, containerColor = colours.top, scrimColor = colours.scrim,
        // A tap on the handle shuts a sheet too, so a held one's is only drawn
        dragHandle = if (held) null else ({ BottomSheetDefaults.DragHandle() }),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = true, shouldDismissOnClickOutside = !held && !fresh),
    ) {
        Column(Modifier.settled(Unit) { fresh }) {
            if (held) BottomSheetDefaults.DragHandle(Modifier.align(Alignment.CenterHorizontally).clearAndSetSemantics {})
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = if (foot == null) 24.dp else 8.dp)) {
                    content { act -> if (state.targetValue != SheetValue.Hidden) scope.launch { state.hide() }.invokeOnCompletion { act() } }
                }
                if (tight) foot?.invoke(this)
            }
            if (!tight && foot != null) {
                val rule = colours.rule
                // A line over it while a row or more is hidden under it, as on a small phone
                Column(Modifier.drawBehind { if (scroll.maxValue - scroll.value > 24.dp.toPx()) drawLine(rule, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }) { foot() }
            }
        }
    }
}

/** The one category picker, for one entry or several. [tiles] come most used first. */
@Composable
fun CategorySheet(tiles: List<CategoryRow>, texts: EntryTexts, chosen: Long?, onClose: () -> Unit, onPick: (Long) -> Unit) = Sheet(onClose) { answer ->
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.Bottom) {
        Text(stringResource(R.string.category), Modifier.padding(end = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.most_used), Modifier.padding(bottom = 4.dp), colours.ink3, style = MaterialTheme.typography.labelMedium)
    }
    // Two a row, until large text no longer fits half the width (Q8)
    val across = if (LocalDensity.current.fontScale > 1.4f) 1 else 2
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
        tiles.chunked(across).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                row.forEach { Tile(it, texts, it.id == chosen, Modifier.weight(1f).fillMaxHeight()) { answer { onPick(it.id) } } }
                if (row.size < across) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tile(c: CategoryRow, texts: EntryTexts, on: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.clip(shape).then(if (on) Modifier.background(colours.accCtr) else Modifier.border(1.dp, colours.rule2, shape))
            .selectable(on, role = Role.RadioButton, onClick = onPick).heightIn(min = 48.dp).padding(start = 14.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Dot(colours.category(c.colour))
        Text(texts.category(c), Modifier.weight(1f), if (on) colours.onAccCtr else colours.ink, style = MaterialTheme.typography.bodyMedium, fontWeight = if (on) FontWeight.Medium else null)
        if (on) Glyph(R.drawable.ic_check, null, Modifier.size(18.dp), colours.onAccCtr)
    }
}

/** `.ch`: one answer of a question. Without [on] a tap acts at once, so it's a button with the ring only drawn; [opens] says it leads on to a sheet. */
@Composable
fun Answer(text: String, small: String, on: Boolean?, opens: Boolean = false, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().then(if (on == null) Modifier.clickable(role = Role.Button, onClick = onTap) else Modifier.selectable(on, role = Role.RadioButton, onClick = onTap))
        .heightIn(min = 64.dp).padding(vertical = 10.dp),
    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) {
    RadioButton(on == true, null, colors = RadioButtonDefaults.colors(selectedColor = colours.accText, unselectedColor = colours.ink3))
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(text)
        Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
    }
    if (opens) Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
}

/** "Just this one?" (R15). Each answer is its text and what it means; the first is picked until you pick the other. */
@Composable
fun WhichDialog(title: String, one: Pair<String, String>, every: Pair<String, String>, onClose: () -> Unit, onChange: (every: Boolean) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onClose, { QuietButton(stringResource(R.string.change)) { onChange(all) } }, dismissButton = { QuietButton(stringResource(R.string.cancel), onClick = onClose) },
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                Answer(one.first, one.second, !all) { all = false }
                HorizontalDivider(color = colours.rule)
                Answer(every.first, every.second, all) { all = true }
            }
        },
        shape = RoundedCornerShape(28.dp), containerColor = colours.top, titleContentColor = colours.ink, textContentColor = colours.ink,
    )
}

/** "Also tag the 12 earlier ones?" (R14). A tap outside doesn't answer it. */
@Composable
fun EarlierDialog(question: String, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(
    onNo, { QuietButton(stringResource(R.string.yes), onClick = onYes) }, dismissButton = { QuietButton(stringResource(R.string.no), onClick = onNo) },
    title = { Text(question, style = MaterialTheme.typography.titleLarge) },
    shape = RoundedCornerShape(28.dp), containerColor = colours.top, titleContentColor = colours.ink, properties = DialogProperties(dismissOnClickOutside = false),
)

/** "Name this number" (R16). */
@Composable
fun NameSheet(number: String, name: String, onClose: () -> Unit, onSave: (String) -> Unit) = Sheet(onClose) { answer ->
    var typed by rememberSaveable { mutableStateOf(name) }
    var missing by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Text(stringResource(R.string.name_number), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    Text(number, Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    Field(R.string.name) { Well { Typing(typed, stringResource(R.string.name), { typed = it; missing = false }, Modifier.focusRequester(focus)) } }
    if (missing) Text(stringResource(R.string.name_missing), Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
    MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(top = 20.dp)) { if (typed.isBlank()) missing = true else answer { onSave(typed.trim()) } }
}
