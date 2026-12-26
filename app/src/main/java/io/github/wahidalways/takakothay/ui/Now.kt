package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Money

// What you have now, for who types everything (design/mockups/money-now-note, owner 26 Dec): what's there to spend, and what you put by.

/** The two amounts on the green, the one being typed bright. */
@Composable
private fun NowRows(spend: Long, saved: Long, second: Boolean, onSecond: (Boolean) -> Unit) = Column(Modifier.padding(top = 8.dp)) {
    NowRow(R.drawable.ic_wallet, R.string.now_spend, R.string.now_spend_small, spend, !second) { onSecond(false) }
    NowRow(R.drawable.ic_bank, R.string.now_saved, R.string.now_saved_small, saved, second) { onSecond(true) }
}

@Composable
private fun NowRow(@DrawableRes icon: Int, @StringRes name: Int, @StringRes small: Int, minor: Long, on: Boolean, onTap: () -> Unit) = Column(Modifier.alpha(if (on) 1f else 0.7f)) {
    Row(
        Modifier.fillMaxWidth().rowTap(Modifier.clickable(role = Role.Button, onClick = onTap)).heightIn(min = 64.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) { if (on) liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Glyph(icon, null, Modifier.size(22.dp), Band.ink)
        Column(Modifier.weight(1f)) {
            Text(stringResource(name), color = Band.ink, fontWeight = FontWeight.Medium)
            Text(stringResource(small), color = Band.ink2, style = MaterialTheme.typography.bodyMedium)
        }
        MoneyFigure(Money(minor), typed = true, colour = Band.ink, unit = Band.ink2, size = 32.sp)
        if (on) Box(Modifier.size(2.dp, 30.dp).background(Band.ink))
    }
    HorizontalDivider(thickness = if (on) 2.dp else 1.dp, color = if (on) Band.coin else Band.ink.copy(alpha = 0.3f))
}

/** The pad under them: Next goes from the first to the second, and then on. */
@Composable
private fun NowPad(spend: Long, saved: Long, second: Boolean, onSecond: (Boolean) -> Unit, onType: (Long, Long) -> Unit, onDone: () -> Unit) {
    // The first digit over an amount that's there already starts it afresh
    var first by rememberSaveable(second) { mutableStateOf(true) }
    var now by asTyped(spend to saved)
    fun type(key: String?) {
        now = if (second) now.copy(second = typeOn(now.second, key, first && key != null)) else now.copy(first = typeOn(now.first, key, first && key != null))
        onType(now.first, now.second)
        first = false
    }
    NumberPad(::type, { type(null) }, save = stringResource(R.string.next), saveIcon = R.drawable.ic_right) { if (second) onDone() else onSecond(true) }
}

/** Setup's own page for it. Skipped, My money asks for it. */
@Composable
fun Now(spend: Long, saved: Long, onType: (Long, Long) -> Unit, onBack: () -> Unit, onSkip: () -> Unit, onNext: () -> Unit) {
    var second by rememberSaveable { mutableStateOf(false) }
    SetupPage(
        4f, null, null, { if (second) second = false else onBack() }, onSkip = onSkip,
        pad = { NowPad(spend, saved, second, { second = it }, onType, onNext) }, art = { Asked(R.string.now_title, R.string.now_sub) { NowRows(spend, saved, second) { second = it } } },
    )
}

/** The same over My money, when it was skipped. */
@Composable
internal fun NowSheet(onClose: () -> Unit, onDone: (Long, Long) -> Unit) {
    var spend by rememberSaveable { mutableStateOf(0L) }
    var saved by rememberSaveable { mutableStateOf(0L) }
    var second by rememberSaveable { mutableStateOf(false) }
    var done by rememberSaveable { mutableStateOf(false) }
    Sheet(onClose, held = spend + saved > 0, leave = done, foot = {
        NowPad(spend, saved, second, { second = it }, { a, b -> spend = a; saved = b }) { if (!done) { done = true; onDone(spend, saved) } }
    }, head = { answer ->
        NoteTop(0) {
            Column(Modifier.padding(start = 24.dp, end = 12.dp, top = 6.dp, bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.now_title), Modifier.weight(1f).semantics { heading() }, Band.ink, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium)
                    IconButton({ answer(onClose) }) { Glyph(R.drawable.ic_close, stringResource(R.string.close_it), Modifier.size(22.dp), Band.ink) }
                }
                Column(Modifier.padding(end = 12.dp)) {
                    Text(stringResource(R.string.now_sub), color = Band.ink2)
                    NowRows(spend, saved, second) { second = it }
                }
            }
        }
    }) {}
}
