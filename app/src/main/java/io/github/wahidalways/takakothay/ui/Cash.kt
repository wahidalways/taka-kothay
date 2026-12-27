package io.github.wahidalways.takakothay.ui

import androidx.annotation.StringRes
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.CashHeld
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.EntryRow
import io.github.wahidalways.takakothay.data.GoalPutRow
import io.github.wahidalways.takakothay.data.MadeEntry
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.ToCount
import io.github.wahidalways.takakothay.data.addCash
import io.github.wahidalways.takakothay.data.addToLoan
import io.github.wahidalways.takakothay.data.cashHeld
import io.github.wahidalways.takakothay.data.countCash
import io.github.wahidalways.takakothay.data.edit
import io.github.wahidalways.takakothay.data.setDeleted
import io.github.wahidalways.takakothay.data.setSalaries
import io.github.wahidalways.takakothay.data.toCount
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Adding cash (design/mockups/add-note) and counting it (05-add-cash: over, count, cat). Another currency joins in
// M3.5 and Event tag in M3.7.

/** Count your cash (R22). */
@Serializable
data object CountPlace : NavKey

/** What a new entry begins with: its name and its category. */
class Begin(val name: String, val category: Long)

/** Add over a page, with the sheet it opens, which begins with [begin]. [small] while the page is scrolled. */
@Composable
fun BoxScope.PlusAdd(data: EntriesData, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav, open: MutableState<Boolean> = rememberSaveable { mutableStateOf(false) }, button: Boolean = true, small: Boolean = false, begin: Begin? = null) {
    var adding by open
    if (button) AddButton(nav, Modifier.align(Alignment.BottomEnd), spot = Spot.ADD, small = small) { adding = true }
    // Still open while you count, so it's there on the way back. Once this page is: a window opening halfway a back swipe ends the swipe
    if (adding && LocalNavAnimatedContentScope.current.transition.currentState == EnterExitState.Visible) CashSheet(data, rememberTexts(data, senders), db, scope, onCount = { nav.open(CountPlace) }, category = begin?.category, called = begin?.name.orEmpty(), nav = nav) { adding = false }
}

/** What cash that came in was. */
private enum class Came(@StringRes val title: Int, @StringRes val small: Int) { EARNED(R.string.income, R.string.came_earned), PAY(R.string.my_salary, R.string.came_pay), BACK(R.string.came_back, R.string.came_back_small), THEIRS(R.string.others_money, R.string.came_theirs) }

/** `.sheet.add` (R23): cash you spent or got, or with [old] one you added before. A new one can begin with a [category], [called] something, as [cameIn], or as your [pay]. With [nav] the page says it's saved, with Undo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CashSheet(data: EntriesData, texts: EntryTexts, db: AppDb, scope: CoroutineScope, old: EntryRow? = null, onCount: (() -> Unit)? = null, category: Long? = null, called: String = "", cameIn: Boolean = false, pay: Boolean = false, nav: Nav? = null, onClose: () -> Unit) {
    val today = Instant.now().dhakaDate()
    val tiles = remember(data.categories) { data.byUse() }
    // Kept out here: a sheet is a window of its own, which forgets when Count your cash opens over this page
    val lent = remember(data.debts) { data.owed.filter { it.side == LoanSide.LENT && it.who != null } }
    // Someone who owes you gave it: most likely that
    var back by rememberSaveable { mutableStateOf(true) }
    var got by rememberSaveable { mutableStateOf(cameIn || pay || old?.type == EntryKind.CASH_GOT) }
    // One you added before says this on its own page
    var came by rememberSaveable { mutableStateOf(if (pay) Came.PAY else Came.EARNED) }
    var minor by rememberSaveable { mutableStateOf(old?.amountMinor ?: 0L) }
    var first by rememberSaveable { mutableStateOf(true) }
    var name by rememberSaveable { mutableStateOf(old?.name ?: called) }
    var category by rememberSaveable { mutableStateOf(old?.categoryId ?: category) }
    // Empty is the moment of Save, so a count made from here comes before it
    var day by rememberSaveable { mutableStateOf<LocalDate?>(old?.let { Instant.ofEpochMilli(it.occurredAt).dhakaDate() }) }
    var dates by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var over by rememberSaveable { mutableStateOf(false) }
    var late by rememberSaveable { mutableStateOf(false) }
    var missing by rememberSaveable { mutableStateOf(false) }
    var which by rememberSaveable { mutableStateOf(false) }
    var asksGoal by rememberSaveable { mutableStateOf(false) }
    // Empty until you said which goal it's for, 0 for none
    var goal by rememberSaveable { mutableStateOf<Long?>(null) }
    val forGoals = if (old == null && !got) remember(data, category, name) { data.goalsFor(category, name) } else emptyList()
    var saved by rememberSaveable { mutableStateOf(false) }
    // Null while you never counted: then nothing here speaks of a wallet. Not once it's saved: the figures would change under the sheet as it slides away
    val cash = produceState<CashHeld?>(null, data) { if (!saved) value = db.cashHeld().takeIf { it.started } }.value

    val debt = if (got && old == null && (came == Came.EARNED || came == Came.BACK)) lent.firstOrNull { it.who.equals(name.trim(), ignoreCase = true) } else null

    fun at(now: Instant): Long {
        val from = old?.let { Instant.ofEpochMilli(it.occurredAt) } ?: now
        return (day?.let { from.on(it) } ?: from).toEpochMilli()
    }
    val said = data.savedText(got, minor, category, day ?: today, today)
    val plain = stringResource(R.string.saved_done)
    fun save(onYou: Long? = null, on: Long? = null, fromSaved: Boolean = false) {
        if (saved) return
        saved = true
        val now = Instant.now()
        val made = MadeEntry(if (got) CountAs.IN else CountAs.SPENT, minor, name, category, null, on ?: at(now))
        val loan = debt?.id.takeIf { back }
        var id = 0L
        val into = goal?.takeIf { g -> forGoals.any { it.row.id == g } }
        // Its entry deleted, by Undo too, the goal has it no more
        suspend fun add() = if (got && came == Came.PAY) db.addCash(made.copy(name = ""), now.toEpochMilli()).also { db.setSalaries(setOf(it)) }
        else if (got && came != Came.EARNED) db.addToLoan(debt?.id, if (came == Came.BACK) LoanSide.LENT else LoanSide.HELD, name.trim().ifEmpty { null }, made.copy(name = ""), now.toEpochMilli(), cash = true)
        else db.addCash(made, now.toEpochMilli(), onYou, loan, fromSaved).also { if (into != null) db.dao().insertPut(GoalPutRow(goalId = into, amountMinor = minor, at = now.toEpochMilli(), entryId = it)) }
        if (old != null) scope.launch { db.edit(old.id, made) }
        else if (nav == null) scope.launch { add() }
        else nav.undoable(if (fromSaved) plain else said, { id = add() }) { db.setDeleted(id, System.currentTimeMillis()) }
    }

    fun trySave(asked: Boolean = false, told: Boolean = false) {
        missing = minor == 0L
        if (!missing && goal == null && forGoals.isNotEmpty()) { asksGoal = true; return }
        // More than the month has, and your savings could pay it all
        if (!missing && !told && !asked && old == null && !got && data.savingsCould(minor, category, day ?: today, today)) { which = true; return }
        // Gone before the last count, it's in what that count found missing, and would be spent twice
        if (!missing && !asked && old == null && !got && day == null && cash != null && data.mayBeLate(cash, minor, category, today)) { late = true; return }
        // Not for a day before the last count, which doesn't move the wallet, nor each time once it's below zero
        val short = old == null && !got && cash != null && cash.minor >= 0 && minor > cash.minor && at(Instant.now()) > cash.countedAt
        if (short) over = true else if (!missing) save()
    }

    val amount = remember { FocusRequester() }
    Sheet(onClose, held = minor != (old?.amountMinor ?: 0L) || name != (old?.name ?: called), leave = saved, window = dates || late || which || asksGoal, foot = {
        if (missing) Missing()
        // The keyboard and the pad take turns, and Save is there with both
        if (WindowInsets.isImeVisible) MainButton(
            if (minor == 0L) stringResource(R.string.save) else stringResource(R.string.save_amount, Money(minor).exact(lang)),
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        ) { trySave() }
        else NumberPad({ minor = typeOn(minor, it, first); first = false; missing = false }, { minor = typeOn(minor, null); first = false }, ready = minor > 0) { trySave() }
    }, head = { answer ->
        CashTop(minor, got, cash, data.own, day.takeIf { it != today }, amount, { got = it }, { dates = true }, onCount?.let { { answer(it) } }) { answer(onClose) }
    }) {
        if (got && old == null) {
            Text(stringResource(R.string.came_ask), Modifier.padding(start = 4.dp, top = 16.dp).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            FlowRow(Modifier.padding(start = 4.dp), Arrangement.spacedBy(8.dp)) {
                Came.entries.forEach { c -> Chip(stringResource(c.title), c == came) { came = c; name = lent.singleOrNull()?.who?.takeIf { c == Came.BACK }.orEmpty() } }
            }
        }
        // As tall as its tallest answer, so choosing another moves nothing
        var tall by remember { mutableIntStateOf(0) }
        Column(Modifier.heightIn(min = with(LocalDensity.current) { tall.toDp() }.coerceAtLeast(if (got && old == null) 200.dp else 0.dp)).onSizeChanged { if (got && old == null) tall = maxOf(tall, it.height) else tall = 0 }) {
            val named = !got || came != Came.PAY
            if (got && named) {
                Text(stringResource(if (came == Came.THEIRS) R.string.their_money else R.string.who_gave), Modifier.padding(start = 4.dp, top = 16.dp).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                // Who gave you cash before, the latest first
                val before = remember(data) { (lent.mapNotNull { it.who } to data.lines.filter { it.type == EntryKind.CASH_GOT && it.hiddenAt == null }.mapNotNull { it.who }) }.let { (owe, gave) -> (if (came == Came.BACK) owe else if (came == Came.THEIRS) data.theirs.mapNotNull { it.who } else owe + gave).distinct().take(3) }
                FlowRow(Modifier.padding(start = 4.dp), Arrangement.spacedBy(8.dp)) { before.forEach { Giver(it, it == name) { name = if (it == name) "" else it } } }
            } else if (!got) Kinds(tiles, category, texts, { category = it }) { choosing = true }
            val line = colours.ink3.copy(alpha = 0.45f)
            if (named) Row(
                Modifier.padding(horizontal = 4.dp).fillMaxWidth().heightIn(min = 48.dp).drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) },
                verticalAlignment = Alignment.CenterVertically,
            ) { Typing(name, stringResource(if (got) R.string.name_type else R.string.cash_what), { name = it }) }
            if (debt != null && came == Came.EARNED) SwitchRow(stringResource(R.string.loan_back), stringResource(R.string.they_owe_you, debt.who.orEmpty(), debt.money.text(lang)), back) { back = it }
            else if (got) Text(stringResource(if (old != null) R.string.got_help else came.small), Modifier.padding(horizontal = 4.dp, vertical = 12.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (choosing) CategorySheet(data, texts, db, category, onClose = { choosing = false }) { choosing = false; category = it }
    if (dates) DayDialog(day ?: today, today, { dates = false }) { day = it.takeIf { d -> old != null || d != today } }
    if (over && cash != null) OverSheet(cash.minor, minor, data.own, leave = saved, onClose = { over = false }) { save(it) }
    if (asksGoal) GoalSheet(forGoals, minor, { asksGoal = false }) { goal = it; asksGoal = false; trySave() }
    if (which) WhichMoney({ which = false }) { which = false; if (it) save(fromSaved = true) else trySave(told = true) }
    if (late && cash != null) LateAsk(cash, { late = false }, { late = false; trySave(asked = true) }) { late = false; save(on = cash.countedAt) }
}

/** "Saved. About Tk 216 a day left": what Home will say after this spend, unless it's hidden, or doesn't come out of your own spending. */
@Composable
private fun EntriesData.savedText(got: Boolean, minor: Long, category: Long?, day: LocalDate, today: LocalDate): String {
    val secrets = LocalSecrets.current
    val after = remember(this, got, minor, category, day) { if (got || plan == null || homeOf(category) in plan.parts || category in categories.toCore().savings || months.of(day) != months.of(today)) null else monthAnswer(today)?.after(Money(minor)) }
    val hidden = Secret.ALL in secrets || Secret.SALARY in secrets && monthMoney(months.of(today), today).tellsIncome(plan)
    return when {
        after == null || hidden || after.days == 0L -> stringResource(R.string.saved_done)
        after.free.minor < 0 -> stringResource(R.string.saved_over, Money(-after.free.minor).text(lang))
        else -> stringResource(R.string.saved_day, after.aDay.text(lang))
    }
}

/** The note's face: spent or got, the amount as its big figure, and under it your cash and the day, empty for today. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CashTop(minor: Long, got: Boolean, cash: CashHeld?, own: Boolean, day: LocalDate?, amount: FocusRequester, onGot: (Boolean) -> Unit, onDay: () -> Unit, onCount: (() -> Unit)?, onClose: () -> Unit) = NoteTop(0) {
    val typing = WindowInsets.isImeVisible
    // One cursor at a time: the amount has it while the pad is up. Android 8 gives a new sheet's to the text by itself
    LaunchedEffect(typing) { if (!typing) amount.requestFocus() }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).selectableGroup()) {
            Side(stringResource(R.string.spent), !got) { onGot(false) }
            Side(stringResource(R.string.got), got) { onGot(true) }
        }
        IconButton(onClose) { Glyph(R.drawable.ic_close, stringResource(R.string.close_it), Modifier.size(22.dp), Band.ink) }
    }
    // While you type what it was for, a tap here brings the pad back
    Row(
        Modifier.fillMaxWidth().then(if (typing) Modifier.clickable { amount.requestFocus() } else Modifier).focusRequester(amount).focusable().padding(horizontal = 24.dp).heightIn(min = 88.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypedOnNote(minor, cursor = !typing)
    }
    FlowRow(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, bottom = 6.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (cash == null) {}
            else if (got) Text(stringResource(if (own) R.string.own_into_wallet else R.string.into_wallet), color = Band.ink2, fontSize = 15.sp)
            else {
                VeilText(Secret.BALANCE, Modifier.weight(1f, fill = false), Band.ink2, LocalTextStyle.current.copy(fontSize = 15.sp)) { stringResource(if (own) R.string.own_from_wallet else R.string.from_wallet, it.of(Money(cash.minor.coerceAtLeast(0)).exact(lang))) }
                if (onCount != null) NoteLink(stringResource(if (own) R.string.change else R.string.count_it), under = true, onClick = onCount)
            }
        }
        NoteLink(day?.shortText(lang) ?: stringResource(R.string.today), R.drawable.ic_down, onClick = onDay)
    }
}

/** The amount as you type it, as big as a note's own. */
@Composable
internal fun RowScope.TypedOnNote(minor: Long, cursor: Boolean = true) {
    MoneyFigure(Money(minor), Modifier.weight(1f, fill = false), typed = true, colour = if (minor == 0L) Band.ink.copy(alpha = 0.45f) else Band.ink, unit = Band.ink2, size = 76.sp)
    if (cursor) Box(Modifier.padding(start = 4.dp).size(2.dp, 54.dp).background(Band.ink))
}

/** Spent or got, the chosen one underlined. */
@Composable
internal fun Side(text: String, on: Boolean, onTap: () -> Unit) = Box(
    Modifier.clip(RoundedCornerShape(8.dp)).selectable(on, role = Role.Tab, onClick = onTap).heightIn(min = 48.dp).padding(horizontal = 8.dp), Alignment.Center,
) {
    val line = if (on) Band.ink else Color.Transparent
    Text(
        text, Modifier.drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx()) }.padding(vertical = 5.dp), if (on) Band.ink else Band.ink2,
        fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium,
    )
}

/** What it was for, a tap each: the seven you use most, with [chosen] always among them, and the rest under More. */
@Composable
private fun Kinds(all: List<CategoryRow>, chosen: Long?, texts: EntryTexts, onChoose: (Long?) -> Unit, onMore: () -> Unit) {
    val shown = remember(all, chosen) { all.take(7).let { top -> if (chosen == null || top.any { it.id == chosen }) top else top.dropLast(1) + all.filter { it.id == chosen } } }
    Box(Modifier.padding(top = 12.dp)) { KindTiles(shown + null, chosen, texts, { onChoose(if (it == chosen) null else it) }, onMore) }
}

/** Someone who gave you cash before. */
@Composable
internal fun Giver(name: String, on: Boolean, onTap: () -> Unit) {
    val taps = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.toggleable(on, taps, null, role = Role.Checkbox) { onTap() }.heightIn(min = 52.dp), Alignment.Center) {
        Text(
            name, Modifier.clip(shape).then(if (on) Modifier.background(colours.acc) else Modifier.border(1.dp, colours.rule2, shape)).indication(taps, LocalIndication.current).padding(horizontal = 16.dp, vertical = 9.dp), if (on) colours.onAcc else colours.ink,
            fontWeight = if (on) FontWeight.Medium else null, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Whether cash you write now most likely went before the last count, this month's: it's more than you have, or for a part of the plan that count could have hit (R22, owner 25 Dec). */
internal fun EntriesData.mayBeLate(cash: CashHeld, minor: Long, category: Long?, today: LocalDate): Boolean =
    cash.unwritten > 0 && months.of(Instant.ofEpochMilli(cash.countedAt).dhakaDate()) == months.of(today) && (minor > cash.minor || cashParts(today, minor).any { it.first == category })

/** Whether a buy is more than this month still has for it, its part of the plan too, or than you have to spend, and your savings hold it all (owner, 26 Dec). */
internal fun EntriesData.savingsCould(minor: Long, category: Long?, day: LocalDate, today: LocalDate): Boolean {
    if (saved == null || minor > saved || months.of(day) != months.of(today) || category in categories.toCore().savings) return false
    val part = homeOf(category)
    val plan = monthAnswer(today)?.let { a -> a.free.minor.coerceAtLeast(0) + (parts(months.of(today), today).firstOrNull { it.category == part }?.kept ?: 0) }
    val has = listOfNotNull(plan, checks.cashMinor.coerceAtLeast(0).takeIf { checks.countedAt > 0 }).minOrNull() ?: return false
    return minor > has
}

/** Your savings, or the month's own money: which one a big buy comes out of. */
@Composable
private fun WhichMoney(onClose: () -> Unit, onSave: (savings: Boolean) -> Unit) {
    var savings by rememberSaveable { mutableStateOf(true) }
    Sheet(onClose) { answer ->
        SheetTitle(stringResource(R.string.which_money))
        Text(stringResource(R.string.which_money_body), Modifier.padding(top = 4.dp, bottom = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        Column(Modifier.selectableGroup()) {
            Answer(stringResource(R.string.which_saved), stringResource(R.string.which_saved_small), savings) { savings = true }
            HorizontalDivider(color = colours.rule)
            Answer(stringResource(R.string.which_spend), stringResource(R.string.which_spend_small), !savings) { savings = false }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(top = 12.dp)) { answer { onSave(savings) } }
    }
}

/** "Was it before you counted?" Yes takes it out of what the count found missing. */
@Composable
internal fun LateAsk(cash: CashHeld, onClose: () -> Unit, onNo: () -> Unit, onYes: () -> Unit) = Question(
    stringResource(R.string.before_count_ask), onNo, stringResource(R.string.before_count_body, Instant.ofEpochMilli(cash.countedAt).dhakaDate().shortText(lang), Money(cash.unwritten).text(lang)),
    R.string.before_count_yes, R.string.before_count_no, onClose, onYes,
)

/** "More than your cash" (flow B3). A sheet where a dialog is drawn: the pad must be on it, as one under a dialog takes no taps. */
@Composable
internal fun OverSheet(has: Long, minor: Long, own: Boolean, leave: Boolean, onClose: () -> Unit, onSave: (onYou: Long?) -> Unit) {
    var onYou by rememberSaveable { mutableStateOf<Long?>(null) }
    var missing by rememberSaveable { mutableStateOf(false) }
    Sheet(onClose, held = onYou != null, leave = leave, foot = {
        if (missing) Missing()
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp, Alignment.End)) {
            QuietButton(stringResource(R.string.save_anyway)) { onSave(null) }
            TonalButton(stringResource(R.string.update_and_save)) { if (onYou == null) missing = true else onSave(onYou) }
        }
        NumberPad({ onYou = typeOn(onYou ?: 0L, it); missing = false }, { onYou = typeOn(onYou ?: 0L, null).takeIf { it > 0 } })
    }) {
        Text(stringResource(if (own) R.string.own_over_title else R.string.over_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        VeilText(Secret.BALANCE, Modifier.padding(top = 4.dp), colours.ink2, MaterialTheme.typography.bodyMedium) { stringResource(if (own) R.string.own_over_body else R.string.over_body, it.of(Money(has.coerceAtLeast(0)).exact(lang)), Money(minor).exact(lang)) }
        Field(if (own) R.string.own_over_now else R.string.over_now) {
            AmountWell(onYou, Modifier.border(2.dp, colours.accText, RoundedCornerShape(12.dp)).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite })
        }
        onYou?.let { now ->
            VeilText(Secret.BALANCE, Modifier.padding(top = 12.dp), colours.ink2, MaterialTheme.typography.bodyMedium) {
                stringResource(if (own) R.string.own_over_effect else R.string.over_effect, it.of(Money(now).exact(lang)), it.of(Money(now - (has - minor)).exact(lang)))
            }
        }
    }
}

@Composable
internal fun Missing() =
    Text(stringResource(R.string.amount_missing), Modifier.padding(horizontal = 24.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)

/** What came and went since the last count, what should be on you, and what is (R22). */
@Composable
fun CountScreen(data: EntriesData, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) = Column(Modifier.fillMaxSize()) {
    TopBar(stringResource(if (data.own) R.string.own_count_title else R.string.count_title), nav.back)
    var saved by remember { mutableStateOf(false) }
    // Read together, so the lines always add up; not once it's saved, while the page fades
    val (to, lines) = produceState<Pair<ToCount, List<EntryLine>>?>(null, data) { if (!saved) value = db.toCount(System.currentTimeMillis()) to data.lines }.value ?: return@Column
    val texts = rememberTexts(data, senders)
    var counted by rememberSaveable { mutableStateOf<Long?>(null) }
    var pad by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var missing by rememberSaveable { mutableStateOf(false) }
    // What of the difference went to the plan's parts, and the one whose amount you're typing
    var given by rememberSaveable { mutableStateOf(emptyMap<Long, Long>()) }
    var typing by rememberSaveable { mutableStateOf<Long?>(null) }
    val gone = counted?.let { to.expectedMinor - it } ?: 0
    val today = Instant.now().dhakaDate()
    val scroll = rememberScrollState()
    // What saving does with the difference is seen before it's saved, however long the page
    LaunchedEffect(counted, scroll.maxValue) { if (counted != null) scroll.animateScrollTo(scroll.maxValue) }

    Column(Modifier.weight(1f).verticalScroll(scroll).padding(start = 12.dp, end = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        VeilText(Secret.BALANCE.takeIf { to.corrects != null }, Modifier.padding(horizontal = 8.dp), colours.ink2, LocalTextStyle.current.copy(lineHeight = 24.sp)) { veil ->
            // Or what should be on you wouldn't be what the add sheet just said
            to.corrects?.let { stringResource(R.string.count_again, veil.of(Money(it.countedMinor).exact(lang))) } ?: stringResource(if (data.own) R.string.own_count_intro else R.string.count_intro)
        }
        Panel { Ledger(to, lines, data.accounts.firstOrNull { it.kind == "cash" }?.id ?: -1, texts) }
        Column(Modifier.clip(RoundedCornerShape(16.dp)), Arrangement.spacedBy(4.dp)) {
            GroupCard(padding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                Field(if (data.own) R.string.own_count_now else R.string.count_now) { AmountWell(counted) { pad = true } }
            }
            val guard = guard(Secret.BALANCE)
            val parts = remember(data, gone) { data.cashParts(today, gone) }
            if (parts.isNotEmpty()) GroupCard {
                // With what you typed it tells what should be there
                VeilText(Secret.BALANCE, Modifier.padding(bottom = 4.dp).semantics { heading() }, style = LocalTextStyle.current.copy(fontWeight = FontWeight.Medium)) { stringResource(R.string.gone_ask, if (it.gone) stringResource(R.string.some_money) else it.of(Money(gone).text(lang))) }
                parts.forEach { (id, kept) ->
                    val on = given[id]
                    val room = gone - (given - id).values.sum()
                    SwitchRow(texts.category(id), stringResource(R.string.kept_in_plan, Money(kept).text(lang)), on != null, side = 0.dp) { if (!it) given -= id else if (room > 0) guard { given += id to minOf(kept, room) } }
                    if (on != null) AmountWell(on, Modifier.padding(bottom = 8.dp)) { typing = id }
                }
            }
            // All of it told, there's nothing more to say
            if (counted != null && (given.isEmpty() || gone > given.values.sum())) GroupCard(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) { Gap(gone - given.values.sum()) }
        }
    }
    Column(Modifier.navigationBarsPadding().padding(12.dp), Arrangement.spacedBy(8.dp)) {
        if (missing) Missing()
        MainButton(stringResource(R.string.save_count), Modifier.fillMaxWidth()) {
            val now = counted
            // Never by itself: an untouched 0 would make the whole wallet spending
            if (now == null) { missing = true; pad = true } else if (!saved) {
                saved = true
                scope.launch { db.countCash(now, System.currentTimeMillis(), to.corrects?.id, given) }
                nav.gone(CountPlace)
            }
        }
        QuietButton(stringResource(R.string.add_remembered), Modifier.fillMaxWidth()) { adding = true }
    }
    if (pad) PadSheet(counted, { counted = it; given = emptyMap(); missing = false }) { pad = false }
    typing?.let { id ->
        // No more than went missing, and emptied it's off again
        PadSheet(given[id], { given = given + (id to (it ?: 0).coerceAtMost(gone - (given - id).values.sum())) }) { typing = null; given = given.filterValues { it > 0 } }
    }
    if (adding) CashSheet(data, texts, db, scope) { adding = false }
}

/** What saving the count does with the difference: [minor] went missing, or below 0 is more than there should be. */
@Composable
private fun Gap(minor: Long) {
    if (minor == 0L) return Text(stringResource(R.string.count_same), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
    MoneyText(Money(abs(minor)), exact = minor % 100 != 0L, style = Reading.copy(fontSize = 32.sp, lineHeight = 36.sp, lineHeightStyle = Tight), secret = Secret.BALANCE)
    val name = stringResource(if (minor > 0) R.string.cash_not_itemised else R.string.cash_elsewhere)
    val text = stringResource(if (minor > 0) R.string.count_less else R.string.count_more, name)
    val ink = colours.ink
    androidx.compose.material3.Text(
        buildAnnotatedString {
            append(text)
            text.indexOf(name).let { addStyle(SpanStyle(ink, fontWeight = FontWeight.Medium), it, it + name.length) }
        },
        Modifier.padding(top = 2.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium.copy(lineHeightStyle = Tight),
    )
}

/** `.sum`: what moved cash since the last count, and what should be on you under it. */
@Composable
private fun Ledger(to: ToCount, lines: List<EntryLine>, wallet: Long, texts: EntryTexts) {
    val since = lines.filter { it.hiddenAt == null && !it.type.fromCount && it.occurredAt > (to.before?.countedAt ?: 0) }
    val moved = since.filter { it.otherAccountId == wallet }.sortedBy { it.occurredAt }
    val (spent, got) = since.filter { it.accountId == wallet }.partition { it.direction == Direction.OUT }
    fun into(e: EntryLine) = if (e.direction == Direction.OUT) e.amountMinor else -e.amountMinor
    @Composable
    fun names(of: List<EntryLine>): String {
        val n = of.size.toLong().lakh(lang)
        val who = of.mapNotNull { it.who }.distinct().take(3)
        return if (who.isEmpty()) pluralStringResource(R.plurals.entries, of.size, n) else stringResource(R.string.n_names, n, who.joinToString(", "))
    }
    // Nobody counted at the wallet's start, its 0 and 0 row
    to.before?.takeIf { it.countedMinor != 0L || it.expectedMinor != 0L }?.let {
        LedgerRow(stringResource(R.string.last_count), Instant.ofEpochMilli(it.countedAt).dhakaDate().shortText(lang), it.countedMinor, secret = Secret.BALANCE)
    }
    moved.forEach { LedgerRow("${texts.title(it)}, ${texts.accountShort(it.accountId)}", it.day.shortText(lang), into(it), signed = true, secret = texts.secret(it)) }
    if (got.isNotEmpty()) LedgerRow(stringResource(R.string.kind_cash_got), names(got), got.sumOf { it.amountMinor }, signed = true, secret = Secret.SALARY.takeIf { got.any { it.maybeSalary } })
    if (spent.isNotEmpty()) LedgerRow(stringResource(R.string.cash_spends), names(spent), -spent.sumOf { it.amountMinor }, signed = true)
    LedgerRow(stringResource(R.string.should_be), null, to.expectedMinor, total = true, secret = Secret.BALANCE)
}

/** A long label pushes its amount to the next line at large text. The [total] stands under a line, on two. */
@Composable
private fun LedgerRow(label: String, small: String?, minor: Long, signed: Boolean = false, total: Boolean = false, secret: Secret? = null) = if (gone(secret)) Unit else FlowRow(
    Modifier.fillMaxWidth().padding(vertical = 3.dp).semantics(mergeDescendants = true) {}, Arrangement.SpaceBetween, itemVerticalAlignment = if (total) Alignment.CenterVertically else Alignment.Top,
) {
    val style = MaterialTheme.typography.bodyMedium.copy(lineHeightStyle = Tight)
    Column(Modifier.padding(end = 8.dp)) {
        Text(label, color = if (total) colours.ink else colours.ink2, style = style, fontWeight = if (total) FontWeight.Medium else null)
        if (small != null) Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall.copy(lineHeightStyle = Tight))
    }
    val line = colours.ink3
    MoneyText(
        Money(minor),
        if (!total) Modifier else Modifier.drawBehind {
            val w = 1.dp.toPx()
            for (y in listOf(w / 2, size.height - 2.5f * w, size.height - w / 2)) drawLine(line, Offset(0f, y), Offset(size.width, y), w)
        }.padding(vertical = 7.dp),
        exact = minor % 100 != 0L, plus = signed && minor > 0, style = style.copy(fontWeight = FontWeight.Medium), color = colours.ink, secret = secret,
    )
}
