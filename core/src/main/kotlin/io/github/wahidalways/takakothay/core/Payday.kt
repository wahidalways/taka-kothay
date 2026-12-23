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
 * The payday answer (R29): the [money] you have from [today] until the day before [until], less the [dues] still to pay
 * by then, at the [pace] you spend a day. [until] is payday, or with no salary to go by (not [salary]) the next month's
 * first day.
 */
data class PaydayAnswer(val money: Money, val pace: Money, val today: LocalDate, val until: LocalDate, val salary: Boolean = true, val dues: List<Due> = emptyList()) {
    /** 0 from payday on, until the salary comes. */
    val days: Long = ChronoUnit.DAYS.between(today, until).coerceAtLeast(0)
    val late: Boolean get() = today > until

    val free: Money get() = Money(money.minor - dues.sumOf { it.bill.amount.minor }, money.currency)

    /** Safe to spend a day, in whole taka. */
    val perDay: Money get() = Money(if (days == 0L) 0 else free.minor.coerceAtLeast(0) / days / 100 * 100, money.currency)

    /** Below zero, you'd run short. */
    val left: Money get() = Money(free.minor - pace.minor * days, money.currency)

    /** What's left [after] so many days at your pace, with the bills due up to the [paid]th day from today. */
    fun left(after: Long, paid: Long): Long = money.minor - pace.minor * after - dues.sumOf { if (it.on <= today.plusDays(paid)) it.bill.amount.minor else 0 }

    /** The day the money runs out, each bill on its own day, or null when it lasts. */
    val shortOn: LocalDate? get() = if (left.minor >= 0) null else (0L..days).firstOrNull { left(it + 1, it) < 0 }?.let(today::plusDays) ?: today

    /** As if you'd spent [money] today (R51). */
    fun after(money: Money) = copy(money = Money(this.money.minor - money.minor, money.currency))
}

/** To the nearest Tk 50, for "about", without its sign. */
fun Money.about(): Money = Money((abs(minor) + 25_00) / 50_00 * 50_00, currency)
