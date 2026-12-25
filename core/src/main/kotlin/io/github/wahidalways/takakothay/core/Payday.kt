package io.github.wahidalways.takakothay.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Payday each month (R26): [day], and when that's a Friday or Saturday the Thursday [before] it or the Sunday after. */
data class PaydayRule(val day: Int, val before: Boolean) {
    fun on(month: YearMonth): LocalDate {
        val d = month.atDay(minOf(day, month.lengthOfMonth()))
        return when (d.dayOfWeek) {
            DayOfWeek.FRIDAY -> if (before) d.minusDays(1) else d.plusDays(2)
            DayOfWeek.SATURDAY -> if (before) d.minusDays(2) else d.plusDays(1)
            else -> d
        }
    }

    /** How far a salary that came on [on] is from the payday nearest to it. */
    fun missed(on: LocalDate): Long = (-1L..1L).minOf { abs(ChronoUnit.DAYS.between(this.on(YearMonth.from(on).plusMonths(it)), on)) }
}

/** The rule that fits the days your last 6 [salaries] came, or null with none. With nothing to tell it by, the Sunday after. */
fun paydayRule(salaries: List<LocalDate>): PaydayRule? {
    val last = salaries.sorted().takeLast(6)
    val newest = last.lastOrNull() ?: return null
    return (1..31).flatMap { listOf(PaydayRule(it, false), PaydayRule(it, true)) }
        .maxWith(compareBy({ r -> last.count { r.missed(it) == 0L } }, { r -> -last.sumOf(r::missed) }, { it.day == newest.dayOfMonth }, { !it.before }, { -it.day }))
}

/**
 * The payday after your newest salary. It's in the past while that salary is late (R50). Null with no salary, or when the
 * newest is over 45 days old, as that job may be over (as for [likelySalary]).
 */
fun nextPayday(salaries: List<LocalDate>, today: LocalDate): LocalDate? {
    val newest = salaries.maxOrNull()?.takeIf { ChronoUnit.DAYS.between(it, today) <= 45 } ?: return null
    val rule = paydayRule(salaries) ?: return null
    // Half a month on, or one that came a few days early would leave its own payday still to come
    return (0L..2L).map { rule.on(YearMonth.from(newest).plusMonths(it)) }.first { ChronoUnit.DAYS.between(newest, it) >= 15 }
}

/**
 * What you plan for every month (R29, owner 25 Dec): to use no more than [minor], of which [parts] are kept for their
 * categories, like family, and the rest is your pocket money. What came in above it is saved. An older plan says how
 * much to [save] instead.
 */
data class MonthPlan(val save: Boolean, val minor: Long, val parts: Map<Long, Long> = emptyMap()) {
    /** "spend 2000000 2=1000000", as Settings keeps it. An older version of the app reads its first two words. */
    fun code(): String = (listOf(if (save) "save" else "spend", "$minor") + parts.map { (id, on) -> "$id=$on" }).joinToString(" ")

    companion object {
        fun of(code: String): MonthPlan? {
            val words = code.split(' ')
            val minor = words.getOrNull(1)?.toLongOrNull() ?: return null
            val parts = words.drop(2).mapNotNull { w -> w.split('=').mapNotNull(String::toLongOrNull).takeIf { it.size == 2 } }
            return MonthPlan(words[0] == "save", minor, parts.associate { (id, on) -> id to on })
        }
    }
}

/** One part of the plan in one month: what you [planned] for a [category], what you [used], and what's still [kept] for it. */
data class Part(val category: Long, val planned: Long, val used: Long, val kept: Long)

/**
 * A month's own money (R29, owner 23 Dec): what you [earned] in it, never what your accounts hold. [expected] is the
 * salary that hasn't come yet. [sent] to people isn't sorted, and [saved] is what you put into
 * savings, with the deposits still due this month. Loans and what you paid for others are no part of it: they're owed,
 * neither earned nor spent (R38, owner 25 Dec).
 */
data class MonthMoney(val earned: Long, val expected: Long = 0, val spent: Long = 0, val sent: Long = 0, val saved: Long = 0) {
    val income: Long get() = earned + expected

    /** What isn't gone, with what you saved. */
    val left: Long get() = income - spent - sent

    /** What the month has for bills and spending. A deposit fills the plan, so it isn't taken off twice. With no income known, a limit stands on its own. */
    fun toUse(plan: MonthPlan?): Long = when {
        plan == null || plan.save -> income - maxOf(plan?.minor ?: 0, saved)
        income == 0L -> plan.minor
        else -> minOf(plan.minor, income - saved)
    }

    /** Whether what's left to spend gives your income away: with what you spent beside it, anyone could add it up (R42). */
    fun tellsIncome(plan: MonthPlan?): Boolean = income > 0 && (plan == null || plan.save || plan.minor > income - saved)

    /** What stays aside at the end of the month by [plan]. */
    fun aside(plan: MonthPlan?): Long = if (income == 0L) 0 else income - toUse(plan)

    /** What of [aside] could still pay for something: a deposit made or still due can't. */
    fun spare(plan: MonthPlan?): Long = (aside(plan) - saved).coerceAtLeast(0)
}

/**
 * The month's answer (R29): the [money] still yours to use from [today] until the day before [until], less the [dues]
 * and [daily] costs still to pay by then, at the [pace] you spend a day.
 */
data class PaydayAnswer(val money: Money, val pace: Money, val today: LocalDate, val until: LocalDate, val dues: List<Due> = emptyList(), val daily: Map<LocalDate, Long> = emptyMap()) {
    /** 0 only from payday on, when your months go from payday to payday and the salary hasn't come. */
    val days: Long = ChronoUnit.DAYS.between(today, until).coerceAtLeast(0)
    val late: Boolean get() = today > until

    val free: Money get() = Money(money.minor - dues.sumOf { it.bill.amount.minor } - daily.values.sum(), money.currency)

    /** What that is a day, in whole taka. */
    val perDay: Money get() = Money(if (days == 0L) 0 else free.minor.coerceAtLeast(0) / days / 100 * 100, money.currency)

    /** At the end, at your pace. Below zero, you'd go over. */
    val left: Money get() = Money(free.minor - pace.minor * days, money.currency)

    /** What's left [after] so many days at your pace, with the bills and [daily] costs up to the [paid]th day from today. */
    fun left(after: Long, paid: Long): Long = money.minor - pace.minor * after - dues.sumOf { if (it.on <= today.plusDays(paid)) it.bill.amount.minor else 0 } - daily.filterKeys { it <= today.plusDays(paid) }.values.sum()

    /** The day the money runs out, each bill on its own day, or null when it lasts. */
    val shortOn: LocalDate? get() = if (left.minor >= 0) null else (0L..days).firstOrNull { left(it + 1, it) < 0 }?.let(today::plusDays) ?: today

    /** As if you'd spent [money] today (R51). */
    fun after(money: Money) = copy(money = Money(this.money.minor - money.minor, money.currency))
}

/** To the nearest Tk 50, for "about", without its sign. */
fun Money.about(): Money = Money((abs(minor) + 25_00) / 50_00 * 50_00, currency)
