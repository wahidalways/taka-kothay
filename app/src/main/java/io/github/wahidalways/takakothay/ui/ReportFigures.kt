package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.MonthMoney
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.Part
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.data.EntryLine
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// What a month's report says (R72, design/mockups/report-better-note), worked out without any Android, like HomeFigures.

/** The plan [month] had, and whether that's known. Before the first one that was kept, it's the plan you have now. */
fun EntriesData.planOf(month: YearMonth): Pair<MonthPlan?, Boolean> = plans.keys.filter { it <= month }.maxOrNull()?.let { plans[it]?.on(month) to true } ?: (said?.on(month) to false)

/** The month that just ended, in the first week after it: later, an update would tell of one long past. */
fun EntriesData.justOver(today: LocalDate): YearMonth? {
    val now = months.of(today)
    return months.before(now).takeIf { ChronoUnit.DAYS.between(months.start(now), today) < 7 && it in over(today) }
}

/** The month before [month] to put beside it. Not the one your entries begin in, unless they begin with it: a part of a month would make everything look like more. */
fun EntriesData.beside(month: YearMonth): YearMonth? {
    val last = months.before(month)
    val shown = lines.filter { it.hiddenAt == null }
    val first = shown.minOfOrNull { it.day } ?: return null
    return last.takeIf { shown.any { months.of(it) == last } && first <= months.start(last).plusDays(2) }
}

/** What a month earned and where that went: [pocket] is what you spent besides [parts], which has family even when the plan doesn't. */
data class WentTo(val money: MonthMoney, val pocket: Long, val parts: List<Part>, val plan: MonthPlan?, val known: Boolean) {
    /** What the plan had for your own spending, or null when it didn't say. */
    val planned: Long? = plan?.takeIf { !it.save }?.let { p -> (p.minor - p.parts.values.sum()).coerceAtLeast(0) }

    /** What went past that. */
    val over: Long get() = planned?.let { (pocket - it).coerceAtLeast(0) } ?: 0

    /** What the plan would have kept, or null when it only set a limit. */
    val toKeep: Long? = if (plan == null || money.income == 0L || money.limitOnly(plan)) null else money.aside(plan)
}

fun EntriesData.wentTo(month: YearMonth, today: LocalDate): WentTo {
    val (was, known) = planOf(month)
    val money = monthMoney(month, today)
    val planned = copy(plan = was).parts(month, today)
    val core = categories.toCore()
    val family = core.family.takeIf { id -> planned.none { it.category == id } }?.let { Part(it, 0, lines.totals(month, months, core).familySupport.minor, 0) }?.takeIf { it.used > 0 }
    val parts = planned + listOfNotNull(family)
    return WentTo(money, money.spent - parts.sumOf { it.used }, parts, was, known)
}

/** The categories a day's own spending leaves out: family, Bills and the plan's parts. */
private fun EntriesData.apart(month: YearMonth): Set<Long> = categories.filter { it.builtInKey == "bills" || it.builtInKey == "family" }.map { it.id }.toSet() + planOf(month).first?.parts?.keys.orEmpty()

/** What [month] took day to day: no bill, no part of the plan, and no cash a count found missing, which has no day of its own. */
fun EntriesData.dayToDay(month: YearMonth): List<EntryLine> = apart(month).let { apart -> lines.counted(month, months).filter { it.id !in billed && it.categoryId !in apart && !it.type.fromCount } }

/** Each day of [month] of these. */
fun EntriesData.daysOf(month: YearMonth, on: List<EntryLine>): List<Long> = months.start(month).let { start -> on.perDay(start, months.end(month) ?: maxOf(start, on.maxOfOrNull { it.day } ?: start)) }

/** A day of the week that took the most: [times] in the month, [minor] in all, and what the [others] took. */
data class BigDay(val on: DayOfWeek, val times: Int, val minor: Long, val others: Int, val rest: Long)

/** Null unless it took at least double what another day does, and no one day of it over two thirds: one big buy is no habit. */
fun List<Long>.bigDay(start: LocalDate): BigDay? {
    val (on, days) = indices.groupBy { start.plusDays(it.toLong()).dayOfWeek }.maxByOrNull { (_, d) -> d.sumOf(::get) } ?: return null
    val big = BigDay(on, days.size, days.sumOf(::get), size - days.size, sum() - days.sumOf(::get))
    return big.takeIf { size >= 14 && big.minor > 0 && days.maxOf(::get) * 3 <= big.minor * 2 && big.minor * big.others >= 2 * big.rest * big.times }
}

/** A [category] that moved from what it [was] in the month before, and the day of the week that took at least half of it. */
data class Moved(val category: Long, val minor: Long, val was: Long, val mostly: DayOfWeek?) {
    val by: Long get() = minor - was
}

/** What went up the most and what went down the most, by a sixth and Tk 100 at least. Less is no news. */
fun EntriesData.moved(month: YearMonth): List<Moved> {
    val last = beside(month) ?: return emptyList()
    val core = categories.toCore()
    val now = lines.totals(month, months, core).byCategory
    val then = lines.totals(last, months, core).byCategory
    val apart = planOf(month).first?.parts?.keys.orEmpty() + setOfNotNull(core.family, core.fees)
    val all = (now.keys + then.keys).filterNotNull().filter { it !in apart }.map { id ->
        val on = daysOf(month, lines.counted(month, months).filter { core.countedAs(it.categoryId) == id })
        Moved(id, now[id]?.minor ?: 0, then[id]?.minor ?: 0, on.bigDay(months.start(month))?.takeIf { it.minor >= it.rest }?.on)
    }.filter { kotlin.math.abs(it.by) >= maxOf(100_00L, it.was / 6) }
    return listOfNotNull(all.filter { it.by > 0 }.maxByOrNull { it.by }, all.filter { it.by < 0 }.minByOrNull { it.by })
}

/** The one buy that took the most, once there are a few to pick from. */
fun EntriesData.biggestBuy(month: YearMonth): EntryLine? =
    dayToDay(month).filter { it.countAs == CountAs.SPENT && it.direction == Direction.OUT && !it.waits && !it.saved }.takeIf { it.size >= 3 }?.maxByOrNull { it.spentMinor }

/** A plan to pick for this month, and how many months [of] yours it comes from: 0 is the plan you have. */
data class NextPlan(val pocket: Long, val plan: MonthPlan, val of: Int)

/** What you usually spend, to the nearest Tk 500, and the plan you have. Only one when they're the same. Never more than what comes in leaves. */
fun EntriesData.nextPlans(today: LocalDate): List<NextPlan> {
    val was = said?.takeIf { !it.save } ?: return emptyList()
    val kept = was.parts.values.sum()
    val same = NextPlan((was.minor - kept).coerceAtLeast(0), was, 0)
    val full = lastFull(today)
    if (full.isEmpty()) return listOf(same)
    val money = monthMoney(months.of(today), today)
    val room = if (money.income == 0L || money.limitOnly(was)) Long.MAX_VALUE else (money.income - kept).coerceAtLeast(0)
    val pocket = minOf((full.map { copy(plans = emptyMap()).wentTo(it, today).pocket }.average().toLong() + 250_00) / 500_00 * 500_00, room)
    return if (pocket <= 0 || pocket == same.pocket) listOf(same) else listOf(NextPlan(pocket, was.copy(minor = pocket + kept), full.size), same)
}

/** The notes that a month's report was seen, and that its next month has a plan. */
fun reportNote(month: YearMonth) = "report $month"
fun planNote(month: YearMonth) = "plan $month"
