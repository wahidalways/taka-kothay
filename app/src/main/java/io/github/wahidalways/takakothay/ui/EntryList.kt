package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.toAsciiDigits
import io.github.wahidalways.takakothay.data.EntryLine
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

// What the Entries screen shows, worked out without any Android, so the PC tests cover it.
// In M1 a cycle is a calendar month (R28); M2's paydays replace YearMonth here.

enum class When { THIS, LAST, WEEK, DATES }

/** The filter sheet's choices (R21). Nothing picked in a group means all of it. Serializable, so it survives a restart. */
data class Filter(
    val time: When = When.THIS, val from: LocalDate? = null, val to: LocalDate? = null,
    val kinds: Set<CountAs> = emptySet(), val accounts: Set<Long> = emptySet(), val categories: Set<Long> = emptySet(),
    /** Only money sent to people, or received from them, that isn't sorted yet. */
    val waiting: Direction? = null,
) : Serializable {
    /** The days it's limited to. This cycle has no limit in the list, which scrolls on into earlier cycles. */
    fun days(today: LocalDate): ClosedRange<LocalDate>? = when (time) {
        When.THIS -> null
        When.LAST -> YearMonth.from(today).minusMonths(1).let { it.atDay(1)..it.atEndOfMonth() }
        When.WEEK -> today.minusDays(6)..today
        When.DATES -> (from ?: today)..(to ?: from ?: today)
    }

    fun shows(e: EntryLine, today: LocalDate): Boolean =
        (kinds.isEmpty() || e.countAs in kinds && !e.waits) &&
            (waiting == null || e.waits && e.direction == waiting) &&
            (accounts.isEmpty() || e.accountId in accounts || e.otherAccountId in accounts) &&
            (categories.isEmpty() || e.categoryId in categories) &&
            (days(today)?.contains(e.day) ?: true)

    /** What the summary and the sheet's button count: the days picked, or this cycle. */
    fun counts(e: EntryLine, today: LocalDate): Boolean = shows(e, today) && (time != When.THIS || e.month == YearMonth.from(today))

    /** Only When is picked: whole cycles, so each can end with its start line and its hidden ones. */
    val wholeCycles: Boolean get() = kinds.isEmpty() && waiting == null && accounts.isEmpty() && categories.isEmpty() && (time == When.THIS || time == When.LAST)

    private companion object {
        const val serialVersionUID = 1L
    }
}

/** What the Entries tab shows: what needs a look, or the list under [filter]. */
data class EntriesView(val looking: Boolean = false, val filter: Filter = Filter()) : Serializable {
    private companion object {
        const val serialVersionUID = 1L
    }
}

val EntryLine.day: LocalDate get() = Instant.ofEpochMilli(occurredAt).dhakaDate()
val EntryLine.month: YearMonth get() = YearMonth.from(day)

/** Spent and In as 08 counts them: spent amounts plus every fee, and in amounts. */
data class Sums(val count: Int, val out: Money, val inflow: Money)

fun List<EntryLine>.sums(): Sums = Sums(
    size,
    // shortcut: taka only, until other currencies come with their rates (R63, M3)
    Money(sumOf { if (it.currency != Money.BDT) 0 else it.feeMinor + if (it.countAs == CountAs.SPENT && !it.waits) it.amountMinor else 0 }),
    Money(sumOf { if (it.currency == Money.BDT && it.countAs == CountAs.IN && !it.waits) it.amountMinor else 0 }),
)

sealed interface ListRow {
    data class Day(val day: LocalDate, val out: Money) : ListRow
    data class Line(val entry: EntryLine, val first: Boolean, val last: Boolean) : ListRow
    data class CycleStart(val month: YearMonth) : ListRow
    data class Hidden(val month: YearMonth, val n: Int) : ListRow
}

/** The list under [filter]: days newest first, and after each whole cycle its start line and how many are hidden (R20). */
fun listRows(lines: List<EntryLine>, filter: Filter, today: LocalDate): List<ListRow> {
    val (hidden, shown) = lines.filter { filter.shows(it, today) }.partition { it.hiddenAt != null }
    if (!filter.wholeCycles) return days(shown)
    val byMonth = shown.groupBy { it.month }
    val hiddenBy = hidden.groupingBy { it.month }.eachCount()
    return (byMonth.keys + hiddenBy.keys).sortedDescending().flatMap { m ->
        days(byMonth[m].orEmpty()) + ListRow.CycleStart(m) + listOfNotNull(hiddenBy[m]?.let { ListRow.Hidden(m, it) })
    }
}

private fun days(lines: List<EntryLine>): List<ListRow> = lines.groupBy { it.day }.flatMap { (day, on) ->
    listOf(ListRow.Day(day, on.sums().out)) + on.mapIndexed { i, e -> ListRow.Line(e, i == 0, i == on.lastIndex) }
}

/**
 * Search (R21): [title] as the list shows it, the receiver's name or number, the note, or the amount. An amount matches
 * as typed, "640" or "1,320.50", so 50 doesn't find every 500.
 */
fun EntryLine.matches(query: String, title: String): Boolean {
    val q = query.trim().toAsciiDigits()
    if (q.isEmpty()) return false
    if (listOfNotNull(title, who, receiverKey, note).any { it.toAsciiDigits().contains(q, ignoreCase = true) }) return true
    val digits = q.replace(NOT_IN_A_NUMBER, "").removePrefix("+").removePrefix("88")
    if (digits.length >= 3 && digits.all(Char::isDigit) && receiverKey?.contains(digits) == true) return true
    val typed = runCatching { Money.parse(q.replace(CURRENCY, ""), currency).minor }.getOrNull() ?: return false
    return amountMinor == typed || ('.' !in q && amountMinor / 100 * 100 == typed)
}

private val NOT_IN_A_NUMBER = Regex("[\\s-]")
private val CURRENCY = Regex("(?i)tk\\.?|bdt|৳")
