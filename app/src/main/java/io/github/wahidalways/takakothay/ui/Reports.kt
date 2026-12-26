package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.Reports
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.Settings
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Your reports (R72, design/mockups/reports-note): only you open them, so nothing in them is hidden.

/** A page that asks for the PIN, once until the app locks. */
sealed interface Private : NavKey

/** Every report in one place. */
@Serializable
data object ReportsPlace : Private

/** One month: how it went, or while it's open how it's heading. */
@Serializable
data class ReportPlace(val month: String) : Private

/** A whole year (R57). */
@Serializable
data class YearPlace(val year: Int) : Private

/** Seven days, from the Friday [start] (R58). */
@Serializable
data class WeekPlace(val start: String) : Private

/** The plan for the month that just began, from the report before it. */
@Serializable
data object NextPlanPlace : Private

/** [onUnlock] while you haven't proved it's you: then nothing but the way to. */
@Composable
fun ReportScreen(data: EntriesData, place: Private, senders: Map<String, Sender>, nav: Nav, onPlan: (MonthPlan?) -> Unit, onNoted: (String) -> Unit, onUnlock: (() -> Unit)?) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    if (onUnlock != null) return Locked(nav, onUnlock)
    CompositionLocalProvider(LocalSecrets provides LocalSecrets.current.intersect(setOf(Secret.ACCOUNT))) {
        when (place) {
            ReportsPlace -> Shelf(data, texts, today, nav)
            is ReportPlace -> YearMonth.parse(place.month).let { if (it == data.months.of(today)) Heading(data, texts, today, nav) else Went(data, it, texts, today, nav, onNoted) }
            NextPlanPlace -> NextPlans(data, texts, today, nav, onPlan)
            is WeekPlace -> WeekReport(data, LocalDate.parse(place.start), texts, today, nav)
            is YearPlace -> Year(data, place.year, texts, today, nav)
        }
    }
}

/** From a notice, or once the app locked meanwhile. */
@Composable
private fun Locked(nav: Nav, onUnlock: () -> Unit) = NotePage(stringResource(R.string.reports), null, nav, {}, top = { Spacer(Modifier.height(4.dp)) }) {
    item("locked") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Glyph(R.drawable.ic_lock, null, Modifier.size(32.dp), colours.accText)
            Text(stringResource(R.string.reports_locked), Modifier.semantics { heading() }, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            Text(stringResource(R.string.reports_locked_body), color = colours.ink2, textAlign = TextAlign.Center)
            MainButton(stringResource(R.string.reports_open), Modifier.padding(top = 12.dp).fillMaxWidth(), onUnlock)
        }
    }
}

@Composable
private fun Shelf(data: EntriesData, texts: EntryTexts, today: LocalDate, nav: Nav) {
    val now = data.months.of(today)
    val over = remember(data, today) { data.over(today) }
    val estimate = remember(data, today) { data.estimate(today) }
    val weeks = remember(data, today) { data.weeksOver(today) }
    var all by rememberSaveable { mutableStateOf(false) }
    var allWeeks by rememberSaveable { mutableStateOf(false) }
    NotePage(stringResource(R.string.reports), null, nav, {}, top = { Spacer(Modifier.height(4.dp)) }) {
        if (over.isEmpty() && estimate == null && weeks.isEmpty()) item("none") { Text(stringResource(R.string.reports_none), Modifier.padding(24.dp), colours.ink2) }
        if (over.isNotEmpty()) item("months") {
            Column {
                PartHead(stringResource(R.string.left_each_month), stringResource(R.string.in_thousands))
                Months(data, over.take(if (largeText) 3 else 5).reversed(), estimate?.takeIf { it.income > 0 }?.left, texts, today) { nav.open(ReportPlace(it.toString())) }
                Spacer(Modifier.height(12.dp))
                Gap()
            }
        }
        if (estimate != null) item("now") {
            Column {
                PartHead(stringResource(R.string.this_month_part))
                PlainRow(
                    stringResource(R.string.report_heading, texts.month(now, today)), stringResource(R.string.report_guess) + if (estimate.days > 0) ", " + days(R.plurals.days_to_end, estimate.days) else "",
                    if (estimate.income > 0) estimate.left else estimate.out, true, lead = { Lead(R.drawable.ic_plan) },
                ) { nav.open(ReportPlace(now.toString())) }
            }
        }
        val week = data.week(weekOf(today), today)
        if (weeks.isNotEmpty() || week.minor > 0) item("weeks") {
            Column {
                if (over.isNotEmpty() || estimate != null) Gap()
                PartHead(stringResource(R.string.week_part), stringResource(R.string.week_from))
                val shown = if (allWeeks) weeks else weeks.take(1)
                PlainRow(stringResource(R.string.week_this), stringResource(R.string.week_so_far), week.minor, true, lead = { Lead(R.drawable.ic_plan) }) { nav.open(WeekPlace(week.start.toString())) }
                shown.forEach { w ->
                    val gone = remember(data, w) { data.week(w, today) }
                    PlainRow(if (w == week.start.minusDays(7)) stringResource(R.string.week_last) else spanOf(gone), if (w == week.start.minusDays(7)) spanOf(gone) else null, gone.minor, false, lead = { Lead(R.drawable.ic_entries) }) { nav.open(WeekPlace(w.toString())) }
                }
                if (shown.size < weeks.size) QuietButton(stringResource(R.string.see_all), Modifier.padding(horizontal = 12.dp)) { allWeeks = true }
            }
        }
        if (over.isNotEmpty()) item("past") {
            Column {
                Gap()
                PartHead(stringResource(R.string.months_before))
                (if (all) over else over.take(3)).forEachIndexed { i, m ->
                    val money = remember(data, m) { data.monthMoney(m, today) }
                    PlainRow(texts.month(m, today), stringResource(R.string.report_spent, Money(money.spent + money.sent).text(lang)), money.left, i == 0, lead = { Lead(R.drawable.ic_entries) }) { nav.open(ReportPlace(m.toString())) }
                }
                if (!all && over.size > 3) QuietButton(stringResource(R.string.see_all), Modifier.padding(horizontal = 12.dp)) { all = true }
            }
        }
        if (over.isNotEmpty()) item("years") {
            Column {
                Gap()
                (over + now).map { it.year }.distinct().sortedDescending().forEachIndexed { i, y ->
                    PlainRow(stringResource(R.string.report_year, year(y)), stringResource(R.string.report_year_small), null, i == 0, lead = { Lead(R.drawable.ic_entries) }) { nav.open(YearPlace(y)) }
                }
            }
        }
    }
}

@Composable
private fun Lead(icon: Int) = Glyph(icon, null, Modifier.padding(end = 12.dp).size(22.dp), colours.accText)

@Composable
internal fun year(y: Int): String = if (lang == Lang.BN) "$y".toBanglaDigits() else "$y"

/** What each month left, a bar a month, and an open one for what this month [ends] with. A tap opens its report. */
@Composable
private fun Months(data: EntriesData, over: List<YearMonth>, ends: Long?, texts: EntryTexts, today: LocalDate, onOpen: (YearMonth) -> Unit) {
    val now = data.months.of(today)
    val left = remember(data, over, ends) { over.map { it to data.leftIn(it, today) } + listOfNotNull(ends?.let { now to it }) }
    val up = left.maxOf { it.second }.coerceAtLeast(0)
    val down = (-left.minOf { it.second }).coerceAtLeast(0)
    val each = 88.dp / (up + down).coerceAtLeast(1).toFloat()
    val word = with(LocalDensity.current) { 24.sp.toDp() }
    Row(Modifier.padding(horizontal = 24.dp).fillMaxWidth()) {
        left.forEach { (m, minor) ->
            val said = "${texts.month(m, today)}, ${Money(minor).text(lang)}"
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { onOpen(m) }.padding(vertical = 6.dp).clearAndSetSemantics { contentDescription = said },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.height(each * up.toFloat() + word), Arrangement.Bottom, Alignment.CenterHorizontally) {
                    Text(thousands(minor), color = colours.ink3, fontSize = 15.sp, lineHeight = 22.sp, maxLines = 1)
                    if (minor > 0) Bar(each * minor.toFloat(), colours.first, open = m == now)
                }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(colours.ink3))
                Column(Modifier.height(each * down.toFloat())) { if (minor < 0) Bar(each * abs(minor).toFloat(), colours.second, open = m == now) }
                Text(m.month.text(lang), Modifier.padding(top = 4.dp), colours.ink3, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 1)
            }
        }
    }
}

/** A report's own figure on the note, and a line under it. */
@Composable
private fun ReportPage(title: String, label: String, minor: Long, small: String?, nav: Nav, content: LazyListScope.() -> Unit) = NotePage(title, null, nav, {}, top = {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
        Text(label, Modifier.padding(top = 4.dp), Band.ink2)
        MoneyFigure(Money(abs(minor)), Modifier.padding(top = 8.dp), colour = Band.ink, unit = Band.ink2, size = 68.sp, exact = false)
        if (small != null) Text(small, Modifier.padding(top = 4.dp), Band.ink)
    }
}, content = content)

/** This month, by its end, at the pace you spend. */
@Composable
private fun Heading(data: EntriesData, texts: EntryTexts, today: LocalDate, nav: Nav) {
    val e = remember(data, today) { data.estimate(today) }
    val name = texts.month(data.months.of(today), today)
    if (e == null) return NotePage(name, null, nav, {}, top = { Spacer(Modifier.height(4.dp)) }) { item("none") { Text(stringResource(R.string.reports_none), Modifier.padding(24.dp), colours.ink2) } }
    val byIncome = e.income > 0
    ReportPage(
        stringResource(R.string.report_end_of, name), stringResource(if (!byIncome) R.string.report_spend_about else if (e.left < 0) R.string.report_short_about else R.string.report_left_about),
        if (byIncome) e.left else e.out, if (byIncome && data.plan != null && e.aside > 0) stringResource(R.string.report_plan_was, Money(e.aside).text(lang)) else null, nav,
    ) {
        item("sum") {
            Column(Modifier.padding(horizontal = 24.dp)) {
                Text(stringResource(R.string.how_worked), Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                val sign = if (byIncome) -1 else 1
                if (byIncome) Sum(stringResource(R.string.earned), Money(e.income))
                e.parts.forEach { (id, minor) -> if (minor > 0) Sum(texts.category(id), Money(minor * sign)) }
                Sum(stringResource(if (e.parts.isEmpty()) R.string.spent_so_far else R.string.report_pocket), Money(e.pocket * sign))
                if (e.sent > 0) Sum(stringResource(R.string.sent_not_sorted), Money(e.sent * sign))
                if (e.due > 0) Sum(stringResource(R.string.report_due), Money(e.due * sign))
                if (e.days > 0) Sum(days(R.plurals.report_ahead, e.days), Money(e.ahead * sign))
                HorizontalDivider(color = colours.ink)
                Sum(stringResource(if (byIncome) R.string.report_stays else R.string.report_spend_about), Money(if (byIncome) e.left else e.out), strong = true)
            }
        }
        if (byIncome && e.days > 0) item("else") {
            Column {
                Spacer(Modifier.height(8.dp))
                Gap()
                Column(Modifier.padding(horizontal = 24.dp)) {
                    Text(stringResource(R.string.report_otherwise), Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                    Sum(stringResource(R.string.report_no_more), Money(e.most))
                    if (data.plan != null && e.aside in 1 until e.most) Sum(stringResource(R.string.report_all_of_it), Money(e.aside))
                }
            }
        }
        item("note") { Text(stringResource(R.string.report_note), Modifier.padding(horizontal = 24.dp, vertical = 12.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** "18 to 24 Dec". */
@Composable
private fun spanOf(w: Week): String {
    val same = w.start.month == w.end.month
    return stringResource(R.string.week_span, if (same) w.start.dayOfMonth.toLong().lakh(lang) else w.start.dayMonth(lang), w.end.dayMonth(lang))
}

/** A week's spending (R58, design/mockups/before-release-note): its days, and where it went beside the week before. */
@Composable
private fun WeekReport(data: EntriesData, start: LocalDate, texts: EntryTexts, today: LocalDate, nav: Nav) {
    val w = remember(data, start, today) { data.week(start, today) }
    val open = w.start == weekOf(today)
    fun entries(category: Long?) = nav.entries(EntriesView(filter = Filter(When.DATES, w.start, w.end, categories = setOfNotNull(category))))
    NotePage(stringResource(if (open) R.string.week_this else if (w.start == weekOf(today).minusDays(7)) R.string.week_last else R.string.week_title), null, nav, {}, top = {
        val by = w.before?.takeIf { it > 0 }?.let { w.minor - it }
        FigureTop(spanOf(w), w.minor, by?.let { if (it == 0L) stringResource(R.string.same) else stringResource(if (it < 0) R.string.by_less else R.string.by_more, Money(abs(it)).text(lang)) }, by?.let { stringResource(if (it == 0L) R.string.week_as else if (open) R.string.week_than_by_now else R.string.week_than) })
        val l = lang
        val most = w.days.indices.maxByOrNull(w.days::get)?.takeIf { w.days[it] > 0 }
        DayBars(w.days, w.start, null, high = 72.dp, marked = setOfNotNull(most), mark = Band.short, name = { it.dayOfWeek.text(l) })
    }) {
        if (w.minor == 0L) item("none") { Text(stringResource(R.string.none_spent), Modifier.padding(24.dp), colours.ink2) }
        else item("where") {
            Column {
                PartHead(stringResource(R.string.week_where))
                val top = w.parts.maxOfOrNull { it.minor } ?: 0
                w.parts.forEachIndexed { i, p ->
                    ShareRow(null, p.category?.let(texts::category) ?: stringResource(R.string.not_tagged_yet), p.minor, top, colours.first, i == 0, small = if (w.before == null) null else ({
                        val by = p.minor - p.was
                        if (p.was <= 0L) stringResource(R.string.week_none) else if (by == 0L) stringResource(R.string.week_same) else stringResource(if (by > 0) R.string.week_more else R.string.week_less, Money(abs(by)).text(lang))
                    })) { entries(p.category) }
                }
                if (w.loose > 0) PlainRow(stringResource(R.string.cash_not_itemised), null, w.loose, w.parts.isEmpty()) { entries(null) }
                if (w.sent > 0) PlainRow(stringResource(R.string.sent_not_sorted), null, w.sent, w.parts.isEmpty() && w.loose <= 0) { nav.entries(EntriesView(filter = Filter(When.DATES, w.start, w.end, waiting = Direction.OUT))) }
            }
        }
    }
}

/** How a month that's over went (design/mockups/report-better-note): where all of it went beside the plan it had, what stood out, its days, and for the one that just ended, the plan for the next. */
@Composable
private fun Went(data: EntriesData, month: YearMonth, texts: EntryTexts, today: LocalDate, nav: Nav, onNoted: (String) -> Unit) {
    val now = data.months.of(today)
    val newest = data.months.before(now) == month
    // Seen, so Home doesn't ask any more
    LaunchedEffect(month) { if (newest && reportNote(month) !in data.noted) onNoted(reportNote(month)) }
    val went = remember(data, month) { data.wentTo(month, today) }
    val last = remember(data, month) { data.beside(month) }
    val was = remember(data, last) { last?.let { data.leftIn(it, today) } }
    val core = remember(data.categories) { data.categories.toCore() }
    val totals = remember(data, month) { data.lines.totals(month, data.months, core) }
    // Your savings paid their own, which has its own row
    val monthly = remember(data, month) { data.lines.ofMonth().totals(month, data.months, core) }
    val before = remember(data, last) { last?.let { data.lines.totals(it, data.months, core).byCategory } }
    val lines = remember(data, month) { data.lines.counted(month, data.months) }
    val moved = remember(data, month) { data.moved(month) }
    val buy = remember(data, month) { data.biggestBuy(month) }
    val dayToDay = remember(data, month) { data.dayToDay(month) }
    val each = remember(data, month) { data.daysOf(month, dayToDay) }
    val left = went.money.left
    val by = left - (was ?: 0)
    // The month next to it needs no year
    val lastName = last?.month?.text(lang, long = true).orEmpty()
    val category = { id: Long -> data.categories.firstOrNull { it.id == id } }
    val toCategory = { id: Long? -> nav.open(CategoryPlace(id, month.toString())) }
    ReportPage(
        stringResource(R.string.report_went, if (data.way == MonthWay.PAYDAY) texts.cycle(month, data.months, today) else texts.month(month, today)),
        stringResource(if (left < 0) R.string.report_over else R.string.report_kept), left,
        if (was == null || by == 0L) null else stringResource(if (by > 0) R.string.report_more_than else R.string.report_less_than, lastName, Money(abs(by)).text(lang)), nav,
    ) {
        item("all") { AllOfIt(went, texts, { nav.open(WentPlace(month.toString())) }, { nav.open(CategoryPlace(it, month.toString(), part = true)) }) { nav.entries(EntriesView(filter = Filter(When.MONTH, month = month, waiting = Direction.OUT))) } }
        if (moved.isNotEmpty() || buy != null) item("stood") {
            Column {
                Gap()
                PartHead(stringResource(R.string.report_stood))
                moved.forEachIndexed { i, m ->
                    val took = Money(m.minor).text(lang)
                    PlainRow(
                        stringResource(if (m.by > 0) R.string.report_up else R.string.report_down, texts.category(m.category), Money(abs(m.by)).text(lang)),
                        if (m.mostly != null) stringResource(R.string.report_mostly, took, m.mostly.text(lang, long = true)) else stringResource(if (m.was <= 0) R.string.report_none_then else R.string.report_this_time, if (m.was <= 0) lastName else took),
                        null, i == 0, lead = { Lead(if (m.by > 0) R.drawable.ic_went_up else R.drawable.ic_went_down) },
                    ) { toCategory(m.category) }
                }
                if (buy != null) PlainRow(stringResource(R.string.report_biggest, texts.title(buy)), buy.day.shortText(lang), buy.spentMinor, moved.isEmpty(), texts.secret(buy), lead = { Lead(R.drawable.ic_bag) }) { nav.open(EntryPlace(buy.id)) }
            }
        }
        // A day or two are no picture
        if (each.count { it > 0 } >= 3) item("days") { Days(each, data.months.start(month)) }
        val keys = went.parts.map { it.category }.toSet()
        val all = monthly.byCategory.entries.filter { (id, sum) -> sum.minor > 0 && id != core.fees && data.homeOf(id, keys) !in keys }.sortedByDescending { it.value.minor }
        val (untagged, tagged) = all.partition { it.key == null }
        if (all.isNotEmpty()) item("pocket") {
            Column {
                Gap()
                PartHead(stringResource(R.string.report_pocket), if (before == null) null else stringResource(R.string.report_beside, lastName))
                tagged.take(5).forEachIndexed { i, (id, sum) ->
                    val then = before?.get(id)?.minor ?: 0
                    PlainRow(
                        texts.category(id!!), when {
                            before == null -> null
                            then <= 0 -> stringResource(R.string.report_none_then, lastName)
                            then == sum.minor -> stringResource(R.string.same)
                            else -> stringResource(if (sum.minor > then) R.string.by_more else R.string.by_less, Money(abs(sum.minor - then)).text(lang))
                        }, sum.minor, i == 0, lead = { Lead(iconOf(category(id)?.builtInKey)) },
                    ) { toCategory(id) }
                }
                untagged.forEach { (_, sum) ->
                    val n = lines.count { it.addsTo(null, core) != 0L }
                    PlainRow(stringResource(R.string.not_tagged_yet), days(R.plurals.report_sort, n.toLong()), sum.minor, tagged.isEmpty(), smallColour = colours.accText, lead = { Lead(R.drawable.ic_tag) }) { toCategory(null) }
                }
                if (tagged.size > 5) QuietButton(stringResource(R.string.see_all), Modifier.padding(horizontal = 12.dp)) { nav.open(WentPlace(month.toString())) }
            }
        }
        val saved = lines.filter { it.fromSaved }
        if (saved.isNotEmpty()) item("saved") {
            Column {
                Gap()
                PlainRow(stringResource(R.string.from_savings), stringResource(R.string.from_savings_small), saved.sumOf { it.spentMinor }, true, Secret.BALANCE, lead = { Lead(R.drawable.ic_wallet) }, onTap = null)
            }
        }
        val unwritten = totals.notItemised.minor
        val fees = totals.byCategory[core.fees]?.minor ?: 0
        if (unwritten > 0 || fees > 0) item("miss") {
            Column {
                Gap()
                PartHead(stringResource(R.string.report_miss))
                if (unwritten > 0) PlainRow(stringResource(R.string.report_unwritten), stringResource(R.string.report_unwritten_small), unwritten, true, lead = { Lead(R.drawable.ic_wallet) }) { nav.open(EntryPlace(lines.first { it.type == EntryKind.CASH_NOT_ITEMISED }.id)) }
                if (fees > 0) PlainRow(stringResource(R.string.report_fees), days(R.plurals.times, lines.count { it.addsTo(core.fees, core) > 0 }.toLong()), fees, unwritten <= 0, lead = { Lead(R.drawable.ic_cat_fees) }) { toCategory(core.fees) }
            }
        }
        // Once is only a buy, which may be the biggest one above
        val places = dayToDay.filter { it.who != null && it.countAs == CountAs.SPENT && !it.waits && !it.saved }.ranked(texts::title) { it.spentMinor }.filter { it.count > 1 }.take(3)
        if (places.isNotEmpty()) item("places") {
            Column {
                Gap()
                PartHead(stringResource(R.string.report_places))
                places.forEachIndexed { i, r -> PlainRow(r.name, days(R.plurals.times, r.count.toLong()), r.money.minor, i == 0) { nav.open(SearchPlace(r.name, System.nanoTime())) } }
            }
        }
        if (newest) item("next") { Next(data, went, texts.month(now, today), planNote(now) in data.noted, nav) { onNoted(planNote(now)) } }
    }
}

/** All that came in as one bar, and each share under it by the same colour, beside what was planned for it. */
@Composable
private fun AllOfIt(went: WentTo, texts: EntryTexts, onPocket: () -> Unit, onPart: (Long) -> Unit, onSent: () -> Unit) = Column {
    val money = went.money
    val shades = listOf(colours.first, colours.second, colours.third)
    val asPlanned = stringResource(R.string.report_as_planned)
    // What it took beside its plan, and whether that's worth amber
    val beside = @Composable { used: Long, planned: Long? ->
        when {
            planned == null || planned == 0L && used == 0L -> null to false
            used == planned -> asPlanned to false
            used > planned -> stringResource(R.string.report_plan_over, Money(planned).text(lang), Money(used - planned).text(lang)) to true
            else -> stringResource(R.string.report_plan, Money(planned).text(lang)) to false
        }
    }
    val shares = buildList {
        val keep = went.toKeep
        if (money.left > 0 || keep != null) add(Slice(stringResource(R.string.report_kept_row), money.left, if (keep == null) null else if (keep == money.left) asPlanned else stringResource(R.string.report_plan, Money(keep).text(lang)), shades[0]))
        beside(went.pocket, went.planned).let { (small, over) -> add(Slice(stringResource(R.string.report_pocket), went.pocket, small, shades[1], over, onPocket)) }
        went.parts.forEachIndexed { i, p ->
            val (small, over) = beside(p.used, p.planned.takeIf { it > 0 })
            add(Slice(texts.category(p.category), p.used, small, if (i == 0) shades[2] else colours.rest, over) { onPart(p.category) })
        }
        if (money.sent > 0) add(Slice(stringResource(R.string.sent_not_sorted), money.sent, null, colours.rule2, onTap = onSent))
    }
    PartHead(stringResource(R.string.report_all_went), if (money.income > 0) stringResource(R.string.report_earned, Money(money.income).text(lang)) else null)
    // The rows say it, so TalkBack skips this
    Row(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp).fillMaxWidth().height(16.dp).clearAndSetSemantics {}, Arrangement.spacedBy(2.dp)) {
        shares.filter { it.minor > 0 }.forEach { Box(Modifier.weight(it.minor.toFloat()).widthIn(min = 4.dp).fillMaxHeight().background(it.colour).engraved()) }
    }
    shares.forEachIndexed { i, s ->
        PlainRow(s.name, s.small, s.minor, i == 0, smallColour = if (s.over) colours.short else colours.ink3, lead = { Box(Modifier.align(Alignment.Top).padding(top = 6.dp, end = 12.dp).size(10.dp).background(s.colour)) }, onTap = s.onTap)
    }
    if (went.plan != null && !went.known) Text(stringResource(R.string.report_by_plan), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
}

private class Slice(val name: String, val minor: Long, val small: String?, val colour: Color, val over: Boolean = false, val onTap: (() -> Unit)? = null)

/** [each] day of a month from its [start]: a weekday that took the most is amber and says so, or else the biggest day is. */
@Composable
private fun Days(each: List<Long>, start: LocalDate) = Column {
    val big = each.bigDay(start)
    val top = each.indices.maxBy(each::get)
    val none = each.count { it <= 0 }
    fun on(i: Int) = start.plusDays(i.toLong())
    Gap()
    PartHead(if (big == null) stringResource(R.string.report_days) else stringResource(R.string.report_day_most, big.on.text(lang, long = true)))
    Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(2.dp)) {
        if (big != null) Text(
            stringResource(R.string.report_day_sums, big.times.toLong().lakh(lang), big.on.text(lang, long = true), Money(big.minor).text(lang), big.others.toLong().lakh(lang), Money(big.rest).text(lang)), color = colours.ink2, style = MaterialTheme.typography.bodyMedium,
        )
        Text(stringResource(R.string.report_day_top, on(top).shortText(lang), Money(each[top]).text(lang)), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
    }
    DayBars(each, start, null, high = 96.dp, ink = colours.first, dim = colours.ink3, marked = if (big == null) setOf(top) else each.indices.filter { on(it).dayOfWeek == big.on }.toSet(), mark = colours.second)
    Text(listOfNotNull(if (none > 0) days(R.plurals.report_quiet, none.toLong()) else null, stringResource(R.string.report_days_without)).joinToString(" "), Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
}

/** What now: plan the month called [name], or keep the plan. Once that's [done], the plan it has. */
@Composable
private fun Next(data: EntriesData, went: WentTo, name: String, done: Boolean, nav: Nav, onKeep: () -> Unit) = Column {
    val plan = data.said
    // Split at once when there's nothing to choose from: no plan, or one from an older version
    val open = { nav.open(if (plan == null || plan.save) SplitPlace() else NextPlanPlace) }
    Gap()
    PartHead(stringResource(R.string.report_next, name))
    Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when {
                plan == null -> stringResource(R.string.report_next_none)
                done && !plan.save -> stringResource(R.string.report_next_set, Money(plan.minor - plan.parts.values.sum()).text(lang))
                done -> stringResource(R.string.report_next_kept)
                went.known && went.over > 0 -> stringResource(R.string.report_next_over, Money(went.over).text(lang))
                else -> stringResource(R.string.report_next_ask)
            }, Modifier.fillMaxWidth().padding(bottom = 12.dp), colours.ink2,
        )
        if (plan == null) MainButton(stringResource(R.string.plan_make), Modifier.fillMaxWidth(), open)
        else if (!done) {
            MainButton(stringResource(R.string.report_plan_month, name), Modifier.fillMaxWidth(), open)
            QuietButton(stringResource(R.string.report_plan_keep), Modifier.padding(top = 4.dp), onKeep)
        }
    }
}

/** Two plans to pick from for this month, with what each would keep, or your own. */
@Composable
private fun NextPlans(data: EntriesData, texts: EntryTexts, today: LocalDate, nav: Nav, onPlan: (MonthPlan?) -> Unit) {
    val now = data.months.of(today)
    val last = data.months.before(now)
    // As it was when the page opened, or saving would change them on the way out
    val plans = remember { data.nextPlans(today) }
    val money = remember(data, today) { data.monthMoney(now, today) }
    val went = remember(data, today) { data.wentTo(last, today) }
    var picked by rememberSaveable { mutableIntStateOf(if (went.over > 0) 0 else plans.lastIndex) }
    val chosen = plans.getOrNull(picked) ?: return
    val byIncome = money.income > 0 && !money.limitOnly(data.plan)
    fun keeps(p: MonthPlan) = money.aside(p)
    val by = keeps(chosen.plan) - went.money.left
    val name = texts.month(now, today)
    ReportPage(
        stringResource(R.string.report_plan_month, name), stringResource(if (byIncome) R.string.next_keep else R.string.next_pocket), if (byIncome) keeps(chosen.plan) else chosen.pocket,
        if (!byIncome || by == 0L || last !in data.over(today)) null else stringResource(if (by > 0) R.string.report_more_than else R.string.report_less_than, last.month.text(lang, long = true), Money(abs(by)).text(lang)), nav,
    ) {
        item("pick") {
            Column {
                PartHead(stringResource(R.string.next_pocket))
                Column(Modifier.selectableGroup()) {
                    plans.forEachIndexed { i, p ->
                        // What Home would say from now on
                        val aDay = data.copy(plan = p.plan).monthAnswer(today)?.takeIf { it.days > 0 }?.perDay
                        Pick(
                            stringResource(if (p.of > 0) R.string.next_usual else R.string.next_same),
                            listOfNotNull(
                                if (p.of > 0) days(R.plurals.next_average, p.of.toLong()) else null,
                                if (byIncome && i != picked) stringResource(R.string.next_would_keep, Money(keeps(p.plan)).text(lang)) else null,
                                aDay?.let { stringResource(R.string.next_a_day, it.text(lang)) },
                            ), p.pocket, i == picked, i == 0,
                        ) { picked = i }
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
                // Back from there is the report, not this page
                AddRow(R.string.next_own) { nav.gone(NextPlanPlace); nav.open(SplitPlace()) }
            }
        }
        if (byIncome) item("from") {
            Column {
                Gap()
                PartHead(stringResource(R.string.next_from))
                Column(Modifier.padding(horizontal = 24.dp)) {
                    Sum(stringResource(if (money.earned > 0) R.string.came_month else R.string.salary_expected), Money(money.income))
                    chosen.plan.parts.forEach { (id, minor) -> Sum(texts.category(id), Money(-minor)) }
                    Sum(stringResource(R.string.report_pocket), Money(-chosen.pocket))
                }
            }
        }
        item("use") { MainButton(stringResource(R.string.use_plan), R.drawable.ic_check, Modifier.padding(horizontal = 24.dp, vertical = 16.dp).fillMaxWidth()) { onPlan(chosen.plan); nav.gone(NextPlanPlace) } }
    }
}

@Composable
private fun Pick(name: String, small: List<String>, minor: Long, on: Boolean, first: Boolean, onPick: () -> Unit) = Column {
    if (!first) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
    Row(Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton, onClick = onPick).padding(horizontal = 24.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
        RadioButton(on, null, colors = RadioButtonDefaults.colors(selectedColor = colours.accText, unselectedColor = colours.ink3))
        Column(Modifier.weight(1f)) {
            Text(name)
            small.forEach { Text(it, color = colours.ink3, style = MaterialTheme.typography.bodyMedium) }
            // Under it in large text (Q8)
            if (largeText) MoneyText(Money(minor), style = MaterialTheme.typography.labelLarge)
        }
        if (!largeText) MoneyText(Money(minor), style = MaterialTheme.typography.labelLarge)
    }
}

/** On Home once a month is over (R72): no amount, as anyone may see it. [asks] is that the PIN comes first. */
@Composable
fun MonthOver(data: EntriesData, senders: Map<String, Sender>, asks: Boolean, onNoted: (String) -> Unit, onOpen: (YearMonth) -> Unit) {
    val today = Instant.now().dhakaDate()
    val month = data.justOver(today)?.takeIf { reportNote(it) !in data.noted } ?: return
    val texts = rememberTexts(data, senders)
    // Until the report is seen: a PIN you didn't finish doesn't use it up
    var closed by rememberSaveable { mutableStateOf(false) }
    if (closed) return
    val later = { closed = true; onNoted(reportNote(month)) }
    Sheet(later) { answer ->
        SheetTitle(stringResource(R.string.report_home, month.month.text(lang, long = true)))
        Text(stringResource(R.string.report_home_body, texts.month(data.months.of(today), today)), Modifier.padding(top = 4.dp, bottom = 20.dp), colours.ink2)
        MainButton(stringResource(if (asks) R.string.report_home_pin else R.string.report_home_see), Modifier.fillMaxWidth()) { answer { closed = true; onOpen(month) } }
        QuietButton(stringResource(R.string.later), Modifier.padding(top = 4.dp).align(Alignment.CenterHorizontally)) { answer(later) }
    }
}

/** A year by month and by category (R57), as far as it has come. */
@Composable
private fun Year(data: EntriesData, year: Int, texts: EntryTexts, today: LocalDate, nav: Nav) {
    val over = remember(data, year) { data.over(today).filter { it.year == year } }
    val each = remember(data, over) { over.map { it to data.monthMoney(it, today) } }
    val categories = remember(data.categories) { data.categories.toCore() }
    val sums = remember(data, over) {
        over.flatMap { m -> data.lines.totals(m, data.months, categories).byCategory.entries }.groupBy({ it.key }, { it.value.minor }).mapValues { it.value.sum() }.entries.filter { it.value > 0 }.sortedByDescending { it.value }
    }
    val left = each.sumOf { it.second.left }
    val spent = each.map { it.second.spent + it.second.sent }
    ReportPage(
        stringResource(R.string.report_year, year(year)), stringResource(if (left < 0) R.string.report_over else R.string.report_kept), left,
        if (each.isEmpty()) null else stringResource(R.string.report_a_month, Money(spent.sum() / each.size / 100 * 100).text(lang)), nav,
    ) {
        if (each.isEmpty()) item("none") { Text(stringResource(R.string.reports_none), Modifier.padding(24.dp), colours.ink2) }
        if (each.isNotEmpty()) item("months") {
            Column {
                PartHead(stringResource(R.string.report_by_month), stringResource(R.string.spent_and_sent))
                val top = spent.max()
                each.forEachIndexed { i, (m, money) ->
                    PlainRow(
                        m.month.text(lang, long = true), if (each.size > 1 && spent[i] == top) stringResource(R.string.report_most) else null, spent[i], i == 0, smallColour = colours.short, lead = { Lead(R.drawable.ic_entries) },
                    ) { nav.open(ReportPlace(m.toString())) }
                }
            }
        }
        if (sums.isNotEmpty()) item("went") {
            Column(Modifier.padding(bottom = 8.dp)) {
                Gap()
                PartHead(stringResource(R.string.where_went))
                sums.take(8).forEach { (id, minor) ->
                    val row = data.categories.firstOrNull { it.id == id }
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Lead(if (row == null) R.drawable.ic_tag else iconOf(row.builtInKey))
                        Text(row?.let(texts::category) ?: stringResource(R.string.not_tagged_yet), Modifier.weight(1f))
                        MoneyText(Money(minor), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** Settings: who may open the reports, and whether they're in sight at all. [onOpen] opens them, so they're never lost. */
@Composable
internal fun ReportsPage(store: Settings, scope: CoroutineScope, nav: Nav, onOpen: () -> Unit) {
    val r = store.reports.collectAsState(null).value ?: return
    val pinned = LocalHasPin.current
    val hiding = LocalSecrets.current.isNotEmpty()
    fun set(to: Reports) { scope.launch { store.setReports(to) } }
    Page(stringResource(R.string.reports), nav) {
        card("who", R.string.reports_who_title, note = R.string.reports_no_pin.takeIf { !pinned }, rows = listOf(
            { SwitchRow(stringResource(R.string.reports_pin), if (hiding && !r.pin) stringResource(R.string.reports_pin_hiding) else null, r.pin, info = stringResource(R.string.reports_pin_detail)) { set(r.copy(pin = it)) } },
            { SwitchRow(stringResource(R.string.reports_tell), if (r.away) stringResource(R.string.reports_tell_away) else null, r.tell, info = stringResource(R.string.reports_tell_detail)) { set(r.copy(tell = it)) } },
        ))
        card("away", R.string.reports_away_title, R.string.reports_away_detail, R.string.reports_lost, rows = listOf {
            SwitchRow(stringResource(R.string.reports_away), null, r.away) { set(r.copy(away = it)) }
        })
        // Shown once it matters, and the strip here is a real one, to try it on
        if (r.away) item("how") {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp).clip(RoundedCornerShape(16.dp)).background(colours.raised)) {
                NoteTop(0, onOpen) { Spacer(Modifier.height(56.dp)) }
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.reports_how), fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.reports_how_body), color = colours.ink2)
                }
            }
        }
        item("open") { MainButton(stringResource(R.string.reports_open), Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp).fillMaxWidth(), onOpen) }
    }
}
