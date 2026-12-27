package io.github.wahidalways.takakothay.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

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
 * categories, like family, and the rest is your own spending. What came in above it is saved. An older plan says how
 * much to [save] instead. [since] is the day you began with it, when that wasn't the start of a month. [only] is what
 * one month has in its place.
 */
data class MonthPlan(val save: Boolean, val minor: Long, val parts: Map<Long, Long> = emptyMap(), val since: LocalDate? = null, val only: OneMonth? = null) {
    /** "spend 2000000 2=1000000", as Settings keeps it. An older version of the app reads its first two words. */
    fun code(): String = (listOf(if (save) "save" else "spend", "$minor") + parts.map { (id, on) -> "$id=$on" } + listOfNotNull(since?.let { "since=$it" }, only?.let { o -> (listOf("only=${o.month}", "${o.minor}") + o.parts.map { (id, on) -> "$id:$on" }).joinToString("/") })).joinToString(" ")

    /**
     * What of it [month] has: the one it began in, only your own spending for the days that were left, to about Tk 50.
     * The parts begin the month after. A month that waits for its payday is taken to be a whole one.
     */
    fun on(month: YearMonth, months: Months = Months()): MonthPlan {
        if (only?.month == month) {
            // A month begun halfway has only a share of the plan, so there it's what the change adds
            val usual = copy(only = null).on(month, months)
            return if (!save && usual.minor != minor) usual.freed(only.minor - minor) else MonthPlan(false, only.minor, only.parts)
        }
        val start = months.start(month)
        if (since == null || save || months.of(since) != month || since <= start) return this
        val end = months.end(month)?.plusDays(1) ?: maxOf(start.plusMonths(1), since.plusDays(1))
        val share = (minor - parts.values.sum()) * ChronoUnit.DAYS.between(since, end) / ChronoUnit.DAYS.between(start, end)
        return MonthPlan(false, Money(share).about().minor.takeIf { it > 0 } ?: share)
    }

    /** With [minor] of its savings moved to your own spending, for one month. */
    fun freed(minor: Long): MonthPlan = if (save) copy(minor = (this.minor - minor).coerceAtLeast(0)) else copy(minor = this.minor + minor)

    companion object {
        fun of(code: String): MonthPlan? {
            val words = code.split(' ')
            val minor = words.getOrNull(1)?.toLongOrNull() ?: return null
            val parts = words.drop(2).mapNotNull { w -> w.split('=').mapNotNull(String::toLongOrNull).takeIf { it.size == 2 } }
            return MonthPlan(words[0] == "save", minor, parts.associate { (id, on) -> id to on }, words.firstNotNullOfOrNull { it.removePrefix("since=").takeIf { d -> d != it }?.let(LocalDate::parse) }, words.firstNotNullOfOrNull(OneMonth::of))
        }
    }
}

/** The whole plan of one [month] that isn't like the others: how much to use, and for which parts. */
data class OneMonth(val month: YearMonth, val minor: Long, val parts: Map<Long, Long> = emptyMap()) {
    companion object {
        fun of(word: String): OneMonth? {
            val on = word.removePrefix("only=").takeIf { it != word }?.split('/') ?: return null
            return OneMonth(YearMonth.parse(on[0]), on.getOrNull(1)?.toLongOrNull() ?: return null, on.drop(2).associate { p -> p.split(':').let { it[0].toLong() to it[1].toLong() } })
        }
    }
}

/** One part of the plan in one month: what you [planned] for a [category], what you [used], and what's still [kept] for it. */
data class Part(val category: Long, val planned: Long, val used: Long, val kept: Long)

/**
 * A month's own money (R29, owner 23 Dec): what you [earned] in it, never what your accounts hold. [expected] is the
 * salary that hasn't come yet. [sent] to people isn't sorted, and [saved] is what you put into
 * savings, with the deposits still due this month. Loans and what you paid for others are no part of it: they're owed,
 * neither earned nor spent (R38, owner 25 Dec). [salaried] is that this month has a salary, here or expected.
 */
data class MonthMoney(val earned: Long, val expected: Long = 0, val spent: Long = 0, val sent: Long = 0, val saved: Long = 0, val salaried: Boolean = true) {
    val income: Long get() = earned + expected

    /** What isn't gone, with what you saved. */
    val left: Long get() = income - spent - sent

    /** A limit that more came in than yet: with no salary, the first Tk 500 a student earns doesn't make it Tk 500 (owner, 25 Dec). */
    fun limitOnly(plan: MonthPlan?): Boolean = plan != null && !plan.save && !salaried && income < plan.minor

    /** What the month has for bills and spending. A deposit fills the plan, so it isn't taken off twice. With no salary, a limit stands on its own. */
    fun toUse(plan: MonthPlan?): Long = when {
        plan == null || plan.save -> income - maxOf(plan?.minor ?: 0, saved)
        income == 0L || !salaried -> plan.minor
        else -> minOf(plan.minor, income - saved)
    }

    /** Whether what's left to spend gives your income away: with what you spent beside it, anyone could add it up (R42). */
    fun tellsIncome(plan: MonthPlan?): Boolean = income > 0 && (plan == null || plan.save || salaried && plan.minor > income - saved)

    /** What stays aside at the end of the month by [plan]. */
    fun aside(plan: MonthPlan?): Long = if (income == 0L) 0 else (income - toUse(plan)).let { if (salaried) it else it.coerceAtLeast(0) }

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

    /** [perDay] as "about" says it. A small one stays as it is, or it could round to nothing. */
    val aDay: Money get() = perDay.roughly()

    /** At the end, at your pace. Below zero, you'd go over. */
    val left: Money get() = Money(free.minor - pace.minor * days, money.currency)

    /** What's left [after] so many days at your pace, with the bills and [daily] costs up to the [paid]th day from today. */
    fun left(after: Long, paid: Long): Long = money.minor - pace.minor * after - dues.sumOf { if (it.on <= today.plusDays(paid)) it.bill.amount.minor else 0 } - daily.filterKeys { it <= today.plusDays(paid) }.values.sum()

    /** The day the money runs out, each bill on its own day, or null when it lasts. */
    val shortOn: LocalDate? get() = if (left.minor >= 0) null else (0L..days).firstOrNull { left(it + 1, it) < 0 }?.let(today::plusDays) ?: today

    /** As if you'd spent [money] today (R51). */
    fun after(money: Money) = copy(money = Money(this.money.minor - money.minor, money.currency))
}

/** How your own spending came to what's left (owner, 28 Dec): the [plan] less what you [spent], what's still to [pay] and what you [sent] and didn't sort. [apart] is what of the bills the plan's parts pay. */
data class OwnMonth(val plan: Long, val spent: Long, val pay: Long, val sent: Long, val apart: Long)

/** That for Home's own [plan] and [spent]. Money sent comes out of the [family] part first, as in what it keeps, and what the bills take is the rest, so it always adds up. */
fun PaydayAnswer.own(plan: Long, spent: Long, sent: Long, family: Part?): OwnMonth {
    val mine = sent - (family?.let { minOf(it.used + sent, it.planned) - minOf(it.used, it.planned) } ?: 0)
    val pay = plan - spent - mine - free.minor
    return OwnMonth(plan, spent, pay, mine, dues.sumOf { it.bill.amount.minor } + daily.values.sum() - pay)
}

/** Which of your money pays: your own spending, what this month saves, both of them, or what you put by before. */
enum class PaidFrom { OWN, MONTH, BOTH, SAVED }

/** One way to pay a price (R51). [take] comes out of this month's savings, and [short] is what's missing. */
data class Source(val from: PaidFrom, val take: Long = 0, val short: Long = 0) {
    val fits: Boolean get() = short == 0L
}

/** Every way there is to pay [price], the best that fits first. [spare] is what this month still saves for nothing else, and [saved] what you put by, null when it isn't known. */
fun PaydayAnswer.sources(price: Long, spare: Long, saved: Long?): List<Source> {
    val own = free.minor.coerceAtLeast(0)
    // What you're over by already comes out of the savings first
    val room = (spare + minOf(free.minor, 0)).coerceAtLeast(0)
    val alone = Source(PaidFrom.OWN, short = (price - own).coerceAtLeast(0))
    val easy = alone.fits && after(Money(price)).shortOn == null
    return listOfNotNull(
        alone.takeIf { easy },
        Source(PaidFrom.MONTH, take = price, short = (price - room).coerceAtLeast(0)).takeIf { room > 0 },
        saved?.takeIf { it > 0 }?.let { Source(PaidFrom.SAVED, short = (price - it).coerceAtLeast(0)) },
        Source(PaidFrom.BOTH, take = room).takeIf { !easy && room in 1..<price && price <= room + own },
        alone.takeIf { !easy },
    ).sortedByDescending { it.fits }
}

/** A month's share of [left], up to a whole Tk 100: it's a promise, so never far above what it takes. */
fun share(left: Long, months: Int): Long = minOf(((left + months - 1) / months + 99_99) / 100_00 * 100_00, left)

/** When what's put by reaches a [price] (R51, owner 25 Dec): this month gives [start] for it, and each month after adds [each]. */
data class SaveUp(val price: Long, val start: Long, val each: Long) {
    /** What there is at the end of the month that's [months] after this one. */
    fun at(months: Int): Long = start + months * each

    /** The first month's end that has enough, or null when three years don't. */
    val ready: Int? get() = (0..36).firstOrNull { at(it) >= price }

    /** The month ends to draw, up to the [ready] one: every one of them, or 6 evenly picked when it's far. */
    val shown: List<Int> get() = (ready ?: 6).let { if (it <= 6) (0..maxOf(it, 3)).toList() else (0..5).map { i -> (i * it / 5f).roundToInt() } }
}

/**
 * Up to three ways to put by for a [price], in equal shares like a goal's (R51, R36). The first is as long as it takes at what a
 * month saves for nothing else, [usual], and the others are sooner. With nothing to go by it's half a year, 9 months and 3.
 * A share this month [can]'t pay, or any while it's [late] in it, begins next month.
 */
fun ways(price: Long, usual: Long, can: Long, late: Boolean): List<SaveUp> {
    if (price <= 0) return emptyList()
    val whole = usual / 100_00 * 100_00
    val n = if (whole <= 0) null else ((price + whole - 1) / whole).coerceAtMost(36).toInt()
    return (if (n == null) listOf(6, 9, 3) else listOf(n, (n * 3 + 3) / 4, n / 2, n + 1)).filter { it in 1..36 }
        .map { share(price, it) }.map { SaveUp(price, if (late || it > can) 0 else it, it) }.distinctBy { it.ready }.take(3)
}

/** [about], but a small one stays as it is. */
fun Money.roughly(): Money = if (minor < 100_00) this else about()

/** To the nearest Tk 50, for "about", without its sign. */
fun Money.about(): Money = Money((abs(minor) + 25_00) / 50_00 * 50_00, currency)
