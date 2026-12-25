package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryWriter
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.sameSpend
import io.github.wahidalways.takakothay.data.setSalaries
import io.github.wahidalways.takakothay.data.tag
import io.github.wahidalways.takakothay.data.twoSpends
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** What needs a look, one thing at a time (design/mockups/entries-note, owner 25 Dec). [first] is the [Look.key] to begin with. */
@Serializable
data class LookPlace(val first: String? = null) : NavKey

@Composable
fun LookScreen(
    data: EntriesData, place: LookPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav, tagging: Boolean, onTagged: () -> Unit, onNoted: (String) -> Unit,
) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val looks = remember(data, tagging, today) { data.looks(today, tagging).sortedByDescending { it.key == place.first } }
    // Later is for this visit: they're all here again next time
    var later by rememberSaveable { mutableStateOf<Set<String>>(emptySet()) }
    val left = looks.filter { it.key !in later }
    val next = left.firstOrNull()
    var all by rememberSaveable { mutableIntStateOf(looks.size) }
    // Money sent stays until its page is done with it: an answer takes it off the list, and may still ask about earlier ones
    var held by rememberSaveable { mutableStateOf<Long?>(null) }
    val entry = held.takeUnless { next?.key == place.first } ?: (next as? Look.Sent)?.entry?.id
    SideEffect { held = entry; all = maxOf(all, left.size) }
    val count = (left.size + if (entry != null && left.none { it.key == "sent $entry" }) 1 else 0).let { stringResource(R.string.look_count, (maxOf(all, it) - it + 1L).lakh(lang), maxOf(all, it).toLong().lakh(lang)) }

    if (entry != null) return key(entry) {
        val pass = { held = null; if (looks.any { it.key == "sent $entry" }) later = later + "sent $entry" }
        EntryScreen(data, EntryPlace(entry), senders, db, scope, nav, EntryStep(count, onLater = pass, onDone = pass))
    }
    Column(Modifier.fillMaxSize().background(colours.page)) {
        var bar by remember { mutableIntStateOf(0) }
        NoteBar(stringResource(R.string.needs_look), null, nav, false, { bar = it }) { if (next != null) Text(count, Modifier.padding(end = 8.dp), Band.ink) }
        NoteTop(bar) { Spacer(Modifier.height(4.dp)) }
        if (next == null) {
            // The last one is done, unless there was nothing from the start
            if (all > 0) LaunchedEffect(Unit) { nav.gone(place) }
            else Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Glyph(R.drawable.ic_inbox, null, Modifier.size(32.dp), colours.ink3)
                Text(stringResource(R.string.look_none), fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            }
            return@Column
        }
        key(next.key) {
            // A double tap's second tap would answer the next one
            val fresh by justChanged(next.key)
            Column(Modifier.weight(1f).settled(Unit) { fresh }.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 24.dp), Arrangement.spacedBy(16.dp)) {
                LookCard(next, data, texts, db, scope, nav, onTagged, onNoted)
                SecondButton(stringResource(R.string.look_later), Modifier.fillMaxWidth()) { later = later + next.key }
            }
        }
    }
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
                TonalButton(stringResource(R.string.less_pay_plan)) { nav.open(SplitPlace) }
                SecondButton(stringResource(R.string.less_pay_ok)) { onNoted(payNote(data.months.of(today))) }
            }
        }
        is Look.CashLeft -> Ask(stringResource(R.string.cash_ask, texts.day(look.out.day), Money(look.out.amountMinor).text(lang)), stringResource(R.string.cash_ask_body)) {
            TonalButton(stringResource(R.string.count_title)) { nav.open(CountPlace) }
            SecondButton(stringResource(R.string.not_now)) { onNoted(cashNote(look.out.id)) }
        }
        is Look.PlaceBill -> Ask(stringResource(R.string.bill_part_ask, look.bill.name), stringResource(R.string.bill_part_body)) {
            data.plan?.parts.orEmpty().keys.forEach { id -> TonalButton(texts.category(id)) { scope.launch { db.dao().setBillPart(look.bill.id, id) } } }
            SecondButton(stringResource(R.string.pocket)) { scope.launch { db.dao().setBillPart(look.bill.id, Bill.POCKET) } }
        }
        is Look.Twice -> {
            val gone = stringResource(R.string.same_gone)
            val (hand, told) = look
            Ask(stringResource(R.string.same_ask, Money(hand.amountMinor).text(lang)), stringResource(R.string.same_body, texts.day(hand.day), texts.accountShort(told.accountId), texts.title(told))) {
                TonalButton(stringResource(R.string.same_yes)) { nav.undoable(gone, { db.sameSpend(hand, told) }) { db.twoSpends(hand, told) } }
                SecondButton(stringResource(R.string.same_no)) { onNoted(twiceNote(hand, told)) }
            }
        }
        is Look.Tag -> {
            var tag by rememberSaveable { mutableStateOf<String?>(null) }
            TagBiggest(look.biggest, onTagged) { r ->
                val e = r.newest ?: return@TagBiggest
                // Money sent to a number can be your own or for family, which the entry's page asks (flow E1)
                if (e.type == EntryKind.SEND_MONEY || e.type == EntryKind.TRANSFER) nav.open(EntryPlace(e.id)) else tag = r.key
            }
            tag?.let { key ->
                CategorySheet(data, texts, db, null, onClose = { tag = null }) { category ->
                    tag = null
                    scope.launch { db.dao().receiverId(key)?.let { db.tag(it, category, alsoEarlier = true) } }
                }
            }
        }
        is Look.Card -> CardPanel(look.card, data, texts, db, nav)
        is Look.Moved -> MovePanel(look.move, texts, db, nav)
        is Look.Missing -> GapPanel(look.gap, texts, db, nav)
        is Look.Sms -> Panel {
            val sms = look.sms
            val dismissed = stringResource(R.string.dismissed)
            val form = guard(Secret.ALL)
            Text(stringResource(R.string.look_title), Modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.look_body), Modifier.padding(top = 4.dp, bottom = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
            SmsBubble(texts.sender(sms.senderId), texts.at(sms.sentAt), sms.body)
            FlowRow(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) {
                TonalButton(stringResource(R.string.make_entry)) { form { nav.open(MakePlace(sms.id)) } }
                SecondButton(stringResource(R.string.dismiss)) {
                    nav.undoable(dismissed, { db.dao().moveSms(sms.id, "ignored", EntryWriter.DISMISSED, System.currentTimeMillis()) }) { db.dao().moveSms(sms.id, "unread", "", System.currentTimeMillis()) }
                }
            }
        }
    }
}
