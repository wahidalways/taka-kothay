package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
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
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.DailyCost
import io.github.wahidalways.takakothay.core.Due
import io.github.wahidalways.takakothay.core.LikelyBill
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dues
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
import java.time.LocalDateTime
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
private fun progress(b: Bill): String? = b.total?.let { stringResource(R.string.n_of_paid, b.paid.toLong().lakh(lang), it.toLong().lakh(lang)) }

@Composable
private fun amountOf(b: Bill): String = b.amount.exact(lang).let { if (b.isAbout) stringResource(R.string.about_amount, it) else it }

@Composable
fun PlanScreen(data: EntriesData, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) = Column(Modifier.fillMaxSize()) {
    TopBar(stringResource(R.string.tab_plan)) { SettingsButton(nav) }
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val late = remember(data, today) { data.bills.dues(today.minusDays(1)) }
    val daily = remember(data) { data.daily.waiting(LocalDateTime.now(DHAKA)) }
    val likely = remember(data, today) { data.likelyBills(today).take(3) }
    val (going, ended) = data.bills.partition { it.next != null }
    val guard = guard(Secret.SALARY)
    val form = guard(Secret.ALL)
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp)) {
        item("month") {
            Column(Modifier.padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp))) {
                val month = data.months.of(today)
                val parts = remember(data, today) { data.parts(month, today) }
                val money = remember(data, today) { data.monthMoney(month, today) }
                val answer = remember(data, today) { data.monthAnswer(today) }
                val plan = data.plan
                Rows(listOf<@Composable () -> Unit> {
                    Line(stringResource(R.string.plan_month), plan?.let { Money(it.minor).text(lang).let { sum -> stringResource(if (plan.save) R.string.plan_saves else R.string.plan_spends, sum) } } ?: stringResource(R.string.plan_ask_body), onTap = { guard { nav.open(SplitPlace) } })
                } + parts.map { part -> {
                    Line(texts.category(part.category), onTap = { nav.open(CategoryPlace(part.category, month.toString())) }) {
                        val used = Money(part.used).text(lang)
                        Text(if (part.used >= part.planned) used else stringResource(R.string.of_planned, used, Money(part.planned).text(lang)))
                    }
                } } + (if (plan == null || money.income == 0L || money.limitOnly(plan)) emptyList() else listOf {
                    // Going over takes from it. It'd tell a hidden salary, so it's one too (R42)
                    val saved = money.aside(plan) + minOf(answer?.free?.minor ?: 0, 0)
                    Line(stringResource(R.string.savings), depositNote(data, month, texts), onTap = { guard { nav.open(SplitPlace) } }) { MoneyText(Money(saved.coerceAtLeast(0)), secret = Secret.SALARY) }
                }))
            }
        }
        daily.take(2).forEach { (c, day) -> item("ask ${c.id} $day") { Column(Modifier.padding(bottom = 12.dp)) { AskDaily(c, day, today, db, nav) } } }
        late.forEach { item("late ${it.bill.id} ${it.on}") { Column(Modifier.padding(bottom = 12.dp)) { LateBill(it, data, texts, db, nav) } } }
        if (data.bills.isEmpty()) item("none") {
            Panel(Modifier.padding(bottom = 12.dp)) {
                Text(stringResource(R.string.bills_none), style = MaterialTheme.typography.labelLarge)
                Text(stringResource(R.string.bills_none_body), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
            }
        }
        likely.forEach { l -> item("likely ${l.receiverId}") { Column(Modifier.padding(bottom = 12.dp)) { MaybeBill(l, db, nav) } } }
        fun row(b: Bill, on: LocalDate?): @Composable () -> Unit = {
            Line(b.name, listOfNotNull(on?.let { dueText(Due(b, it), today) }, progress(b)).joinToString(", "), onTap = { nav.open(BillPlace(b.id)) }) { Text(amountOf(b)) }
        }
        // A late one is above, so here it's its next one
        card("bills", R.string.coming_bills, rows = going.map { b -> b to (b.open(today.plusYears(2)).firstOrNull { it >= today } ?: b.next) }.sortedBy { it.second }.map { (b, on) -> row(b, on) })
        card("ended", R.string.ended_bills, rows = ended.map { row(it, null) })
        item("add") { SecondButton(stringResource(R.string.add_bill), Modifier.fillMaxWidth().padding(top = 12.dp)) { nav.open(BillFormPlace()) } }
        card("daily", R.string.daily_costs, R.string.daily_note.takeIf { data.daily.costs.isEmpty() }, data.daily.costs.map<DailyCost, @Composable () -> Unit> { c -> {
            Line(c.name, listOf(daysText(c.days), stringResource(if (c.asks) R.string.daily_asks else R.string.daily_auto)).joinToString(", "), onTap = { form { nav.open(DailyPlace(c.id)) } }) { Text(c.amount.exact(lang)) }
        } } + { Line(stringResource(R.string.daily_add), onTap = { nav.open(DailyPlace()) }) })
    }
}

/** "Tk 5,000 in DPS": which of your savings [month]'s money went to. */
@Composable
internal fun depositNote(data: EntriesData, month: YearMonth, texts: EntryTexts): String? =
    remember(data, month) { data.deposits(month) }.map { (id, sum) -> stringResource(R.string.saved_there, sum.text(lang), texts.category(id)) }.joinToString(", ").ifEmpty { null }

/** One that wasn't paid by its day (R34). */
@Composable
internal fun LateBill(due: Due, data: EntriesData, texts: EntryTexts, db: AppDb, nav: Nav) =
    Ask(stringResource(R.string.late_title, due.bill.name), stringResource(R.string.late_body, amountOf(due.bill), due.on.shortText(lang))) { BillAnswers(due, data, texts, db, nav) }

/** Paid, which asks how, and Skip this time. */
@Composable
private fun BillAnswers(due: Due, data: EntriesData, texts: EntryTexts, db: AppDb, nav: Nav) {
    var paying by rememberSaveable(due.bill.id, due.on.toString()) { mutableStateOf(false) }
    val paid = stringResource(R.string.bill_paid_done, due.bill.name)
    val skipped = stringResource(R.string.bill_skipped_done, due.bill.name)
    TonalButton(stringResource(R.string.bill_paid)) { paying = true }
    SecondButton(stringResource(R.string.bill_skip)) { nav.answer(db, due, BillStatus.SKIPPED, skipped) }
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
    Rows(could.map<EntryLine, @Composable () -> Unit> { e -> { Line(texts.title(e), texts.detail(e, today), onTap = { answer { onPaid(e, false) } }) { MoneyText(Money(e.amountMinor), exact = e.amountMinor % 100 != 0L) } } } + listOf(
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
fun BillScreen(data: EntriesData, place: BillPlace, senders: Map<String, Sender>, db: AppDb, nav: Nav) {
    val b = data.bills.firstOrNull { it.id == place.id }
    val form = guard(Secret.ALL)
    LaunchedEffect(b == null) { if (b == null) nav.gone(place) }
    if (b == null) return
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val next = b.next
    val deleted = stringResource(R.string.deleted)
    Page(b.name, nav) {
        item("next") {
            Panel(Modifier.padding(top = 4.dp)) {
                Text(if (next == null) stringResource(R.string.all_paid) else dueText(Due(b, next), today), color = colours.ink3, style = MaterialTheme.typography.labelMedium)
                MoneyFigure(b.amount, Modifier.padding(top = 8.dp), size = 32.sp)
                listOfNotNull(stringResource(R.string.amount_changes).takeIf { b.isAbout }, everyText(b.everyMonths), progress(b)).let {
                    Text(it.joinToString(", "), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
                }
                if (next != null) FlowRow(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) { BillAnswers(Due(b, next), data, texts, db, nav) }
            }
        }
        card("payments", R.string.bill_payments, rows = b.answers.entries.filter { it.value.status != BillStatus.OPEN }.sortedByDescending { it.key }.map { (on, a) -> {
            Line(texts.day(on, today), stringResource(if (a.status == BillStatus.PAID) R.string.bill_paid else R.string.bill_skipped), onTap = { asking = on.toString() }) {
                if (a.status == BillStatus.PAID) MoneyText(a.amount, exact = a.amount.minor % 100 != 0L)
            }
        } })
        card("change", rows = listOf { Line(stringResource(R.string.change_bill), onTap = { form { nav.open(BillFormPlace(b.id)) } }) })
        item("delete") {
            QuietButton(stringResource(R.string.delete), Modifier.fillMaxWidth().padding(top = 12.dp)) {
                nav.undoable(deleted, { db.dao().setBillDeleted(b.id, System.currentTimeMillis()) }) { db.dao().setBillDeleted(b.id, null) }
            }
        }
        item("why") { Note(R.string.delete_bill_note) }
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
            val parts = data.plan?.parts?.keys.orEmpty()
            if (parts.isNotEmpty() && !(saving ?: soundsLikeSaving(name))) {
                val pocket = stringResource(R.string.pocket)
                val guess = data.partOf(Bill(was?.id ?: 0, name, Money(minor), about, today, answers = was?.answers.orEmpty(), categoryId = part)) ?: Bill.POCKET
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
                        saving = saving ?: soundsLikeSaving(name), categoryId = part,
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
