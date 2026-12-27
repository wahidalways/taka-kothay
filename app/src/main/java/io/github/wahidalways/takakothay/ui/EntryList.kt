package io.github.wahidalways.takakothay.ui

import java.time.temporal.ChronoUnit
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.Months
import io.github.wahidalways.takakothay.core.Pay
import io.github.wahidalways.takakothay.core.likelySalary
import io.github.wahidalways.takakothay.core.salaryMonth
import io.github.wahidalways.takakothay.core.toAsciiDigits
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.EntryLine
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth

// What the Entries screen shows, worked out without any Android, so the PC tests cover it.
// A cycle is a month by [Months] (R28), named by its YearMonth.

enum class When { THIS, LAST, WEEK, DATES, MONTH }

/** The filter sheet's choices (R21). Nothing picked in a group means all of it. Serializable, so it survives a restart. */
data class Filter(
    val time: When = When.THIS, val from: LocalDate? = null, val to: LocalDate? = null,
    val kinds: Set<CountAs> = emptySet(), val accounts: Set<Long> = emptySet(), val categories: Set<Long> = emptySet(),
    /** Only money sent to people, or that came in, that isn't sorted yet. */
    val waiting: Direction? = null,
    /** The one month of [When.MONTH]. */
    val month: YearMonth? = null,
    /** Only what was spent in this one, which Spent leaves out. */
    val currency: String? = null,
    /** Only investment returns with your own money in them. */
    val back: Boolean = false,
) : Serializable {
    /** The time it's limited to. This cycle has no limit in the list, which scrolls on into earlier cycles. */
    private fun holds(e: EntryLine, today: LocalDate, months: Months): Boolean = when (time) {
        When.THIS -> true
        When.LAST -> months.of(e) == months.before(months.of(today))
        When.MONTH -> months.of(e) == month
        When.WEEK -> e.day in today.minusDays(6)..today
        When.DATES -> e.day in (from ?: today)..(to ?: from ?: today)
    }

    fun shows(e: EntryLine, today: LocalDate, months: Months): Boolean =
        (kinds.isEmpty() || e.countAs in kinds && !e.waits && !e.saved) &&
            (waiting == null || e.waits && e.direction == waiting) &&
            (currency == null || e.currency == currency && e.countAs == CountAs.SPENT && e.direction == Direction.OUT) &&
            (!back || (e.backMinor ?: 0) > 0) &&
            (accounts.isEmpty() || e.accountId in accounts || e.otherAccountId in accounts) &&
            (categories.isEmpty() || e.categoryId in categories) &&
            holds(e, today, months)

    /** What the summary and the sheet's button count: the days picked, or this cycle. */
    fun counts(e: EntryLine, today: LocalDate, months: Months): Boolean = shows(e, today, months) && (time != When.THIS || months.of(e) == months.of(today))

    /** Nothing but When is picked. */
    val all: Boolean get() = kinds.isEmpty() && waiting == null && currency == null && !back && accounts.isEmpty() && categories.isEmpty()

    /** The one month it shows, or null for some days of your own. */
    fun month(today: LocalDate, months: Months): YearMonth? = when (time) {
        When.THIS -> months.of(today)
        When.LAST -> months.before(months.of(today))
        When.MONTH -> month
        When.WEEK, When.DATES -> null
    }

    private companion object {
        const val serialVersionUID = 2L
    }
}

/** An investment return as only your own money in it, so the rows under Back from investment add up to its sum. */
internal fun EntryLine.ownPart(): EntryLine = copy(countAs = CountAs.NONE, amountMinor = backMinor ?: 0)

/** What the Entries tab shows: the list under [filter], or its month as a [calendar]. */
data class EntriesView(val calendar: Boolean = false, val filter: Filter = Filter()) : Serializable {
    private companion object {
        const val serialVersionUID = 2L
    }
}

/** The month a salary is for: the one you said, or by its day. Null for anything else. */
val EntryLine.salaryMonth: YearMonth? get() = if (!isSalary) null else salaryFor?.takeIf { it.isNotEmpty() }?.let(YearMonth::parse) ?: salaryMonth(day)

/** The month [e] counts in. In the list it stays on its own day, which is [Months.of] its day. */
fun Months.of(e: EntryLine): YearMonth = e.salaryMonth?.takeIf { way == MonthWay.SALARY_NEXT } ?: of(e.day)

fun MonthWay.months(lines: List<EntryLine>) = Months(this, lines.mapNotNull { e -> e.salaryMonth?.takeIf { e.hiddenAt == null }?.let { e.day to it } })

/** What came in and could be a salary. Money from a mobile number is from a person, so it's never guessed (R26). */
fun List<EntryLine>.likelySalary(accounts: List<AccountRow>, today: LocalDate): List<EntryLine> {
    if (any { it.isSalary }) return emptyList()
    val quiet = accounts.filter { it.noSalaryQuestion }.map { it.id }
    val could = filter { it.type == EntryKind.RECEIVED && it.countAs == CountAs.IN && !it.paired && it.hiddenAt == null && it.accountId !in quiet && it.receiverKey?.let(MOBILE::matches) != true }
    val ids = could.map { Pay(it.id, it.accountId, it.receiverKey, it.day, it.amountMinor, it.saysSalary) }.likelySalary(today).map { it.id }.toSet()
    return could.filter { it.id in ids }
}

private val MOBILE = Regex("""01\d{9}""")

/** Spent and In as 08 counts them: spent amounts plus every fee, and in amounts. */
data class Sums(val count: Int, val out: Money, val inflow: Money)

fun List<EntryLine>.sums(): Sums = Sums(
    size,
    // shortcut: taka only, until other currencies come with their rates (R63, M3)
    Money(sumOf { if (it.currency != Money.BDT) 0 else it.feeMinor + if (it.countAs == CountAs.SPENT && !it.waits && !it.saved) it.spentMinor else 0 }),
    Money(sumOf { if (it.currency == Money.BDT && it.countAs == CountAs.IN && !it.waits) it.earnedMinor else 0 }),
)

sealed interface ListRow {
    data class Day(val day: LocalDate, val out: Money) : ListRow
    data class Line(val entry: EntryLine, val first: Boolean, val last: Boolean) : ListRow
    data class CycleStart(val month: YearMonth) : ListRow
    data class Hidden(val month: YearMonth, val n: Int) : ListRow
}

/** The list under [filter]: days newest first, and after each cycle its start line, with how many are hidden (R20) unless only some kinds are picked. */
fun listRows(lines: List<EntryLine>, filter: Filter, today: LocalDate, months: Months): List<ListRow> {
    val (hidden, shown) = lines.filter { filter.shows(it, today, months) }.partition { it.hiddenAt != null }
    if (filter.time == When.WEEK || filter.time == When.DATES) return days(shown)
    // One month alone keeps its salary, though that came before it began
    fun of(e: EntryLine) = if (filter.time == When.THIS) months.of(e.day) else months.of(e)
    val byMonth = shown.groupBy(::of)
    val hiddenBy = if (filter.all) hidden.groupingBy(::of).eachCount() else emptyMap()
    return (byMonth.keys + hiddenBy.keys).sortedDescending().flatMap { m ->
        days(byMonth[m].orEmpty()) + ListRow.CycleStart(m) + listOfNotNull(hiddenBy[m]?.let { ListRow.Hidden(m, it) })
    }
}

/** What a day took, as its head in the list says it: a refund doesn't make that day's shopping smaller. */
fun List<EntryLine>.dayOut(): Money = filter { !it.refund }.sums().out

/** [dayOut] of each day from [start] to [end], for the bars and the calendar. */
fun List<EntryLine>.perDay(start: LocalDate, end: LocalDate): List<Long> = groupBy { it.day }.let { by ->
    (0..ChronoUnit.DAYS.between(start, end)).map { by[start.plusDays(it)].orEmpty().dayOut().minor }
}

/** [start] to [end] in weeks, which begin on Saturday here. Null is a day of the month beside it. */
fun weeks(start: LocalDate, end: LocalDate): List<List<LocalDate?>> {
    val lead = (start.dayOfWeek.value + 1) % 7
    val days = List(lead) { null } + (0..ChronoUnit.DAYS.between(start, end)).map(start::plusDays)
    return days.chunked(7).map { it + List(7 - it.size) { null } }
}

private fun days(lines: List<EntryLine>): List<ListRow> = lines.groupBy { it.day }.flatMap { (day, on) ->
    listOf(ListRow.Day(day, on.dayOut())) + on.mapIndexed { i, e -> ListRow.Line(e, i == 0, i == on.lastIndex) }
}

/**
 * Search (R21): [title] as the list shows it, the receiver's name or number, the note, its [events], or the amount. An amount matches
 * as typed, "640" or "1,320.50", so 50 doesn't find every 500. Not at all when it's hidden, or a guess would tell it.
 */
fun EntryLine.matches(query: String, title: String, amount: Boolean = true, events: String? = null): Boolean {
    val q = query.trim().toAsciiDigits()
    if (q.isEmpty()) return false
    if (listOfNotNull(title, who, receiverKey, note, events).any { it.toAsciiDigits().contains(q, ignoreCase = true) }) return true
    val digits = q.replace(NOT_IN_A_NUMBER, "").removePrefix("+").removePrefix("88")
    if (digits.length >= 3 && digits.all(Char::isDigit) && receiverKey?.contains(digits) == true) return true
    if (!amount) return false
    val typed = runCatching { Money.parse(q.replace(CURRENCY, ""), currency).minor }.getOrNull() ?: return false
    return amountMinor == typed || ('.' !in q && amountMinor / 100 * 100 == typed)
}

private val NOT_IN_A_NUMBER = Regex("[\\s-]")
private val CURRENCY = Regex("(?i)tk\\.?|bdt|৳")
