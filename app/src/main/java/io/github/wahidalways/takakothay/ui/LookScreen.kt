package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.EntryWriter
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.sameSpend
import io.github.wahidalways.takakothay.data.setSalaries
import io.github.wahidalways.takakothay.data.setTaka
import io.github.wahidalways.takakothay.data.tag
import io.github.wahidalways.takakothay.data.twoSpends
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** What needs a look, one thing at a time (design/mockups/entries-note, owner 25 Dec). [first] is the [Look.key] to begin with, and [on] a day of the month to look at, this one when it's null. */
@Serializable
data class LookPlace(val first: String? = null, val on: String? = null) : NavKey

@Composable
fun LookScreen(
    data: EntriesData, place: LookPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav, tagging: Boolean, onTagged: () -> Unit, onNoted: (String) -> Unit,
) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val looks = remember(data, tagging, today) { data.looks(today, tagging, data.months.of(place.on?.let(LocalDate::parse) ?: today)) }
    // Where you are: an answer takes one off the list, and the next one moves into its place
    var at by rememberSaveable { mutableIntStateOf(looks.indexOfFirst { it.key == place.first }.coerceAtLeast(0)) }
    var now by rememberSaveable { mutableStateOf(looks.getOrNull(at)?.key) }
    var some by rememberSaveable { mutableStateOf(looks.isNotEmpty()) }
    val found = looks.indexOfFirst { it.key == now }
    // Money sent stays until its page is done with it: an answer takes it off the list, and may still ask about earlier ones
    val held = now?.takeIf { found < 0 && it.startsWith(SENT) }
    val spot = if (found >= 0) found else if (held != null) at else at.coerceIn(0, looks.lastIndex.coerceAtLeast(0))
    val next = if (held != null) null else looks.getOrNull(spot)
    SideEffect { at = spot; now = held ?: next?.key; some = some || looks.isNotEmpty() }
    val count = looks.size + if (held != null) 1 else 0
    // They stay for the last one too, or all over them would drop down
    var many by rememberSaveable { mutableStateOf(count > 1) }
    SideEffect { many = many || count > 1 }
    val moves = Moves(spot, count, many) { by -> now = looks.getOrNull(if (held != null && by > 0) spot else spot + by)?.key ?: now }

    val entry = (held ?: next?.key?.takeIf { next is Look.Sent })?.removePrefix(SENT)?.toLong()
    if (entry != null) return key(entry) {
        // Gone some other way it can still be on the list for a moment, so go past it
        EntryScreen(data, EntryPlace(entry), senders, db, scope, nav, EntryStep(moves) { now = if (found >= 0) looks.getOrNull(spot + 1)?.key else null })
    }
    Column(Modifier.fillMaxSize().background(colours.page)) {
        var bar by remember { mutableIntStateOf(0) }
        NoteBar(stringResource(R.string.needs_look), null, nav, false, { bar = it }) {}
        NoteTop(bar) { Spacer(Modifier.height(4.dp)) }
        if (next == null) {
            // The last one is done, unless there was nothing from the start
            if (some) LaunchedEffect(Unit) { nav.gone(place) }
            else Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Glyph(R.drawable.ic_inbox, null, Modifier.size(32.dp), colours.ink3)
                Text(stringResource(R.string.look_none), fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            }
            return@Column
        }
        key(next.key) {
            // A double tap's second tap would answer the next one
            val fresh by justChanged(next.key)
            Column(Modifier.weight(1f).swipes(moves).settled(Unit) { fresh }.verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 24.dp + with(LocalDensity.current) { nav.bar().toDp() })) {
                LookCard(next, data, texts, db, scope, nav, onTagged, onNoted)
            }
        }
        MoveBar(moves, Modifier.foot(nav))
    }
}

/** All that needs a look on one page, to pick from. [on] is as in [LookPlace]. */
@Serializable
data class LooksPlace(val on: String? = null) : NavKey

@Composable
fun LooksScreen(data: EntriesData, place: LooksPlace, senders: Map<String, Sender>, nav: Nav, tagging: Boolean) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val looks = remember(data, tagging, today) { data.looks(today, tagging, data.months.of(place.on?.let(LocalDate::parse) ?: today)) }
    LaunchedEffect(looks.isEmpty()) { if (looks.isEmpty()) nav.gone(place) }
    if (looks.isEmpty()) return
    val (money, rest) = looks.partition { it is Look.Sent }
    val (came, sent) = money.filterIsInstance<Look.Sent>().partition { it.entry.direction == Direction.IN }
    val parts = listOf(R.string.look_sent to sent, R.string.look_came to came, R.string.look_rest to rest).filter { it.second.isNotEmpty() }
    NotePage(stringResource(R.string.needs_look), null, nav, {
        Text(stringResource(R.string.look_n, looks.size.toLong().lakh(lang)), Modifier.padding(end = 20.dp), Band.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }, top = { Spacer(Modifier.height(4.dp)) }) {
        item("each") { MainButton(stringResource(R.string.look_each), Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) { nav.open(LookPlace(on = place.on)) } }
        parts.forEachIndexed { p, (head, on) ->
            item("head $head") { Column { if (p > 0) Gap(); PartHead(stringResource(head)) } }
            itemsIndexed(on, key = { _, l -> l.key }) { i, l -> LookRow(l, i == 0, today, texts) { nav.open(LookPlace(l.key, place.on)) } }
        }
    }
}

/** One of them: whose money it is, or the question itself. */
@Composable
private fun LookRow(look: Look, first: Boolean, today: LocalDate, texts: EntryTexts, onTap: () -> Unit) {
    val lead: (Int) -> @Composable RowScope.() -> Unit = { icon -> { Glyph(icon, null, Modifier.padding(end = 14.dp).size(22.dp), colours.accText) } }
    if (look is Look.Sent) return look.entry.let { e ->
        val day = if (e.day == today) stringResource(R.string.today) else texts.day(e.day, today)
        PlainRow(texts.title(e), listOf(day, texts.accountShort(e.accountId)).filter { it.isNotEmpty() && it != texts.title(e) }.joinToString(", "), e.amountMinor, first, texts.secret(e), lead = lead(if (e.direction == Direction.IN) R.drawable.ic_in else R.drawable.ic_out), onTap = onTap)
    }
    val (title, on, icon) = when (look) {
        is Look.Pay -> Triple(stringResource(R.string.salary_ask), null, R.drawable.ic_bag)
        is Look.LessPay -> Triple(stringResource(R.string.look_less_pay), null, R.drawable.ic_bag)
        is Look.CashLeft -> Triple(stringResource(R.string.look_cash), look.out.day, R.drawable.ic_cash)
        is Look.PlaceBill -> Triple(stringResource(R.string.bill_part_ask, look.bill.name), null, R.drawable.ic_cat_bills)
        is Look.Twice -> Triple(stringResource(R.string.same_ask, Money(look.hand.amountMinor).text(lang)), look.hand.day, R.drawable.ic_entries)
        is Look.Abroad -> Triple(stringResource(R.string.abroad_ask, Money(look.entry.amountMinor, look.entry.currency).exact(lang)).let { if (texts.away(look.entry)) it.withoutMoney() else it }, look.entry.day, R.drawable.ic_card)
        is Look.Tag -> Triple(stringResource(R.string.tag_biggest), null, R.drawable.ic_tag)
        is Look.Card -> Triple(stringResource(R.string.card_which, texts.tail(look.card.tail)), null, R.drawable.ic_card)
        is Look.Moved -> Triple(look.move.let { m -> stringResource(R.string.move_title, m.into.amount.exact(lang), texts.account(m.into.accountId)).let { if ((m.from + m.into).any { e -> texts.away(e.accountId) }) it.withoutMoney() else it } }, look.move.into.occurredAt.dhakaDate(), R.drawable.ic_in)
        is Look.Missing -> Triple(gapTitle(look.gap, texts), look.gap.to.dhakaDate(), R.drawable.ic_bank)
        is Look.Sms, is Look.Sent -> Triple(stringResource(R.string.look_sms), (look as? Look.Sms)?.let { Instant.ofEpochMilli(it.sms.sentAt).dhakaDate() }, R.drawable.ic_message)
    }
    PlainRow(title, on?.let { texts.day(it, today) }, null, first, lead = lead(icon), onTap = onTap)
}

private const val SENT = "sent "

/** Which one of how many you're at, whether there were [many], and how to [go] to the one before (-1) or after (1). */
class Moves(val at: Int, val of: Int, val many: Boolean, val go: (Int) -> Unit) {
    fun can(by: Int) = at + by in 0 until of
}

/** The way back and on, always in the same place. */
@Composable
internal fun MoveBar(moves: Moves, modifier: Modifier = Modifier) {
    if (!moves.many) return Spacer(modifier.navigationBarsPadding())
    Row(modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        MoveButton(R.drawable.ic_left, R.string.look_back, moves.can(-1)) { moves.go(-1) }
        Text(stringResource(R.string.look_count, (moves.at + 1L).lakh(lang), moves.of.toLong().lakh(lang)), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontWeight = FontWeight.Medium)
        MoveButton(R.drawable.ic_right, R.string.look_next, moves.can(1)) { moves.go(1) }
    }
}

@Composable
private fun MoveButton(@DrawableRes icon: Int, @StringRes label: Int, on: Boolean, onTap: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.alpha(if (on) 1f else .35f).size(64.dp, 48.dp).clip(shape).border(1.dp, colours.rule2, shape).clickable(on, role = Role.Button, onClick = onTap), Alignment.Center) {
        Glyph(icon, stringResource(label), Modifier.size(22.dp), colours.accText)
    }
}

/** A swipe does what the arrows do: the page follows your finger, and goes back when there's nothing that way. */
@Composable
internal fun Modifier.swipes(moves: Moves): Modifier {
    val now by rememberUpdatedState(moves)
    val scope = rememberCoroutineScope()
    val aside = remember { Animatable(0f) }
    return pointerInput(Unit) {
        val far = 72.dp.toPx()
        val back = { scope.launch { aside.animateTo(0f) } }
        detectHorizontalDragGestures(
            onDragEnd = {
                val by = if (aside.value < 0) 1 else -1
                if (abs(aside.value) > far && now.can(by)) now.go(by)
                back()
            },
            onDragCancel = { back() },
        ) { change, x ->
            change.consume()
            val by = if (aside.value + x < 0) 1 else -1
            scope.launch { aside.snapTo(aside.value + if (now.can(by)) x else x / 4) }
        }
    }.graphicsLayer { translationX = aside.value }
}

/** One thing with its question and answers. */
@Composable
private fun LookCard(look: Look, data: EntriesData, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav, onTagged: () -> Unit, onNoted: (String) -> Unit) {
    val today = Instant.now().dhakaDate()
    when (look) {
        is Look.Sent -> {} // its own page asks
        is Look.Pay -> IsSalary(look.on, texts, onNo = { scope.launch { db.dao().noSalaryQuestion(look.on.first().accountId) } }) {
            scope.launch { db.setSalaries(look.on.map { it.id }.toSet()) }
            nav.open(SettingsPlace(SettingsPage.MONTH))
        }
        is Look.LessPay -> {
            val veil = veil(Secret.SALARY)
            Ask(stringResource(R.string.less_pay, veil.of(Money(look.last.minor - look.now.minor).text(lang))), stringResource(R.string.less_pay_body)) {
                TonalButton(stringResource(R.string.less_pay_plan)) { nav.open(SplitPlace()) }
                SecondButton(stringResource(R.string.less_pay_ok)) { onNoted(payNote(data.months.of(today))) }
            }
        }
        is Look.CashLeft -> Ask(stringResource(R.string.cash_ask, texts.day(look.out.day), Money(look.out.amountMinor).text(lang)).let { if (texts.away(look.out)) it.withoutMoney() else it }, stringResource(R.string.cash_ask_body)) {
            TonalButton(stringResource(R.string.count_title)) { nav.open(CountPlace) }
            SecondButton(stringResource(R.string.not_now)) { onNoted(cashNote(look.out.id)) }
        }
        is Look.PlaceBill -> Ask(stringResource(R.string.bill_part_ask, look.bill.name), stringResource(R.string.bill_part_body)) {
            data.said?.parts.orEmpty().keys.forEach { id -> TonalButton(texts.category(id)) { scope.launch { db.dao().setBillPart(look.bill.id, id) } } }
            SecondButton(stringResource(R.string.pocket)) { scope.launch { db.dao().setBillPart(look.bill.id, Bill.POCKET) } }
        }
        is Look.Twice -> {
            val gone = stringResource(R.string.same_gone)
            val (hand, told) = look
            val bill = data.bills.firstOrNull { b -> b.answers.values.any { it.entryId == hand.id } }
            val body = when {
                told.id in data.daily.added -> stringResource(R.string.same_daily, texts.day(hand.day), texts.title(told))
                bill != null -> stringResource(R.string.same_bill, bill.name, texts.accountShort(told.accountId), Money(told.amountMinor).text(lang)).let { if (texts.away(told)) it.withoutMoney() else it }
                else -> stringResource(R.string.same_body, texts.day(hand.day), texts.accountShort(told.accountId), texts.title(told))
            }
            Ask(stringResource(R.string.same_ask, Money(hand.amountMinor).text(lang)), body) {
                TonalButton(stringResource(R.string.same_yes)) {
                    var moved = false
                    nav.undoable(gone, { moved = db.sameSpend(hand, told) }) { db.twoSpends(hand, told, moved) }
                }
                SecondButton(stringResource(R.string.same_no)) { onNoted(twiceNote(hand, told)) }
            }
        }
        is Look.Abroad -> {
            val e = look.entry
            fun String.kept() = if (texts.away(e)) withoutMoney() else this
            Ask(stringResource(R.string.abroad_ask, Money(e.amountMinor, e.currency).exact(lang)).kept(), stringResource(R.string.abroad_body, texts.title(e), texts.day(e.day))) {
                TakaButton(e, db, nav)
                SecondButton(stringResource(R.string.not_now)) { onNoted(abroadNote(e.id)) }
            }
        }
        is Look.Tag -> {
            TagBiggest(look.biggest, onTagged) { nav.open(it.newest?.takeIf { _ -> it.count == 1 }?.let { e -> EntryPlace(e.id) } ?: ReceiverPlace(it.key)) }
        }
        is Look.Card -> CardPanel(look.card, data, texts, db, nav)
        is Look.Moved -> MovePanel(look.move, texts, db, nav)
        is Look.Missing -> GapPanel(look.gap, texts, db, nav)
        is Look.Sms -> Panel {
            val sms = look.sms
            val dismissed = stringResource(R.string.dismissed)
            val form = guard(if (texts.awaySender(sms.senderId)) Secret.ACCOUNT else Secret.ALL)
            Text(stringResource(R.string.look_title), Modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.look_body), Modifier.padding(top = 4.dp, bottom = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
            SmsBubble(sms, texts)
            FlowRow(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) {
                TonalButton(stringResource(R.string.make_entry)) { form { nav.open(MakePlace(sms.id)) } }
                SecondButton(stringResource(R.string.dismiss)) {
                    nav.undoable(dismissed, { db.dao().moveSms(sms.id, "ignored", EntryWriter.DISMISSED, System.currentTimeMillis()) }) { db.dao().moveSms(sms.id, "unread", "", System.currentTimeMillis()) }
                }
            }
        }
    }
}

/** Opens the pad for what [e], in another currency, took in taka (R63). */
@Composable
internal fun TakaButton(e: EntryLine, db: AppDb, nav: Nav) {
    val open = guard(Secret.ALL)
    var pad by rememberSaveable(e.id) { mutableStateOf(false) }
    TonalButton(stringResource(R.string.abroad_write)) { open { pad = true } }
    if (pad) TakaPad(e, db, nav) { pad = false }
}

/** The pad itself. Only Done saves, and Undo puts back what was there. */
@Composable
internal fun TakaPad(e: EntryLine, db: AppDb, nav: Nav, onClose: () -> Unit) {
    val saved = stringResource(R.string.abroad_saved)
    val was = e.amountMinor.takeIf { e.paidMinor != null }
    var typed by rememberSaveable(e.id) { mutableStateOf(was) }
    PadSheet(typed, { typed = it }, onDone = { if (it > 0 && it != was) nav.undoable(saved, { db.setTaka(e.id, it) }) { db.setTaka(e.id, was) } }, onClose)
}
