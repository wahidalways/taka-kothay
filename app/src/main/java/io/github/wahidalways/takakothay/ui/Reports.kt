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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.Reports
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

/** A page the PIN opens each time. */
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

/** [onUnlock] while you haven't proved it's you: then nothing but the way to. */
@Composable
fun ReportScreen(data: EntriesData, place: Private, senders: Map<String, Sender>, nav: Nav, onUnlock: (() -> Unit)?) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    if (onUnlock != null) return Locked(nav, onUnlock)
    CompositionLocalProvider(LocalSecrets provides emptySet()) {
        when (place) {
            ReportsPlace -> Shelf(data, texts, today, nav)
            is ReportPlace -> YearMonth.parse(place.month).let { if (it == data.months.of(today)) Heading(data, texts, today, nav) else Went(data, it, texts, today, nav) }
            is YearPlace -> Year(data, place.year, texts, today, nav)
        }
    }
}

/** From a notice, or back from another tab. */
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
    var all by rememberSaveable { mutableStateOf(false) }
    NotePage(stringResource(R.string.reports), null, nav, {}, top = { Spacer(Modifier.height(4.dp)) }) {
        if (over.isEmpty() && estimate == null) item("none") { Text(stringResource(R.string.reports_none), Modifier.padding(24.dp), colours.ink2) }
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
private fun year(y: Int): String = if (lang == Lang.BN) "$y".toBanglaDigits() else "$y"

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

/** How a month that's over went: what it left, beside your plan, and where the money went beside the month before. */
@Composable
private fun Went(data: EntriesData, month: YearMonth, texts: EntryTexts, today: LocalDate, nav: Nav) {
    val money = remember(data, month) { data.monthMoney(month, today) }
    val last = data.months.before(month).takeIf { it in data.over(today) }
    val was = remember(data, last) { last?.let { data.leftIn(it, today) } }
    val categories = remember(data.categories) { data.categories.toCore() }
    val totals = remember(data, month) { data.lines.totals(month, data.months, categories) }
    val before = remember(data, last) { last?.let { data.lines.totals(it, data.months, categories) } }
    val by = money.left - (was ?: 0)
    val lastName = last?.let { texts.month(it, today) }.orEmpty()
    ReportPage(
        stringResource(R.string.report_went, if (data.way == MonthWay.PAYDAY) texts.cycle(month, data.months, today) else texts.month(month, today)),
        stringResource(if (money.left < 0) R.string.report_over else R.string.report_kept), money.left,
        if (was == null || by == 0L) null else stringResource(if (by > 0) R.string.report_more_than else R.string.report_less_than, lastName, Money(abs(by)).text(lang)), nav,
    ) {
        item("sum") {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Sum(stringResource(R.string.earned), Money(money.income))
                Sum(stringResource(R.string.spent), Money(-money.spent))
                if (money.sent > 0) Sum(stringResource(R.string.sent_not_sorted), Money(-money.sent))
                HorizontalDivider(color = colours.ink)
                Sum(stringResource(R.string.left_with_saved), Money(money.left), strong = true)
            }
        }
        val plan = data.plan
        if (plan != null && !plan.save) item("plan") {
            Column {
                Gap()
                // Only today's plan is kept, so that's the one it can say
                PartHead(stringResource(R.string.report_by_plan))
                val parts = data.parts(month, today)
                Against(stringResource(R.string.report_pocket), money.spent - parts.sumOf { it.used }, plan.minor - parts.sumOf { it.planned }, true)
                parts.forEach { Against(texts.category(it.category), it.used, it.planned, false) }
            }
        }
        val all = totals.byCategory.entries.filter { it.value.minor > 0 }.sortedByDescending { it.value.minor }
        if (all.isNotEmpty()) item("went") {
            Column {
                Gap()
                PartHead(stringResource(R.string.where_went))
                all.take(5).forEachIndexed { i, (id, sum) ->
                    val row = data.categories.firstOrNull { it.id == id }
                    PlainRow(
                        row?.let(texts::category) ?: stringResource(R.string.not_tagged_yet), before?.byCategory?.get(id)?.takeIf { it.minor > 0 }?.let { stringResource(R.string.report_in_last, lastName, it.text(lang)) }, sum.minor, i == 0,
                        lead = { Lead(if (row == null) R.drawable.ic_tag else iconOf(row.builtInKey)) },
                    ) { nav.open(CategoryPlace(id, month.toString())) }
                }
                if (all.size > 5) QuietButton(stringResource(R.string.see_all), Modifier.padding(horizontal = 12.dp)) { nav.open(WentPlace(month.toString())) }
            }
        }
    }
}

/** What went to one part of the plan beside what's planned for it: the bar's amber end is what was over. */
@Composable
private fun Against(name: String, used: Long, planned: Long, first: Boolean) {
    if (planned <= 0) return
    if (!first) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 24.dp, vertical = 10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(name, Modifier.weight(1f))
            MoneyText(Money(used), style = MaterialTheme.typography.labelLarge)
        }
        val most = maxOf(used, planned).toFloat()
        Row(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(8.dp).background(colours.rule2)) {
            val within = minOf(used, planned) / most
            if (within > 0) Box(Modifier.weight(within).fillMaxHeight().background(colours.first).engraved())
            if (used > planned) Box(Modifier.weight(1 - within).fillMaxHeight().background(colours.second).engraved())
            else if (within < 1) Spacer(Modifier.weight(1 - within))
        }
        val plan = Money(planned).text(lang)
        Text(
            if (used > planned) stringResource(R.string.report_plan_over, plan, Money(used - planned).text(lang)) else stringResource(R.string.report_plan, plan),
            color = colours.ink3, style = MaterialTheme.typography.bodyMedium,
        )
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
        card("who", R.string.reports_who_title, R.string.reports_no_pin.takeIf { !pinned }, rows = listOf(
            { SwitchRow(stringResource(R.string.reports_pin), stringResource(if (hiding && !r.pin) R.string.reports_pin_hiding else R.string.reports_pin_detail), r.pin) { set(r.copy(pin = it)) } },
            { SwitchRow(stringResource(R.string.reports_tell), stringResource(if (r.away) R.string.reports_tell_away else R.string.reports_tell_detail), r.tell) { set(r.copy(tell = it)) } },
        ))
        card("away", R.string.reports_away_title, rows = listOf {
            SwitchRow(stringResource(R.string.reports_away), stringResource(R.string.reports_away_detail), r.away) { set(r.copy(away = it)) }
        })
        // Shown once it matters, and the strip here is a real one, to try it on
        if (r.away) item("how") {
            Column(Modifier.padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(colours.card)) {
                NoteTop(0, onOpen) { Spacer(Modifier.height(56.dp)) }
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.reports_how), fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.reports_how_body), color = colours.ink2)
                }
            }
        }
        item("open") { MainButton(stringResource(R.string.reports_open), Modifier.padding(top = 20.dp).fillMaxWidth(), onOpen) }
        item("lost") { Note(R.string.reports_lost) }
    }
}
