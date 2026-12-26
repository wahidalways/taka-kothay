package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.locksAway
import io.github.wahidalways.takakothay.core.roundUp
import io.github.wahidalways.takakothay.data.EntryLine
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
fun EntriesData.used(category: Long, month: YearMonth): Long = lines.ofMonth().totals(month, months, categories.toCore()).byCategory.let { by -> withCloser(category).sumOf { by[it]?.minor ?: 0 } }

fun EntriesData.limits(month: YearMonth): List<Limit> {
    val on = categories.filter { it.limitMinor != null && it.deletedAt == null }.ifEmpty { return emptyList() }
    val by = lines.ofMonth().totals(month, months, categories.toCore()).byCategory
    return on.map { c -> Limit(c.id, c.limitMinor ?: 0, withCloser(c.id).sumOf { by[it]?.minor ?: 0 }, c.limitTells) }
}

/** Something you save for, with what you put in it, the newest first. */
data class Goal(val row: GoalRow, val puts: List<GoalPutRow>) {
    val has: Long = puts.sumOf { it.amountMinor }.coerceAtLeast(0)
    val left: Long get() = (row.targetMinor - has).coerceAtLeast(0)
    val by: YearMonth = YearMonth.parse(row.byMonth)

    /** What to keep a month to have it in time, from which month and for how many. Null once it's there or its time is over. */
    fun pace(today: LocalDate): Pace? = pace(left, by, today, puts.any { it.amountMinor > 0 && it.at.toMonth() == YearMonth.from(today) })
}

data class Pace(val each: Long, val from: YearMonth, val months: Int)

/** [already] is that something went in this month, so it goes on with the next one. */
fun pace(left: Long, by: YearMonth, today: LocalDate, already: Boolean): Pace? {
    val now = YearMonth.from(today)
    if (left <= 0 || by < now) return null
    val from = if (already && by > now) now.plusMonths(1) else now
    val n = (ChronoUnit.MONTHS.between(from, by) + 1).toInt()
    return Pace(minOf(roundUp(left, n), left), from, n)
}

private fun Long.toMonth() = YearMonth.from(Instant.ofEpochMilli(this).dhakaDate())

fun goals(rows: List<GoalRow>, puts: List<GoalPutRow>): List<Goal> = puts.groupBy { it.goalId }.let { by -> rows.map { Goal(it, by[it.id].orEmpty()) } }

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
