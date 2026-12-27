package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.PaydayAnswer
import io.github.wahidalways.takakothay.core.Totals
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.own
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.tag
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.Serializable

// Home (design/mockups/home-note-colours, the green one) and a category's page (06-home-more: cycles, category). The
// month's answer on top is in Payday.kt. Pace and the changes from last cycle come later. Never your total: that's only
// on My money (owner, 25 Dec).

/** A category in one cycle, "2026-12" (R19). An empty [category] is what isn't tagged yet. As the plan counts it with [part], and as its limit does with [limited] (R35). */
@Serializable
data class CategoryPlace(val category: Long?, val month: String, val part: Boolean = false, val limited: Boolean = false) : NavKey

/** One calm page, like a banknote: the month's answer with two things to do, where it went, and the latest. What waits for you is a dot on its tab, never a card here (owner, 25 Dec). */
@Composable
fun HomeScreen(
    data: EntriesData, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav, onSms: (() -> Unit)?, yours: Yours?, banner: (@Composable () -> Unit)?, onReports: (() -> Unit)?, onHide: (Boolean) -> Unit, onNote: suspend (String, on: Boolean) -> Unit,
) = Column(Modifier.fillMaxSize().background(colours.nav)) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val months = data.months
    val now = months.of(today)
    // Empty is the open cycle, whichever that is by the time you come back
    var past by rememberSaveable { mutableStateOf<YearMonth?>(null) }
    val month = past ?: now
    val open = past == null
    var cycles by rememberSaveable { mutableStateOf(false) }
    val lines = remember(data, month) { data.lines.filter { it.hiddenAt == null && months.of(it) == month } }
    // By its day, so a salary that counts for next month is still the latest today
    val latest = remember(data, month) { data.lines.filter { it.hiddenAt == null && months.of(it.day) == month && !(data.own && it.type.fromCount) }.take(3) }
    val totals = remember(lines, data.categories) { lines.totals(month, months, data.categories.toCore()) }
    // Only this month can still last or not
    val answer = remember(data, today, past) { if (past == null) data.monthAnswer(today) else null }
    val money = remember(data, today) { data.monthMoney(now, today) }
    val parts = remember(data, today) { data.parts(now, today) }
    val notHere = remember(data, today) { data.shortNow(today) }
    val asked = remember(data) { data.daily.waiting(LocalDateTime.now(DHAKA)) }.firstOrNull()
    // What went past a part comes out of your own spending
    val forPocket = money.toUse(data.plan) - parts.sumOf { it.planned }
    val pocketSpent = money.spent - parts.sumOf { minOf(it.used, it.planned) }
    var how by rememberSaveable { mutableStateOf(false) }
    var affording by rememberSaveable { mutableStateOf(false) }
    var waiting by rememberSaveable { mutableStateOf(false) }
    var paid by rememberSaveable { mutableStateOf(false) }
    val secrets = LocalSecrets.current
    val tells = money.tellsIncome(data.plan)
    // Your own spending once you have a plan, and else what you spent. What would tell a hidden salary stays away (R42)
    val pocket = answer.takeUnless { data.plan == null || Secret.SALARY in secrets && tells }
    // Both answer to amounts you try, so with your salary hidden they'd let anyone guess it
    // Lines you put away for this month, from what they open (owner, 27 Dec). Going over is news again after it only looked likely
    val late = remember(data, today) { data.salaryLate(today) }
    val paceNote = homeNote(if (pocket != null && pocket.free.minor < 0) "over" else "soon", month)
    val hereNote = homeNote(if (late) "salary" else "money", month)
    val quiet = stringResource(R.string.note_quiet)
    val shut = { note: String -> nav.undoable(quiet, { onNote(note, true) }) { onNote(note, false) } }
    val planGuard = guard(Secret.SALARY)
    val affordGuard = affordGuard(tells)
    val plan = toSplit(data, nav)
    // Nothing at all yet: one thing to do, in place of an empty list
    val fresh = open && remember(data) { data.lines.none { it.hiddenAt == null && !it.type.fromCount } }
    val adding = rememberSaveable { mutableStateOf(false) }
    // The quick start you tapped, by its category's key
    var quick by rememberSaveable { mutableStateOf<String?>(null) }
    // Another cycle starts at the top
    val list = key(month.toString()) { rememberLazyListState() }
    // Off the top, and past the big figure
    val scrolled = list.scrolled()
    val high = with(LocalDensity.current) { 100.dp.roundToPx() }
    val passed by remember(list, high) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > high } }

    LaunchedEffect(nav.tour.on, list) { if (nav.tour.on) { past = null; list.scrollToItem(0) } }

    // The top's waves go on behind this bar
    var bar by remember { mutableIntStateOf(0) }
    NoteRow({ bar = it }, start = 16.dp) {
        // Payday to payday, a month's name doesn't say which days
        MonthTitle(if (data.way == MonthWay.PAYDAY) texts.cycle(month, months, today) else texts.month(month, today), if (pocket == null || !passed || largeText) null else ({
            // The figure goes on up here, small
            val over = pocket.free.minor < 0
            Text(stringResource(if (over) R.string.by_more else R.string.still_left, Money(abs(pocket.free.minor)).text(lang)), color = if (over) Band.short else Band.ink, style = MaterialTheme.typography.bodyMedium.copy(lineHeightStyle = Tight))
        })) { cycles = true }
        Spacer(Modifier.weight(1f))
        Eye(Secret.ALL in secrets, R.string.hide_all_money, R.string.show_all_money, Band.ink, nav, onHide)
        SettingsButton(nav, Band.ink)
    }

    Box(Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 88.dp)) { // the last row clears Add
            item("top") {
                NoteTop(bar, onReports) {
                    if (pocket != null) {
                        val start = data.began(month)
                        val gone = if (pocket.days == 0L) null else (ChronoUnit.DAYS.between(start, today) + 1f) / ChronoUnit.DAYS.between(start, pocket.until)
                        // What's over the plan, or on payday, isn't what you can still spend
                        Box(Modifier.spot(nav.tour, if (pocket.free.minor < 0 || pocket.days == 0L) Spot.SPENT else Spot.LEFT)) { PocketLeft(pocket, forPocket, pocketSpent, gone) { how = true } }
                    } else Box(Modifier.spot(nav.tour, Spot.SPENT)) { SpentSoFar(totals.spent, if (open) today else null, months.start(month), months.end(month), plan.takeIf { open && data.plan == null && yours == null }) }
                    if (open) Ways(if (answer != null && answer.days > 0) ({ affordGuard { affording = true } }) else null, nav.tour) { nav.open(MoneyPlace) }
                    else Spacer(Modifier.height(20.dp))
                }
            }
            // Under the two buttons, so they never move
            if (pocket != null) item("warn") {
                Column {
                    if (paceNote !in data.noted) if (tight(pocket) != null) Warn({ tight(pocket, it).orEmpty() }) { how = true }
                    // No sum with it: that would tell the total (R69)
                    if (notHere && Secret.ALL !in secrets && hereNote !in data.noted) Warn({ stringResource(lateName(data, today)) }, if (late) colours.ink else colours.short) { waiting = true }
                }
            }
            if (fresh) {
                item("start") { StartOne(data, { quick = it; adding.value = true }, nav.tour, onSms) }
                return@LazyColumn
            }
            if (banner != null) item("sms") { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) { banner() } }
            if (open && asked != null) item("daily") { Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)) { AskDaily(asked.first, asked.second, today, data, texts, db, nav) } }
            if (yours != null && open) item("yours") { MakeYours(yours, data, today, plan, nav) }
            if (totals.spent.minor > 0) item("went") {
                Went(totals, texts, { nav.open(WentPlace(month.toString())) }, { nav.open(EntryPlace(lines.first { it.type == EntryKind.CASH_NOT_ITEMISED }.id)) }) { nav.open(CategoryPlace(it, month.toString())) }
            }
            item("latest") {
                Column {
                    HomeHead(R.string.latest) { nav.entries(EntriesView(filter = if (open) Filter() else Filter(When.MONTH, month = month))) }
                    if (latest.isEmpty()) Column(Modifier.padding(horizontal = 24.dp)) {
                        Text(stringResource(R.string.no_entries), style = MaterialTheme.typography.labelLarge)
                        Text(stringResource(R.string.none_body), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
                    }
                    latest.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
                        Box(Modifier.padding(horizontal = 8.dp)) { EntryRow(e, texts, today = today, icon = iconOf(e, data)) { nav.open(EntryPlace(e.id)) } }
                    }
                }
            }
        }
        val start = QUICK.firstOrNull { it.first == quick }?.let { (key, name) -> data.starter(key)?.let { Begin(stringResource(name), it.id) } }
        PlusAdd(data, senders, db, scope, nav, adding, button = !fresh, small = scrolled, begin = start)
        LaunchedEffect(adding.value) { if (!adding.value) quick = null }
    }

    if (how && pocket != null) HowSheet(pocket, pocket.own(forPocket, pocketSpent, money.sent, parts.firstOrNull { p -> data.categories.any { it.id == p.category && it.builtInKey == "family" } }), parts.isNotEmpty(), nav, now, plan, if (data.bills.isEmpty()) ({ nav.open(BillFormPlace()) }) else null, if (tight(pocket) != null && paceNote !in data.noted) ({ shut(paceNote) }) else null) { how = false }
    if (affording && answer != null) Affording(data, answer, today, nav) { affording = false }
    if (waiting) NotHereSheet(data, today, nav, { waiting = false; shut(hereNote) }, { waiting = false; paid = true }, { waiting = false; planGuard { nav.open(SettingsPlace(SettingsPage.MONTH)) } }) { waiting = false }
    if (paid) CashSheet(data, texts, db, scope, pay = true, nav = nav) { paid = false }
    if (cycles) CyclesSheet(data, month, texts, today, onClose = { cycles = false }) { past = it.takeIf { m -> m != now } }
}

/** Who may ask Can I afford it?: when the month [tells] what came in, its answers would give away a hidden salary. */
@Composable
internal fun affordGuard(tells: Boolean): (() -> Unit) -> Unit = if (tells) salaryGuard() else guard(Secret.ALL)

/** Can I afford it?, over the page that asked: open it through [affordGuard]. [answer] is this month's. */
@Composable
internal fun Affording(data: EntriesData, answer: PaydayAnswer, today: LocalDate, nav: Nav, onClose: () -> Unit) {
    val now = data.months.of(today)
    val secrets = LocalSecrets.current
    val hides = Secret.BALANCE in secrets || LocalUnwarned.current
    val money = remember(data, today) { data.monthMoney(now, today) }
    val forPocket = money.toUse(data.plan) - remember(data, today) { data.parts(now, today) }.sumOf { it.planned }
    val planGuard = guard(Secret.SALARY)
    // You've proved it's you, so its answer shows
    CompositionLocalProvider(LocalSecrets provides secrets - Secret.ALL) {
        val told = money.tellsIncome(data.plan) || Secret.SALARY !in secrets
        // What your goals have, or this month still gives them, buys nothing else
        val held = remember(data, today) { data.goalsHold(now) }
        val spare = money.spare(data.plan)
        val room = if (told) remember(data, today) { data.goalRoom(today) } else null
        AffordSheet(
            answer, forPocket, if (told) (spare - held).coerceAtLeast(0) else 0, now, data.lateIn(today),
            room?.takeIf { it > 0 } ?: if (told) remember(data, today) { (data.usuallyLeft(today) - data.goalsEach(now)).coerceAtLeast(0) } else 0, remember(data, today) { data.shortNow(today) },
            data.theirs.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.afford_theirs, Money(it.sumOf { d -> d.money.minor }).text(lang), whose(it)) },
            data.freeSavings?.coerceAtLeast(0), hides, data.goals.any { it.has > 0 },
            money.aside(data.plan) + minOf(answer.free.minor, 0), room, { onClose(); planGuard { nav.open(SplitPlace(it)) } }, { onClose(); planGuard { nav.open(it) } }, onClose,
        )
    }
}

/** What you spent, for a past month or while there's no plan. [today] is empty for a past one, [end] until the next payday comes, and [onPlan] once you have a plan. */
@Composable
internal fun SpentSoFar(spent: Money, today: LocalDate?, start: LocalDate, end: LocalDate?, onPlan: (() -> Unit)?, size: TextUnit = 68.sp) = Column(Modifier.padding(horizontal = 24.dp)) {
    Text(stringResource(if (today == null) R.string.spent else R.string.spent_so_far), Modifier.padding(top = 4.dp), Band.ink2)
    MoneyFigure(spent, Modifier.padding(top = 8.dp), colour = Band.ink, unit = Band.ink2, size = size, exact = false)
    if (today != null) Text(dayOf(today, start, end), Modifier.padding(top = 4.dp), Band.ink2)
    if (onPlan != null) Row(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onPlan).heightIn(min = 48.dp).padding(end = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Text(stringResource(R.string.plan_month), color = Band.bright, fontWeight = FontWeight.Medium)
        Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), Band.bright)
    }
}

@Composable
private fun dayOf(today: LocalDate, start: LocalDate, end: LocalDate?): String = (ChronoUnit.DAYS.between(start, today) + 1).lakh(lang).let { day ->
    if (end == null) stringResource(R.string.day_n, day) else stringResource(R.string.day_of, day, (ChronoUnit.DAYS.between(start, end) + 1).lakh(lang))
}

/** Can I afford it?, while the month can still answer, and My money: side by side, or under each other in large text (Q8). */
@Composable
private fun Ways(onAfford: (() -> Unit)?, tour: Tour, onMoney: () -> Unit) {
    val ways = listOfNotNull(onAfford?.let { Triple(R.drawable.ic_bag, R.string.afford, it) }, Triple(R.drawable.ic_wallet, R.string.my_money, onMoney))
    val space = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 12.dp)
    fun Modifier.lit(name: Int) = if (name == R.string.afford) spot(tour, Spot.AFFORD) else this
    if (largeText) Column(space, Arrangement.spacedBy(10.dp)) { ways.forEach { (icon, name, onTap) -> Way(icon, name, Modifier.fillMaxWidth().lit(name), onTap) } }
    else Row(space.height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) { ways.forEach { (icon, name, onTap) -> Way(icon, name, Modifier.weight(1f).fillMaxHeight().lit(name), onTap) } }
}

@Composable
internal fun Way(@DrawableRes icon: Int, @StringRes name: Int, modifier: Modifier, onTap: () -> Unit) {
    val ink = colours.onBandCtr
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(colours.bandCtr).clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        Glyph(icon, null, Modifier.size(20.dp), ink)
        Text(stringResource(name), color = ink, fontWeight = FontWeight.Medium)
    }
}

@StringRes
private fun lateName(data: EntriesData, today: LocalDate) = if (!data.salaryLate(today)) R.string.not_here else if (data.salaryCame(today)) R.string.not_here_one else R.string.not_here_salary

/** What you can do about a salary, or other money of the plan, that isn't here (design/mockups/home-two-lines-note, owner 27 Dec). [onQuiet] puts its line away, [onPaid] writes it down as cash, and [onDay] opens what its day is told by. */
@Composable
private fun NotHereSheet(data: EntriesData, today: LocalDate, nav: Nav, onQuiet: () -> Unit, onPaid: () -> Unit, onDay: () -> Unit, onClose: () -> Unit) = Sheet(onClose) { answer ->
    SheetTitle(stringResource(lateName(data, today)))
    if (data.salaryLate(today)) AboutSalary(data, today, nav, answer, onPaid, onDay, onClose)
    else {
        Text(stringResource(R.string.not_here_why), Modifier.padding(top = 4.dp, bottom = 8.dp), colours.ink2)
        HorizontalDivider(color = colours.rule)
        Sum(stringResource(R.string.not_here_see), null, stringResource(R.string.not_here_see_small)) { answer { onClose(); nav.open(MoneyPlace) } }
    }
    QuietButton(stringResource(R.string.note_shut), Modifier.fillMaxWidth().padding(top = 8.dp)) { answer(onQuiet) }
}

@Composable
private fun AboutSalary(data: EntriesData, today: LocalDate, nav: Nav, answer: (() -> Unit) -> Unit, onPaid: () -> Unit, onDay: () -> Unit, onClose: () -> Unit) {
    // The day alone would tell when you're paid (R42)
    val hidden = Secret.SALARY in LocalSecrets.current
    val due = if (hidden) null else data.salaryDue(today)
    Text(
        listOfNotNull(due?.let { stringResource(if (it < today) R.string.salary_was_due else R.string.salary_is_due, it.shortText(lang)) }, stringResource(R.string.salary_wait)).joinToString(" "),
        Modifier.padding(top = 4.dp, bottom = 8.dp), colours.ink2,
    )
    HorizontalDivider(color = colours.rule)
    // From any month, as one nobody marked may be in the month before
    Sum(stringResource(R.string.salary_came), null, stringResource(R.string.salary_came_small)) { answer { onClose(); nav.entries(EntriesView(filter = Filter(kinds = setOf(CountAs.IN)))) } }
    HorizontalDivider(color = colours.rule)
    Sum(stringResource(R.string.salary_cash), null, stringResource(R.string.salary_cash_small)) { answer(onPaid) }
    // With salaries marked, their days tell the next one. That page has none of it while your salary is hidden
    val said = data.own && data.lines.none { it.isSalary && it.hiddenAt == null }
    if (!hidden) HorizontalDivider(color = colours.rule)
    if (!hidden) Sum(stringResource(if (said) R.string.salary_day else R.string.salary_past), null, stringResource(if (said) R.string.salary_day_small else R.string.salary_past_small)) { answer(onDay) }
}

/** What needs a look, in amber, or in [colour] when it's only news. */
@Composable
private fun Warn(text: @Composable (Veil) -> String, colour: Color = colours.short, onTap: () -> Unit) = Column {
    Row(Modifier.clickable(role = Role.Button, onClick = onTap).fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 24.dp, vertical = 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        VeilText(null, Modifier.weight(1f), colour, LocalTextStyle.current.copy(fontWeight = FontWeight.Medium), text)
        Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colour)
    }
    HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
}

/** A part of Home, with all of it a tap away. */
@Composable
private fun HomeHead(@StringRes text: Int, onAll: () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(text), Modifier.weight(1f).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    LinkText(stringResource(R.string.see_all), colours.accText, onTap = onAll)
}

/** Where it went at a glance: one bar, and the three biggest by name, each a tap from its own page. What's left of the bar is the rest. */
@Composable
private fun Went(totals: Totals, texts: EntryTexts, onAll: () -> Unit, onCount: () -> Unit, onCategory: (Long?) -> Unit) = Column {
    val all = totals.byCategory.entries.map { (id, sum) -> Triple(id?.let(texts::category) ?: stringResource(R.string.no_category), sum.minor) { onCategory(id) } }
        .plus(Triple(stringResource(R.string.cash_not_itemised), totals.notItemised.minor, onCount)).filter { it.second > 0 }.sortedByDescending { it.second }
    val shades = listOf(colours.first, colours.second, colours.third)
    HomeHead(R.string.where_went, onAll)
    // The names below say it, so TalkBack skips this
    Row(Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(20.dp), Arrangement.spacedBy(2.dp)) {
        all.take(3).forEachIndexed { i, (_, minor, _) -> Box(Modifier.weight(minor.toFloat()).widthIn(min = 4.dp).fillMaxHeight().background(shades[i]).engraved()) }
        val rest = all.drop(3).sumOf { it.second }
        if (rest > 0) Box(Modifier.weight(rest.toFloat()).widthIn(min = 4.dp).fillMaxHeight().background(colours.rest).engraved())
    }
    // Three equal parts, so the latest stay in sight (design/mockups/home-cats-note, owner 27 Dec). Large text needs a row each (Q8)
    if (largeText) all.take(3).forEachIndexed { i, (name, minor, onTap) -> PlainRow(name, null, minor, true, lead = { Box(Modifier.padding(end = 10.dp).size(8.dp).background(shades[i])) }, onTap = onTap) }
    else Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp)) {
        all.take(3).forEachIndexed { i, (name, minor, onTap) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(shades[i]))
                    Text(name, color = colours.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
                MoneyText(Money(minor), style = MaterialTheme.typography.labelLarge.copy(fontSize = 18.sp, lineHeight = 24.sp))
            }
        }
        // One or two keep their places
        repeat(3 - all.size) { Spacer(Modifier.weight(1f)) }
    }
    Gap()
}

/** An entry's picture in a list: its category's, people for a loan, or which way the money went. */
@DrawableRes
internal fun iconOf(e: EntryLine, data: EntriesData): Int = if (e.countAs == CountAs.LOAN) R.drawable.ic_people else data.categories.firstOrNull { it.id == e.categoryId }?.let { iconOf(it.builtInKey) } ?: if (e.direction == Direction.IN) R.drawable.ic_in else R.drawable.ic_out

/** A category's own picture, and a tag for one you made. */
@DrawableRes
internal fun iconOf(builtInKey: String?): Int = when (builtInKey) {
    "food" -> R.drawable.ic_cat_food
    "groceries" -> R.drawable.ic_cat_groceries
    "transport" -> R.drawable.ic_cat_transport
    "bills" -> R.drawable.ic_cat_bills
    "recharge" -> R.drawable.ic_phone
    "shopping" -> R.drawable.ic_bag
    "health" -> R.drawable.ic_cat_health
    "education" -> R.drawable.ic_cat_education
    "family" -> R.drawable.ic_people
    "fees" -> R.drawable.ic_cat_fees
    "saved" -> R.drawable.ic_wallet
    "snacks" -> R.drawable.ic_cat_snacks
    "breakfast" -> R.drawable.ic_cat_breakfast
    "lunch" -> R.drawable.ic_cat_lunch
    "dinner" -> R.drawable.ic_cat_dinner
    "fuel" -> R.drawable.ic_cat_fuel
    "rent" -> R.drawable.ic_cat_rent
    "house" -> R.drawable.ic_cat_house
    "help" -> R.drawable.ic_cat_help
    "clothes" -> R.drawable.ic_cat_clothes
    "care" -> R.drawable.ic_cat_care
    "sports" -> R.drawable.ic_cat_sports
    "gadgets" -> R.drawable.ic_cat_gadgets
    "subscriptions" -> R.drawable.ic_cat_subscriptions
    "fun" -> R.drawable.ic_cat_fun
    "trips" -> R.drawable.ic_cat_trips
    "children" -> R.drawable.ic_cat_children
    "gifts" -> R.drawable.ic_cat_gifts
    "giving" -> R.drawable.ic_cat_giving
    else -> R.drawable.ic_tag
}

/** "Is this your salary?" (R26, flow C1), once: Yes leads to how you count a month, No isn't asked again for that account. */
@Composable
internal fun IsSalary(on: List<EntryLine>, texts: EntryTexts, onNo: () -> Unit, onYes: () -> Unit) = Panel {
    Text(stringResource(R.string.salary_ask), Modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    VeilText(Secret.SALARY, Modifier.padding(top = 4.dp), colours.ink2, MaterialTheme.typography.bodyMedium) { salaryLines(on, texts, it) }
    FlowRow(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) {
        TonalButton(stringResource(R.string.yes), onClick = onYes)
        SecondButton(stringResource(R.string.no), onClick = onNo)
    }
}

/** What "Make it yours" knows: whether you type everything yourself, whether the biggest receivers still wait for a tag, and whether there's a backup. [onClose] ends it for good. */
class Yours(val own: Boolean, val tagging: Boolean, val backedUp: Boolean, val onClose: () -> Unit)

/** What setup left for later (flow A1 step 8): what's done, small, and under it what's still to do, the next one first. It goes once all are done, or with its X. */
@Composable
private fun MakeYours(yours: Yours, data: EntriesData, today: LocalDate, onPlan: () -> Unit, nav: Nav) {
    val biggest = remember(data, today) { data.toTag(today) }
    val plan = YoursRow(R.drawable.ic_plan, stringResource(R.string.plan_month), R.string.yours_plan, data.said != null, onPlan)
    val rows = if (yours.own) listOf(plan, YoursRow(R.drawable.ic_cat_bills, stringResource(R.string.yours_bills), R.string.yours_bills_why, data.bills.isNotEmpty()) { nav.open(BillFormPlace()) }, backup(yours, nav))
    else listOfNotNull(
        if (biggest.isEmpty()) null
        else YoursRow(R.drawable.ic_tag, stringResource(R.string.tag_biggest), R.string.yours_tag, !yours.tagging || biggest.all { it.newest == null }) { nav.open(LookPlace("tag")) },
        plan, backup(yours, nav),
    )
    val (done, open) = rows.partition { it.done }
    LaunchedEffect(open.isEmpty()) { if (open.isEmpty()) yours.onClose() }
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.make_yours), Modifier.weight(1f).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.tag_done, done.size.toLong().lakh(lang), rows.size.toLong().lakh(lang)), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
            IconButton(yours.onClose) { Glyph(R.drawable.ic_close, stringResource(R.string.close_it), Modifier.size(18.dp)) }
        }
        // The same count, to see at once
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 6.dp), Arrangement.spacedBy(6.dp)) {
            rows.indices.forEach { i -> Box(Modifier.weight(1f).height(4.dp).background(if (i < done.size) colours.accText else colours.rule2, RoundedCornerShape(2.dp))) }
        }
        done.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.size(22.dp), Alignment.Center) { Glyph(R.drawable.ic_check, stringResource(R.string.is_done), Modifier.size(18.dp), colours.accText) }
                Text(row.title, color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
            }
        }
        open.forEachIndexed { i, row ->
            Row(
                Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (i == 0) colours.raised else Color.Transparent).clickable(role = Role.Button, onClick = row.onTap).heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Glyph(row.icon, null, Modifier.size(22.dp), colours.accText)
                Column(Modifier.weight(1f)) {
                    // The next one stands out
                    Text(row.title, fontWeight = if (i == 0) FontWeight.Medium else null)
                    Text(stringResource(row.why), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
                }
                Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
            }
        }
        Spacer(Modifier.height(8.dp))
        Gap()
    }
}

@Composable
private fun backup(yours: Yours, nav: Nav) = YoursRow(R.drawable.ic_folder, stringResource(R.string.keep_title), R.string.yours_backup, yours.backedUp) { nav.open(SettingsPlace(SettingsPage.BACKUP)) }

private class YoursRow(@DrawableRes val icon: Int, val title: String, @StringRes val why: Int, val done: Boolean, val onTap: () -> Unit)

/** The quick starts, by their category's key, and what each is called. */
private val QUICK = listOf("snacks" to R.string.part_tea, "transport" to R.string.part_rickshaw, "groceries" to R.string.cat_groceries)

/** One of the app's own categories, unless you turned it off. */
private fun EntriesData.starter(key: String) = offered.firstOrNull { it.builtInKey == key }

/** Home with nothing on it yet. [onAdd] gets the quick start you tapped, or nothing. [onSms] is there while the app can't read SMS. */
@Composable
private fun StartOne(data: EntriesData, onAdd: (String?) -> Unit, tour: Tour, onSms: (() -> Unit)?) = Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp)) {
    Text(stringResource(R.string.start_one), Modifier.semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    Text(stringResource(R.string.start_one_body), Modifier.padding(top = 4.dp), colours.ink2)
    Row(Modifier.padding(vertical = 16.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
        QUICK.filter { data.starter(it.first) != null }.forEach { (key, name) ->
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(colours.raised).clickable(role = Role.Button) { onAdd(key) }.heightIn(min = 68.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                Glyph(iconOf(key), null, Modifier.size(24.dp), colours.accText)
                Text(stringResource(name), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }
    }
    MainButton(stringResource(R.string.start_one_add), Modifier.fillMaxWidth().spot(tour, Spot.ADD)) { onAdd(null) }
    if (onSms != null) QuietButton(stringResource(R.string.start_one_sms), Modifier.fillMaxWidth(), onSms)
}

/** The first-time card (flow A1 step 10): a few tags make the chart useful straight away. It goes once all are tagged, or with its X. */
@Composable
internal fun TagBiggest(biggest: List<ToTag>, onClose: () -> Unit, onTag: (ToTag) -> Unit) = Panel(padding = PaddingValues(bottom = 8.dp)) {
    Row(Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp)) {
        Column(Modifier.weight(1f).padding(top = 10.dp)) {
            Text(stringResource(R.string.tag_biggest), Modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.tag_biggest_body), Modifier.padding(top = 2.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
            val done = biggest.count { it.newest == null }
            if (done > 0) Text(stringResource(R.string.tag_done, done.toLong().lakh(lang), biggest.size.toLong().lakh(lang)), Modifier.padding(top = 4.dp), colours.accText, style = MaterialTheme.typography.labelMedium)
        }
        IconButton(onClose) { Glyph(R.drawable.ic_close, stringResource(R.string.close_it), Modifier.size(20.dp)) }
    }
    biggest.filter { it.newest != null }.forEachIndexed { i, r ->
        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colours.rule)
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.say_why), role = Role.Button) { onTag(r) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(r.name)
                Text(entries(r.count) + ", " + r.money.text(lang), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
            }
            SayMark()
        }
    }
}

// ---------- Where it went ----------

/** One month's "Where it went", from its row on Home. */
@Serializable
data class WentPlace(val month: String) : NavKey

/** What a month spent, by category, and under it what's in neither sum (R18). */
@Composable
fun WentScreen(data: EntriesData, place: WentPlace, senders: Map<String, Sender>, nav: Nav) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val months = data.months
    var month by rememberSaveable { mutableStateOf(YearMonth.parse(place.month)) }
    val now = months.of(today)
    val open = month == now
    val secrets = LocalSecrets.current
    val categories = remember(data.categories) { data.categories.toCore() }
    val lines = remember(data, month) { data.lines.filter { it.hiddenAt == null && months.of(it) == month } }
    val totals = remember(lines, categories) { lines.totals(month, months, categories) }
    val last = remember(data, month, today) { data.lines.before(month, months, today.takeIf { open }).totals(months.before(month), months, categories) }
    val own = lines.counted(month, months).filter { it.countAs == CountAs.TRANSFER }.sumOf { it.amountMinor }
    // Already here, but next month's
    val ahead = if (open) data.lines.filter { it.hiddenAt == null && it.currency == Money.BDT && months.of(it) > now } else emptyList()
    val apart = listOfNotNull(
        ahead.firstOrNull()?.let { months.of(it) }?.let { m -> Apart(stringResource(R.string.salary_for, texts.month(m, today)), ahead.filter { months.of(it) == m }.sumOf { it.amountMinor }, Filter(When.MONTH, month = m), Secret.SALARY) },
        Apart(stringResource(R.string.savings), totals.saved.minor, Filter(categories = categories.savings)),
        Apart(stringResource(R.string.back_invested), lines.filter { it.currency == Money.BDT }.sumOf { it.backMinor ?: 0 }, Filter(back = true)),
        Apart(stringResource(R.string.sent_waiting), totals.sentWaiting.minor, Filter(waiting = Direction.OUT)),
        Apart(stringResource(R.string.got_waiting), totals.gotWaiting.minor, Filter(waiting = Direction.IN), Secret.SALARY),
        Apart(stringResource(R.string.lent_or_for), lines.filter { it.countAs == CountAs.LOAN && it.direction == Direction.OUT }.sumOf { it.amountMinor }, Filter(kinds = setOf(CountAs.LOAN))),
        Apart(stringResource(R.string.own_transfers), own, Filter(kinds = setOf(CountAs.TRANSFER))),
    ).plus(
        // Not in Spent until other currencies come with their rates (R63)
        lines.filter { it.currency != Money.BDT && it.countAs == CountAs.SPENT && it.direction == Direction.OUT }.groupBy { it.currency }.map { (c, on) -> Apart(stringResource(R.string.spent_abroad, c), on.sumOf { it.amountMinor }, Filter(currency = c), currency = c) },
    ).filter { it.minor > 0 && (it.secret == null || it.secret !in secrets) }

    NotePage(stringResource(R.string.where_went), null, nav, { MonthLink(data, month, texts, today) { month = it } }, top = {
        SpentTop(totals.spent.minor, last.spent.minor, open)
        Spacer(Modifier.height(16.dp))
    }) {
        val all = totals.byCategory.entries.filter { it.value.minor > 0 }.sortedByDescending { it.value.minor }
        val most = maxOf(all.firstOrNull()?.value?.minor ?: 0, totals.notItemised.minor)
        item("air") { Spacer(Modifier.height(8.dp)) }
        if (most == 0L) item("none") { Text(stringResource(R.string.none_spent), Modifier.padding(24.dp), colours.ink2) }
        itemsIndexed(all, key = { _, (id, _) -> "c$id" }) { i, (id, sum) ->
            val row = data.categories.firstOrNull { it.id == id }
            ShareRow(
                if (row == null) R.drawable.ic_tag else iconOf(row.builtInKey), row?.let(texts::category) ?: stringResource(R.string.not_tagged_yet), sum.minor, most,
                listOf(colours.first, colours.second, colours.third).getOrElse(i) { colours.rest }, first = i == 0, small = if (last.spent.minor > 0) ({ change(it, sum.minor, last.byCategory[id]?.minor ?: 0, open) }) else null,
            ) { nav.open(CategoryPlace(id, month.toString())) }
        }
        // It has no category (R22), so it opens the count that found it
        if (totals.notItemised.minor > 0) item("count") {
            ShareRow(R.drawable.ic_wallet, stringResource(R.string.cash_not_itemised), totals.notItemised.minor, most, colours.rest, first = all.isEmpty(), small = { stringResource(R.string.from_count) }) {
                nav.open(EntryPlace(lines.first { it.type == EntryKind.CASH_NOT_ITEMISED }.id))
            }
        }
        if (apart.isNotEmpty()) item("apart") {
            Column {
                Gap()
                PartHead(stringResource(R.string.not_in_spent))
                apart.forEachIndexed { i, a -> PlainRow(a.name, null, a.minor, i == 0, a.secret, currency = a.currency) { nav.entries(EntriesView(filter = if (open) a.filter else a.filter.copy(time = When.MONTH, month = month))) } }
            }
        }
    }
}

/** A sum that isn't spending, with its list. */
private class Apart(val name: String, val minor: Long, val filter: Filter, val secret: Secret? = null, val currency: String = Money.BDT)

/** Which month a page shows, and the way to another. */
@Composable
private fun MonthLink(data: EntriesData, month: YearMonth, texts: EntryTexts, today: LocalDate, onPick: (YearMonth) -> Unit) {
    var cycles by rememberSaveable { mutableStateOf(false) }
    NoteLink(if (data.way == MonthWay.PAYDAY) texts.cycle(month, data.months, today) else texts.month(month, today), R.drawable.ic_down) { cycles = true }
    if (cycles) CyclesSheet(data, month, texts, today, onClose = { cycles = false }, onPick = onPick)
}

/** What was spent, and beside it how that differs from the month [before], which is 0 when there's nothing to compare with (R54). */
@Composable
private fun SpentTop(minor: Long, before: Long, open: Boolean) = Column(Modifier.padding(horizontal = 24.dp)) {
    val differs = @Composable { modifier: Modifier, side: Alignment.Horizontal ->
        Column(modifier, horizontalAlignment = side) {
            val by = minor - before
            VeilText(null, color = Band.ink, style = MaterialTheme.typography.titleLarge) { if (by == 0L) stringResource(R.string.same) else stringResource(if (by < 0) R.string.by_less else R.string.by_more, it.of(Money(abs(by)).text(lang))) }
            Text(stringResource(if (by == 0L) (if (open) R.string.as_by_now else R.string.as_before) else if (open) R.string.than_by_now else R.string.than_before), color = Band.ink2, style = MaterialTheme.typography.labelMedium, textAlign = if (side == Alignment.End) TextAlign.End else null)
        }
    }
    Text(stringResource(if (open) R.string.spent_this_month else R.string.spent), Modifier.padding(top = 4.dp), Band.ink2)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        MoneyFigure(Money(minor), Modifier.weight(1f), colour = Band.ink, unit = Band.ink2, size = 60.sp, exact = false)
        if (before > 0 && !largeText) differs(Modifier.widthIn(max = 160.dp), Alignment.End)
    }
    if (before > 0 && largeText) differs(Modifier.padding(top = 4.dp), Alignment.Start)
}

/** "Tk 320 less than last month". */
@Composable
private fun change(veil: Veil, minor: Long, before: Long, open: Boolean): String = when {
    before == 0L -> stringResource(if (open) R.string.none_by_now else R.string.none_before)
    minor == before -> stringResource(if (open) R.string.same_last else R.string.same_before)
    else -> stringResource(if (minor < before) (if (open) R.string.less_last else R.string.less_before) else if (open) R.string.more_last else R.string.more_before, veil.of(Money(abs(minor - before)).text(lang)))
}

/** A name and its sum, and that as a bar against the [most]. */
@Composable
internal fun ShareRow(@DrawableRes icon: Int?, name: String, minor: Long, most: Long, colour: Color, first: Boolean, small: (@Composable (Veil) -> String)?, secret: Secret? = null, onTap: () -> Unit) = Column {
    if (!first) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).padding(horizontal = 24.dp, vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        if (icon != null) Glyph(icon, null, Modifier.size(24.dp), colours.accText)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f).padding(end = 8.dp), style = LocalTextStyle.current.copy(lineHeightStyle = Tight))
                MoneyText(Money(minor), style = MaterialTheme.typography.labelLarge.copy(lineHeightStyle = Tight), secret = secret)
                Glyph(R.drawable.ic_right, null, Modifier.padding(start = 4.dp).size(16.dp), colours.ink3)
            }
            // Beside the others its length would tell
            if (!gone(secret)) Spacer(Modifier.padding(top = 6.dp).fillMaxWidth((minor.toFloat() / most).coerceIn(0.01f, 1f)).height(5.dp).background(colour).engraved())
            if (small != null) VeilText(null, Modifier.padding(top = 4.dp), colours.ink3, MaterialTheme.typography.bodyMedium.copy(lineHeightStyle = Tight), small)
        }
    }
}

/** A name and its sum on one line, with [small] under the name and [lead] before it. */
@Composable
internal fun PlainRow(
    name: String, small: String?, minor: Long?, first: Boolean, secret: Secret? = null, smallColour: Color = colours.ink3, currency: String = Money.BDT, lead: (@Composable RowScope.() -> Unit)? = null, onHold: (() -> Unit)? = null, onTap: (() -> Unit)?,
) = Column {
    if (!first) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
    Row(Modifier.fillMaxWidth().then(if (onTap == null) Modifier else Modifier.combinedClickable(role = Role.Button, onLongClick = onHold, onClick = onTap)).heightIn(min = 48.dp).padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        lead?.invoke(this)
        Column(Modifier.weight(1f).padding(end = 8.dp), Arrangement.spacedBy(2.dp)) {
            Text(name, style = LocalTextStyle.current.copy(lineHeightStyle = Tight))
            if (small != null) Text(small, color = smallColour, style = MaterialTheme.typography.bodyMedium.copy(lineHeightStyle = Tight))
        }
        if (minor != null) MoneyText(Money(minor, currency), style = MaterialTheme.typography.labelLarge, secret = secret)
        // The room stays, so the amounts line up
        if (onTap != null) Glyph(R.drawable.ic_right, null, Modifier.padding(start = 4.dp).size(16.dp), colours.ink3) else Spacer(Modifier.size(20.dp, 16.dp))
    }
}

/** What a part of the page is, with a word about it [after]. */
@Composable
internal fun PartHead(text: String, after: String? = null) = FlowRow(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
    Text(text, Modifier.padding(end = 12.dp).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    if (after != null) Text(after, color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
}

/** [PartHead] with a word to tap at its end. */
@Composable
internal fun LinkHead(text: String, link: String, onTap: () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    LinkText(link, colours.accText, arrow = false, onTap)
}

/** Short facts on one line: "In 5 days, the amount changes". */
internal fun List<String>.inOneLine(): String = mapIndexed { i, s -> if (i == 0) s else s.replaceFirstChar(Char::lowercase) }.joinToString(", ")

/** The line between two parts of a page. */
@Composable
internal fun Gap() = Spacer(Modifier.fillMaxWidth().height(7.dp).background(colours.rule.copy(alpha = colours.rule.alpha * 0.6f)))

// ---------- Small parts ----------

/** `.link`, without its arrow where a tap stays on the page. */
@Composable
internal fun LinkText(text: String, colour: Color, arrow: Boolean = true, onTap: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp).padding(start = 12.dp, end = 8.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
) {
    Text(text, color = colour, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    if (arrow) Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colour)
}

// ---------- The cycle switcher ----------

/** `.sheet.cys` (R18): every cycle with entries, newest first, and this one. How each one lasted comes with M2's balances, the year in M4. */
@Composable
internal fun CyclesSheet(data: EntriesData, chosen: YearMonth, texts: EntryTexts, today: LocalDate, onClose: () -> Unit, onPick: (YearMonth) -> Unit) = Sheet(onClose) { answer ->
    val cycles = remember(data, today) {
        val by = data.lines.filter { it.hiddenAt == null }.groupBy { data.months.of(it) }
        (by.keys + data.months.of(today)).sortedDescending().map { it to by[it].orEmpty().sums() }
    }
    Text(stringResource(R.string.cycles), Modifier.padding(bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    Column(Modifier.selectableGroup()) {
        cycles.forEach { (month, sums) ->
            val on = month == chosen
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) colours.raised else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { answer { onPick(month); onClose() } }.heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Text(texts.cycle(month, data.months, today), fontWeight = if (on) FontWeight.Medium else null)
                VeilText(Secret.SALARY, color = colours.ink3, style = MaterialTheme.typography.bodySmall) { if (it.gone) stringResource(R.string.spent) + " " + sums.out.text(lang) else stringResource(R.string.cycle_sums, sums.out.text(lang), it.of(sums.inflow.text(lang))) }
            }
        }
    }
}

// ---------- A category's page ----------

/** What a category spent in one month and on which days, who got it, and its entries (R19). */
@Composable
fun CategoryScreen(data: EntriesData, place: CategoryPlace, senders: Map<String, Sender>, nav: Nav, onLimit: SaveLimit) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val months = data.months
    var month by rememberSaveable { mutableStateOf(YearMonth.parse(place.month)) }
    val open = month == months.of(today)
    val categories = remember(data.categories) { data.categories.toCore() }
    // As the plan has it: with what's a closer look at it, and without what your savings paid
    val of = remember(data, place) { if (place.limited && place.category != null) data.withCloser(place.category).toList() else if (place.part) data.categories.map { it.id }.filter { data.homeOf(it) == place.category } else listOf(place.category) }
    fun adds(e: EntryLine) = if ((place.part || place.limited) && e.fromSaved) 0 else of.sumOf { e.addsTo(it, categories) }
    val lines = remember(data, place, month, categories) { data.lines.counted(month, months).filter { adds(it) != 0L } }
    val ranks = remember(lines, texts) { lines.ranked(texts::title) { adds(it) } }
    val last = remember(data, month, today) { data.lines.before(month, months, today.takeIf { open }).sumOf { adds(it) } }
    val row = data.categories.firstOrNull { it.id == place.category }
    val start = months.start(month)
    // Payday to payday, the month has no last day until the next one comes
    val end = months.end(month) ?: maxOf(today, start.plusDays(29))
    val days = remember(lines, start, end) {
        val by = lines.groupBy { it.day }.mapValues { (_, on) -> on.sumOf { adds(it) } }
        (0..ChronoUnit.DAYS.between(start, end)).map { (by[start.plusDays(it)] ?: 0L).coerceAtLeast(0) }
    }
    var all by rememberSaveable { mutableStateOf(false) }
    val spent = lines.sumOf { adds(it) }
    // Only where both say the same sum: tea counts in Food's limit, but not on Food's own page
    val limit = remember(data, open) { if (open) data.limits(month).firstOrNull { it.category == place.category } else null }?.takeIf { place.limited || it.used == spent }
    var setting by rememberSaveable { mutableStateOf(false) }
    val form = guard(Secret.ALL)
    NotePage(row?.let(texts::category) ?: stringResource(R.string.not_tagged_yet), if (row == null) R.drawable.ic_tag else iconOf(row.builtInKey), nav, {
        MonthLink(data, month, texts, today) { month = it }
        if (limit != null) IconButton({ form { setting = true } }) { Glyph(R.drawable.ic_edit, stringResource(R.string.limit_change), Modifier.size(22.dp), Band.ink) }
    }, top = {
        if (limit != null) LimitTop(limit)
        else {
            SpentTop(spent, last, open)
            DayBars(days, start, today.takeIf { open })
        }
    }) {
        if (lines.isEmpty()) item("none") { Text(stringResource(R.string.none_spent), Modifier.padding(24.dp), colours.ink2) }
        else {
            if (ranks.isNotEmpty()) item("where") { PartHead(stringResource(R.string.who_where)) }
            val shown = if (all || ranks.size <= 6) ranks else ranks.take(5)
            itemsIndexed(shown, key = { _, r -> "r${r.name}" }) { i, r ->
                ShareRow(null, r.name, r.money.minor, ranks.first().money.minor, colours.first, first = i == 0, small = { times(r.count) }) { nav.open(SearchPlace(r.name, System.nanoTime())) }
            }
            if (shown.size < ranks.size) item("more") { MoreRow(stringResource(R.string.more, (ranks.size - shown.size).toLong().lakh(lang)), 24.dp) { all = true } }
            item("head") { Column { Gap(); PartHead(entries(lines.size)) } }
        }
        itemsIndexed(lines, key = { _, e -> e.id }) { i, e ->
            val day = if (e.day == today) stringResource(R.string.today) else e.day.shortText(lang)
            PlainRow(texts.title(e), day + ", " + texts.accountShort(e.accountId), adds(e), i == 0, texts.secret(e)) { nav.open(EntryPlace(e.id)) }
        }
    }
    if (setting && row != null) LimitSheet(data, row.id, texts, today, nav, onLimit) { setting = false }
}

@Composable
internal fun times(n: Int): String = pluralStringResource(R.plurals.times, n, n.toLong().lakh(lang))
