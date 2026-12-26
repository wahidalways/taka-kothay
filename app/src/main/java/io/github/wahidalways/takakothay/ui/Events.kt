package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.Totals
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.EventRow
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.bringBack
import io.github.wahidalways.takakothay.data.makeEvent
import io.github.wahidalways.takakothay.data.removeEvent
import io.github.wahidalways.takakothay.data.categorise
import io.github.wahidalways.takakothay.data.tag
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Events (R55) and a receiver's own page, from design/mockups/entry-details-note (owner, 26 Dec)

/** The names of the events [e] is part of, or null with none. */
fun EntriesData.eventsOf(e: EntryLine): String? = e.eventIds.let { ids -> events.filter { it.id in ids } }.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.name }

/** Everything in an event, the newest first, without what you hid. */
fun EntriesData.inEvent(id: Long): List<EntryLine> = lines.filter { it.hiddenAt == null && id in it.eventIds }

/** What an event took, by the same rules as a month's Spent: a loan or your own transfer in it adds nothing. shortcut: taka only, as in [counted]. */
fun EntriesData.eventTotals(id: Long): Totals = inEvent(id).filter { it.currency == Money.BDT }.totals(categories.toCore())

/** How many of an event's entries add nothing but a fee to its total, like savings, a loan, or money sent that isn't sorted yet. */
fun EntriesData.outsideTotal(id: Long): Int = categories.toCore().let { all -> inEvent(id).count { it.currency != Money.BDT || listOf(it).totals(all).spent.minor == it.feeMinor } }

/** What went to one receiver this month and the last, the newest first: what [toTag] counts, and what you paid there for someone else. */
fun EntriesData.toReceiver(key: String, today: LocalDate): List<EntryLine> = months.before(months.of(today)).let { last ->
    lines.filter { it.receiverKey == key && it.hiddenAt == null && it.currency == Money.BDT && (it.direction == Direction.OUT || it.refund) && it.countAs != CountAs.TRANSFER && months.of(it) >= last }
}

/** A thing you can say about an entry, and what it is now: [small] under it, and [end] beside it. */
@Composable
internal fun DetailRow(@DrawableRes icon: Int, title: String, first: Boolean = false, small: (@Composable () -> Unit)? = null, end: (@Composable () -> Unit)? = null, onTap: () -> Unit) = Column {
    if (!first) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = 60.dp).padding(horizontal = 24.dp, vertical = 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Glyph(icon, null, Modifier.size(22.dp), colours.accText)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(title)
            small?.invoke()
        }
        if (end != null) end() else Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
    }
}

@Composable
internal fun DetailSmall(text: String) = Text(text, color = colours.ink3, style = MaterialTheme.typography.bodyMedium)

/** "+ Add", where nothing is said yet. */
@Composable
internal fun AddMark() = Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
    Glyph(R.drawable.ic_plus, null, Modifier.size(18.dp), colours.accText)
    Text(stringResource(R.string.daily_add_these), color = colours.accText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
}

/** The events of one entry or several: a tap puts them all in one or takes them out, and the arrow opens its page. */
@Composable
internal fun EventSheet(data: EntriesData, entries: List<EntryLine>, db: AppDb, scope: CoroutineScope, onOpen: (Long) -> Unit, onClose: () -> Unit) = Sheet(onClose) { answer ->
    val ids = remember { entries.map { it.id }.toSet() }
    var naming by rememberSaveable { mutableStateOf(data.events.isEmpty()) }
    SheetTitle(stringResource(if (naming) R.string.new_event else R.string.event))
    if (naming) {
        DetailNote(R.string.event_hint)
        NameForm("", hint = R.string.event_example) { name -> answer { scope.launch { db.dao().putInEvent(ids, db.makeEvent(name)) }; onClose() } }
        return@Sheet
    }
    // The one you added to last is most likely the one that's going on
    val events = remember(data) { data.events.sortedByDescending { e -> data.lines.firstOrNull { e.id in it.eventIds }?.occurredAt ?: Long.MAX_VALUE } }
    events.forEach { event ->
        val on = entries.all { event.id in it.eventIds }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).toggleable(on, role = Role.Checkbox) { answer { scope.launch { if (on) db.dao().takeOutOfEvent(ids, event.id) else db.dao().putInEvent(ids, event.id) }; onClose() } }.heightIn(min = 52.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Glyph(if (on) R.drawable.ic_check else R.drawable.ic_tag, null, Modifier.size(22.dp), if (on) colours.accText else colours.ink3)
                Text(event.name, fontWeight = if (on) FontWeight.Medium else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton({ answer { onClose(); onOpen(event.id) } }) { Glyph(R.drawable.ic_right, stringResource(R.string.event_open, event.name), Modifier.size(18.dp), colours.ink3) }
        }
    }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { naming = true }.heightIn(min = 52.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Glyph(R.drawable.ic_plus, null, Modifier.size(22.dp), colours.accText)
        Text(stringResource(R.string.new_event), color = colours.accText, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DetailNote(text: Int) = Text(stringResource(text), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)

/** An event's page: a trip, Eid or a wedding. */
@Serializable
data class EventPlace(val id: Long) : NavKey

/** What an event took, split by category, and its entries (R55, flow G2). */
@Composable
fun EventScreen(data: EntriesData, place: EventPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) {
    val event = data.events.firstOrNull { it.id == place.id }
    // Deleted here, and its page may be under another
    LaunchedEffect(event == null) { if (event == null) nav.gone(place) }
    if (event == null) return
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val lines = remember(data, place) { data.inEvent(place.id) }
    val totals = remember(data, place) { data.eventTotals(place.id) }
    val outside = remember(data, place) { data.outsideTotal(place.id) }
    val parts = remember(totals) { totals.byCategory.entries.filter { it.value.minor > 0 }.sortedByDescending { it.value.minor } }
    val shades = listOf(colours.first, colours.second, colours.third)
    var renaming by rememberSaveable { mutableStateOf(false) }
    val gone = stringResource(R.string.event_gone)
    // A sum with a hidden account's in it would tell that one
    val secret = Secret.ACCOUNT.takeIf { lines.any(texts::away) }
    NotePage(event.name, null, nav, {
        More(listOf(
            Triple(R.drawable.ic_edit, R.string.event_rename) { renaming = true },
            Triple(R.drawable.ic_delete, R.string.event_delete) {
                var was = emptyList<Long>()
                nav.undoable(gone, { was = db.removeEvent(event) }) { db.bringBack(event, was) }
            },
        ))
    }, top = {}) {
        item("sum") {
            val days = lines.map { it.day }
            val span = when {
                days.isEmpty() -> null
                days.min() == days.max() -> texts.day(days.min(), today)
                else -> stringResource(R.string.event_span, texts.day(days.min(), today), texts.day(days.max(), today))
            }
            PageSum(listOfNotNull(span, entries(lines.size)).joinToString(", "), totals.spent, secret)
            // Or the list wouldn't add up to it
            if (outside > 0) Text(pluralStringResource(R.plurals.event_outside, outside, outside.toLong().lakh(lang)), Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
        }
        // The rows say it, so TalkBack skips this
        if (parts.size > 1 && secret == null) item("bar") {
            Row(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp).fillMaxWidth().height(16.dp), Arrangement.spacedBy(2.dp)) {
                parts.forEachIndexed { i, (_, sum) -> Box(Modifier.weight(sum.minor.toFloat()).widthIn(min = 4.dp).fillMaxHeight().background(shades.getOrElse(i) { colours.rest }).engraved()) }
            }
        }
        itemsIndexed(parts, key = { _, (id, _) -> "c$id" }) { i, (id, sum) ->
            PlainRow(id?.let(texts::category) ?: stringResource(R.string.not_tagged_yet), null, sum.minor, i == 0, secret, lead = {
                Box(Modifier.padding(end = 12.dp).size(10.dp).background(shades.getOrElse(i) { colours.rest }))
            }, onTap = null)
        }
        if (lines.isEmpty()) item("none") { Text(stringResource(R.string.event_empty), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), colours.ink2) }
        else item("head") { Column { Gap(); PartHead(stringResource(R.string.receiver_entries)) } }
        itemsIndexed(lines, key = { _, e -> e.id }) { i, e -> VisitRow(e, texts.title(e), listOf(texts.day(e.day, today), about(e, texts)).joinToString(", "), i == 0, texts) { nav.open(EntryPlace(e.id)) } }
    }
    if (renaming) Sheet({ renaming = false }) { answer ->
        SheetTitle(stringResource(R.string.event_rename))
        NameForm(event.name, { typed -> if (data.events.any { it.id != event.id && it.name.equals(typed, ignoreCase = true) }) R.string.event_exists else null }) { name ->
            answer { renaming = false; scope.launch { db.dao().renameEvent(event.id, name) } }
        }
    }
}

/** A receiver's page, by what it's filed under. */
@Serializable
data class ReceiverPlace(val key: String) : NavKey

/** All that went to one receiver lately, each a tap from its own page, with one category for them all (R14). */
@Composable
fun ReceiverScreen(data: EntriesData, place: ReceiverPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val lines = remember(data, place) { data.toReceiver(place.key, today) }
    LaunchedEffect(lines.isEmpty()) { if (lines.isEmpty()) nav.gone(place) }
    if (lines.isEmpty()) return
    // Money bought with follows its receiver from then on. Sent money can be for something else next time, so only these are said
    val (bought, sent) = remember(lines) { lines.filter { hasCategory(it.countAs, it.type) }.partition { it.type in BOUGHT && it.receiverId != null } }
    val category = (bought + sent).map { it.categoryId }.distinct().singleOrNull()
    var picking by rememberSaveable { mutableStateOf(false) }
    NotePage(lines.firstNotNullOfOrNull { texts.title(it).takeIf { _ -> texts.byWho(it) } } ?: place.key, null, nav, {}, top = {}) {
        item("sum") { PageSum(stringResource(R.string.receiver_span) + ", " + times(lines.size), Money(lines.sumOf { if (it.refund) -it.amountMinor else it.amountMinor }), Secret.ACCOUNT.takeIf { lines.any(texts::away) }) }
        if (bought.isNotEmpty() || sent.isNotEmpty()) item("category") {
            DetailRow(R.drawable.ic_tag, stringResource(R.string.receiver_all), first = true, small = { DetailSmall(stringResource(if (category == null) R.string.receiver_pick else R.string.receiver_category)) }, end = {
                if (category == null) Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3) else Chip(texts.category(category), true) { picking = true }
            }) { picking = true }
        }
        item("head") { Column { Gap(); PartHead(stringResource(if (lines.any(::asks)) R.string.receiver_each else R.string.receiver_entries)) } }
        itemsIndexed(lines, key = { _, e -> e.id }) { i, e -> SayRow(e, today, data.eventsOf(e), i == 0, texts) { nav.open(EntryPlace(e.id)) } }
    }
    if (picking) CategorySheet(data, texts, db, category, onClose = { picking = false }) { to ->
        picking = false
        scope.launch {
            bought.firstOrNull()?.receiverId?.let { db.tag(it, to, alsoEarlier = true) }
            // One you said before stays as it was, unless they all were
            db.categorise(sent.filter { it.categoryId == null }.ifEmpty { sent }.map { it.id }.toSet(), to)
        }
    }
}

/** What an entry was: whose it was, its category, or that nobody said yet. */
@Composable
private fun about(e: EntryLine, texts: EntryTexts): String = when {
    e.countAs == CountAs.LOAN -> stringResource(loanText(e))
    e.waits -> stringResource(R.string.what_was_this)
    e.categoryId != null -> texts.category(e.categoryId)
    hasCategory(e.countAs, e.type) -> stringResource(R.string.not_tagged_yet)
    else -> texts.answer(e)
}

private fun asks(e: EntryLine): Boolean = e.waits || hasCategory(e.countAs, e.type) && e.categoryId == null

/** "Say why", only drawn: the row it's in takes the tap. */
@Composable
internal fun SayMark() = Box(Modifier.clearAndSetSemantics {}.border(1.dp, colours.rule2, RoundedCornerShape(10.dp)).heightIn(min = 36.dp).padding(horizontal = 12.dp), Alignment.Center) {
    Text(stringResource(R.string.say_why), color = colours.accText, fontSize = 15.sp, fontWeight = FontWeight.Medium)
}

/** One payment to a receiver: its time, and a button until you say what it was, then a tick. */
@Composable
private fun SayRow(e: EntryLine, today: LocalDate, events: String?, first: Boolean, texts: EntryTexts, onTap: () -> Unit) = Column {
    val open = asks(e)
    if (!first) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = if (open) stringResource(R.string.say_why) else null, role = Role.Button, onClick = onTap).heightIn(min = 60.dp).padding(horizontal = 24.dp, vertical = 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Glyph(if (e.direction == Direction.IN) R.drawable.ic_in else R.drawable.ic_out, null, Modifier.size(20.dp), colours.accText)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(if (e.day == today) stringResource(R.string.today_at, Instant.ofEpochMilli(e.occurredAt).dhakaTime().text(lang)) else texts.day(e.day, today))
            VeilText(texts.secret(e), color = colours.ink3, style = MaterialTheme.typography.bodyMedium) { listOfNotNull(it.of(Money(e.amountMinor, e.currency).text(lang)), about(e, texts).takeIf { !open }, events).joinToString(", ") }
        }
        if (open) SayMark() else Glyph(R.drawable.ic_check, stringResource(R.string.is_done), Modifier.size(18.dp), colours.accText)
    }
}

@Composable
private fun VisitRow(e: EntryLine, title: String, small: String, first: Boolean, texts: EntryTexts, onTap: () -> Unit) {
    val icon = if (e.countAs == CountAs.LOAN) R.drawable.ic_people else if (e.direction == Direction.IN) R.drawable.ic_in else R.drawable.ic_out
    PlainRow(title, small, e.amountMinor, first, texts.secret(e), if (asks(e)) colours.accText else colours.ink3, e.currency, lead = { Glyph(icon, null, Modifier.padding(end = 14.dp).size(20.dp), colours.accText) }, onTap = onTap)
}

/** What it's of, and the sum under it. */
@Composable
private fun PageSum(of: String, sum: Money, secret: Secret?) = Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
    Text(of, color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
    MoneyFigure(sum, Modifier.padding(top = 2.dp), colour = colours.ink, unit = colours.ink3, size = 40.sp, exact = false, secret = secret)
}
