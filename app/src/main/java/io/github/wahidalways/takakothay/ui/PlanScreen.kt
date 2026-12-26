package io.github.wahidalways.takakothay.ui

import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dues
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope

// The Plan tab (design/mockups/plan-note, owner 25 Dec): what's left on the green, each part with a bar, and what's coming.

/** "Today", "Tomorrow", or "In 5 days". */
@Composable
internal fun untilText(on: LocalDate, today: LocalDate): String = when (val n = ChronoUnit.DAYS.between(today, on)) {
    0L -> stringResource(R.string.today)
    1L -> stringResource(R.string.tomorrow)
    else -> days(R.plurals.in_days, n)
}

/** The way to the month's plan. It hides a hidden salary itself, but a first guess is made of it, so then it's asked first. */
@Composable
internal fun toSplit(data: EntriesData, nav: Nav): () -> Unit {
    val guard = guard(if (guesses(data)) Secret.SALARY else Secret.ALL)
    return { guard { nav.open(SplitPlace()) } }
}

/** What you spend yourself is worked out from what came in, as you never said it. */
internal fun guesses(data: EntriesData): Boolean = data.said?.save != false

@Composable
fun PlanScreen(data: EntriesData, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav, onLimit: SaveLimit) {
    var comes by rememberSaveable { mutableStateOf(false) }
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val month = data.months.of(today)
    val plan = data.plan
    // One question a bill, the oldest first
    val late = remember(data, today) { data.bills.dues(today.minusDays(1)).distinctBy { it.bill.id } }
    val daily = remember(data) { data.daily.waiting(LocalDateTime.now(DHAKA)) }.take(2)
    val likely = remember(data, today) { data.likelyBills(today).take(3) }
    val (going, ended) = data.bills.partition { it.next != null }
    val parts = remember(data, today) { data.parts(month, today) }
    val money = remember(data, today) { data.monthMoney(month, today) }
    val answer = remember(data, today) { data.monthAnswer(today) }
    // What's late this month is in the sum above the list, so it's in the list too. An older one is only asked about
    val coming = (answer?.dues.orEmpty().filter { it.on < today }.map { it.bill to it.on } + going.map { b -> b to (b.open(today.plusYears(2)).firstOrNull { it >= today } ?: b.next) }).sortedBy { it.second }
    val asks = remember(data, today) { data.goalAsks(today) }
    val totals = remember(data, today) { data.lines.totals(month, data.months, data.categories.toCore()) }
    val hidden = Secret.SALARY in LocalSecrets.current
    // As on Home: what would tell a hidden salary stays away (R42)
    val pocket = answer.takeUnless { plan == null || hidden && money.tellsIncome(plan) }
    val split = toSplit(data, nav)
    val form = guard(Secret.ALL)

    NotePage(if (data.way == MonthWay.PAYDAY) stringResource(R.string.plan_month) else stringResource(R.string.plan_of, texts.month(month, today)), null, nav, {}, tab = true, top = {
        if (plan == null) Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.plan_ask_body), color = Band.ink, fontSize = 20.sp, lineHeight = 30.sp)
            Way(R.drawable.ic_plan, R.string.plan_make, Modifier.fillMaxWidth(), split)
        } else if (pocket == null) {
            SpentSoFar(totals.spent, today, data.months.start(month), data.months.end(month), null, SmallFigure)
            Spacer(Modifier.height(16.dp))
        } else Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
            val over = pocket.free.minor < 0
            Text(stringResource(if (over) R.string.over_by else R.string.pocket_over), Modifier.padding(top = 4.dp), Band.ink2)
            // Beside the figure while there's room, as on Home (Q8)
            val beside = pocket.days > 0 && !over && !largeText
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                MoneyFigure(Money(abs(pocket.free.minor)), Modifier.weight(1f), colour = if (over) Band.short else Band.ink, unit = Band.ink2, size = SmallFigure, exact = false)
                if (beside) Column(horizontalAlignment = Alignment.End) {
                    VeilText(null, color = Band.ink, style = MaterialTheme.typography.labelLarge) { it.of(pocket.perDay.text(lang)) }
                    Text(days(R.plurals.a_day_more, pocket.days), color = Band.ink2, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (!beside) VeilText(null, Modifier.padding(top = 4.dp), Band.ink) {
                if (pocket.days == 0L) stringResource(if (pocket.late) R.string.salary_late else R.string.payday_today, pocket.until.shortText(lang))
                else if (over) days(R.plurals.days_to_end, pocket.days) else days(R.plurals.a_day_for, pocket.days, it.of(pocket.perDay.text(lang)))
            }
        }
    }) {
        // What waits for an answer comes first
        if (daily.isNotEmpty() || late.isNotEmpty() || likely.isNotEmpty() || asks.isNotEmpty()) item("asks") {
            Column(Modifier.background(colours.page).padding(12.dp), Arrangement.spacedBy(12.dp)) {
                daily.forEach { (c, day) -> AskDaily(c, day, today, data, db, nav) }
                late.forEach { LateBill(it, data, texts, db, nav) }
                asks.forEach { AskGoals(it, data, today, db, nav) }
                likely.forEach { MaybeBill(it, db, nav) }
            }
        }
        if (plan != null) item("parts") {
            Column {
                LinkHead(stringResource(R.string.plan_where), stringResource(R.string.change), split)
                if (pocket != null) {
                    // What went past a part comes out of it, and bills still due are off it already
                    val whole = money.toUse(plan) - parts.sumOf { it.planned }
                    val used = whole - pocket.free.minor
                    val spent = money.spent - parts.sumOf { minOf(it.used, it.planned) }
                    val gone = if (pocket.days == 0L) null else data.began(month).let { (ChronoUnit.DAYS.between(it, today) + 1f) / ChronoUnit.DAYS.between(it, pocket.until) }
                    PlanRow(stringResource(R.string.pocket), used, if (whole > 0) used.toFloat() / whole else null, true, gone, over = used > whole, small = {
                        val of = it.of(Money(whole.coerceAtLeast(0)).text(lang))
                        if (used > whole) stringResource(R.string.part_over, of, it.of(Money(used - whole).text(lang)))
                        else stringResource(if (used == spent) R.string.pocket_spent else R.string.pocket_gone, of)
                    }) { nav.open(WentPlace(month.toString())) }
                }
                parts.forEachIndexed { i, p ->
                    val family = data.categories.any { it.id == p.category && it.builtInKey == "family" }
                    PlanRow(texts.category(p.category), p.used, if (p.planned > 0) p.used.toFloat() / p.planned else null, pocket == null && i == 0, over = p.used > p.planned, small = {
                        val lang = lang
                        fun sum(minor: Long) = it.of(Money(minor).text(lang))
                        when {
                            p.used > p.planned -> stringResource(R.string.part_over, sum(p.planned), sum(p.used - p.planned))
                            p.used == p.planned -> stringResource(if (family) R.string.part_all_sent else R.string.part_all_used)
                            else -> stringResource(R.string.part_kept, sum(p.planned), sum(p.planned - p.used))
                        }
                    }) { nav.open(CategoryPlace(p.category, month.toString(), part = true)) }
                }
                // Begun partway into this month, its parts wait for the next
                val waiting = data.said?.parts.orEmpty().filterKeys { id -> plan.parts.isEmpty() && data.said != plan && data.categories.any { it.id == id && it.deletedAt == null } }
                waiting.entries.forEach { (id, minor) -> PlainRow(texts.category(id), stringResource(R.string.aside_from, month.plusMonths(1).month.text(lang, long = true)), minor, false, onTap = split) }
                if (money.income == 0L) PlainRow(stringResource(R.string.comes_in), stringResource(R.string.comes_in_small), null, false, lead = { Glyph(R.drawable.ic_in, null, Modifier.padding(end = 10.dp).size(20.dp), colours.accText) }) { comes = true }
                // A limit alone says nothing about saving
                if (money.income > 0 && !money.limitOnly(plan)) {
                    // Going over takes from it
                    val keep = (money.aside(plan) + minOf(answer?.free?.minor ?: 0, 0)).coerceAtLeast(0)
                    // What a goal was given this month is saved too, written down or not
                    val put = maxOf(money.saved, minOf(money.saved + data.keptUnwritten(month), keep))
                    // Its bar and words would tell a hidden salary, so they go with it (R42)
                    PlanRow(stringResource(R.string.savings), if (put > 0) put else keep, if (put > 0 && keep > 0 && !hidden) put.toFloat() / keep else null, pocket == null && parts.isEmpty(), secret = Secret.SALARY, small = if (hidden) ({ stringResource(R.string.savings_away) }) else ({
                        if (put > 0) stringResource(R.string.savings_goal, it.of(Money(keep).text(lang))) else stringResource(R.string.savings_small)
                    }), onTap = split)
                }
            }
        }
        item("goals") { GoalsPart(data, texts, today, plan != null, nav) }
        item("limits") { LimitsPart(data, texts, db, today, nav, onLimit) }
        item("coming") {
            Column {
                Gap()
                val still = answer?.dues.orEmpty().sumOf { it.bill.amount.minor }
                val veil = veil()
                PartHead(stringResource(R.string.coming_bills), if (still > 0) stringResource(R.string.due_this_month, veil.of(Money(still).text(lang))) else null)
                if (data.bills.isEmpty()) Text(stringResource(R.string.bills_none_body), Modifier.padding(horizontal = 24.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
                coming.forEachIndexed { i, (b, on) -> BillRow(b, on ?: today, today, i == 0) { nav.open(BillPlace(b.id)) } }
                AddRow(R.string.add_bill) { nav.open(BillFormPlace()) }
            }
        }
        if (ended.isNotEmpty()) item("ended") {
            Column {
                Gap()
                PartHead(stringResource(R.string.ended_bills))
                ended.forEachIndexed { i, b -> PlainRow(b.name, progress(b), b.amount.minor, i == 0) { nav.open(BillPlace(b.id)) } }
            }
        }
        item("daily") {
            Column {
                Gap()
                PartHead(stringResource(R.string.daily_costs))
                if (data.daily.costs.isEmpty()) Text(stringResource(R.string.daily_note), Modifier.padding(horizontal = 24.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
                data.daily.costs.forEachIndexed { i, c ->
                    val veil = veil()
                    val ahead = remember(data, today) { data.dailyLeft(today, data.daily.copy(costs = listOf(c))) }
                    val sums = c.each.groupBy { it.categoryId }.takeIf { it.size > 1 }?.map { (id, on) -> (id?.let(texts::category) ?: stringResource(R.string.not_tagged_yet)) + " " + veil.of(Money(on.sumOf { it.amount.minor }).text(lang)) }?.joinToString(", ")
                    val small = listOfNotNull(
                        listOf(daysText(c.days), stringResource(if (c.asks) R.string.daily_asks else R.string.daily_auto)).inOneLine(), sums,
                        if (ahead.isEmpty()) null else days(R.plurals.daily_ahead, ahead.size.toLong(), veil.of(Money(ahead.values.sum()).text(lang))),
                    ).joinToString("\n")
                    PlainRow(c.name, small, c.amount.minor, i == 0, lead = { Glyph(iconOf(data.categories.firstOrNull { it.id == c.each.first().categoryId }?.builtInKey), null, Modifier.padding(end = 14.dp).size(22.dp), colours.accText) }) { form { nav.open(DailyPlace(c.id)) } }
                }
                AddRow(R.string.daily_add) { nav.open(DailyPlace()) }
            }
        }
    }
    if (comes) CashSheet(data, texts, db, scope, cameIn = true, nav = nav) { comes = false }
}

/** One part of the plan: what it took, and a bar of how much that is of it. [today] marks how much of the month is gone, and past the part the bar is amber. The words say it too. */
@Composable
internal fun PlanRow(name: String, minor: Long, share: Float?, first: Boolean, today: Float? = null, over: Boolean = false, secret: Secret? = null, small: (@Composable (Veil) -> String)?, onTap: () -> Unit) = Column {
    if (!first) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp).padding(horizontal = 24.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f).padding(end = 8.dp), style = LocalTextStyle.current.copy(lineHeightStyle = Tight))
            MoneyText(Money(minor), style = MaterialTheme.typography.labelLarge.copy(lineHeightStyle = Tight), secret = secret)
            Glyph(R.drawable.ic_right, null, Modifier.padding(start = 4.dp).size(16.dp), colours.ink3)
        }
        if (share != null) {
            val ink = colours.ink
            Box(Modifier.fillMaxWidth().height(8.dp).drawWithContent {
                drawContent()
                if (today != null) (size.width * today).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx()).let { drawLine(ink, Offset(it, -4.dp.toPx()), Offset(it, size.height + 4.dp.toPx()), 2.dp.toPx()) }
            }.clearAndSetSemantics {}) {
                Spacer(Modifier.fillMaxWidth().fillMaxHeight().background(colours.rule2))
                Spacer(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().background(if (over) colours.second else colours.first).engraved())
            }
        }
        if (small != null) VeilText(null, color = colours.ink3, style = MaterialTheme.typography.bodyMedium.copy(lineHeightStyle = Tight), text = small)
    }
}

/** A bill by its day, as on a calendar's leaf. */
@Composable
private fun BillRow(b: Bill, on: LocalDate, today: LocalDate, first: Boolean, onTap: () -> Unit) {
    val small = listOfNotNull(if (on < today) stringResource(R.string.bill_unpaid) else untilText(on, today), stringResource(R.string.bill_in_savings).takeIf { b.saving }, progress(b), stringResource(R.string.amount_changes).takeIf { b.isAbout }).inOneLine()
    PlainRow(b.name, small, b.amount.minor, first, smallColour = if (on < today) colours.short else colours.ink3, lead = {
        val (day, name) = on.dayMonth(lang).split(' ', limit = 2)
        Column(Modifier.widthIn(min = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(day, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            Text(name, color = colours.ink3, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.padding(horizontal = 12.dp).width(1.dp).height(36.dp).background(colours.rule))
    }, onTap = onTap)
}

/** "+ Add a bill", under the ones there are. */
@Composable
internal fun AddRow(@StringRes text: Int, onTap: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = 52.dp).padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Glyph(R.drawable.ic_plus, null, Modifier.size(20.dp), colours.accText)
    Text(stringResource(text), color = colours.accText, fontWeight = FontWeight.Medium)
}
