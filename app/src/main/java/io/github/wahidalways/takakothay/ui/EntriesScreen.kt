package io.github.wahidalways.takakothay.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Daily
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.LikelyBill
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.Months
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.likelyBills
import io.github.wahidalways.takakothay.core.locksAway
import io.github.wahidalways.takakothay.core.sameName
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.CardRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.Checks
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.EntryRow
import io.github.wahidalways.takakothay.data.EventRow
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.SmsRow
import io.github.wahidalways.takakothay.data.categorise
import io.github.wahidalways.takakothay.data.paying
import io.github.wahidalways.takakothay.data.setHidden
import io.github.wahidalways.takakothay.data.tag
import io.github.wahidalways.takakothay.data.uncategorise
import io.github.wahidalways.takakothay.sms.Sender
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// The Entries tab (design/mockups/entries-note, owner 25 Dec): the note's top with what the month took a day, one row an
// entry, or the month as a calendar. What needs a look is a page of its own, LookScreen. Download and Hide balances join in M2, Event tag in M3, Help add
// this in M4.

/** Everything the tab shows, read together so the parts always agree. */
data class EntriesData(val lines: List<EntryLine>, val accounts: List<AccountRow>, val categories: List<CategoryRow>, val unread: List<SmsRow>, val checks: Checks, val way: MonthWay,
    val bills: List<Bill> = emptyList(),
    /** Receivers you said aren't a bill. */
    val noBills: Set<Long> = emptySet(),
    /** What this month has of [said]. */
    val plan: MonthPlan? = null,
    val daily: Daily = Daily(),
    /** The notes you said OK to: [payNote] and [cashNote]. */
    val noted: Set<String> = emptySet(),
    /** Every loan, settled ones too. */
    val debts: List<Debt> = emptyList(),
    /** The plan from each month on, since the app keeps them. Null is that you took it away. */
    val plans: Map<YearMonth, MonthPlan?> = emptyMap(),
    /** The plan for every month, as you said it. */
    val said: MonthPlan? = plan,
    /** Whether you type everything yourself: then the Cash wallet is all you have to spend, in a bank or in hand. */
    val own: Boolean = false,
    /** What you said you had put by, and when. */
    val savedMoney: Pair<Long, Long>? = null,
    /** Your salary and its day, as you said it, until there's one written down. */
    val saidPay: Pair<Long, Int>? = null,
    /** What you save for (R36). */
    val goals: List<Goal> = emptyList(),
    /** What you gather entries under, like a trip (R55). */
    val events: List<EventRow> = emptyList(),
) {
    private val kept = ConcurrentHashMap<Any, Lazy<*>>()

    /** What [make] works out of all this, kept as long as this is: going back to a tab adds nothing up again. [key] names it and all else it goes by. */
    @Suppress("UNCHECKED_CAST")
    internal fun <T> once(vararg key: Any?, make: () -> T): T = kept.getOrPut(key.asList()) { lazy(make) }.value as T

    /** Whether an entry is savings you can take out when you like. */
    internal val pot: (EntryLine) -> Boolean get() {
        val pot = categories.firstOrNull { it.builtInKey == "saved" }?.id
        val paid = bills.flatMap { b -> b.answers.values.mapNotNull { it.entryId } }.toSet()
        return { it.categoryId == pot && pot != null && it.id !in paid && !locksAway(it.who.orEmpty()) }
    }

    /**
     * What you put by and can take out today, or null when it isn't known: what you said, and what went in and out of it since
     * (owner, 26 Dec). Never a DPS or FDR, nor a deposit that's a bill: those are locked away.
     */
    val saved: Long? = savedMoney?.takeIf { own }?.let { (minor, at) ->
        val pot = pot
        (minor + lines.filter { it.hiddenAt == null && it.occurredAt > at && it.currency == Money.BDT && it.countAs == CountAs.SPENT && it.direction == Direction.OUT }.sumOf {
            if (it.fromSaved) -it.amountMinor else if (pot(it)) it.amountMinor else 0
        }).coerceAtLeast(0)
    }

    /** Cash you put by at home while your SMS tell the rest: yours, and never to spend (owner, 26 Dec). */
    val savedCash: Long? = savedMoney?.first?.takeIf { !own && it > 0 }

    private val within: Map<Long, Long> by lazy {
        val id = categories.filter { it.builtInKey != null }.associate { it.builtInKey to it.id }
        Category.WITHIN.mapNotNull { (child, of) -> id[child]?.let { c -> id[of]?.let { c to it } } }.toMap()
    }

    /** A category with the ones that are a closer look at it. */
    fun withCloser(category: Long): Set<Long> = within.filterValues { it == category }.keys + category

    /** Which of the plan's [parts] a category comes out of: its own, or the one it's a closer look at, so only Bills in the plan covers rent too. Itself when it's in none. */
    fun homeOf(category: Long?, parts: Set<Long> = plan?.parts?.keys.orEmpty()): Long? = if (category in parts) category else within[category]?.takeIf { it in parts } ?: category

    /** The categories a day's own spending leaves out: family, bills of any kind, and what comes out of the plan's [parts]. */
    fun apart(parts: Set<Long>): Set<Long> = categories.filter { c ->
        c.builtInKey == "bills" || c.builtInKey == "family" || Category.WITHIN[c.builtInKey] == "bills" || homeOf(c.id, parts) in parts
    }.map { it.id }.toSet()

    /** The loans with money still owed. */
    val owed: List<Debt> get() = debts.filter { it.open }

    val months: Months = way.months(lines)

    /** The first day this month's plan is for: later than the month's own when you began partway into it. */
    fun began(month: YearMonth): LocalDate = said?.since?.takeIf { said != plan } ?: months.start(month)

    /** The categories you can pick. */
    val offered: List<CategoryRow> get() = categories.filter { it.deletedAt == null && it.offAt == null }

    /** The cards whose account nothing told: only a bank with more than one leaves a doubt. */
    val cardsToAsk: List<CardRow> get() = checks.cards.filter { c -> !c.settled && accounts.count { it.senderId == c.senderId && it.kind == "bank" } > 1 }

    /** What looks like a monthly bill and isn't one of yours yet (R32). */
    fun likelyBills(today: LocalDate): List<LikelyBill> = once("likelyBills", today) {
        lines.mapNotNull { it.paying() }.likelyBills(today).filter { l -> l.receiverId !in noBills && bills.none { it.receiverId == l.receiverId || sameName(it.name, l.name) } }
    }
}

/** Hidden entries, narrowed by what the filter sheet had picked. */
@Serializable
data class HiddenPlace(
    val time: When = When.THIS, val from: String? = null, val to: String? = null,
    val kinds: Set<CountAs> = emptySet(), val accounts: Set<Long> = emptySet(), val categories: Set<Long> = emptySet(), val month: String? = null,
) : NavKey {
    constructor(f: Filter) : this(f.time, f.from?.toString(), f.to?.toString(), f.kinds, f.accounts, f.categories, f.month?.toString())

    val filter: Filter get() = Filter(time, from?.let(LocalDate::parse), to?.let(LocalDate::parse), kinds, accounts, categories, month = month?.let(YearMonth::parse))
}

/** Search across every cycle (R21), empty from Entries, or filled in by an entry's See all. A new [id] opens it afresh, not with what you typed over it. */
@Serializable
data class SearchPlace(val query: String = "", val id: Long = 0) : NavKey

@Composable
fun EntriesScreen(
    data: EntriesData, view: EntriesView, onView: (EntriesView) -> Unit, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav,
    banner: (@Composable () -> Unit)?, tagging: Boolean,
) = Column(Modifier.fillMaxSize().background(colours.nav)) {
    val (calendar, filter) = view
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val months = data.months
    val now = months.of(today)
    // Null is some days of your own, which have no calendar
    val month = filter.month(today, months)
    var picked by rememberSaveable { mutableStateOf<Set<Long>>(emptySet()) }
    var sheet by rememberSaveable { mutableStateOf(false) }
    var cycles by rememberSaveable { mutableStateOf(false) }
    var day by rememberSaveable(month.toString()) { mutableStateOf<LocalDate?>(null) }
    // Another filter starts at the top, wherever it was picked
    val list = key(view.toString()) { rememberLazyListState() }
    // Of the ones picked, those still in the list: a new SMS can make one of them half of a pair
    val ticked = data.lines.filter { it.id in picked }
    val selecting = ticked.isNotEmpty()
    val stop = { picked = emptySet() }
    BackHandler(selecting, stop)
    var choosing by rememberSaveable { mutableStateOf(false) }
    var gathering by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selecting) { if (!selecting) { choosing = false; gathering = false } }

    val counted = remember(data, filter, today) { data.once("counted", filter, today) { data.lines.filter { it.hiddenAt == null && filter.counts(it, today, months) } } }
    val rows = remember(data, filter, today) { data.once("rows", filter, today) { listRows(data.lines, filter, today, months) } }
    val looks = remember(data, tagging, today, month) { if (month == null) emptyList() else data.looks(today, tagging, month) }
    // A day's sum would tell a hidden account's payment
    val away = remember(data, texts) { data.lines.filter { texts.away(it) && it.hiddenAt == null && listOf(it).dayOut().minor != 0L }.map { it.day }.toSet() }
    val start = month?.let(months::start) ?: today
    // Payday to payday, the month has no last day until the next one comes
    val end = month?.let(months::end) ?: maxOf(today, start.plusDays(29))
    val days = remember(counted, start, end) { counted.perDay(start, end) }

    var bar by remember { mutableIntStateOf(0) }
    if (selecting) NoteRow({ bar = it }) {
        IconButton(stop) { Glyph(R.drawable.ic_close, stringResource(R.string.select_stop), Modifier.size(24.dp), Band.ink) }
        Text(stringResource(R.string.n_selected, ticked.size.toLong().lakh(lang)), Modifier.weight(1f).semantics { heading() }, Band.ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
        MoneyText(ticked.sums().out, Modifier.padding(end = 12.dp), color = Band.ink, style = MaterialTheme.typography.titleLarge, secret = Secret.ACCOUNT.takeIf { ticked.any(texts::away) })
    } else NoteRow({ bar = it }, start = 16.dp) {
        MonthTitle(if (month == null) timeName(filter, texts, today) else if (data.way == MonthWay.PAYDAY) texts.cycle(month, months, today) else texts.month(month, today)) { cycles = true }
        Spacer(Modifier.weight(1f))
        IconButton({ nav.open(SearchPlace()) }) { Glyph(R.drawable.ic_search, stringResource(R.string.search), Modifier.size(24.dp), Band.ink) }
        // The calendar is of everything the month took, so what was picked goes
        IconButton({ onView(EntriesView(!calendar, if (month == null) Filter() else Filter(filter.time, month = filter.month))) }) {
            Glyph(if (calendar) R.drawable.ic_entries else R.drawable.ic_plan, stringResource(if (calendar) R.string.as_list else R.string.as_calendar), Modifier.size(24.dp), Band.ink)
        }
    }
    Box(Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 88.dp)) { // the last row clears Add
            item("top") { NoteTop(bar) { Figure(counted, filter, days.takeIf { month != null && !calendar }, start, today.takeIf { month == now }, (month == null || !filter.all) && counted.any(texts::away)) } }
            if (banner != null) item("sms") { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) { banner() } }
            if (calendar) {
                val chosen = day ?: if (month == now) today else counted.firstOrNull()?.let { minOf(it.day, end) } ?: end
                val on = data.lines.filter { it.hiddenAt == null && it.day == chosen }
                item("calendar") { Calendar(start, end, days, away, chosen, today) { day = it } }
                item("day") { DayHead(chosen, on.dayOut(), today, chosen in away) }
                if (on.isEmpty()) item("none") { Text(stringResource(R.string.day_none), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), colours.ink3) }
                itemsIndexed(on, key = { _, e -> e.id }) { i, e -> FlatRow(e, i == 0, data, texts) { nav.open(EntryPlace(e.id)) } }
                return@LazyColumn
            }
            // These stay while selecting, or the rows would jump away under the finger; using one ends the selection
            item("chips") { FilterChips(filter, texts, { stop(); onView(view.copy(filter = it)) }) { stop(); sheet = true } }
            if (looks.isNotEmpty() && filter.all) item("look") { LookBox(looks) { stop(); start.toString().takeIf { month != now }.let { on -> nav.open(if (looks.size > 1) LooksPlace(on) else LookPlace(on = on)) } } }
            if (rows.isEmpty()) item("none") {
                Text(stringResource(if (data.lines.isEmpty()) R.string.no_entries else R.string.nothing_matches), Modifier.padding(horizontal = 24.dp, vertical = 16.dp), colours.ink2)
            }
            items(
                rows,
                key = {
                    when (it) {
                        is ListRow.Day -> "day ${it.day}"
                        is ListRow.Line -> it.entry.id
                        is ListRow.CycleStart -> "start ${it.month}"
                        is ListRow.Hidden -> "hidden ${it.month}"
                    }
                },
                contentType = { it::class },
            ) { row ->
                when (row) {
                    is ListRow.Day -> DayHead(row.day, row.out, today, row.day in away)
                    is ListRow.Line -> {
                        val id = row.entry.id
                        FlatRow(if (filter.back) row.entry.ownPart() else row.entry, row.first, data, texts, if (selecting) id in picked else null, { picked = picked + id }) {
                            if (selecting) picked = if (id in picked) picked - id else picked + id else nav.open(EntryPlace(id))
                        }
                    }
                    is ListRow.CycleStart -> CycleLine(
                        months.start(row.month).shortText(lang),
                        if (row.month == now) stringResource(R.string.this_cycle_starts) else stringResource(R.string.month_starts, texts.month(row.month, today)),
                    )
                    is ListRow.Hidden -> Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { nav.open(HiddenPlace()) }.heightIn(min = 48.dp).padding(horizontal = 24.dp),
                        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                    ) {
                        Glyph(R.drawable.ic_hide, null, Modifier.size(16.dp), colours.ink3)
                        val n = row.n.toLong().lakh(lang)
                        Text(
                            if (row.month == now) pluralStringResource(R.plurals.hidden_this_cycle, row.n, n)
                            else pluralStringResource(R.plurals.hidden_in_month, row.n, n, texts.month(row.month, today)),
                            Modifier.weight(1f), colours.ink3, style = MaterialTheme.typography.labelMedium,
                        )
                        Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
                    }
                }
            }
        }
        if (!selecting && !calendar) PlusAdd(data, senders, db, scope, nav)
    }
    val hidden = stringResource(R.string.hidden_done)
    if (selecting) ActionBar(nav) {
        if (ticked.any { hasCategory(it.countAs, it.type) }) Action(R.drawable.ic_folder, stringResource(R.string.category)) { choosing = true }
        Action(R.drawable.ic_tag, stringResource(R.string.event)) { gathering = true }
        Action(R.drawable.ic_hide, stringResource(R.string.hide)) {
            val ids = ticked.map { it.id }.toSet()
            stop()
            nav.undoable(hidden, { db.setHidden(ids, System.currentTimeMillis()) }) { db.setHidden(ids, null) }
        }
    }
    if (choosing && selecting) CategorySheet(data, texts, db, null, onClose = { choosing = false }) { category ->
        val ids = ticked.filter { hasCategory(it.countAs, it.type) }.map { it.id }.toSet()
        choosing = false
        stop()
        var before = emptyList<EntryRow>()
        nav.undoable(texts.tagged(ids.size, category), { before = db.categorise(ids, category) }) { db.uncategorise(before, category) }
    }
    if (gathering && selecting) EventSheet(data, ticked, db, scope, onOpen = { nav.open(EventPlace(it)) }) { gathering = false; stop() }
    if (sheet) FilterSheet(filter, data, texts, today, onClose = { sheet = false }) { chosen, hidden ->
        sheet = false
        if (hidden) nav.open(HiddenPlace(chosen)) else onView(view.copy(filter = chosen))
    }
    if (cycles) CyclesSheet(data, month ?: now, texts, today, onClose = { cycles = false }) { m ->
        stop()
        onView(view.copy(filter = filter.copy(time = if (m == now) When.THIS else When.MONTH, from = null, to = null, month = m.takeIf { it != now })))
    }
}

/** What the list under it adds up to: Spent, or the sum of the one kind you picked. [days] are its bars, only for Spent: bars of what came in would tell a hidden salary (R42). One that's only of some entries is [away] when a hidden account is in it. */
@Composable
private fun Figure(counted: List<EntryLine>, filter: Filter, days: List<Long>?, start: LocalDate, today: LocalDate?, away: Boolean) {
    val sums = counted.sums()
    fun sum(on: List<EntryLine>) = Money(on.sumOf { if (it.currency == Money.BDT) it.amountMinor else 0 })
    val (name, money) = when {
        filter.currency != null -> stringResource(R.string.spent_abroad, filter.currency) to Money(counted.sumOf { it.amountMinor }, filter.currency)
        filter.waiting != null -> stringResource(waitingName(filter.waiting)) to sum(counted)
        filter.back -> stringResource(R.string.back_invested) to Money(counted.sumOf { if (it.currency == Money.BDT) it.backMinor ?: 0 else 0 })
        filter.kinds == setOf(CountAs.IN) -> stringResource(R.string.came_in) to sums.inflow
        filter.kinds == setOf(CountAs.LOAN) -> stringResource(R.string.lent_or_for) to sum(counted.filter { it.direction == Direction.OUT })
        filter.kinds == setOf(CountAs.TRANSFER) -> stringResource(R.string.own_transfers) to sum(counted)
        // In neither sum, so it's simply added up
        counted.isNotEmpty() && counted.all { it.saved } -> stringResource(R.string.savings) to sum(counted)
        else -> null to sums.out
    }
    val secret = if (away) Secret.ACCOUNT else Secret.SALARY.takeIf { filter.waiting == Direction.IN || filter.kinds == setOf(CountAs.IN) }
    if (!gone(secret)) Column(Modifier.padding(horizontal = 24.dp)) {
        Text(name ?: stringResource(if (today == null) R.string.spent else R.string.spent_so_far), Modifier.padding(top = 4.dp), Band.ink2)
        MoneyFigure(money, Modifier.padding(top = 4.dp), colour = Band.ink, unit = Band.ink2, size = SmallFigure, exact = false, secret = secret)
    }
    if (days != null && name == null) DayBars(days, start, today, quiet = today != null, high = 28.dp) else Spacer(Modifier.height(16.dp))
}

/** How many things need a look, and the way to them. */
@Composable
private fun LookBox(looks: List<Look>, onTap: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp).fillMaxWidth().clip(shape).border(1.5.dp, colours.accText, shape).clickable(role = Role.Button, onClick = onTap)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        val n = looks.size.toLong().lakh(lang)
        Text(
            // Not everything here is money nobody knew
            if (looks.all { it is Look.Sent || it is Look.Sms }) pluralStringResource(R.plurals.look_unknown, looks.size, n) else pluralStringResource(R.plurals.look_things, looks.size, n),
            Modifier.weight(1f), fontWeight = FontWeight.Medium,
        )
        Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink)
    }
}

/** The days' names over a month, from Saturday. */
@Composable
internal fun WeekNames() = Row(Modifier.clearAndSetSemantics {}, Arrangement.spacedBy(4.dp)) {
    for (i in 0L..6L) Text(
        // Thursday's name is too long for a seventh of the width
        DayOfWeek.SATURDAY.plus(i).text(lang).let { if (it.length > 5) it.take(3) else it }, Modifier.weight(1f), colours.ink3, TextAutoSize.StepBased(8.sp, 13.sp),
        textAlign = TextAlign.Center, maxLines = 1, style = MaterialTheme.typography.labelMedium,
    )
}

/** The month a day at a time: the more a day took, the deeper its colour. The days in [away] keep their sums. */
@Composable
private fun Calendar(start: LocalDate, end: LocalDate, days: List<Long>, away: Set<LocalDate>, chosen: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) = Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), Arrangement.spacedBy(4.dp)) {
    val weeks = remember(start, end) { weeks(start, end) }
    val most = days.max().coerceAtLeast(1)
    WeekNames()
    weeks.forEach { week ->
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(4.dp)) {
            week.forEach { d ->
                if (d == null) Spacer(Modifier.weight(1f)) else DayCell(d, days[ChronoUnit.DAYS.between(start, d).toInt()], most, d in away, d == chosen, today, Modifier.weight(1f).fillMaxHeight()) { onPick(d) }
            }
        }
    }
}

@Composable
private fun DayCell(d: LocalDate, minor: Long, most: Long, secret: Boolean, on: Boolean, today: LocalDate, modifier: Modifier, onTap: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val ahead = d > today
    // A hidden account's day says nothing of its sum, not even by its colour
    val gone = secret && minor != 0L
    val away = Secret.ALL in LocalSecrets.current
    val ink = if (on) colours.onAcc else colours.ink
    val tight = LocalTextStyle.current.copy(lineHeightStyle = Tight)
    val said = d.shortText(lang) + if (minor == 0L || gone) "" else ", " + if (away) stringResource(R.string.hidden) else Money(minor).text(lang)
    Column(
        modifier.clip(shape).background(if (on) colours.acc else colours.first.copy(alpha = if (gone) 0f else 0.42f * minor / most)).then(if (d == today && !on) Modifier.border(2.dp, colours.acc, shape) else Modifier)
            .then(if (ahead) Modifier.alpha(0.4f) else Modifier.selectable(on, role = Role.Button, onClick = onTap)).semantics { contentDescription = said }.heightIn(min = 48.dp).padding(horizontal = 2.dp, vertical = 4.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Text(d.dayOfMonth.toLong().lakh(lang), color = ink, fontSize = 15.sp, lineHeight = 18.sp, maxLines = 1, style = tight)
        // Whole taka with no sign and no comma, or it wouldn't fit
        if (minor > 0 && !gone) Text(
            if (away) "••" else (minor / 100.0).roundToLong().toString().let { if (lang == Lang.BN) it.toBanglaDigits() else it }, color = if (on) ink else colours.ink2,
            autoSize = TextAutoSize.StepBased(7.sp, 11.5.sp), lineHeight = 14.sp, maxLines = 1, style = tight,
        )
    }
}

/** A day and what it took, unless a hidden account is in it. */
@Composable
private fun DayHead(day: LocalDate, out: Money, today: LocalDate, away: Boolean) = Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Text(
        when (day) { today -> stringResource(R.string.today); today.minusDays(1) -> stringResource(R.string.yesterday); else -> day.shortText(lang) },
        Modifier.weight(1f).semantics { heading() }, fontWeight = FontWeight.Medium,
    )
    if (out.minor != 0L) MoneyText(out, color = colours.ink3, secret = Secret.ACCOUNT.takeIf { away })
}

/** One entry on the page itself, with a line over it unless it's the [first] of its day. */
@Composable
private fun FlatRow(e: EntryLine, first: Boolean, data: EntriesData, texts: EntryTexts, picked: Boolean? = null, onHold: (() -> Unit)? = null, onTap: () -> Unit) = Column {
    if (!first) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
    Box(Modifier.padding(horizontal = 8.dp)) { EntryRow(e, texts, picked, icon = iconOf(e, data), onHold = onHold, onTap = onTap) }
}

/** `.tb` while selecting: how many, and what they add up to. */
@Composable
private fun SelectBar(ticked: List<EntryLine>, texts: EntryTexts, onStop: () -> Unit) =
    TopBar(stringResource(R.string.n_selected, ticked.size.toLong().lakh(lang)), onStop, R.drawable.ic_close, stringResource(R.string.select_stop)) {
        MoneyText(ticked.sums().out, Modifier.padding(end = 16.dp), style = MaterialTheme.typography.headlineSmall, secret = Secret.ACCOUNT.takeIf { ticked.any(texts::away) })
    }

/** `.actbar`: takes the tabs' place. */
@Composable
private fun ActionBar(nav: Nav, actions: @Composable RowScope.() -> Unit) = Column(Modifier.background(colours.nav).navigationBarsPadding()) {
    DisposableEffect(Unit) {
        nav.cover(true)
        onDispose { nav.cover(false) }
    }
    HorizontalDivider(color = colours.rule)
    Row(content = actions)
}

@Composable
private fun RowScope.Action(@DrawableRes icon: Int, text: String, onTap: () -> Unit) = Column(
    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onTap).heightIn(min = 64.dp),
    Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    Glyph(icon, null, Modifier.size(20.dp), colours.ink)
    Text(text, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun entries(n: Int) = pluralStringResource(R.plurals.entries, n, n.toLong().lakh(lang))

/** `.dayh` */
@Composable
private fun GroupHead(name: String, sum: String) = Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
    Text(name, Modifier.weight(1f).semantics { heading() }, colours.ink2, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
    Text(sum, color = colours.ink3, style = MaterialTheme.typography.labelMedium)
}

/** `.payday`: the line in ink where a cycle starts, with a green ring at its start. */
@Composable
private fun CycleLine(day: String, what: String) = Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp).semantics(mergeDescendants = true) {}) {
    val (ink, ring) = colours.ink to colours.accText
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val y = size.height / 2
        drawLine(ink, Offset(12.dp.toPx(), y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
        drawCircle(ring, 5.dp.toPx(), Offset(6.dp.toPx(), y), style = Stroke(2.dp.toPx()))
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
        Text(day, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
        Text(what, color = colours.ink3, style = MaterialTheme.typography.labelMedium)
    }
}

/** One row of a card whose rows are separate list items, so a long list stays quick. */
@Composable
internal fun CardRow(first: Boolean, last: Boolean, content: @Composable () -> Unit) {
    val (top, bottom) = (if (first) 16.dp else 0.dp) to (if (last) 16.dp else 0.dp)
    Column(Modifier.clip(RoundedCornerShape(top, top, bottom, bottom)).background(colours.card).padding(top = if (first) 4.dp else 0.dp, bottom = if (last) 4.dp else 0.dp)) {
        if (!first) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colours.rule)
        content()
    }
}

/** [picked] is null while nothing is being selected. [mark] is what was searched for, and [today] puts the day in the small line, and [icon] stands before it, with only that and the category in the small line, for Home, or without [today] the account, for the list. */
@Composable
internal fun EntryRow(
    e: EntryLine, texts: EntryTexts, picked: Boolean? = null, today: LocalDate? = null, @DrawableRes icon: Int? = null, mark: String = "", onHold: (() -> Unit)? = null, onTap: () -> Unit,
) {
    // A count's entry changes only by counting again (08), so there's nothing to do to it from here
    val canPick = !e.type.fromCount
    val tap = if (picked != null) Modifier.toggleable(picked, canPick, Role.Checkbox) { onTap() }
    else Modifier.combinedClickable(onLongClickLabel = stringResource(R.string.select_entry), onLongClick = onHold.takeIf { canPick }, onClick = onTap)
    Row(
        Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(12.dp)).background(if (picked == true) colours.raised else Color.Transparent).then(tap)
            .fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        if (picked != null) Checkbox(picked, null, Modifier.padding(end = 8.dp), canPick, colors = CheckboxDefaults.colors(checkedColor = colours.acc, uncheckedColor = colours.ink3, checkmarkColor = colours.onAcc))
        val asks = e.hiddenAt == null && (e.waits || hasCategory(e.countAs, e.type) && e.categoryId == null)
        if (icon != null && picked == null) Glyph(icon, null, Modifier.padding(end = 8.dp).size(24.dp), colours.accText)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            val title = texts.title(e)
            val at = if (mark.isEmpty()) -1 else title.indexOf(mark, ignoreCase = true)
            val marked = colours.rule2
            androidx.compose.material3.Text(buildAnnotatedString {
                append(title)
                if (at >= 0) addStyle(SpanStyle(background = marked), at, at + mark.length)
            }, style = if (icon != null) LocalTextStyle.current.copy(lineHeightStyle = Tight) else LocalTextStyle.current)
            if (icon != null) Text(
                if (asks) stringResource(R.string.what_was_this) else if (today == null) texts.brief(e) else listOf(e.categoryId?.let(texts::category) ?: texts.accountShort(e.accountId), if (e.day == today) stringResource(R.string.today_small) else e.day.shortText(lang)).joinToString(", "),
                color = if (asks) colours.accText else colours.ink3, style = MaterialTheme.typography.bodyMedium.copy(lineHeightStyle = Tight),
            ) else FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(texts.detail(e, today) + if (e.categoryId == null) "" else ",", color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                if (e.categoryId != null) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dot(colours.category(texts.colour(e.categoryId)))
                    Text(texts.category(e.categoryId), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        // `.tagbtn`: the row itself opens the page that asks. Large text needs its room (Q8), and the small line says it too
        if (picked == null && icon == null && asks && LocalDensity.current.fontScale <= 1.4f) TagMark()
        Column(horizontalAlignment = Alignment.End) {
            val quiet = e.countAs != CountAs.SPENT && e.countAs != CountAs.IN || e.saved
            val money = Money(if (e.countAs == CountAs.SPENT) -e.spentMinor else if (e.countAs == CountAs.IN) e.earnedMinor else e.amountMinor - e.splitMinor, e.currency)
            MoneyText(
                money, plus = e.countAs == CountAs.IN || e.refund, color = if (e.countAs == CountAs.IN || e.refund) colours.accText else if (quiet || e.hiddenAt != null) colours.ink3 else colours.ink,
                style = if (quiet || e.hiddenAt != null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.labelLarge,
                secret = texts.secret(e),
            )
            val label = when {
                e.hiddenAt != null -> R.string.hidden
                // The small line says it already
                icon != null && today == null && (e.countAs == CountAs.LOAN || e.otherAccountId != null) -> null
                e.countAs == CountAs.LOAN -> loanText(e)
                e.refund -> R.string.refund
                e.splitMinor > 0 -> R.string.your_share
                e.backMinor != null -> if (e.countAs == CountAs.IN) R.string.profit else R.string.own_back
                uncounted(e) -> R.string.not_counted
                e.countAs != CountAs.TRANSFER -> null
                e.type == EntryKind.CASH_OUT || e.type == EntryKind.ATM_WITHDRAWAL -> R.string.to_cash
                else -> R.string.transfer
            }
            if (label != null) Text(stringResource(label), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
        }
        if (icon != null && picked == null) Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
    }
}

/** `.tagbtn`, only drawn: the row it's in takes the tap. */
@Composable
internal fun TagMark() = Box(
    Modifier.clearAndSetSemantics {}.border(1.dp, colours.rule2, RoundedCornerShape(8.dp)).heightIn(min = 28.dp).padding(horizontal = 10.dp), Alignment.Center,
) { Text(stringResource(R.string.tag), style = MaterialTheme.typography.labelMedium) }

/** The last row of a list that opens in place. */
@Composable
internal fun MoreRow(text: String, inset: Dp = 16.dp, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp).padding(horizontal = inset), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    Text(text, color = colours.ink2, style = MaterialTheme.typography.labelMedium)
    Glyph(R.drawable.ic_down, null, Modifier.size(16.dp))
}

// ---------- Hidden entries ----------

@Composable
fun HiddenScreen(data: EntriesData, place: HiddenPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    var picked by rememberSaveable { mutableStateOf<Set<Long>>(emptySet()) }
    val hidden = remember(data, place, today) { data.lines.filter { it.hiddenAt != null && place.filter.shows(it, today, data.months) } }
    // Undo for Hide takes them out of this list, picked or not
    val ticked = hidden.filter { it.id in picked }
    BackHandler(ticked.isNotEmpty()) { picked = emptySet() }
    Column(Modifier.fillMaxSize()) {
        if (ticked.isEmpty()) TopBar(stringResource(R.string.hidden_entries), nav.back)
        else SelectBar(ticked, texts) { picked = emptySet() }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
            item {
                Text(stringResource(if (hidden.isEmpty()) R.string.hidden_none else R.string.hidden_help), Modifier.padding(horizontal = 4.dp), colours.ink2, style = MaterialTheme.typography.labelMedium)
            }
            hidden.groupBy { data.months.of(it.day) }.forEach { (month, on) ->
                item("month $month") { GroupHead(texts.month(month, today), entries(on.size)) }
                itemsIndexed(on, key = { _, e -> e.id }) { i, e ->
                    CardRow(i == 0, i == on.lastIndex) {
                        EntryRow(e, texts, if (ticked.isEmpty()) null else e.id in picked, today, onHold = { picked = picked + e.id }) {
                            if (ticked.isEmpty()) nav.open(EntryPlace(e.id)) else picked = if (e.id in picked) picked - e.id else picked + e.id
                        }
                    }
                }
            }
        }
        if (ticked.isNotEmpty()) ActionBar(nav) {
            Action(R.drawable.ic_show, stringResource(R.string.show_again)) {
                val ids = picked
                picked = emptySet()
                scope.launch { db.setHidden(ids, null) }
            }
        }
    }
}

// ---------- Search ----------

@Composable
fun SearchScreen(data: EntriesData, place: SearchPlace, senders: Map<String, Sender>, nav: Nav) = Column(Modifier.fillMaxSize()) {
    var query by rememberSaveable { mutableStateOf(place.query) }
    SearchField(query, place.query.isEmpty(), { query = it }, nav.top)
    SearchResults(data, query, rememberTexts(data, senders), Instant.now().dhakaDate(), { nav.open(EventPlace(it)) }) { nav.open(EntryPlace(it)) }
}

/** [typing] opens it ready to type. */
@Composable
private fun SearchField(query: String, typing: Boolean, onChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    var opened by rememberSaveable { mutableStateOf(!typing) }
    LaunchedEffect(Unit) {
        if (!opened) focus.requestFocus()
        opened = true
    }
    Well(Modifier.belowCamera().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp), colours.top) {
        Glyph(R.drawable.ic_search, null, Modifier.size(20.dp), colours.ink3)
        Typing(query, stringResource(R.string.search), onChange, Modifier.focusRequester(focus), search = true)
        IconButton(onClose) { Glyph(R.drawable.ic_close, stringResource(R.string.search_close), Modifier.size(20.dp), colours.ink3) }
    }
}

/** Across all cycles (R21), grouped by cycle; each group shows 3 and opens in place, and Earlier starts closed. */
@Composable
private fun SearchResults(data: EntriesData, query: String, texts: EntryTexts, today: LocalDate, onEvent: (Long) -> Unit, onOpen: (Long) -> Unit) {
    val (lines, months) = data.lines to data.months
    // With nothing typed, all of them: this is the way back to one
    val events = data.events.filter { it.name.contains(query.trim(), ignoreCase = true) }
    val secrets = LocalSecrets.current
    val found = remember(data, query, texts, secrets) { lines.filter { it.hiddenAt == null && it.matches(query, texts.title(it), amount = !texts.hides(it, secrets), events = data.eventsOf(it)) } }
    var opened by rememberSaveable(query) { mutableStateOf<Set<String>>(emptySet()) }
    val now = months.of(today)
    val last = months.before(now)
    val groups = listOf(
        stringResource(R.string.this_cycle) to found.filter { months.of(it.day) >= now },
        texts.month(last, today) to found.filter { months.of(it.day) == last },
        stringResource(R.string.earlier) to found.filter { months.of(it.day) < last },
    ).filter { it.second.isNotEmpty() }
    val earlier = stringResource(R.string.earlier)
    fun String.of(on: List<EntryLine>) = if (on.any(texts::away)) withoutMoney() else this
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
        item {
            Text(
                when {
                    query.isBlank() -> stringResource(R.string.search_help)
                    found.isEmpty() -> stringResource(R.string.found_nothing)
                    else -> found.sums().let { stringResource(R.string.found_all, it.count.toLong().lakh(lang), it.out.text(lang)) }.of(found)
                },
                Modifier.padding(horizontal = 4.dp, vertical = 4.dp), colours.ink2, style = MaterialTheme.typography.labelMedium,
            )
        }
        if (events.isNotEmpty()) item("events") { GroupHead(stringResource(R.string.events), "") }
        itemsIndexed(events, key = { _, it -> "event ${it.id}" }) { i, event -> CardRow(i == 0, i == events.lastIndex) { DetailRow(R.drawable.ic_tag, event.name, first = true) { onEvent(event.id) } } }
        groups.forEach { (name, on) ->
            val shown = if (name in opened) on else on.take(if (name == earlier) 0 else 3)
            item(name) { GroupHead(name, on.sums().let { stringResource(R.string.found_group, it.count.toLong().lakh(lang), it.out.text(lang)) }.of(on)) }
            itemsIndexed(shown, key = { _, e -> e.id }) { i, e -> CardRow(i == 0, i == on.lastIndex) { EntryRow(e, texts, today = today, mark = query.trim()) { onOpen(e.id) } } }
            if (shown.size < on.size) item("more $name") {
                CardRow(shown.isEmpty(), true) {
                    MoreRow(if (shown.isEmpty()) stringResource(R.string.show) else stringResource(R.string.more, (on.size - shown.size).toLong().lakh(lang))) { opened = opened + name }
                }
            }
        }
    }
}

// ---------- Filters ----------

@StringRes
private fun kindName(k: CountAs) = when (k) { CountAs.SPENT -> R.string.spent; CountAs.IN -> R.string.came_in; CountAs.LOAN -> R.string.loans; else -> R.string.transfers }

@StringRes
private fun waitingName(w: Direction) = if (w == Direction.OUT) R.string.sent_waiting else R.string.got_waiting

@Composable
private fun timeName(f: Filter, texts: EntryTexts, today: LocalDate): String = when (f.time) {
    When.THIS -> stringResource(R.string.this_cycle)
    When.LAST -> stringResource(R.string.last_cycle)
    When.WEEK -> stringResource(R.string.last_week)
    When.MONTH -> f.month?.let { texts.month(it, today) }.orEmpty()
    When.DATES -> if (f.from == null) stringResource(R.string.pick_dates) else if (f.to == null || f.to == f.from) f.from.dayMonth(lang)
    else stringResource(R.string.date_range, f.from.dayMonth(lang), f.to.dayMonth(lang))
}

@Composable
private fun FilterChips(filter: Filter, texts: EntryTexts, onPick: (Filter) -> Unit, onOpen: () -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 6.dp), Arrangement.spacedBy(8.dp),
) {
    // One choice shows by name, more as how many
    @Composable
    fun <T> chip(name: Int, chosen: Set<T>, one: @Composable (T) -> String) =
        Chip(chosen.singleOrNull()?.let { one(it) } ?: (stringResource(name) + if (chosen.isEmpty()) "" else " ${chosen.size.toLong().lakh(lang)}"), chosen.isNotEmpty(), R.drawable.ic_down, solid = true, onClick = onOpen)
    Chip(stringResource(R.string.all), filter.all, solid = true) { onPick(Filter(filter.time, filter.from, filter.to, month = filter.month)) }
    val kinds = listOf(CountAs.SPENT, CountAs.IN, CountAs.LOAN)
    kinds.forEach { k -> Chip(stringResource(kindName(k)), filter.kinds == setOf(k), solid = true) { onPick(filter.copy(kinds = setOf(k), waiting = null, currency = null, back = false)) } }
    // Picked in the sheet, or on another page
    if (filter.kinds.size > 1 || filter.kinds.any { it !in kinds }) chip(R.string.kind, filter.kinds) { stringResource(kindName(it)) }
    if (filter.waiting != null) Chip(stringResource(waitingName(filter.waiting)), true, R.drawable.ic_down, solid = true, onClick = onOpen)
    if (filter.back) Chip(stringResource(R.string.back_invested), true, R.drawable.ic_down, solid = true, onClick = onOpen)
    if (filter.currency != null) Chip(stringResource(R.string.spent_abroad, filter.currency), true, R.drawable.ic_down, solid = true, onClick = onOpen)
    chip(R.string.account, filter.accounts) { texts.accountShort(it) }
    chip(R.string.category, filter.categories) { texts.category(it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(start: Filter, data: EntriesData, texts: EntryTexts, today: LocalDate, onClose: () -> Unit, onShow: (Filter, Boolean) -> Unit) {
    var f by rememberSaveable { mutableStateOf(start) }
    var hidden by rememberSaveable { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf(start.categories.isNotEmpty()) }
    var dates by rememberSaveable { mutableStateOf(false) }
    val n = remember(data, f, hidden, today) { data.lines.count { if (hidden) it.hiddenAt != null && f.shows(it, today, data.months) else it.hiddenAt == null && f.counts(it, today, data.months) } }
    fun <T> Set<T>.flip(x: T) = if (x in this) this - x else this + x

    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = colours.top, scrimColor = colours.scrim) {
        StayFull()
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.filter), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                QuietButton(stringResource(R.string.reset)) { f = Filter(); hidden = false }
            }
            Group(R.string.time) {
                When.entries.filter { it != When.MONTH || start.time == it }.forEach { t ->
                    val label = if (t == When.DATES && f.time != t) stringResource(R.string.pick_dates) else timeName(f.copy(time = t, month = start.month), texts, today)
                    Chip(label, f.time == t, ticks = true) { if (t == When.DATES) dates = true else f = f.copy(time = t, from = null, to = null, month = start.month.takeIf { t == When.MONTH }) }
                }
            }
            Group(R.string.kind) {
                listOf(CountAs.SPENT, CountAs.IN, CountAs.TRANSFER, CountAs.LOAN).forEach { k -> Chip(stringResource(kindName(k)), k in f.kinds, ticks = true) { f = f.copy(kinds = f.kinds.flip(k), waiting = null, currency = null, back = false) } }
                listOf(Direction.OUT, Direction.IN).forEach { w -> Chip(stringResource(waitingName(w)), f.waiting == w, ticks = true) { f = f.copy(kinds = emptySet(), waiting = w.takeIf { f.waiting != w }, currency = null, back = false) } }
                start.currency?.let { c -> Chip(stringResource(R.string.spent_abroad, c), f.currency == c, ticks = true) { f = f.copy(kinds = emptySet(), waiting = null, currency = c.takeIf { f.currency == null }, back = false) } }
                if (start.back) Chip(stringResource(R.string.back_invested), f.back, ticks = true) { f = f.copy(kinds = emptySet(), waiting = null, currency = null, back = !f.back) }
                Chip(stringResource(R.string.hidden), hidden, ticks = true) { hidden = !hidden }
            }
            Group(R.string.account) {
                data.accounts.filter { it.isOwn && !texts.away(it.id) }.forEach { a -> Chip(texts.accountShort(a.id), a.id in f.accounts, ticks = true) { f = f.copy(accounts = f.accounts.flip(a.id)) } }
            }
            Group(R.string.category) {
                val live = data.categories.filter { it.deletedAt == null }
                live.take(if (all) live.size else 4).forEach { c ->
                    Chip(texts.category(c), c.id in f.categories, dot = colours.categories[c.colour], ticks = true) { f = f.copy(categories = f.categories.flip(c.id)) }
                }
                if (!all && live.size > 4) Chip(stringResource(R.string.more, (live.size - 4L).lakh(lang)), false) { all = true }
            }
        }
        MainButton(pluralStringResource(R.plurals.show_entries, n, n.toLong().lakh(lang)), Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)) { onShow(f, hidden) }
    }
    if (dates) {
        val state = rememberDateRangePickerState(f.from?.utc(), f.to?.utc(), selectableDates = UpToToday(today))
        DatePickerDialog(
            onDismissRequest = { dates = false },
            confirmButton = {
                QuietButton(stringResource(R.string.done)) {
                    dates = false
                    state.selectedStartDateMillis?.let { from -> f = f.copy(time = When.DATES, from = from.utcDate(), to = (state.selectedEndDateMillis ?: from).utcDate()) }
                }
            },
            dismissButton = { QuietButton(stringResource(R.string.cancel)) { dates = false } },
        ) { StayFull(); DateRangePicker(state, Modifier.weight(1f).padding(top = 16.dp)) }
    }
}

@Composable
private fun Group(@StringRes name: Int, chips: @Composable () -> Unit) {
    Text(stringResource(name), Modifier.padding(top = 8.dp), colours.ink3, style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
}
