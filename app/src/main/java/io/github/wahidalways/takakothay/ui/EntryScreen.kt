package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.salaryMonth
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.Answered
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.EntryParts
import io.github.wahidalways.takakothay.data.EntryRow
import io.github.wahidalways.takakothay.data.PersonRow
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.earlierToTag
import io.github.wahidalways.takakothay.data.joinOwn
import io.github.wahidalways.takakothay.data.maybeSalary
import io.github.wahidalways.takakothay.data.nameNumber
import io.github.wahidalways.takakothay.data.notLoan
import io.github.wahidalways.takakothay.data.notSalary
import io.github.wahidalways.takakothay.data.ownMatches
import io.github.wahidalways.takakothay.data.pick
import io.github.wahidalways.takakothay.data.putBack
import io.github.wahidalways.takakothay.data.setDeleted
import io.github.wahidalways.takakothay.data.nameLoan
import io.github.wahidalways.takakothay.data.setHidden
import io.github.wahidalways.takakothay.data.setPaidBack
import io.github.wahidalways.takakothay.data.setIncome
import io.github.wahidalways.takakothay.data.setLoan
import io.github.wahidalways.takakothay.data.setRefund
import io.github.wahidalways.takakothay.data.setSalary
import io.github.wahidalways.takakothay.data.setTransfer
import io.github.wahidalways.takakothay.data.setUncounted
import io.github.wahidalways.takakothay.data.tag
import io.github.wahidalways.takakothay.data.unjoin
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** One entry's page (R20). */
@Serializable
data class EntryPlace(val id: Long) : NavKey

private enum class Ask { CATEGORY, WHICH, EARLIER, NAME, EDIT, OWN, WHO, REFUND, SALARY }

/**
 * design/mockups/04-entry-detail.html. Later steps add the rest of what's drawn: Event tag, Note and Receipt photo
 * (M3), Share and Download (M4).
 */
@Composable
fun EntryScreen(data: EntriesData, place: EntryPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) = Column(Modifier.fillMaxSize()) {
    TopBar("", nav.back)
    val scroll = rememberScrollState()
    // Read together, or joining a pair would show its other half until the list catches up. With when cash was last counted
    val (sides, lines, counted) = produceState<Triple<List<EntryParts>, List<EntryLine>, Long>?>(null, place, data) {
        value = Triple(db.dao().entryParts(place.id), data.lines, db.dao().cashCounts().firstOrNull()?.countedAt ?: 0)
    }.value ?: return@Column
    // Deleted here, or gone for good since
    LaunchedEffect(sides.isEmpty()) { if (sides.isEmpty()) nav.gone(place) }
    // The list's own line, so both say the same. A pair's is its debit, whichever side was opened
    val e = lines.firstOrNull { l -> sides.any { it.entry.id == l.id } } ?: return@Column
    val main = sides.first { it.entry.id == e.id }
    val receiver = main.receiver
    val rule = main.rule?.takeIf { it.deletedAt == null }
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val page = rememberCoroutineScope()

    val spent = hasCategory(e.countAs, e.type)
    val shown = e.hiddenAt == null
    // Changed to something else, a hidden salary would show its amount
    val guard = guard(Secret.SALARY.takeIf { e.maybeSalary })
    val edit = guard(if (e.maybeSalary) Secret.SALARY else Secret.ALL)
    var ask by rememberSaveable { mutableStateOf<Ask?>(null) }
    var chosen by rememberSaveable { mutableStateOf(0L) }
    val inCash = data.accounts.any { it.id == e.accountId && it.kind == "cash" }
    // Money sent, or that came in, which only you know the reason of. Asked until answered, and again when you change it
    val personal = shown && !e.paired && e.countAs != CountAs.TRANSFER && e.type in PERSONAL
    var again by rememberSaveable { mutableStateOf(false) }
    val asking = personal && (e.waits || again)
    // While a question is open, a new SMS can make this half of a pair
    LaunchedEffect(spent, personal) { if (!spent && !personal && ask != Ask.NAME && ask != Ask.EDIT && ask != Ask.OWN && ask != Ask.WHO && ask != Ask.SALARY && ask != Ask.REFUND) ask = null }
    val owed = data.owed
    val closing by justChanged(ask)
    fun pick(category: Long) {
        ask = null
        again = false
        if (category == e.categoryId) return
        chosen = category
        if (rule != null && rule.categoryId != category) ask = Ask.WHICH else {
            scope.launch { db.pick(e.id, category) }
            // Also when the rule says so already but this one was untagged: No to the earlier ones once isn't No for good
            if (receiver != null && (rule == null || e.categoryId == null)) ask = Ask.EARLIER
        }
    }

    val loanSaved = stringResource(R.string.loan_saved)
    val incomeSaved = receiver?.let { stringResource(R.string.income_saved, e.who.orEmpty()) } ?: stringResource(R.string.income_saved_one)
    val uncounted = stringResource(R.string.uncounted_saved)
    val mineAgain = stringResource(R.string.for_someone_off)
    val refundSaved = stringResource(R.string.refund_saved)
    val salarySaved = stringResource(R.string.salary_saved)
    val salaryOff = stringResource(R.string.salary_off)
    fun answer(done: String, save: suspend () -> Answered) {
        again = false
        var before = Answered(emptyList())
        nav.undoable(done, { before = save() }) { db.putBack(before) }
    }
    // Saved at once: who it was can be said after, or never (owner, 25 Dec)
    fun loan(side: LoanSide) = answer(loanSaved) { db.setLoan(e.id, side) }
    val debt = data.debts.firstOrNull { it.id == e.loanId }
    fun name(who: String) {
        ask = null
        if (debt != null && who != debt.who) scope.launch { if (debt.who == null) db.nameLoan(debt.id, who) else db.setLoan(e.id, debt.side, who) }
    }

    val alone = stringResource(R.string.move_done)
    val joined = stringResource(R.string.own_joined)
    fun join(other: EntryRow?) {
        again = false
        var before = emptyList<EntryRow>()
        nav.undoable(other?.let { joined.format(texts.account(it.accountId), texts.at(it.occurredAt, today)) } ?: alone, { before = db.joinOwn(e.id, other?.id) }) { db.unjoin(before) }
    }
    // One that fits joins at once, and anything less sure is yours to pick
    fun own() {
        page.launch {
            val matches = db.ownMatches(e.id)
            val same = matches.filter { it.amountMinor == e.amountMinor }
            if (matches.isEmpty() || same.size == 1) join(same.singleOrNull()) else ask = Ask.OWN
        }
    }

    Column(Modifier.weight(1f).settled(Unit) { closing }.verticalScroll(scroll).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 32.dp), Arrangement.spacedBy(12.dp)) {
        if (!shown) HiddenBanner { scope.launch { db.setHidden(setOf(e.id), null) } }
        Slip(remember(e, sides, texts, today) { texts.slip(e, sides.map { it.entry }, today) }, faded = !shown)

        val number = receiver != null && texts.byWho(e) && NUMBER.containsMatchIn(receiver.key)
        @Composable
        fun rows(asking: Boolean) = buildList<@Composable () -> Unit> {
            // A pair comes apart first, or its two sides would differ
            if (shown && main.entry.source == "hand" && !e.paired && e.countAs != CountAs.LOAN && !e.refund && !uncounted(e)) add {
                TapRow(R.string.amount_name_date, stringResource(R.string.edit)) {
                    val smsId = main.entry.smsId
                    edit { if (smsId == null && inCash) ask = Ask.EDIT else nav.open(MakePlace(smsId, e.id)) }
                }
            }
            if (spent && !asking) add { TapRow(R.string.category, e.categoryId?.let(texts::category), e.categoryId?.let(texts::colour)) { ask = Ask.CATEGORY } }
            // Naming the loan names its number too
            if (number && (asking || debt == null || debt.who != null)) add { TapRow(R.string.name_number, e.who.takeIf { receiver?.personId != null }) { ask = Ask.NAME } }
            if (!asking && personal) add { TapRow(R.string.what_was_this, texts.answer(e)) { guard { again = true } } }
            if (!asking && personal && e.countAs == CountAs.IN) add {
                SwitchRow(stringResource(R.string.is_salary), null, e.isSalary) { on -> if (on) answer(salarySaved) { db.setSalary(e.id) } else guard { answer(salaryOff) { db.notSalary(e.id) } } }
            }
            val salaryFor = e.salaryMonth
            if (!asking && personal && salaryFor != null && data.way != MonthWay.CALENDAR) add { TapRow(R.string.counts_for, texts.month(salaryFor, today)) { ask = Ask.SALARY } }
            if (shown && e.type in BOUGHT && !e.paired && (spent || e.countAs == CountAs.LOAN)) add {
                val theirs = e.countAs == CountAs.LOAN
                SwitchRow(stringResource(R.string.for_someone), if (theirs) debt?.who?.let { stringResource(R.string.for_someone_on, it) } ?: stringResource(R.string.for_someone_owed) else stringResource(R.string.for_someone_small), theirs) { on -> if (on) loan(LoanSide.LENT) else answer(mineAgain) { db.notLoan(e.id) } }
            }
            if (!asking && !personal && e.countAs != CountAs.LOAN && canSwitch(e)) add {
                OwnSwitch(e.countAs == CountAs.TRANSFER, alone = !e.paired && e.type.defaultCountAs() != CountAs.TRANSFER) { on -> if (on) own() else scope.launch { db.setTransfer(e.id, false) } }
            }
        }
        if (asking || rows(false).isNotEmpty()) Column(Modifier.clip(RoundedCornerShape(16.dp)), Arrangement.spacedBy(4.dp)) {
            // The row under your finger changes with an answer, so it takes no taps until it stands still
            AnimatedContent(asking, transitionSpec = { fade() }) { question ->
                Column(Modifier.settled(this), Arrangement.spacedBy(4.dp)) {
                    if (question) {
                        fun owes(side: LoanSide) = owed.firstOrNull { it.side == side && it.who != null && it.who == e.who }
                        WhatWasThis(if (e.direction == Direction.OUT) listOfNotNull(
                            Reply(R.string.spending, stringResource(R.string.pick_category), opens = true) { ask = Ask.CATEGORY },
                            data.offered.firstOrNull { it.builtInKey == "family" }?.let { Reply(R.string.cat_family, stringResource(R.string.family_small)) { pick(it.id) } },
                            data.offered.firstOrNull { it.builtInKey == "saved" }?.let { Reply(R.string.cat_saved, stringResource(R.string.saved_small)) { pick(it.id) } },
                            Reply(R.string.i_lent, stringResource(R.string.i_lent_small)) { loan(LoanSide.LENT) },
                            Reply(R.string.i_repaid, owes(LoanSide.BORROWED)?.let { stringResource(R.string.you_owe_them, it.who.orEmpty(), it.money.text(lang)) } ?: stringResource(R.string.i_repaid_small)) { loan(LoanSide.BORROWED) },
                            Reply(R.string.to_own, stringResource(R.string.to_own_small)) { own() }.takeIf { canSwitch(e) },
                        ) else listOfNotNull(
                            Reply(R.string.income, stringResource(if (receiver == null) R.string.income_small_one else R.string.income_small)) { guard { answer(incomeSaved) { db.setIncome(e.id) } } },
                            Reply(R.string.my_salary, stringResource(R.string.my_salary_small)) { answer(salarySaved) { db.setSalary(e.id) } },
                            Reply(R.string.they_repaid_me, owes(LoanSide.LENT)?.let { stringResource(R.string.they_owe_you, it.who.orEmpty(), it.money.text(lang)) } ?: stringResource(R.string.they_repaid_small)) { guard { loan(LoanSide.LENT) } },
                            Reply(R.string.refund, stringResource(R.string.refund_small), opens = true) { guard { ask = Ask.REFUND } },
                            Reply(R.string.i_borrowed, stringResource(R.string.i_borrowed_small)) { guard { loan(LoanSide.BORROWED) } },
                            Reply(R.string.from_own, stringResource(R.string.to_own_small)) { guard { own() } }.takeIf { canSwitch(e) },
                            Reply(R.string.something_else, stringResource(R.string.something_else_small)) { guard { answer(uncounted) { db.setUncounted(e.id) } } },
                        ))
                    }
                    rows(question).let { if (it.isNotEmpty()) Rows(it) }
                    if (!question && spent && !e.saved && shown && receiver != null) Rows(listOf<@Composable () -> Unit>({
                        val month = data.months.of(e.day)
                        // By name, as the line says: someone's two numbers add up
                        val all = remember(lines, e) { lines.filter { it.hiddenAt == null && it.countAs == CountAs.SPENT && data.months.of(it.day) == month && it.who == e.who }.sums() }
                        TapRow(
                            if (month == data.months.of(today)) stringResource(R.string.who_this_cycle, e.who.orEmpty())
                            else stringResource(R.string.who_in_month, e.who.orEmpty(), texts.month(month, today)),
                            pluralStringResource(R.plurals.payments, all.count, all.count.toLong().lakh(lang), all.out.text(lang)), stringResource(R.string.see_all),
                        ) { nav.open(SearchPlace(e.who.orEmpty(), System.nanoTime())) }
                    }))
                }
            }
        }

        if (shown && !asking && e.countAs == CountAs.LOAN) {
            if (debt != null && e.direction == debt.side.given) Column(Modifier.clip(RoundedCornerShape(16.dp))) { LoanWho(db, debt, ::name) { ask = Ask.WHO } }
            else Column(Modifier.clip(RoundedCornerShape(16.dp))) { LoanWhich(owed.filter { it.side.back == e.direction } + listOfNotNull(debt?.takeIf { !it.open }), e.loanId, texts, today) { scope.launch { db.setPaidBack(e.id, it) } } }
        }

        val sms = sides.mapNotNull { it.sms }
        if (sms.isNotEmpty()) Panel {
            Text(stringResource(if (sms.size == 1) R.string.sms_source else R.string.sms_source_2), Modifier.padding(bottom = 8.dp).semantics { heading() }, colours.ink3, style = MaterialTheme.typography.labelMedium)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { sms.forEach { SmsBubble(texts.sender(it.senderId), texts.at(it.sentAt, today), it.body, Money(e.amountMinor, e.currency).takeIf { e.maybeSalary }) } }
        }

        val deleted = stringResource(R.string.deleted)
        when {
            !shown -> {}
            e.type.fromCount -> {
                SecondButton(stringResource(R.string.count_title), Modifier.fillMaxWidth()) { nav.open(CountPlace) }
                Text(stringResource(R.string.count_why), Modifier.fillMaxWidth(), colours.ink3, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
            }
            sms.isNotEmpty() -> Foot(R.drawable.ic_hide, R.string.hide_entry, stringResource(R.string.hide_why)) {
                scope.launch { db.setHidden(setOf(e.id), System.currentTimeMillis()) }
                page.launch { scroll.animateScrollTo(0) } // where Show again now is
            }
            else -> veil(Secret.SALARY.takeIf { e.maybeSalary }).let { veil -> Foot(
                R.drawable.ic_trash, R.string.delete,
                // Dated at or before a count, it was in what you counted
                if (!inCash) stringResource(R.string.delete_gap)
                else if (e.occurredAt <= counted) stringResource(R.string.delete_same)
                else stringResource(if (e.countAs == CountAs.IN) R.string.delete_out else R.string.delete_back, veil.of(Money(e.amountMinor, e.currency).exact(lang))),
            ) { nav.undoable(deleted, { db.setDeleted(e.id, System.currentTimeMillis()) }) { db.setDeleted(e.id, null) } } }
        }
    }

    when (ask) {
        Ask.CATEGORY -> CategorySheet(data, texts, db, e.categoryId, onClose = { if (ask == Ask.CATEGORY) ask = null }, onPick = ::pick)
        Ask.WHICH, Ask.EARLIER -> if (receiver != null) {
            val others = produceState<Int?>(null, receiver.id, chosen) { value = db.earlierToTag(receiver.id, chosen).count { it.id != e.id } }.value
            val who = e.who.orEmpty()
            if (ask == Ask.WHICH) WhichDialog(
                stringResource(R.string.change_to, texts.category(chosen)),
                one = stringResource(R.string.just_this) to stringResource(R.string.rest_stay, who, rule?.let { texts.category(it.categoryId) }.orEmpty()),
                every = stringResource(R.string.every_one, who) to
                    if ((others ?: 0) == 0) stringResource(R.string.from_now_on) else pluralStringResource(R.plurals.from_now_and, others ?: 0, (others ?: 0).toLong().lakh(lang)),
                onClose = { ask = null },
            ) { every ->
                ask = null
                scope.launch { db.pick(e.id, chosen, every) }
            } else if (others == 0) LaunchedEffect(Unit) { ask = null }
            else if (others != null) Question(pluralStringResource(R.plurals.tag_earlier, others, others.toLong().lakh(lang), who), onNo = { ask = null }) {
                ask = null
                scope.launch { db.tag(receiver.id, chosen, alsoEarlier = true) }
            }
        }
        Ask.NAME -> if (receiver != null) NameSheet(receiver.name.ifEmpty { receiver.key }, if (receiver.personId == null) "" else e.who.orEmpty(), onClose = { ask = null }) { name ->
            ask = null
            scope.launch { db.nameNumber(receiver.id, name) }
        }
        Ask.WHO -> WhoSheet(db, if (e.type in BOUGHT) "" else receiver?.takeIf { it.kind != "number" }?.name ?: main.entry.name, onClose = { if (ask == Ask.WHO) ask = null }, ::name)
        Ask.REFUND -> RefundSheet(e, remember(lines, e) { lines.boughtFor(e) }, data, texts, today, onClose = { if (ask == Ask.REFUND) ask = null }) { ask = null; answer(refundSaved) { db.setRefund(e.id, it) } }
        Ask.SALARY -> Sheet({ if (ask == Ask.SALARY) ask = null }) { close ->
            SheetTitle(stringResource(R.string.salary_which))
            Column(Modifier.selectableGroup()) {
                YearMonth.from(e.day).let { listOf(it, it.plusMonths(1)) }.forEach { m ->
                    Answer(texts.month(m, today), stringResource(if (m == salaryMonth(e.day)) R.string.salary_by_day else R.string.salary_by_you), m == e.salaryMonth) {
                        close { ask = null; scope.launch { db.dao().setSalaryFor(e.id, m.toString()) } }
                    }
                }
            }
        }
        Ask.EDIT -> CashSheet(data, texts, db, scope, main.entry) { ask = null }
        Ask.OWN -> produceState<List<EntryRow>?>(null, e.id) { value = db.ownMatches(e.id) }.value?.let { matches ->
            OwnSheet(e, matches, texts, today, onClose = { if (ask == Ask.OWN) ask = null }) { ask = null; join(it) }
        }
        null -> {}
    }
}

/** What only you know the reason of: an SMS, or cash you gave or got. */
private val PERSONAL = setOf(EntryKind.SEND_MONEY, EntryKind.TRANSFER, EntryKind.RECEIVED, EntryKind.ADD_MONEY, EntryKind.CASH_IN, EntryKind.CASH_SPEND, EntryKind.CASH_GOT)

/** Whose loan it is (R37): someone you've named before, or a new name. */
@Composable
internal fun WhoSheet(db: AppDb, name: String, onClose: () -> Unit, onPick: (String) -> Unit) = Sheet(onClose) { answer ->
    val people = produceState<List<PersonRow>?>(null) { value = db.dao().people() }.value ?: return@Sheet
    SheetTitle(stringResource(R.string.loan_who))
    if (people.isNotEmpty()) FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        people.forEach { p -> Chip(p.name, false) { answer { onPick(p.name) } } }
    }
    NameForm(name, typing = people.isEmpty()) { typed -> answer { onPick(typed) } }
}

/** "Which one is it?" (R24, flow E2): what can be the other side of your own transfer, or none of them. */
@Composable
private fun OwnSheet(e: EntryLine, matches: List<EntryRow>, texts: EntryTexts, today: LocalDate, onClose: () -> Unit, onPick: (EntryRow?) -> Unit) = Sheet(onClose) { answer ->
    val out = e.direction == Direction.OUT
    SheetTitle(stringResource(if (out) R.string.own_where else R.string.own_from))
    Text(stringResource(R.string.own_which_body), Modifier.padding(top = 4.dp, bottom = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    Rows(matches.map<EntryRow, @Composable () -> Unit> { m ->
        {
            val charge = abs(e.amountMinor - m.amountMinor)
            val at = texts.at(m.occurredAt, today)
            Line(
                texts.account(m.accountId), if (charge == 0L) at else stringResource(R.string.own_charge, at, Money(charge, m.currency).exact(lang)),
                onTap = { answer { onPick(m) } },
            ) { MoneyText(Money(m.amountMinor, m.currency), exact = m.amountMinor % 100 != 0L, secret = Secret.SALARY.takeIf { m.maybeSalary }) }
        }
    })
    QuietButton(stringResource(R.string.own_none), Modifier.fillMaxWidth().padding(top = 8.dp)) { answer { onPick(null) } }
}

/** "What was it for?" (R68): what you bought that the money can be back for, or only which category. */
@Composable
private fun RefundSheet(e: EntryLine, bought: List<EntryLine>, data: EntriesData, texts: EntryTexts, today: LocalDate, onClose: () -> Unit, onPick: (Long?) -> Unit) = Sheet(onClose) { answer ->
    SheetTitle(stringResource(R.string.refund_for))
    Text(stringResource(R.string.refund_body, Money(e.amountMinor, e.currency).text(lang)), Modifier.padding(top = 4.dp, bottom = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    if (bought.isNotEmpty()) Rows(bought.map<EntryLine, @Composable () -> Unit> { b ->
        { Line(texts.title(b), listOfNotNull(b.categoryId?.let(texts::category), texts.day(b.day, today)).joinToString(", "), onTap = { answer { onPick(b.categoryId) } }) { MoneyText(Money(b.amountMinor, b.currency)) } }
    })
    Text(stringResource(if (bought.isEmpty()) R.string.pick_category else R.string.refund_other), Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() }, fontWeight = FontWeight.Medium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { data.byUse().filter { it.builtInKey != "saved" }.forEach { c -> Chip(texts.category(c), false) { answer { onPick(c.id) } } } }
}

/** A phone or account number, which a name reads better than. A shop or the bank's own words have one already. */
private val NUMBER = Regex("""^01\d{9}$|A/C.*\d{3,}""")

/** Whether the page asks "Between my own accounts" (R24). Cash you take out already goes to your own wallet, and what you add or count is in it. */
private fun canSwitch(e: EntryLine) = e.hiddenAt == null && !e.type.fromCount &&
    e.type !in setOf(EntryKind.CASH_OUT, EntryKind.ATM_WITHDRAWAL, EntryKind.CASH_SPEND, EntryKind.CASH_GOT)

/** `.banner` */
@Composable
private fun HiddenBanner(onShow: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colours.card).heightIn(min = 64.dp).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Glyph(R.drawable.ic_hide, null, Modifier.size(20.dp))
    FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.padding(end = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(stringResource(R.string.hidden), fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.entry_hidden), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
        }
        Button(onShow, Modifier.heightIn(min = 32.dp), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
            Text(stringResource(R.string.show_again), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** `.card.list` in a `.group`: rows with a line between them. */
@Composable
internal fun Rows(rows: List<@Composable () -> Unit>) = GroupCard(padding = PaddingValues(vertical = 4.dp)) {
    rows.forEachIndexed { i, row ->
        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colours.rule)
        row()
    }
}

/** A part you can set, with what it is now, or Add. */
@Composable
private fun TapRow(@StringRes label: Int, value: String?, dot: String? = null, onTap: () -> Unit) = TapRow(onTap, { Text(stringResource(label)) }) {
    if (dot != null) Dot(colours.category(dot))
    Text(value ?: stringResource(R.string.add), color = if (value == null) colours.ink3 else colours.ink2, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun TapRow(label: String, small: String, value: String, onTap: () -> Unit) = TapRow(onTap, {
    Text(label)
    Text(small, Modifier.padding(top = 2.dp), colours.ink3, style = MaterialTheme.typography.bodySmall)
}) { Text(value, color = colours.ink2, style = MaterialTheme.typography.bodyMedium) }

/** `.r`. A long value drops under its label. */
@Composable
private fun TapRow(onTap: () -> Unit, label: @Composable ColumnScope.() -> Unit, value: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.padding(end = 8.dp), content = label)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { value() }
    }
    Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
}

/** "Between my own accounts" (R24). [alone] says no other half is known, whose SMS may have come hours apart. */
@Composable
private fun OwnSwitch(on: Boolean, alone: Boolean, onChange: (Boolean) -> Unit) =
    SwitchRow(stringResource(R.string.between_own), if (on) stringResource(if (alone) R.string.between_own_alone else R.string.between_own_small) else null, on, onChange = onChange)

/** The whole row is the switch. */
@Composable
internal fun SwitchRow(text: String, small: String?, on: Boolean, side: Dp = 16.dp, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(horizontal = side, vertical = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(text)
        if (small != null) Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
    }
    Switch(
        on, null,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colours.onAcc, checkedTrackColor = colours.acc,
            uncheckedThumbColor = colours.ink3, uncheckedTrackColor = colours.raised, uncheckedBorderColor = colours.ink3,
        ),
    )
}

private class Reply(@param:StringRes val text: Int, val small: String, val opens: Boolean = false, val act: () -> Unit)

/** `.ask`: money to or from someone is in no total until you say what it was (08). */
@Composable
private fun WhatWasThis(replies: List<Reply>) = GroupCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
    Text(stringResource(R.string.what_was_this), Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() }, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    replies.forEachIndexed { i, r ->
        if (i > 0) HorizontalDivider(color = colours.rule)
        Answer(stringResource(r.text), r.small, on = null, opens = r.opens, onTap = r.act)
    }
}

/** Hide or Delete, quiet at the very end, with what it does and why it's not the other one (R20). */
@Composable
private fun Foot(@DrawableRes icon: Int, @StringRes text: Int, why: String, onTap: () -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    TextButton(onTap, Modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp)) {
        Glyph(icon, null, Modifier.padding(end = 8.dp).size(20.dp), colours.ink3)
        Text(stringResource(text), color = colours.ink3)
    }
    Text(why, color = colours.ink3, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
}

/** The categories you can pick, the ones you use most first. */
internal fun EntriesData.byUse() = lines.groupingBy { it.categoryId }.eachCount().let { used -> offered.sortedByDescending { used[it.id] ?: 0 } }
