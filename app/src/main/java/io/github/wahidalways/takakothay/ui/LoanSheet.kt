package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.Answered
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.CashHeld
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.MadeEntry
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.addToLoan
import io.github.wahidalways.takakothay.data.cashHeld
import io.github.wahidalways.takakothay.data.putBack
import io.github.wahidalways.takakothay.data.setLoan
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The names you've given before. */
@Composable
private fun known(db: AppDb): List<String> = produceState(emptyList<String>()) { value = db.dao().people().map { it.name } }.value

/** Where a part that's back is now, or what you paid it back from. */
private enum class Place { HAND, ELSEWHERE, BANK }

/**
 * A loan you type (R37, design/mockups/loan-note): a new one, or on [on] either [more] of it or a part that's back. Only the
 * amount is asked. A part that came by a bank or wallet has its SMS here already, so you pick which it was (person-note).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoanSheet(data: EntriesData, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav, on: Debt?, more: Boolean, onClose: () -> Unit) {
    val today = Instant.now().dhakaDate()
    var side by rememberSaveable { mutableStateOf(on?.side ?: LoanSide.LENT) }
    var minor by rememberSaveable { mutableStateOf(0L) }
    var first by rememberSaveable { mutableStateOf(true) }
    var name by rememberSaveable { mutableStateOf("") }
    var inCash by rememberSaveable { mutableStateOf(true) }
    // Empty is the moment of Save
    var day by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var dates by rememberSaveable { mutableStateOf(false) }
    var over by rememberSaveable { mutableStateOf(false) }
    var late by rememberSaveable { mutableStateOf(false) }
    var missing by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val left = rememberSaveable { on?.money?.minor ?: 0L }
    var place by rememberSaveable { mutableStateOf(Place.HAND) }
    var noSms by rememberSaveable { mutableStateOf(false) }
    var pick by rememberSaveable { mutableStateOf<Long?>(null) }
    val part = on.takeIf { !more }
    // One of an account you hide would tell its amount
    val maybe = remember(data, texts, part) { if (part == null) emptyList() else data.maybeBack(part, today).filter { !texts.away(it) } }
    val picking = place == Place.BANK && !noSms
    val picked = maybe.firstOrNull { it.id == pick }
    val shown = if (picking) picked?.amountMinor ?: 0L else minor
    val linked = stringResource(R.string.part_linked)
    val cash = produceState<CashHeld?>(null, data) { if (!saved) value = db.cashHeld().takeIf { it.started } }.value
    val out = (if (more) side.given else side.back) == Direction.OUT

    fun at(now: Instant) = (day?.let { now.on(it) } ?: now).toEpochMilli()
    fun save(onYou: Long? = null, before: Long? = null) {
        if (saved) return
        saved = true
        val now = Instant.now()
        val made = MadeEntry(if (out) CountAs.SPENT else CountAs.IN, minor, "", null, null, before ?: at(now))
        scope.launch { db.addToLoan(on?.id, side, name.trim().ifEmpty { null }, made, now.toEpochMilli(), inCash, onYou) }
    }
    fun link(e: EntryLine) {
        if (saved || part == null) return
        saved = true
        var before = Answered(emptyList())
        nav.undoable(linked, { before = db.setLoan(e.id, part.side, part.who, part.id) }) { db.putBack(before) }
    }
    fun trySave(asked: Boolean = false) {
        missing = minor == 0L
        if (!missing && !asked && out && inCash && day == null && cash != null && data.mayBeLate(cash, minor, null, today)) { late = true; return }
        // As for cash you spent: it asks what's on you when it's more than the wallet has
        val short = out && inCash && cash != null && cash.minor >= 0 && minor > cash.minor && at(Instant.now()) > cash.countedAt
        if (short) over = true else if (!missing) save()
    }

    val amount = remember { FocusRequester() }
    val typing = WindowInsets.isImeVisible
    Sheet(onClose, held = minor != 0L || name.isNotEmpty() || pick != null, leave = saved, window = dates || late, foot = {
        if (missing) Missing()
        if (picking) { if (picked != null) MainButton(stringResource(R.string.save), R.drawable.ic_check, Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) { link(picked) } }
        else if (WindowInsets.isImeVisible) MainButton(
            if (minor == 0L) stringResource(R.string.save) else stringResource(R.string.save_amount, Money(minor).exact(lang)), Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        ) { trySave() }
        else NumberPad({ minor = typeOn(minor, it, first); first = false; missing = false }, { minor = typeOn(minor, null); first = false }, ready = minor > 0) { trySave() }
    }, head = { answer ->
        NoteTop(0) {
            LaunchedEffect(typing) { if (!typing) amount.requestFocus() }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (on == null) FlowRow(Modifier.weight(1f).selectableGroup()) {
                    Side(stringResource(R.string.lent_tab), side == LoanSide.LENT) { side = LoanSide.LENT }
                    Side(stringResource(R.string.borrowed_tab), side == LoanSide.BORROWED) { side = LoanSide.BORROWED }
                } else Text(
                    when {
                        more -> stringResource(if (side == LoanSide.LENT) R.string.lend_more else R.string.borrow_more)
                        side == LoanSide.BORROWED -> stringResource(R.string.paid_some)
                        else -> on.who?.let { stringResource(R.string.name_repaid, it) } ?: stringResource(R.string.got_some)
                    },
                    Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() }, Band.ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium,
                )
                IconButton({ answer(onClose) }) { Glyph(R.drawable.ic_close, stringResource(R.string.close_it), Modifier.size(22.dp), Band.ink) }
            }
            Row(
                Modifier.fillMaxWidth().then(if (typing) Modifier.clickable { amount.requestFocus() } else Modifier).focusRequester(amount).focusable().padding(horizontal = 24.dp).heightIn(min = 88.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) { TypedOnNote(shown, cursor = !typing && !picking) }
            FlowRow(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, bottom = 6.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                val after = if (more) left + shown else left - shown
                Text(
                    if (on == null) "" else if (after < 0) stringResource(R.string.more_than_left, Money(-after).text(lang)) else stringResource(R.string.left_after, Money(after).text(lang)),
                    color = if (after < 0) Band.short else Band.ink2, fontSize = 15.sp,
                )
                // A payment has its own day
                if (!picking) NoteLink(day?.shortText(lang) ?: stringResource(R.string.today), R.drawable.ic_down) { dates = true }
            }
        }
    }) {
        if (on == null) {
            Text(stringResource(if (side == LoanSide.LENT) R.string.lent_who else R.string.borrowed_who), Modifier.padding(start = 4.dp, top = 16.dp).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            FlowRow(Modifier.padding(start = 4.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) { known(db).take(4).forEach { Giver(it, it == name) { name = if (it == name) "" else it } } }
            Well(Modifier.padding(horizontal = 4.dp)) { Typing(name, stringResource(R.string.who_optional), { name = it }) }
        }
        if (part != null) Where(out, place, { place = it; inCash = it == Place.HAND; noSms = false; missing = false }) {
            if (picking) Payments(maybe, part.side, pick, texts, today, { pick = it }) { noSms = true }
        } else SwitchRow(stringResource(if (out) R.string.cash_out else R.string.cash_in), stringResource(if (out) R.string.cash_out_small else R.string.cash_in_small), inCash, side = 4.dp) { inCash = it }
    }
    if (dates) DayDialog(day ?: today, today, { dates = false }) { day = it.takeIf { d -> d != today } }
    if (over && cash != null) OverSheet(cash.minor, minor, data.own, leave = saved, onClose = { over = false }) { save(it) }
    if (late && cash != null) LateAsk(cash, { late = false }, { late = false; trySave(asked = true) }) { late = false; save(before = cash.countedAt) }
}

/** "Where is the money now?", or what you paid it from. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Where(out: Boolean, place: Place, onPick: (Place) -> Unit, more: @Composable () -> Unit) = Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp)) {
    Head(if (out) R.string.paid_from else R.string.where_now, null)
    FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
        Giver(stringResource(if (out) R.string.from_hand else R.string.in_hand), place == Place.HAND) { onPick(Place.HAND) }
        Giver(stringResource(if (out) R.string.from_elsewhere else R.string.spent_already), place == Place.ELSEWHERE) { onPick(Place.ELSEWHERE) }
        Giver(stringResource(R.string.bank_or_wallet), place == Place.BANK) { onPick(Place.BANK) }
    }
    if (place == Place.HAND && !out) Text(stringResource(R.string.in_hand_small), Modifier.padding(top = 4.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
    more()
}

/** "Which payment was theirs?" */
@Composable
private fun Payments(maybe: List<EntryLine>, side: LoanSide, chosen: Long?, texts: EntryTexts, today: LocalDate, onPick: (Long) -> Unit, onNone: () -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(if (maybe.isEmpty()) R.string.no_payments else if (side == LoanSide.LENT) R.string.which_theirs else R.string.which_yours), Modifier.padding(top = 8.dp), colours.ink3)
    Column(Modifier.selectableGroup()) {
        (if (all) maybe else maybe.take(FEW)).forEachIndexed { i, e ->
            if (i > 0) HorizontalDivider(color = colours.rule)
            // Money you haven't said anything about may be a salary you hide, so it asks for the PIN first
            val secret = texts.secret(e)
            val guard = guard(secret)
            Which(texts.title(e), texts.at(e.occurredAt, today) + ", " + texts.accountShort(e.accountId), Money(e.amountMinor), e.id == chosen, secret.takeIf { e.id != chosen }) { guard { onPick(e.id) } }
        }
    }
    if (!all && maybe.size > FEW) QuietButton(stringResource(R.string.show_more)) { all = true }
    QuietButton(stringResource(R.string.no_sms_type), onClick = onNone)
}

private const val FEW = 5

/** "Who did you lend it to?", which needs no answer: the names you've used, or a new one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LoanWho(db: AppDb, debt: Debt, onPick: (String) -> Unit, onNew: () -> Unit) = GroupCard(padding = PaddingValues(16.dp)) {
    Head(if (debt.side == LoanSide.LENT) R.string.lent_who else R.string.borrowed_who, R.string.who_optional.takeIf { debt.who == null })
    val names = known(db)
    FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
        (listOfNotNull(debt.who) + names).distinct().take(6).forEach { Giver(it, it == debt.who) { onPick(it) } }
        Giver(stringResource(R.string.new_name), false, onNew)
    }
}

/** "Which loan is it for?", which needs no answer either: one of the [open] ones, or none you wrote down. */
@Composable
internal fun LoanWhich(open: List<Debt>, chosen: Long?, texts: EntryTexts, today: LocalDate, onPick: (Long?) -> Unit) {
    if (open.isNotEmpty()) GroupCard(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
        Head(R.string.which_loan, R.string.which_optional)
        Column(Modifier.selectableGroup()) {
            Which(stringResource(R.string.not_written), null, null, chosen == null) { onPick(null) }
            open.forEach { d ->
                HorizontalDivider(color = colours.rule)
                Which(d.name(), if (!d.open) stringResource(R.string.nothing_owed) else if (d.who != null) stringResource(R.string.still_owed) else texts.where(d.moves.last(), today), d.money.takeIf { d.open }, d.id == chosen) { onPick(d.id) }
            }
        }
    }
}

@Composable
private fun Head(text: Int, small: Int?) {
    Text(stringResource(text), Modifier.semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    if (small != null) Text(stringResource(small), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Which(text: String, small: String?, money: Money?, on: Boolean, secret: Secret? = null, onPick: () -> Unit) = Row(
    Modifier.fillMaxWidth().rowTap(Modifier.selectable(on, role = Role.RadioButton, onClick = onPick)).heightIn(min = 56.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    RadioButton(on, null, colors = RadioButtonDefaults.colors(selectedColor = colours.accText, unselectedColor = colours.ink3))
    Column(Modifier.weight(1f)) {
        Text(text)
        if (small != null) Text(small, color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
    }
    if (money != null) MoneyText(money, style = MaterialTheme.typography.labelLarge, secret = secret)
}
