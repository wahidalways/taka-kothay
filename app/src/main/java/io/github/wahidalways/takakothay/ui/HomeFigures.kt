package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.Categories
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.Cycle
import io.github.wahidalways.takakothay.core.Entry
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.Months
import io.github.wahidalways.takakothay.core.Totals
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.core.owed
import io.github.wahidalways.takakothay.core.totals
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.EntryLine
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

// What Home and a category's page show, worked out from the Entries list's own lines without any Android, so both
// always say the same and the PC tests cover it.

/** The lines [month] counts. shortcut: taka only, until other currencies come with their rates (R63, M3). */
fun List<EntryLine>.counted(month: YearMonth, months: Months): List<EntryLine> = filter { it.hiddenAt == null && it.currency == Money.BDT && months.of(it) == month }

fun List<CategoryRow>.toCore() = Categories(map { Category(it.id, it.builtInKey, it.name, it.deletedAt?.let(Instant::ofEpochMilli)) })

/** [month]'s Spent, In and categories (R18), by `:core`'s rules. */
fun List<EntryLine>.totals(month: YearMonth, months: Months, categories: Categories): Totals {
    val entries = counted(month, months).map {
        Entry(
            it.id, it.accountId, it.direction, it.type, Money(it.amountMinor), Instant.ofEpochMilli(it.occurredAt), it.countAs,
            fee = Money(it.feeMinor).takeIf { fee -> fee.minor != 0L }, categoryId = it.categoryId, receiverId = 0L.takeIf { _ -> it.receiverKey != null }, known = it.known,
        )
    }
    return totals(entries, ALL, entries.map { it.accountId }.toSet(), categories)
}

/** Every day: which month an entry counts in is already settled by [counted]. */
private val ALL = Cycle(LocalDate.MIN, null)

/** What an entry adds to a category in [totals]: its amount, and under Fees its fee (R17). Null is what isn't tagged yet. */
fun EntryLine.addsTo(category: Long?, categories: Categories): Long =
    (if (hasCategory(countAs, type) && !waits && categories.countedAs(categoryId) == category) amountMinor else 0) + (if (category == categories.fees) feeMinor else 0)

/** One receiver with what it got, and the category most of that is under. */
data class Rank(val name: String, val money: Money, val count: Int, val categoryId: Long?)

/** The biggest first. [name] null leaves an entry out, and so does [minor] 0. */
fun List<EntryLine>.ranked(name: (EntryLine) -> String?, minor: (EntryLine) -> Long): List<Rank> = filter { minor(it) > 0 }
    .groupBy(name).mapNotNull { (who, on) ->
        who?.let { Rank(it, Money(on.sumOf(minor)), on.size, on.groupBy { e -> e.categoryId }.maxBy { (_, same) -> same.sumOf(minor) }.key) }
    }.sortedByDescending { it.money.minor }

/** Who got the most (R18). A name you typed for cash counts too, and fees don't: the receiver never got them. */
fun List<EntryLine>.receivers(): List<Rank> = ranked({ it.who }) { if (hasCategory(it.countAs, it.type) && !it.waits) it.amountMinor else 0 }

/** What's still owed between you and someone, on one [side] (R37). */
data class Owed(val who: String, val side: LoanSide, val money: Money)

/** Every open loan, the biggest first. */
fun List<EntryLine>.owed(): List<Owed> = filter { it.loanSide != null && it.hiddenAt == null && it.currency == Money.BDT }.groupBy { it.loanId }.values.mapNotNull { on ->
    val side = on.first().loanSide ?: return@mapNotNull null
    val left = side.owed(on.sortedWith(compareBy({ it.occurredAt }, { it.id })).map { it.direction to it.amountMinor })
    Owed(on.first().who.orEmpty(), side, Money(left)).takeIf { left > 0 }
}.sortedByDescending { it.money.minor }

/** A receiver on Home's first-time card. [newest] is its newest entry that isn't tagged, empty once all are. */
data class ToTag(val key: String, val name: String, val money: Money, val count: Int, val newest: EntryLine?)

/** The 5 who got the most in every cycle together, tagged or not, so the card can count down (R14, flow A1 step 10). */
fun List<EntryLine>.biggest(): List<ToTag> = filter { it.hiddenAt == null && it.currency == Money.BDT && it.receiverKey != null && hasCategory(it.countAs, it.type) }
    .groupBy { it.receiverKey.orEmpty() }
    .map { (key, on) -> ToTag(key, on.first().who ?: key, Money(on.sumOf { it.amountMinor }), on.size, on.firstOrNull { it.categoryId == null }) }
    .sortedByDescending { it.money.minor }.take(5)

/** Whole percent of [all], never 0 for something. */
fun Money.percentOf(all: Money): Long = if (all.minor == 0L || minor == 0L) 0 else ((minor * 100 + all.minor / 2) / all.minor).coerceAtLeast(1)
