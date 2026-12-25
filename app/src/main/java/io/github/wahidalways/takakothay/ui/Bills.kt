package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.BillStatus
import io.github.wahidalways.takakothay.core.Due
import io.github.wahidalways.takakothay.core.LikelyBill
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.soundsLikeSaving
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toAsciiDigits
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.BillBefore
import io.github.wahidalways.takakothay.data.BillRow
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.answerBill
import io.github.wahidalways.takakothay.data.payBills
import io.github.wahidalways.takakothay.data.paying
import io.github.wahidalways.takakothay.data.unanswerBill
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Bills (R31 to R34, R52; design/mockups/07-plan). One form makes them all: an installment or a DPS is a bill that ends
// after some payments (my call). Budgets and goals join the Plan tab later.

@Serializable
data class BillPlace(val id: Long) : NavKey

/** A new bill, one filled in from what [likely] receiver got, or with [id] a change to one. */
@Serializable
data class BillFormPlace(val id: Long? = null, val likely: Long? = null) : NavKey

/** "Due Tue 22 Dec", or "Was due" once that's past. */
@Composable
internal fun dueText(due: Due, today: LocalDate): String = stringResource(if (due.on < today) R.string.was_due else R.string.due_on, due.on.shortText(lang))

/** "7 of 12 paid", only for one that ends. */
@Composable
internal fun progress(b: Bill): String? = b.total?.let { stringResource(R.string.n_of_paid, b.paid.toLong().lakh(lang), it.toLong().lakh(lang)) }

@Composable
internal fun amountOf(b: Bill): String = b.amount.exact(lang).let { if (b.isAbout) stringResource(R.string.about_amount, it) else it }

/** "Tk 5,000 in DPS": which of your savings [month]'s money went to. */
@Composable
internal fun depositNote(data: EntriesData, month: YearMonth, texts: EntryTexts): String? =
    remember(data, month) { data.deposits(month) }.map { (id, sum) -> stringResource(R.string.saved_there, sum.text(lang), texts.category(id)) }.joinToString(", ").ifEmpty { null }

/** One that wasn't paid by its day (R34). */
@Composable
internal fun LateBill(due: Due, data: EntriesData, texts: EntryTexts, db: AppDb, nav: Nav) =
    Ask(stringResource(R.string.late_title, due.bill.name), stringResource(R.string.late_body, amountOf(due.bill), due.on.shortText(lang))) { BillAnswers(due, data, texts, db, nav) }

/** Paid, which asks how, and Skip this time. On the bill's own page Paid is [main]. */
@Composable
private fun BillAnswers(due: Due, data: EntriesData, texts: EntryTexts, db: AppDb, nav: Nav, main: Boolean = false) {
    var paying by rememberSaveable(due.bill.id, due.on.toString()) { mutableStateOf(false) }
    val paid = stringResource(R.string.bill_paid_done, due.bill.name)
    val skipped = stringResource(R.string.bill_skipped_done, due.bill.name)
    val skip = { nav.answer(db, due, BillStatus.SKIPPED, skipped) }
    if (main) {
        // Right after one is paid, a second tap would pay the next month too
        if (due.on <= Instant.now().dhakaDate().plusDays(15)) MainButton(stringResource(R.string.bill_is_paid), R.drawable.ic_check, Modifier.fillMaxWidth()) { paying = true }
        else SecondButton(stringResource(R.string.bill_paid_early)) { paying = true }
        QuietButton(stringResource(R.string.bill_skip), onClick = skip)
    } else {
        TonalButton(stringResource(R.string.bill_paid)) { paying = true }
        SecondButton(stringResource(R.string.bill_skip), onClick = skip)
    }
    if (paying) PaidSheet(due, data, texts, { paying = false }) { entry, cash -> paying = false; nav.answer(db, due, BillStatus.PAID, paid, entry, cash) }
}

private fun Nav.answer(db: AppDb, due: Due, status: BillStatus, done: String, entry: EntryLine? = null, cash: Boolean = false) {
    var before: BillBefore? = null
    undoable(done, { before = db.answerBill(due.bill, due.on, status, entry, cash) }) { before?.let { db.unanswerBill(it) } }
}

/** "How did you pay it?": a payment the app has, cash, which it then adds, or some way it can't see. */
@Composable
private fun PaidSheet(due: Due, data: EntriesData, texts: EntryTexts, onClose: () -> Unit, onPaid: (EntryLine?, cash: Boolean) -> Unit) = Sheet(onClose) { answer ->
    val today = Instant.now().dhakaDate()
    val could = remember(data, due) {
        val used = data.bills.flatMap { b -> b.answers.values.filter { it.status == BillStatus.PAID }.mapNotNull { it.entryId } }.toSet()
        data.lines.filter { it.id !in used && it.day in due.on.minusDays(25)..due.on.plusDays(40) && it.paying() != null && due.bill.fits(it.amountMinor) }
            .sortedBy { abs(it.amountMinor - due.bill.amount.minor) }.take(3)
    }
    SheetTitle(stringResource(R.string.paid_how), Modifier.padding(bottom = 12.dp))
    Rows(could.map<EntryLine, @Composable () -> Unit> { e -> { Line(texts.title(e), texts.detail(e, today), onTap = { answer { onPaid(e, false) } }) { MoneyText(Money(e.amountMinor), exact = e.amountMinor % 100 != 0L, secret = texts.secret(e)) } } } + listOf(
        { Line(stringResource(R.string.paid_cash), stringResource(R.string.paid_cash_small, due.bill.amount.exact(lang)), onTap = { answer { onPaid(null, true) } }) },
        { Line(stringResource(R.string.paid_other), stringResource(R.string.paid_other_small), onTap = { answer { onPaid(null, false) } }) },
    ))
}

/** "Looks like a monthly bill" (R32, flow D1). */
@Composable
internal fun MaybeBill(l: LikelyBill, db: AppDb, nav: Nav) {
    val amount = l.amount.exact(lang).let { if (l.isAbout) stringResource(R.string.about_amount, it) else it }
    val no = stringResource(R.string.not_bill_done, l.name)
    val form = guard(Secret.ALL)
    Ask(stringResource(R.string.likely_bill, l.name), stringResource(R.string.likely_bill_body, amount)) {
        TonalButton(stringResource(R.string.add_bill)) { form { nav.open(BillFormPlace(likely = l.receiverId)) } }
        SecondButton(stringResource(R.string.not_bill)) { nav.undoable(no, { db.dao().setNoBill(l.receiverId, true) }) { db.dao().setNoBill(l.receiverId, false) } }
    }
}

/** One bill: what's next, and every due date you answered or a payment did. */
@Composable
fun BillScreen(data: EntriesData, place: BillPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) {
    val b = data.bills.firstOrNull { it.id == place.id }
    val form = guard(Secret.ALL)
    LaunchedEffect(b == null) { if (b == null) nav.gone(place) }
    if (b == null) return
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val next = b.next
    val deleted = stringResource(R.string.deleted)
    val done = b.answers.entries.filter { it.value.status != BillStatus.OPEN }.sortedByDescending { it.key }
    // Who the SMS will name, once a payment to them is known
    val payee = if (next == null || b.receiverId == null) null else done.firstNotNullOfOrNull { (_, a) -> data.lines.firstOrNull { it.id == a.entryId }?.who }
    NotePage(b.name, null, nav, {}, top = {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
            Text(if (next == null) stringResource(R.string.all_paid) else dueText(Due(b, next), today), Modifier.padding(top = 4.dp), Band.ink2)
            MoneyFigure(b.amount, Modifier.padding(top = 8.dp), colour = Band.ink, unit = Band.ink2, size = 68.sp, exact = b.amount.minor % 100 != 0L)
            Text(listOfNotNull(next?.takeIf { it >= today }?.let { untilText(it, today) }, everyText(b.everyMonths), stringResource(R.string.amount_changes).takeIf { b.isAbout }, progress(b)).inOneLine(), Modifier.padding(top = 4.dp), Band.ink)
        }
    }) {
        if (next != null) item("answer") {
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                BillAnswers(Due(b, next), data, texts, db, nav, main = true)
                if (payee != null) Text(stringResource(R.string.bill_by_sms, payee), Modifier.fillMaxWidth().padding(bottom = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (done.isNotEmpty()) item("payments") {
            Column {
                PartHead(stringResource(R.string.bill_payments))
                done.forEachIndexed { i, (on, a) ->
                    val e = data.lines.firstOrNull { it.id == a.entryId }
                    val paid = a.status == BillStatus.PAID
                    val small = if (!paid) stringResource(R.string.bill_skipped) else if (e == null) on.dayMonth(lang) else stringResource(R.string.day_and, e.day.dayMonth(lang), texts.accountShort(e.accountId))
                    PlainRow(texts.month(YearMonth.from(on), today), small, a.amount.minor.takeIf { paid }, i == 0, e?.let(texts::secret), lead = {
                        Glyph(if (paid) R.drawable.ic_check else R.drawable.ic_then, null, Modifier.padding(end = 14.dp).size(22.dp), if (paid) colours.accText else colours.ink3)
                    }) { asking = on.toString() }
                }
            }
        }
        item("this") {
            Column {
                if (next != null || done.isNotEmpty()) Gap()
                PartHead(stringResource(R.string.this_bill))
                if (next != null) SwitchRow(stringResource(R.string.bill_remind), null, b.remind, 24.dp) { scope.launch { db.dao().setBillRemind(b.id, it) } }
                PlainRow(stringResource(R.string.change_bill), stringResource(R.string.change_bill_small), null, next == null) { form { nav.open(BillFormPlace(b.id)) } }
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    QuietButton(stringResource(R.string.delete)) {
                        nav.undoable(deleted, { db.dao().setBillDeleted(b.id, System.currentTimeMillis()) }) { db.dao().setBillDeleted(b.id, null) }
                    }
                    Text(stringResource(R.string.delete_bill_note), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    val on = asking?.let(LocalDate::parse)
    val a = b.answers[on]
    if (on != null && a != null) Sheet({ asking = null }) { answer ->
        val undone = stringResource(R.string.bill_open_done, b.name)
        SheetTitle(texts.day(on, today), Modifier.padding(bottom = 12.dp))
        Rows(listOfNotNull<@Composable () -> Unit>(
            a.entryId?.let { id -> { Line(stringResource(R.string.see_payment), onTap = { answer { asking = null; nav.open(EntryPlace(id)) } }) } },
            { Line(stringResource(if (a.status == BillStatus.PAID) R.string.bill_not_paid else R.string.bill_not_skipped), stringResource(R.string.bill_open_small), onTap = { answer { asking = null; nav.answer(db, Due(b, on), BillStatus.OPEN, undone) } }) },
        ))
    }
}

/** Every month, Every 3 months, Every year */
@Composable
private fun everyText(months: Int): String = when (months) {
    1 -> stringResource(R.string.every_month)
    12 -> stringResource(R.string.every_year)
    else -> stringResource(R.string.every_months, months.toLong().lakh(lang))
}

@Composable
fun BillForm(data: EntriesData, place: BillFormPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) = Column(Modifier.fillMaxSize()) {
    val texts = rememberTexts(data, senders)
    TopBar(stringResource(if (place.id == null) R.string.add_bill else R.string.change_bill), nav.back)
    val today = Instant.now().dhakaDate()
    // As they were when the form opened
    val was = remember { data.bills.firstOrNull { it.id == place.id } }
    val likely = remember { place.likely?.let { r -> data.likelyBills(today).firstOrNull { it.receiverId == r } } }
    if (place.id != null && was == null) return@Column

    var name by rememberSaveable { mutableStateOf(was?.name ?: likely?.name.orEmpty()) }
    var minor by rememberSaveable { mutableStateOf(was?.amount?.minor ?: likely?.amount?.minor ?: 0L) }
    var about by rememberSaveable { mutableStateOf(was?.isAbout ?: likely?.isAbout ?: false) }
    val next = was?.let { it.next ?: it.firstDue } ?: likely?.next
    var due by rememberSaveable { mutableStateOf(next) }
    var every by rememberSaveable { mutableStateOf(was?.everyMonths ?: 1) }
    var ends by rememberSaveable { mutableStateOf(was?.total != null) }
    var total by rememberSaveable { mutableStateOf(was?.total?.toString().orEmpty()) }
    var paid by rememberSaveable { mutableStateOf(was?.takeIf { it.total != null }?.paid?.toString().orEmpty()) }
    // By its name until you say
    var saving by rememberSaveable { mutableStateOf(was?.saving) }
    // What the app takes it for until you say
    var part by rememberSaveable { mutableStateOf(was?.categoryId) }
    var kind by rememberSaveable { mutableStateOf(was?.kindId) }
    var kinds by rememberSaveable { mutableStateOf(false) }
    var pad by rememberSaveable { mutableStateOf(false) }
    var dates by rememberSaveable { mutableStateOf(false) }
    var missing by rememberSaveable { mutableStateOf<Int?>(null) }
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(name, minor, due, ends, total, paid) { missing = null }

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        Panel {
            Field(R.string.bill_name) { Well { Typing(name, stringResource(R.string.bill_name_hint), { name = it }) } }
            Field(R.string.amount) { AmountWell(minor.takeIf { it > 0 }, Modifier.clickable(role = Role.Button) { pad = true }) }
            Field(R.string.next_due) {
                Well(Modifier.clickable(role = Role.Button) { dates = true }) {
                    Text(due?.shortText(lang) ?: stringResource(R.string.pick_day), Modifier.weight(1f), if (due == null) colours.ink3 else colours.ink)
                    Glyph(R.drawable.ic_plan, null, Modifier.size(20.dp), colours.ink3)
                }
            }
            Field(R.string.repeats) { Choice(everyText(every), R.string.repeats, listOf(1, 2, 3, 6, 12).map { it to everyText(it) }) { every = it } }
            val bills = data.categories.firstOrNull { it.builtInKey == "bills" }?.id
            if (!(saving ?: soundsLikeSaving(name))) Field(R.string.category) {
                Well(Modifier.clickable(role = Role.Button) { kinds = true }) {
                    Glyph(iconOf(data.categories.firstOrNull { it.id == (kind ?: bills) }?.builtInKey), null, Modifier.size(20.dp), colours.accText)
                    Text((kind ?: bills)?.let(texts::category).orEmpty(), Modifier.weight(1f))
                    Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
                }
            }
            if (kinds) CategorySheet(data, texts, db, kind ?: bills, onClose = { kinds = false }) { kinds = false; kind = it.takeIf { id -> id != bills } }
            val parts = data.said?.parts?.keys.orEmpty()
            if (parts.isNotEmpty() && !(saving ?: soundsLikeSaving(name))) {
                val pocket = stringResource(R.string.pocket)
                val guess = data.partOf(Bill(was?.id ?: 0, name, Money(minor), about, today, answers = was?.answers.orEmpty(), categoryId = part, kindId = kind)) ?: Bill.POCKET
                val shown = parts.map { it to texts.category(it) } + (Bill.POCKET to pocket)
                Field(R.string.bill_part) { Choice(shown.first { it.first == guess }.second, R.string.bill_part, shown) { part = it } }
            }
        }
        Panel(padding = PaddingValues(vertical = 4.dp)) {
            SwitchRow(stringResource(R.string.amount_changes), stringResource(R.string.amount_changes_small), about) { about = it }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colours.rule)
            SwitchRow(stringResource(R.string.bill_ends), stringResource(R.string.bill_ends_small), ends) { ends = it }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colours.rule)
            SwitchRow(stringResource(R.string.bill_saving), stringResource(R.string.bill_saving_small), saving ?: soundsLikeSaving(name)) { saving = it }
        }
        if (ends) Panel {
            fun count(s: String) = s.toAsciiDigits().filter { it in '0'..'9' }.take(3)
            Field(R.string.payments_in_all) { Well { Typing(total, "12", { total = count(it) }, digits = true) } }
            Field(R.string.payments_made) { Well { Typing(paid, "0", { paid = count(it) }, digits = true) } }
        }
    }
    Column(Modifier.navigationBarsPadding().imePadding().padding(12.dp), Arrangement.spacedBy(8.dp)) {
        missing?.let { Text(stringResource(it), Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium) }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth()) {
            val on = due
            val all = total.toIntOrNull() ?: 0
            val made = paid.toIntOrNull() ?: 0
            missing = when {
                name.isBlank() -> R.string.bill_name_missing
                minor == 0L -> R.string.amount_missing
                on == null -> R.string.due_missing
                ends && all == 0 -> R.string.total_missing
                ends && made > all -> R.string.total_small
                else -> null
            }
            if (missing == null && on != null && !saved) {
                saved = true
                val moved = was == null || on != next || every != was.everyMonths
                scope.launch {
                    // What it learned while the form was open stays
                    val row = was?.let { db.dao().bill(it.id) } ?: BillRow(name = "", amountMinor = 0, firstDueOn = "", receiverId = likely?.receiverId)
                    db.dao().saveBill(row.copy(
                        name = name.trim(), amountMinor = minor, isAbout = about, firstDueOn = if (moved) on.toString() else row.firstDueOn, everyMonths = every,
                        total = all.takeIf { ends }, paidBefore = if (ends) made - (was?.let { it.paid - it.paidBefore } ?: 0) else 0,
                        saving = saving ?: soundsLikeSaving(name), categoryId = part, kindId = kind,
                    ))
                    db.payBills()
                }
                nav.gone(place)
            }
        }
    }
    if (pad) PadSheet(minor, { minor = it ?: 0L }) { pad = false }
    if (dates) DayDialog(due ?: today, today.plusYears(2), { dates = false }, from = minOf(today, next ?: today)) { due = it }
}
