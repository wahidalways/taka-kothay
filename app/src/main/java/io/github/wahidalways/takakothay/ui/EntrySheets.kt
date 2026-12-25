package io.github.wahidalways.takakothay.ui

import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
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
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.CategoryRow
import kotlinx.coroutines.launch

// The sheets and questions of an entry's page (design/mockups/04-entry-detail: cat, which, name).

/**
 * [content] gets a way to answer: the sheet slides away first and then acts, so a double tap's second tap can't land on
 * the page. [foot] stays put under it, for Save and the pad, until there's too little room. [held] while something's
 * typed: only Back and Close shut it then, not a brush of the thumb. [leave] slides it away for good. It takes no taps
 * just after it opens, or after a [window] over it opens or closes. [head] goes across its top in place of the handle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Sheet(
    onClose: () -> Unit, held: Boolean = false, leave: Boolean = false, window: Boolean = false, foot: (@Composable ColumnScope.() -> Unit)? = null,
    head: (@Composable ColumnScope.(answer: (() -> Unit) -> Unit) -> Unit)? = null,
    content: @Composable ColumnScope.(answer: (() -> Unit) -> Unit) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val fresh by justChanged(window)
    // Also when the phone turned halfway: the new sheet would cut the slide short and stand there again
    LaunchedEffect(leave) { if (leave) try { state.hide() } finally { onClose() } }
    val tight = foot != null && tightForPad()
    val answer = { act: () -> Unit -> if (state.targetValue != SheetValue.Hidden) scope.launch { state.hide() }.invokeOnCompletion { act() } }
    ModalBottomSheet(
        onClose, sheetState = state, sheetGesturesEnabled = !held, containerColor = if (head == null) colours.top else Band.back, scrimColor = colours.scrim,
        // A tap on the handle shuts a sheet too, so a held one's is only drawn
        dragHandle = if (held || head != null) null else ({ BottomSheetDefaults.DragHandle() }),
        // The green goes on behind the status bar, and what's under it behind the bar below
        contentWindowInsets = { BottomSheetDefaults.modalWindowInsets.union(WindowInsets.displayCutout.only(WindowInsetsSides.Top)).let { if (head == null) it else it.only(WindowInsetsSides.Top) } },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = true, shouldDismissOnClickOutside = !held && !fresh),
    ) {
        StayFull()
        Column(Modifier.settled(Unit) { fresh }.then(if (head == null) Modifier else Modifier.background(colours.nav))) {
            if (held && head == null) BottomSheetDefaults.DragHandle(Modifier.align(Alignment.CenterHorizontally).clearAndSetSemantics {})
            if (!tight) head?.invoke(this, answer)
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
                if (tight) head?.invoke(this, answer)
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = if (foot == null) 24.dp else 8.dp)) {
                    content(answer)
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

/** The one category picker, for one entry, several, or with [title] a receiver's rule, which [onDelete] deletes. The last tile makes a new category and picks it (R13). */
@Composable
fun CategorySheet(
    data: EntriesData, texts: EntryTexts, db: AppDb, chosen: Long?, onClose: () -> Unit, title: String? = null, small: String? = null, onDelete: (() -> Unit)? = null, onPick: (Long) -> Unit,
) = Sheet(onClose) { answer ->
    // Most used first, and not in another order while you look
    val tiles = remember { data.byUse() }
    val scope = rememberCoroutineScope()
    var naming by rememberSaveable { mutableStateOf(false) }
    var made by rememberSaveable { mutableStateOf<Long?>(null) }
    // Picked once the page knows it too, or it would have no name there yet
    LaunchedEffect(made, data.categories) { made?.let { id -> if (data.categories.any { it.id == id }) answer { onPick(id) } } }
    if (naming) {
        SheetTitle(stringResource(R.string.new_category))
        NameForm("", { data.taken(it, texts) }) { name -> scope.launch { made = db.dao().insertCategory(CategoryRow(name = name, colour = "other")) } }
        return@Sheet
    }
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.Bottom) {
        SheetTitle(title ?: stringResource(R.string.category), Modifier.padding(end = 8.dp))
        Text(small ?: stringResource(R.string.most_used), Modifier.padding(bottom = 4.dp), colours.ink3, style = MaterialTheme.typography.labelMedium)
    }
    // Two a row, until large text no longer fits half the width (Q8)
    val across = if (LocalDensity.current.fontScale > 1.4f) 1 else 2
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
        (tiles + null).chunked(across).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                row.forEach { c ->
                    val tile = Modifier.weight(1f).fillMaxHeight()
                    if (c == null) NewTile(tile) { naming = true } else Tile(c, texts, c.id == chosen, tile) { answer { onPick(c.id) } }
                }
                if (row.size < across) Spacer(Modifier.weight(1f))
            }
        }
    }
    if (onDelete != null) QuietButton(stringResource(R.string.delete_rule), Modifier.fillMaxWidth().padding(top = 12.dp)) { answer(onDelete) }
}

@Composable
private fun NewTile(modifier: Modifier, onTap: () -> Unit) = Row(
    modifier.clip(RoundedCornerShape(12.dp)).background(colours.raised).border(1.dp, colours.rule2, RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp).padding(start = 10.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    Glyph(R.drawable.ic_plus, null, Modifier.size(16.dp))
    Text(stringResource(R.string.new_category), Modifier.weight(1f), colours.ink2, style = MaterialTheme.typography.bodyMedium)
}

/** What's wrong with [name] for a category, or null: two with one name can't be told apart. [id] is the one being renamed. */
internal fun EntriesData.taken(name: String, texts: EntryTexts, id: Long? = null): Int? =
    if (categories.any { it.deletedAt == null && it.id != id && texts.category(it).equals(name, ignoreCase = true) }) R.string.category_exists else null

@Composable
internal fun SheetTitle(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)

/** A name to type and its Save. [wrong] says what's the matter with one, or null. Without [typing] the keyboard waits for a tap. */
@Composable
internal fun NameForm(name: String, wrong: (String) -> Int? = { null }, typing: Boolean = true, onSave: (String) -> Unit) {
    var typed by rememberSaveable { mutableStateOf(name) }
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (typing) focus.requestFocus() }
    Field(R.string.name) { Well { Typing(typed, stringResource(R.string.name_type), { typed = it; problem = null }, Modifier.focusRequester(focus)) } }
    problem?.let { Text(stringResource(it), Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium) }
    MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(top = 20.dp)) {
        problem = if (typed.isBlank()) R.string.name_missing else wrong(typed.trim())
        if (problem == null && !saved) {
            saved = true
            onSave(typed.trim())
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
        title = { StayFull(); Text(title, style = MaterialTheme.typography.titleLarge) },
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

/** A question with two answers, such as "Also tag the 12 earlier ones?" (R14). A tap outside doesn't answer it. */
@Composable
fun Question(question: String, onNo: () -> Unit, body: String? = null, @StringRes yes: Int = R.string.yes, @StringRes no: Int = R.string.no, onClose: () -> Unit = onNo, onYes: () -> Unit) = AlertDialog(
    onClose, { QuietButton(stringResource(yes), onClick = onYes) }, dismissButton = { QuietButton(stringResource(no), onClick = onNo) },
    title = { StayFull(); Text(question, style = MaterialTheme.typography.titleLarge) }, text = body?.let { { Text(it, style = MaterialTheme.typography.bodyMedium) } },
    shape = RoundedCornerShape(28.dp), containerColor = colours.top, titleContentColor = colours.ink, textContentColor = colours.ink2, properties = DialogProperties(dismissOnClickOutside = false),
)

/** Something to know, with one OK. */
@Composable
internal fun Notice(@StringRes title: Int, body: String, onClose: () -> Unit) = AlertDialog(
    onClose, { QuietButton(stringResource(R.string.ok), onClick = onClose) },
    title = { StayFull(); Text(stringResource(title), style = MaterialTheme.typography.titleLarge) }, text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
    shape = RoundedCornerShape(28.dp), containerColor = colours.top, titleContentColor = colours.ink, textContentColor = colours.ink2,
)

/** "Name this number" (R16). */
@Composable
fun NameSheet(number: String, name: String, onClose: () -> Unit, onSave: (String) -> Unit) = Sheet(onClose) { answer ->
    SheetTitle(stringResource(R.string.name_number))
    Text(number, Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    NameForm(name) { typed -> answer { onSave(typed) } }
}
