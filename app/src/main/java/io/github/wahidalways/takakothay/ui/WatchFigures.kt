package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.locksAway
import io.github.wahidalways.takakothay.core.share
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.GoalMonthRow
import io.github.wahidalways.takakothay.data.GoalPutRow
import io.github.wahidalways.takakothay.data.GoalRow
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

// What only watches your money: limits (R35), goals (R36) and a week's spending (R58; design/mockups/before-release-note).
// None of it is taken off anything, so no taka is counted twice. Without any Android, like HomeFigures.

/** The most for a [category] in a month, and what's [used] of it, with what's a closer look at it: tea counts in Food. */
data class Limit(val category: Long, val minor: Long, val used: Long, val tells: Boolean) {
    val over: Boolean get() = used > minor

    /** 100 once it's all gone, 80 from there on, or 0. */
    val part: Int get() = if (used >= minor) 100 else if (used * 5 >= minor * 4) 80 else 0
}

/** What your savings paid is no month's money, so it's in no limit. */
fun EntriesData.used(category: Long, month: YearMonth): Long = byCategory(month).let { by -> withCloser(category).sumOf { by[it]?.minor ?: 0 } }

private fun EntriesData.byCategory(month: YearMonth): Map<Long?, Money> = once("byCategory", month) { lines.ofMonth().totals(month, months, categories.toCore()).byCategory }

fun EntriesData.limits(month: YearMonth): List<Limit> {
    val on = categories.filter { it.limitMinor != null && it.deletedAt == null }.ifEmpty { return emptyList() }
    val by = byCategory(month)
    return on.map { c -> Limit(c.id, c.limitMinor ?: 0, withCloser(c.id).sumOf { by[it]?.minor ?: 0 }, c.limitTells) }
}

/** Something you save for, with what you put in it, the newest first, and what you said about each month. */
data class Goal(val row: GoalRow, val puts: List<GoalPutRow>, val said: Map<YearMonth, GoalMonthRow> = emptyMap()) {
    val has: Long = puts.sumOf { it.amountMinor }.coerceAtLeast(0)
    val left: Long get() = (row.targetMinor - has).coerceAtLeast(0)
    val by: YearMonth = YearMonth.parse(row.byMonth)
    val from: YearMonth? = row.fromMonth?.let(YearMonth::parse)
}

/**
 * What to keep a month, [from] which one and for how many. [want] is this month's own share, which you may have changed,
 * and [still] what of it isn't in yet: 0 once you answered, or before it starts.
 */
data class Pace(val each: Long, val from: YearMonth, val months: Int, val want: Long = 0, val still: Long = 0)

private fun YearMonth.upTo(to: YearMonth): Int = (ChronoUnit.MONTHS.between(this, to) + 1).toInt()

/** For a goal that isn't there yet: [left] to keep from [from] on, by the end of [by]. Your [own] amount a month stays, unless it would be late. */
fun pace(left: Long, by: YearMonth, from: YearMonth, own: Long = 0): Pace? = if (left <= 0 || by < from) null else from.upTo(by).let { Pace(if (own * it >= left) minOf(own, left) else share(left, it), from, it) }

/** The month [each] a month from [from] on gets [left] there, or null when three years don't. */
fun doneBy(left: Long, each: Long, from: YearMonth): YearMonth? = if (left <= 0 || each <= 0) null else ((left + each - 1) / each).takeIf { it <= 36 }?.let { from.plusMonths(it - 1) }

/** What went into it for [month]: marked for it, or saved in it. */
fun EntriesData.put(g: Goal, month: YearMonth): Long = g.puts.filter { p ->
    if (p.entryId != null) months.of(Instant.ofEpochMilli(p.at).dhakaDate()) == month else p.month == month.toString()
}.sumOf { it.amountMinor }.coerceAtLeast(0)

/** What it takes to be in time, in the months the plan goes by. Null once it's there or its time is over. */
fun EntriesData.pace(g: Goal, month: YearMonth): Pace? {
    if (g.left <= 0 || g.by < month) return null
    if (g.from != null && g.from > month) return pace(g.left, g.by, g.from, g.row.ownMinor)
    val put = put(g, month)
    val said = g.said[month]
    // As if nothing was in for this month: a small part of it doesn't settle it
    val whole = pace(g.row.targetMinor - (g.has - put), g.by, month, g.row.ownMinor) ?: return null
    val want = minOf(said?.amountMinor ?: whole.each, g.left + put)
    val settled = said?.way == GoalMonthRow.SKIP || said?.way == GoalMonthRow.DONE || put > 0 && put >= want
    // With an amount of its own this month, the months after it share what that leaves
    val later = if (said?.amountMinor == null) null else pace(g.left + put - want, g.by, month.plusMonths(1), g.row.ownMinor)
    if (!settled) return whole.copy(each = later?.each ?: whole.each, want = want, still = want - put)
    return pace(g.left, g.by, if (g.by > month) month.plusMonths(1) else month, g.row.ownMinor)?.copy(want = want)
}

/** What [month] would have kept for a goal you left out of it, or null when you didn't. */
fun EntriesData.skipped(g: Goal, month: YearMonth): Long? = g.said[month]?.takeIf { it.way == GoalMonthRow.SKIP && put(g, month) == 0L && g.left > 0 }?.let { pace(g.copy(said = g.said - month), month)?.still ?: 0 }

/** What the goals of the plan take a month, all together. */
fun EntriesData.goalsEach(month: YearMonth): Long = goals.filter { it.row.inPlan }.sumOf { pace(it, month)?.each ?: 0 }

/** What each month of the plan saves for no goal. Null without a plan, or an income to save from. */
fun EntriesData.goalRoom(today: LocalDate): Long? = months.of(today).let { m ->
    val income = monthMoney(m, today).income
    said?.takeIf { income > 0 }?.let { p -> ((if (p.save) p.minor else income - p.minor) - goalsEach(m)).coerceAtLeast(0) }
}

/** The month is nearly over, so what you save for most likely begins with the next one. */
fun EntriesData.lateIn(today: LocalDate): Boolean = daysLeft(today) <= 7

/** Its share of [month] before you changed anything about it. */
fun EntriesData.usualShare(g: Goal, month: YearMonth): Long = pace(g.left + put(g, month), g.by, month, g.row.ownMinor)?.each ?: 0

/** What this month saved that no goal has: you may give it to one, and nothing more needs keeping. */
fun EntriesData.looseSavings(month: YearMonth): Long = (savedIn(month) - goals.sumOf { put(it, month) }).coerceAtLeast(0)

private fun EntriesData.savedIn(month: YearMonth): Long = pot.let { pot -> lines.counted(month, months).filter { it.saved && !it.fromSaved && pot(it) }.sumOf { it.spentMinor } }

/** What the goals were given this month above the savings you wrote. Where the app knows all you've put by, there's no such thing. */
fun EntriesData.keptUnwritten(month: YearMonth): Long = if (saved != null) 0 else (goals.sumOf { put(it, month) } - savedIn(month)).coerceAtLeast(0)

/** What of this month's savings is the goals', in already or still to come, so nothing else can count on it. */
fun EntriesData.goalsHold(month: YearMonth): Long = keptUnwritten(month) + goals.filter { it.row.inPlan }.sumOf { pace(it, month)?.still ?: 0 }

/** The goals to ask about today, and whether it's the last question of the month. */
data class GoalAsk(val goals: List<Pair<Goal, Long>>, val end: Boolean)

/**
 * Once a month, when a salary of it is in or from its first day (owner, 26 Dec). One you weren't sure of waits for the last 3 days,
 * and then no salary is waited for either: a second job may never pay.
 */
fun EntriesData.goalAsks(today: LocalDate): List<GoalAsk> {
    val month = months.of(today)
    val due = goals.filter { it.row.inPlan }.mapNotNull { g -> pace(g, month)?.still?.takeIf { it > 0 }?.let { g to it } }
    val end = daysLeft(today) <= 3
    val paid = lines.any { it.isSalary && it.hiddenAt == null && months.of(it) == month }
    if (due.isEmpty() || !paid && !end && monthMoney(month, today).expected > 0) return emptyList()
    val (unsure, sure) = due.partition { it.first.said[month]?.way == GoalMonthRow.UNSURE }
    return listOf(GoalAsk(sure, false), GoalAsk(if (end) unsure else emptyList(), true)).filter { it.goals.isNotEmpty() }
}

/** This month's plan, with what you moved from a goal to your own spending. */
fun EntriesData.freed(today: LocalDate): EntriesData = months.of(today).let { m -> goals.sumOf { it.said[m]?.freedMinor ?: 0 } }.let { if (it == 0L || plan == null) this else copy(plan = plan.freed(it)) }

fun goals(rows: List<GoalRow>, puts: List<GoalPutRow>, said: List<GoalMonthRow> = emptyList()): List<Goal> {
    val (by, on) = puts.groupBy { it.goalId } to said.groupBy { it.goalId }
    return rows.map { r -> Goal(r, by[r.id].orEmpty(), on[r.id].orEmpty().associateBy { YearMonth.parse(it.month) }) }
}

/** What of your savings is in no goal, below 0 when the goals hold more. Null while the app doesn't know what you've put by. */
val EntriesData.freeSavings: Long? get() = saved?.let { it - goals.sumOf { g -> g.has } }

/** The goals money you just saved may be for. Not of a DPS: that's locked away. */
fun EntriesData.goalsFor(category: Long?, name: String): List<Goal> = if (category in categories.toCore().savings && !locksAway(name)) goals.filter { it.left > 0 } else emptyList()

/** The Friday the week of [day] begins with. */
fun weekOf(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY))

/** Seven days from a Friday, or as far as today: what each took, and each category's beside the week [before], which is null when your entries don't go back that far. [sent] isn't sorted yet, and [loose] is cash a count found gone. */
data class Week(val start: LocalDate, val end: LocalDate, val days: List<Long>, val before: Long?, val parts: List<WeekPart>, val sent: Long, val loose: Long) {
    val minor: Long get() = days.sum()
}

data class WeekPart(val category: Long?, val minor: Long, val was: Long)

/** As a month's report: with money sent to people that isn't sorted yet, and without what your savings paid. */
fun EntriesData.week(start: LocalDate, today: LocalDate): Week {
    val core = categories.toCore()
    val all = lines.ofMonth().filter { it.hiddenAt == null && it.currency == Money.BDT }
    fun on(from: LocalDate, to: LocalDate) = all.filter { it.day in from..to }
    fun List<EntryLine>.out() = totals(core).let { it.spent.minor + it.sentWaiting.minor }
    val end = minOf(start.plusDays(6), today)
    val now = on(start, end)
    val last = on(start.minusDays(7), end.minusDays(7))
    val (by, was) = now.totals(core) to last.totals(core)
    val each = now.groupBy { it.day }
    return Week(
        start, end, (0L..6).map { each[start.plusDays(it)].orEmpty().out() }, last.out().takeIf { all.any { it.day <= start.minusDays(7) } },
        by.byCategory.filterValues { it.minor > 0 }.map { (id, sum) -> WeekPart(id, sum.minor, was.byCategory[id]?.minor ?: 0) }.sortedByDescending { it.minor }, by.sentWaiting.minor, by.notItemised.minor,
    )
}

/** The weeks that are over and have spending, the newest first, 12 at most. */
fun EntriesData.weeksOver(today: LocalDate): List<LocalDate> = weekOf(today).let { now ->
    lines.filter { it.hiddenAt == null && it.countAs == CountAs.SPENT }.map { weekOf(it.day) }.filter { it < now }.distinct().sortedDescending().take(12)
}
