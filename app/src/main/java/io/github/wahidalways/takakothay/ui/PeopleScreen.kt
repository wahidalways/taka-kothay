package io.github.wahidalways.takakothay.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.Answered
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.LoanNoteRow
import io.github.wahidalways.takakothay.data.Taken
import io.github.wahidalways.takakothay.data.giveRestBack
import io.github.wahidalways.takakothay.data.nameLoan
import io.github.wahidalways.takakothay.data.noteToCash
import io.github.wahidalways.takakothay.data.putBack
import io.github.wahidalways.takakothay.data.setLoan
import io.github.wahidalways.takakothay.data.settleLoan
import io.github.wahidalways.takakothay.data.settleParts
import io.github.wahidalways.takakothay.data.takeRest
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** One loan (R37): what's left, what came back and when. */
@Serializable
data class LoanPlace(val id: Long) : NavKey

/** The People tab (R37, design/mockups/loan-note): who owes you and who you owe, with a name or without, each settled with one tap. */
@Composable
fun PeopleScreen(data: EntriesData, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) = Box(Modifier.fillMaxSize()) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val sides = listOf(LoanSide.LENT to R.string.owed_to_you, LoanSide.BORROWED to R.string.you_owe, LoanSide.HELD to R.string.others_money).map { (side, title) -> title to data.owed.filter { it.side == side } }.filter { it.second.isNotEmpty() }
    val settled = data.debts.filter { !it.open }
    val settle = settling(db, nav)
    var adding by rememberSaveable { mutableStateOf(false) }
    var past by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    NotePage(stringResource(R.string.tab_people), null, nav, {}, top = { Totals(sides) }, tab = true, list = list) {
        sides.forEachIndexed { i, (title, debts) ->
            item("side$title") {
                Column {
                    if (i > 0) Gap()
                    PartHead(stringResource(title))
                    debts.forEachIndexed { n, d -> DebtRow(d, texts, today, n == 0, onSettle = { settle(d) }) { nav.open(LoanPlace(d.id)) } }
                }
            }
        }
        if (settled.isNotEmpty()) item("settled") {
            Column {
                if (sides.isNotEmpty()) Gap()
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { past = !past }.heightIn(min = 56.dp).padding(horizontal = 24.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                    Text(stringResource(R.string.settled), Modifier.weight(1f), fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                    Text(settled.size.toLong().lakh(lang), color = colours.ink3)
                    Glyph(if (past) R.drawable.ic_down else R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
                }
                if (past) settled.forEachIndexed { i, d -> PlainRow(d.name(), texts.day(d.moves.first().day, today), null, i == 0) { nav.open(LoanPlace(d.id)) } }
            }
        }
        // Room for Add over the last row
        item("room") { Spacer(Modifier.height(72.dp)) }
    }
    AddButton(nav, Modifier.align(Alignment.BottomEnd), R.string.loan_add, R.string.loan_add, small = list.scrolled()) { adding = true }
    if (adding) LoanSheet(data, texts, db, scope, nav, null, more = true) { adding = false }
}

/** The sides' sums beside each other, or the one there is as the page's big figure. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Totals(sides: List<Pair<Int, List<Debt>>>) {
    fun sum(debts: List<Debt>) = Money(debts.sumOf { it.money.minor })
    if (sides.size >= 2) FlowRow(Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(32.dp), Arrangement.spacedBy(8.dp)) {
        sides.forEach { (title, debts) ->
            Column {
                Text(stringResource(title), color = Band.ink2)
                MoneyFigure(sum(debts), colour = Band.ink, unit = Band.ink2, size = 30.sp, exact = false)
            }
        }
    } else Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
        val one = sides.firstOrNull()
        if (one != null) {
            Text(stringResource(one.first), Modifier.padding(top = 4.dp), Band.ink2)
            MoneyFigure(sum(one.second), Modifier.padding(top = 8.dp), colour = Band.ink, unit = Band.ink2, size = SmallFigure, exact = false)
        } else {
            Text(stringResource(R.string.people_none), Modifier.padding(top = 8.dp), Band.ink, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.people_none_body), Modifier.padding(top = 8.dp), Band.ink2)
        }
    }
}

/** A loan with what's left of it, and Settled. */
@Composable
private fun DebtRow(d: Debt, texts: EntryTexts, today: LocalDate, first: Boolean, onSettle: () -> Unit, onTap: () -> Unit) = Column(Modifier.clickable(role = Role.Button, onClick = onTap)) {
    if (!first) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
    val name = d.name()
    val label = stringResource(R.string.settle_label, name)
    @Composable
    fun what(modifier: Modifier) = Column(modifier, Arrangement.spacedBy(2.dp)) {
        Text(name, style = LocalTextStyle.current.copy(lineHeightStyle = Tight))
        Text(
            if (d.held && d.back > 0) (if (d.side == LoanSide.HELD) stringResource(R.string.held_sent_so_far, Money(d.back).text(lang)) else stringResource(R.string.held_over, Money(d.back).text(lang), Money(d.given).text(lang)))
            else if (d.back > 0) stringResource(if (d.side == LoanSide.LENT) R.string.repaid_so_far else R.string.repaid_you_so_far, Money(d.back).text(lang)) else texts.where(d.moves.first { it.direction == d.side.given }, today),
            color = colours.ink3, style = MaterialTheme.typography.bodyMedium.copy(lineHeightStyle = Tight),
        )
    }
    @Composable
    fun Settle() = Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onSettle).heightIn(min = 48.dp).semantics { contentDescription = label }, Alignment.Center) {
        Text(stringResource(R.string.settle), Modifier.border(1.dp, colours.rule2, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 7.dp), colours.accText, fontWeight = FontWeight.Medium)
    }
    if (largeText) Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        what(Modifier)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { MoneyText(d.money, style = MaterialTheme.typography.labelLarge); Settle() }
    } else Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 24.dp, vertical = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        what(Modifier.weight(1f))
        MoneyText(d.money, style = MaterialTheme.typography.labelLarge)
        Settle()
    }
    if (d.back > 0) PaidBar(d, 8.dp, Modifier.padding(start = 24.dp, end = 24.dp, bottom = 14.dp))
}

/** How much of a loan is back. The words beside it say it too, so TalkBack skips this. */
@Composable
private fun PaidBar(d: Debt, high: Dp, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().height(high), Arrangement.spacedBy(2.dp)) {
    if (d.back > 0) Box(Modifier.weight(d.back.toFloat()).fillMaxHeight().background(colours.first).engraved())
    if (d.open) Box(Modifier.weight(d.money.minor.toFloat()).fillMaxHeight().background(colours.axis).engraved())
}

/** A loan's own page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoanScreen(data: EntriesData, place: LoanPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) {
    val d = data.debts.firstOrNull { it.id == place.id }
    // Its last entry was deleted. A moment first, as its parts are read one after another
    LaunchedEffect(d == null) { if (d == null) { delay(700); nav.gone(place) } }
    if (d == null) return
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val page = rememberCoroutineScope()
    val settle = settling(db, nav)
    // Choosing which parts are settled (owner, 26 Dec)
    var ticked by rememberSaveable { mutableStateOf<ArrayList<Long>?>(null) }
    val picked = ticked?.filter { (d.rests[it] ?: 0) > 0 }
    if (ticked != null) BackHandler { ticked = null }
    val lent = d.side == LoanSide.LENT
    // More was lent, or a part is back
    var typing by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var sorting by rememberSaveable { mutableStateOf(false) }
    val earned = stringResource(R.string.income_saved_one)
    val spent = stringResource(R.string.spent_saved)
    fun take(done: String, category: Long?) {
        var taken: Taken? = null
        nav.undoable(done, { taken = db.takeRest(d.id, category) }) { taken?.let { db.giveRestBack(it) } }
    }
    var note by rememberSaveable { mutableStateOf<Long?>(null) }
    val secrets = LocalSecrets.current
    // Its amount is in the question, so not while that's hidden
    val first = remember(data, d) { data.cameFirst(d) }?.takeIf { (e) -> texts.secret(e)?.let(secrets::hide) != true }
    Box(Modifier.fillMaxSize()) {
        NotePage(picked?.let { stringResource(R.string.n_selected, it.size.toLong().lakh(lang)) } ?: d.name(), null, nav, { if (d.who == null) NoteLink(stringResource(R.string.give_name), under = true) { naming = true } }, top = {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
                Text(stringResource(if (!d.open) R.string.settled else if (lent) R.string.owed_to_you else if (d.held) R.string.held_you else R.string.you_owe), Modifier.padding(top = 4.dp), Band.ink2)
                MoneyFigure(d.money, Modifier.padding(top = 8.dp), colour = Band.ink, unit = Band.ink2, size = SmallFigure, exact = false)
            }
        }) {
            if ((d.open || !d.held) && picked == null) item("left") {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                    if (d.open && d.back > 0) {
                        PaidBar(d, 16.dp)
                        Text(
                            if (d.held && lent) stringResource(R.string.held_over, Money(d.back).text(lang), Money(d.given).text(lang))
                            else stringResource(if (d.held) R.string.held_sent_of else if (lent) R.string.repaid_of else R.string.repaid_you_of, Money(d.given).text(lang), Money(d.back).text(lang)),
                            Modifier.padding(top = 8.dp, bottom = 16.dp), colours.ink3)
                    }
                    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(8.dp), maxItemsInEachRow = if (largeText) 1 else 2) {
                        if (d.held) {
                            // What's left goes back, or it's yours after all (R77)
                            Act(if (lent) R.drawable.ic_in else R.drawable.ic_out, stringResource(if (lent) R.string.get_back else R.string.give_back), true, Modifier.weight(1f)) { typing = false }
                            Act(if (lent) R.drawable.ic_bag else R.drawable.ic_check, stringResource(if (lent) R.string.my_spending else R.string.keep_rest), false, Modifier.weight(1f)) { if (lent) sorting = true else take(earned, null) }
                        } else {
                            if (d.open) Act(if (lent) R.drawable.ic_in else R.drawable.ic_out, stringResource(if (lent) R.string.got_some else R.string.paid_some), true, Modifier.weight(1f)) { typing = false }
                            Act(if (lent) R.drawable.ic_out else R.drawable.ic_in, stringResource(if (lent) R.string.lend_more else R.string.borrow_more), false, Modifier.weight(1f)) { typing = true }
                        }
                    }
                    if (d.open && !d.held) QuietButton(stringResource(R.string.settle_all), Modifier.align(Alignment.CenterHorizontally)) { settle(d) }
                }
            }
            // Money that came before what it was for (owner, 26 Dec)
            if (first != null && picked == null) item("first") { Box(Modifier.background(colours.page).padding(12.dp)) { CameFirst(d, first.first, first.second, texts, today, db, nav) } }
            if (picked != null) item("tick") {
                Column(Modifier.selectableGroup()) {
                    LinkHead(stringResource(R.string.when_what), stringResource(R.string.cancel)) { ticked = null }
                    d.waiting.reversed().forEachIndexed { i, m ->
                        val on = m.key in picked
                        Row(
                            Modifier.fillMaxWidth().background(if (on) colours.raised else Color.Transparent).toggleable(on, role = Role.Checkbox) { ticked = ArrayList(if (on) picked - m.key else picked + m.key) }.heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 8.dp),
                            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                        ) {
                            Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = colours.acc, uncheckedColor = colours.ink3, checkmarkColor = colours.onAcc))
                            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                                Text(stringResource(if (lent) R.string.you_lent else R.string.you_borrowed))
                                Text(texts.where(m, today), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
                            }
                            MoneyText(Money(d.rests[m.key] ?: 0), style = MaterialTheme.typography.labelLarge)
                        }
                        if (i < d.waiting.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
                    }
                }
            } else item("moves") {
                Column {
                    Gap()
                    if (d.waiting.size > 1 && !d.held) LinkHead(stringResource(R.string.when_what), stringResource(R.string.settle_some)) { ticked = arrayListOf() } else PartHead(stringResource(R.string.when_what))
                    d.moves.forEachIndexed { i, m ->
                        val given = m.direction == d.side.given
                        PlainRow(if (d.held) d.said(i) else stringResource(if (lent) (if (given) R.string.you_lent else R.string.they_repaid) else if (given) R.string.you_borrowed else R.string.you_repaid), texts.where(m, today) + if (given && d.open && !d.held && d.rests[m.key] == 0L) ", " + stringResource(R.string.settled) else "", m.minor, i == 0, onHold = { ticked = arrayListOf(m.key) }.takeIf { given && !d.held && (d.rests[m.key] ?: 0) > 0 }, lead = {
                            Glyph(if (m.direction == Direction.OUT) R.drawable.ic_out else R.drawable.ic_in, null, Modifier.padding(end = 14.dp).size(20.dp), colours.accText)
                        }) { if (m.line != null) nav.open(EntryPlace(m.line.id)) else note = m.note?.id }
                    }
                }
            }
            item("room") { Spacer(Modifier.navigationBarsPadding().height(84.dp)) }
        }
        if (!picked.isNullOrEmpty()) Box(Modifier.align(Alignment.BottomCenter).foot(nav).fillMaxWidth().background(colours.nav).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
            val sum = Money(picked.sumOf { d.rests[it] ?: 0 }).text(lang)
            val done = stringResource(R.string.settled_done)
            MainButton(stringResource(R.string.settle_sum, sum), Modifier.fillMaxWidth()) {
                ticked = null
                var notes = emptyList<LoanNoteRow>()
                nav.undoable(done, { notes = db.settleParts(d.id, picked.toSet(), System.currentTimeMillis()) }) { notes.forEach { db.dao().removeLoanNote(it.id) } }
            }
        }
    }
    typing?.let { LoanSheet(data, texts, db, scope, nav, d, more = it) { typing = null } }
    if (sorting) CategorySheet(data, texts, db, null, { sorting = false }) { sorting = false; take(spent, it) }
    if (naming) WhoSheet(db, "", if (d.held) R.string.their_money else R.string.loan_who, onClose = { naming = false }) { name ->
        naming = false
        // It may go into a loan that person has already
        page.launch { db.nameLoan(d.id, name).let { if (it != d.id) { nav.open(LoanPlace(it)); nav.gone(place) } } }
    }
    d.moves.firstOrNull { it.note != null && it.note.id == note }?.note?.let { n -> NoteSheet(n, db, nav) { note = null } }
}

/** "Rafi gave you Tk 3,000 before. Is it for this?" (owner, 26 Dec): [e] came before [part] went. No is asked once. */
@Composable
private fun CameFirst(d: Debt, e: EntryLine, part: LoanMove, texts: EntryTexts, today: LocalDate, db: AppDb, nav: Nav) {
    val who = d.who.orEmpty()
    val linked = stringResource(R.string.part_linked_to, whose(who, lang))
    val body = listOfNotNull(
        texts.day(e.day, today) + ", " + texts.accountShort(e.accountId),
        stringResource(R.string.came_first_for, Money(part.minor).text(lang), part.day.shortText(lang)).takeIf { d.waiting.size > 1 },
    ).joinToString("\n")
    Ask(stringResource(if (e.direction == Direction.IN) R.string.came_first else R.string.came_first_you, who, Money(e.amountMinor).text(lang)), body) {
        TonalButton(stringResource(R.string.yes_for_this)) {
            var before = Answered(emptyList())
            nav.undoable(linked, { before = db.setLoan(e.id, d.kept, d.who, d.id, part.key) }) { db.putBack(before) }
        }
        val scope = rememberCoroutineScope()
        SecondButton(stringResource(R.string.no_for_older)) { scope.launch { db.dao().setPaysFor(e.id, 0) } }
    }
}

/** What the [i]th of [Debt.moves] was, with someone's money (R77): it came from them, went on, or went back either way. */
@Composable
private fun Debt.said(i: Int): String {
    val m = moves[i]
    // Below zero you had sent more than they gave
    val had = moves.drop(i + 1).sumOf { if (it.direction == Direction.IN) it.minor else -it.minor }
    return if (m.direction == Direction.IN) (if (had < 0) stringResource(R.string.they_repaid) else who?.let { stringResource(R.string.they_gave, it) } ?: stringResource(R.string.they_gave_one))
    // A part of a payment has both
    else stringResource(if (m.line == null || m.note == null && (m.line.shop == null || m.line.shop == who)) R.string.you_repaid else R.string.sent_for_them)
}

/** `.bb`: one of a loan's two buttons, the [main] one filled. */
@Composable
internal fun Act(icon: Int, text: String, main: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.clip(shape).then(if (main) Modifier.background(colours.acc) else Modifier.border(1.dp, colours.rule2, shape)).clickable(role = Role.Button, onClick = onTap).heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        Glyph(icon, null, Modifier.size(20.dp), if (main) colours.onAcc else colours.accText)
        Text(text, color = if (main) colours.onAcc else colours.ink, fontWeight = FontWeight.Medium)
    }
}

/** What isn't in any account has no page of its own, so this says so, and takes it away. */
@Composable
private fun NoteSheet(n: LoanNoteRow, db: AppDb, nav: Nav, onClose: () -> Unit) = Sheet(onClose) { answer ->
    val removed = stringResource(R.string.note_removed)
    SheetTitle(stringResource(R.string.note_title))
    Text(stringResource(R.string.note_body), Modifier.padding(top = 4.dp, bottom = 16.dp), colours.ink2)
    SecondButton(stringResource(R.string.note_remove), Modifier.fillMaxWidth()) { answer { onClose(); nav.undoable(removed, { db.dao().removeLoanNote(n.id) }) { db.dao().insertLoanNote(n) } } }
}

/** Settles a loan at once. The Undo bar takes it back, or puts it in the Cash wallet when that's how it was paid. */
@Composable
private fun settling(db: AppDb, nav: Nav): (Debt) -> Unit {
    val done = stringResource(R.string.settled_done)
    val even = stringResource(R.string.settled)
    val into = stringResource(R.string.into_cash)
    val out = stringResource(R.string.out_of_cash)
    return { d ->
        var note: LoanNoteRow? = null
        nav.undoableOr(if (d.held) even else done, (if (d.side == LoanSide.LENT) into else out) to { note?.let { db.noteToCash(it, System.currentTimeMillis()) } }, { note = db.settleLoan(d.id, System.currentTimeMillis()) }) { note?.let { db.dao().removeLoanNote(it.id) } }
    }
}

/** Its person, or No name. */
@Composable
internal fun Debt.name(): String = who ?: stringResource(R.string.no_name)

internal val LoanMove.day: LocalDate get() = Instant.ofEpochMilli(at).dhakaDate()
