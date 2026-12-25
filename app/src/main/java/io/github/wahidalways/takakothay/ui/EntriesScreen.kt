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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Daily
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.LikelyBill
import io.github.wahidalways.takakothay.core.LoanSide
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
import io.github.wahidalways.takakothay.core.sameName
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.CardRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.Checks
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.EntryRow
import io.github.wahidalways.takakothay.data.EntryWriter
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.SmsRow
import io.github.wahidalways.takakothay.data.categorise
import io.github.wahidalways.takakothay.data.paying
import io.github.wahidalways.takakothay.data.sameSpend
import io.github.wahidalways.takakothay.data.twoSpends
import io.github.wahidalways.takakothay.data.setHidden
import io.github.wahidalways.takakothay.data.setSalaries
import io.github.wahidalways.takakothay.data.tag
import io.github.wahidalways.takakothay.data.uncategorise
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// The Entries tab (design/mockups/03-entries.html). Download and Hide balances join in M2, Event tag in M3, Help add
// this in M4.

/** Everything the tab shows, read together so the parts always agree. */
data class EntriesData(val lines: List<EntryLine>, val accounts: List<AccountRow>, val categories: List<CategoryRow>, val unread: List<SmsRow>, val checks: Checks, val way: MonthWay,
    val bills: List<Bill> = emptyList(),
    /** Receivers you said aren't a bill. */
    val noBills: Set<Long> = emptySet(),
    val plan: MonthPlan? = null,
    val daily: Daily = Daily(),
    /** The notes you said OK to: [payNote] and [cashNote]. */
    val noted: Set<String> = emptySet(),
    /** Every loan, settled ones too. */
    val debts: List<Debt> = emptyList(),
) {
    /** The loans with money still owed. */
    val owed: List<Debt> get() = debts.filter { it.open }

    val months: Months = way.months(lines)

    /** The categories you can pick. */
    val offered: List<CategoryRow> get() = categories.filter { it.deletedAt == null && it.offAt == null }

    /** The cards whose account nothing told: only a bank with more than one leaves a doubt. */
    val cardsToAsk: List<CardRow> get() = checks.cards.filter { c -> !c.settled && accounts.count { it.senderId == c.senderId && it.kind == "bank" } > 1 }

    /** What looks like a monthly bill and isn't one of yours yet (R32). */
    fun likelyBills(today: LocalDate): List<LikelyBill> = lines.mapNotNull { it.paying() }.likelyBills(today)
        .filter { l -> l.receiverId !in noBills && bills.none { it.receiverId == l.receiverId || sameName(it.name, l.name) } }

    /** How many things need a look. */
    val look: Int get() = unread.size + cardsToAsk.size + checks.moves.size + checks.newGaps.size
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
    banner: (@Composable () -> Unit)?, tagging: Boolean, onTagged: () -> Unit, onNoted: (String) -> Unit,
) {
    val (looking, filter) = view
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    var picked by rememberSaveable { mutableStateOf<Set<Long>>(emptySet()) }
    var sheet by rememberSaveable { mutableStateOf(false) }
    // Another filter starts at the top, wherever it was picked
    val list = key(filter.toString()) { rememberLazyListState() }
    // Of the ones picked, those still in the list: a new SMS can make one of them half of a pair
    val ticked = data.lines.filter { it.id in picked }
    val selecting = ticked.isNotEmpty()
    BackHandler(selecting) { picked = emptySet() }
    var choosing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selecting) { if (!selecting) choosing = false }

    Column(Modifier.fillMaxSize()) {
        if (selecting) SelectBar(ticked) { picked = emptySet() }
        else TopBar(stringResource(R.string.tab_entries)) { SettingsButton(nav) }
        Box(Modifier.weight(1f)) {
            Column {
                // These stay while selecting, or the rows would jump away under the finger; using one ends the selection
                if (banner != null) Box(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) { banner() }
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 4.dp)) {
                    Well(Modifier.clickable(role = Role.Button) { picked = emptySet(); nav.open(SearchPlace()) }, colours.top) {
                        Glyph(R.drawable.ic_search, null, Modifier.size(20.dp), colours.ink3)
                        Text(stringResource(R.string.search), color = colours.ink3)
                    }
                    Segments(
                        listOf(false to stringResource(R.string.all), true to stringResource(R.string.needs_look)), looking, full = true, well = colours.card,
                        count = { if (it) data.look + data.asks(today) else 0 },
                    ) { picked = emptySet(); onView(view.copy(looking = it)) }
                }
                val dismissed = stringResource(R.string.dismissed)
                if (looking) LookList(data, texts, db, scope, nav, tagging, onTagged, onNoted) { sms ->
                    nav.undoable(dismissed, { db.dao().moveSms(sms.id, "ignored", EntryWriter.DISMISSED, System.currentTimeMillis()) }) {
                        db.dao().moveSms(sms.id, "unread", "", System.currentTimeMillis())
                    }
                } else {
                    FilterChips(filter, texts, today) { picked = emptySet(); sheet = true }
                    EntryList(data.lines, data.months, filter, texts, today, list, if (selecting) picked else emptySet(), { picked = it }, nav.open)
                }
            }
            if (!selecting && !looking) PlusAdd(data, senders, db, scope, nav)
        }
        val hidden = stringResource(R.string.hidden_done)
        if (selecting) ActionBar(nav) {
            if (ticked.any { hasCategory(it.countAs, it.type) }) Action(R.drawable.ic_folder, stringResource(R.string.category)) { choosing = true }
            Action(R.drawable.ic_hide, stringResource(R.string.hide)) {
                val ids = ticked.map { it.id }.toSet()
                picked = emptySet()
                nav.undoable(hidden, { db.setHidden(ids, System.currentTimeMillis()) }) { db.setHidden(ids, null) }
            }
        }
    }
    if (choosing && selecting) CategorySheet(data, texts, db, null, onClose = { choosing = false }) { category ->
        val ids = ticked.filter { hasCategory(it.countAs, it.type) }.map { it.id }.toSet()
        choosing = false
        picked = emptySet()
        var before = emptyList<EntryRow>()
        nav.undoable(texts.tagged(ids.size, category), { before = db.categorise(ids, category) }) { db.uncategorise(before, category) }
    }
    if (sheet) FilterSheet(filter, data, texts, today, onClose = { sheet = false }) { chosen, hidden ->
        sheet = false
        if (hidden) nav.open(HiddenPlace(chosen)) else onView(view.copy(filter = chosen))
    }
}

/** `.tb` while selecting: how many, and what they add up to. */
@Composable
private fun SelectBar(ticked: List<EntryLine>, onStop: () -> Unit) =
    TopBar(stringResource(R.string.n_selected, ticked.size.toLong().lakh(lang)), onStop, R.drawable.ic_close, stringResource(R.string.select_stop)) {
        MoneyText(ticked.sums().out, Modifier.padding(end = 16.dp), style = MaterialTheme.typography.headlineSmall)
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
    Modifier.weight(1f).clickable(role = Role.Button, onClick = onTap).heightIn(min = 64.dp),
    Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    Glyph(icon, null, Modifier.size(20.dp), colours.ink)
    Text(text, style = MaterialTheme.typography.bodySmall)
}

// ---------- The list ----------

@Composable
private fun EntryList(
    lines: List<EntryLine>, months: Months, filter: Filter, texts: EntryTexts, today: LocalDate, state: LazyListState,
    picked: Set<Long>, onPick: (Set<Long>) -> Unit, open: (NavKey) -> Unit,
) {
    val rows = remember(lines, months, filter, today) { listRows(lines, filter, today, months) }
    val counted = remember(lines, months, filter, today) { lines.filter { it.hiddenAt == null && filter.counts(it, today, months) } }
    val now = months.of(today)
    val sums = remember(counted) { counted.sums() }
    // In neither sum, so it's simply added up
    val aside = filter.waiting != null || counted.isNotEmpty() && counted.all { it.saved }
    LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(start = 12.dp, end = 12.dp, bottom = 88.dp)) { // the last row clears Add
        item("summary") {
            VeilText(Secret.SALARY.takeIf { rows.isNotEmpty() && (!aside || filter.waiting == Direction.IN) }, Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp), colours.ink2, MaterialTheme.typography.labelMedium) {
                if (rows.isEmpty()) stringResource(if (lines.isEmpty()) R.string.no_entries else R.string.nothing_matches)
                else if (aside) entries(sums.count) + ", " + it.of(Money(counted.sumOf { e -> if (e.currency == Money.BDT) e.amountMinor else 0 }).text(lang))
                else stringResource(R.string.summary, entries(sums.count), sums.out.text(lang), it.of(sums.inflow.text(lang)))
            }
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
                is ListRow.Day -> {
                    val name = row.day.shortText(lang)
                    GroupHead(
                        when (row.day) {
                            today -> stringResource(R.string.day_today, name)
                            today.minusDays(1) -> stringResource(R.string.day_yesterday, name)
                            else -> name
                        },
                        if (row.out.minor == 0L) "" else stringResource(R.string.out, row.out.text(lang)),
                    )
                }
                is ListRow.Line -> CardRow(row.first, row.last) {
                    val id = row.entry.id
                    EntryRow(row.entry, texts, picked = if (picked.isEmpty()) null else id in picked, onHold = { onPick(picked + id) }) {
                        if (picked.isEmpty()) open(EntryPlace(id)) else onPick(if (id in picked) picked - id else picked + id)
                    }
                }
                is ListRow.CycleStart -> CycleLine(
                    months.start(row.month).shortText(lang),
                    if (row.month == now) stringResource(R.string.this_cycle_starts) else stringResource(R.string.month_starts, texts.month(row.month, today)),
                )
                is ListRow.Hidden -> Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { open(HiddenPlace()) }.heightIn(min = 48.dp).padding(horizontal = 4.dp),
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
private fun CycleLine(day: String, what: String) = Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 4.dp).semantics(mergeDescendants = true) {}) {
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

/** [picked] is null while nothing is being selected. [mark] is what was searched for, and [today] puts the day in the small line, and [icon] stands before it, with only that and the category in the small line, for Home. */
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
        if (icon != null) {
            Glyph(icon, null, Modifier.padding(end = 8.dp).size(24.dp), colours.accText)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            val title = texts.title(e)
            val at = if (mark.isEmpty()) -1 else title.indexOf(mark, ignoreCase = true)
            val marked = colours.rule2
            androidx.compose.material3.Text(buildAnnotatedString {
                append(title)
                if (at >= 0) addStyle(SpanStyle(background = marked), at, at + mark.length)
            }, style = if (icon != null) LocalTextStyle.current.copy(lineHeightStyle = Tight) else LocalTextStyle.current)
            if (icon != null) Text(
                if (asks) stringResource(R.string.what_was_this) else listOf(e.categoryId?.let(texts::category) ?: texts.accountShort(e.accountId), if (e.day == today) stringResource(R.string.today_small) else e.day.shortText(lang)).joinToString(", "),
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
            val money = Money(if (e.countAs == CountAs.SPENT) -e.spentMinor else e.amountMinor, e.currency)
            MoneyText(
                money, plus = e.countAs == CountAs.IN || e.refund, color = if (e.countAs == CountAs.IN || e.refund) colours.accText else if (quiet || e.hiddenAt != null) colours.ink3 else colours.ink,
                style = if (quiet || e.hiddenAt != null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.labelLarge,
                secret = Secret.SALARY.takeIf { e.maybeSalary },
            )
            val label = when {
                e.hiddenAt != null -> R.string.hidden
                e.countAs == CountAs.LOAN -> loanText(e)
                e.refund -> R.string.refund
                e.splitMinor > 0 -> R.string.your_share
                uncounted(e) -> R.string.not_counted
                e.countAs != CountAs.TRANSFER -> null
                e.type == EntryKind.CASH_OUT || e.type == EntryKind.ATM_WITHDRAWAL -> R.string.to_cash
                else -> R.string.transfer
            }
            if (label != null) Text(stringResource(label), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
        }
        if (icon != null) Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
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
        else SelectBar(ticked) { picked = emptySet() }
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
    SearchResults(data.lines, data.months, query, rememberTexts(data, senders), Instant.now().dhakaDate()) { nav.open(EntryPlace(it)) }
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
    Well(Modifier.statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp).border(2.dp, colours.accText, RoundedCornerShape(12.dp)), colours.top) {
        Glyph(R.drawable.ic_search, null, Modifier.size(20.dp), colours.ink3)
        Typing(query, stringResource(R.string.search), onChange, Modifier.focusRequester(focus), search = true)
        IconButton(onClose) { Glyph(R.drawable.ic_close, stringResource(R.string.search_close), Modifier.size(20.dp), colours.ink3) }
    }
}

/** Across all cycles (R21), grouped by cycle; each group shows 3 and opens in place, and Earlier starts closed. */
@Composable
private fun SearchResults(lines: List<EntryLine>, months: Months, query: String, texts: EntryTexts, today: LocalDate, onOpen: (Long) -> Unit) {
    val found = remember(lines, query, texts) { lines.filter { it.hiddenAt == null && it.matches(query, texts.title(it)) } }
    var opened by rememberSaveable(query) { mutableStateOf<Set<String>>(emptySet()) }
    val now = months.of(today)
    val last = months.before(now)
    val groups = listOf(
        stringResource(R.string.this_cycle) to found.filter { months.of(it.day) >= now },
        texts.month(last, today) to found.filter { months.of(it.day) == last },
        stringResource(R.string.earlier) to found.filter { months.of(it.day) < last },
    ).filter { it.second.isNotEmpty() }
    val earlier = stringResource(R.string.earlier)
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
        item {
            Text(
                when {
                    query.isBlank() -> stringResource(R.string.search_help)
                    found.isEmpty() -> stringResource(R.string.found_nothing)
                    else -> found.sums().let { stringResource(R.string.found_all, it.count.toLong().lakh(lang), it.out.text(lang)) }
                },
                Modifier.padding(horizontal = 4.dp, vertical = 4.dp), colours.ink2, style = MaterialTheme.typography.labelMedium,
            )
        }
        groups.forEach { (name, on) ->
            val shown = if (name in opened) on else on.take(if (name == earlier) 0 else 3)
            item(name) { GroupHead(name, on.sums().let { stringResource(R.string.found_group, it.count.toLong().lakh(lang), it.out.text(lang)) }) }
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
private fun FilterChips(filter: Filter, texts: EntryTexts, today: LocalDate, onOpen: () -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp),
) {
    // One choice shows by name, more as how many
    @Composable
    fun <T> chip(name: Int, chosen: Set<T>, one: @Composable (T) -> String) =
        Chip(chosen.singleOrNull()?.let { one(it) } ?: (stringResource(name) + if (chosen.isEmpty()) "" else " ${chosen.size.toLong().lakh(lang)}"), chosen.isNotEmpty(), R.drawable.ic_down, onClick = onOpen)
    Chip(timeName(filter, texts, today), true, R.drawable.ic_down, onClick = onOpen)
    if (filter.waiting == null && filter.currency == null || filter.kinds.isNotEmpty()) chip(R.string.kind, filter.kinds) { stringResource(kindName(it)) }
    if (filter.waiting != null) Chip(stringResource(waitingName(filter.waiting)), true, R.drawable.ic_down, onClick = onOpen)
    if (filter.currency != null) Chip(stringResource(R.string.spent_abroad, filter.currency), true, R.drawable.ic_down, onClick = onOpen)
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
                listOf(CountAs.SPENT, CountAs.IN, CountAs.TRANSFER, CountAs.LOAN).forEach { k -> Chip(stringResource(kindName(k)), k in f.kinds, ticks = true) { f = f.copy(kinds = f.kinds.flip(k), waiting = null, currency = null) } }
                listOf(Direction.OUT, Direction.IN).forEach { w -> Chip(stringResource(waitingName(w)), f.waiting == w, ticks = true) { f = f.copy(kinds = emptySet(), waiting = w.takeIf { f.waiting != w }, currency = null) } }
                start.currency?.let { c -> Chip(stringResource(R.string.spent_abroad, c), f.currency == c, ticks = true) { f = f.copy(kinds = emptySet(), waiting = null, currency = c.takeIf { f.currency == null }) } }
                Chip(stringResource(R.string.hidden), hidden, ticks = true) { hidden = !hidden }
            }
            Group(R.string.account) {
                data.accounts.filter { it.isOwn }.forEach { a -> Chip(texts.accountShort(a.id), a.id in f.accounts, ticks = true) { f = f.copy(accounts = f.accounts.flip(a.id)) } }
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
        ) { DateRangePicker(state, Modifier.weight(1f).padding(top = 16.dp)) }
    }
}

@Composable
private fun Group(@StringRes name: Int, chips: @Composable () -> Unit) {
    Text(stringResource(name), Modifier.padding(top = 8.dp), colours.ink3, style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
}

// ---------- Needs a look ----------

/** The cards whose account isn't known (R25), money that may be your own (R24), the SMS no rule could read (R9), and the balances that don't follow (R60). */
@Composable
private fun LookList(data: EntriesData, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav, tagging: Boolean, onTagged: () -> Unit, onNoted: (String) -> Unit, onDismiss: (SmsRow) -> Unit) {
    val today = Instant.now().dhakaDate()
    val salary = remember(data, today) { data.lines.likelySalary(data.accounts, today) }
    val sent = remember(data, today) { data.monthMoney(data.months.of(today), today).sent }
    val less = remember(data, today) { data.lessPay(today) }
    val cash = remember(data, today) { data.cashOut(today) }
    val billToPlace = remember(data, today) { data.billToPlace(today) }
    val twice = remember(data, today) { data.twice(today) }
    val biggest = remember(data.lines) { data.lines.biggest() }
    val tags = tagging && biggest.any { it.newest != null }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    if (data.look + data.asks(today) == 0 && !tags) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Glyph(R.drawable.ic_inbox, null, Modifier.size(32.dp), colours.ink3)
            Text(stringResource(R.string.look_none), fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
        }
        return
    }
    tag?.let { key ->
        CategorySheet(data, texts, db, null, onClose = { tag = null }) { category ->
            tag = null
            scope.launch { db.dao().receiverId(key)?.let { db.tag(it, category, alsoEarlier = true) } }
        }
    }
    val form = guard(Secret.ALL)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (salary.isNotEmpty()) item("salary") {
            IsSalary(salary, texts, onNo = { scope.launch { db.dao().noSalaryQuestion(salary.first().accountId) } }) {
                scope.launch { db.setSalaries(salary.map { it.id }.toSet()) }
                nav.open(SettingsPlace(SettingsPage.MONTH))
            }
        }
        // It's off what's left until you say, so sorting it can give some back
        if (sent > 0) item("sent") {
            Ask(stringResource(R.string.sent_ask, Money(sent).text(lang)), stringResource(R.string.sent_ask_body)) {
                TonalButton(stringResource(R.string.sort_them)) { nav.entries(EntriesView(filter = Filter(When.MONTH, waiting = Direction.OUT, month = data.months.of(today)))) }
            }
        }
        less?.let { (now, last) -> item("pay") {
            val veil = veil(Secret.SALARY)
            Ask(stringResource(R.string.less_pay, veil.of(Money(last.minor - now.minor).text(lang))), stringResource(R.string.less_pay_body)) {
                val note = payNote(data.months.of(today))
                TonalButton(stringResource(R.string.less_pay_plan)) { nav.open(SplitPlace) }
                SecondButton(stringResource(R.string.less_pay_ok)) { onNoted(note) }
            }
        } }
        cash?.let { out -> item("cash") {
            Ask(stringResource(R.string.cash_ask, texts.day(out.day), Money(out.amountMinor).text(lang)), stringResource(R.string.cash_ask_body)) {
                TonalButton(stringResource(R.string.count_title)) { nav.open(CountPlace) }
                SecondButton(stringResource(R.string.not_now)) { onNoted(cashNote(out.id)) }
            }
        } }
        billToPlace?.let { bill -> item("bill") {
            Ask(stringResource(R.string.bill_part_ask, bill.name), stringResource(R.string.bill_part_body)) {
                data.plan?.parts.orEmpty().keys.forEach { id -> TonalButton(texts.category(id)) { scope.launch { db.dao().setBillPart(bill.id, id) } } }
                SecondButton(stringResource(R.string.pocket)) { scope.launch { db.dao().setBillPart(bill.id, Bill.POCKET) } }
            }
        } }
        twice?.let { (hand, told) -> item("twice") {
            val gone = stringResource(R.string.same_gone)
            Ask(stringResource(R.string.same_ask, Money(hand.amountMinor).text(lang)), stringResource(R.string.same_body, texts.day(hand.day), texts.accountShort(told.accountId), texts.title(told))) {
                TonalButton(stringResource(R.string.same_yes)) { nav.undoable(gone, { db.sameSpend(hand, told) }) { db.twoSpends(hand, told) } }
                SecondButton(stringResource(R.string.same_no)) { onNoted(twiceNote(hand, told)) }
            }
        } }
        if (tags) item("tag") {
            TagBiggest(biggest, onTagged) { r ->
                val e = r.newest ?: return@TagBiggest
                // Money sent to a number can be your own or for family, which the entry's page asks (flow E1)
                if (e.type == EntryKind.SEND_MONEY || e.type == EntryKind.TRANSFER) nav.open(EntryPlace(e.id)) else tag = r.key
            }
        }
        items(data.cardsToAsk, key = { "card ${it.id}" }) { CardPanel(it, data, texts, db, nav) }
        items(data.checks.moves, key = { "move ${it.into.id}" }) { MovePanel(it, texts, db, nav) }
        items(data.unread, key = { it.id }) { sms ->
            Panel {
                Text(stringResource(R.string.look_title), Modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                Text(stringResource(R.string.look_body), Modifier.padding(top = 4.dp, bottom = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
                SmsBubble(texts.sender(sms.senderId), texts.at(sms.sentAt), sms.body)
                FlowRow(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) {
                    TonalButton(stringResource(R.string.make_entry)) { form { nav.open(MakePlace(sms.id)) } }
                    SecondButton(stringResource(R.string.dismiss)) { onDismiss(sms) }
                }
            }
        }
        items(data.checks.newGaps, key = { "gap ${it.entryId}" }) { GapPanel(it, texts, db, nav) }
    }
}
