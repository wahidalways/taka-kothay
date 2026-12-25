package io.github.wahidalways.takakothay.core

import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A cycle's days, both ends included; [endOn] is empty while it's the open cycle (08 `cycle`). */
data class Cycle(val startOn: LocalDate, val endOn: LocalDate?) {
    /** An entry belongs to the cycle whose dates hold its Dhaka day (08). */
    fun holds(at: Instant): Boolean = at.dhakaDate().let { !it.isBefore(startOn) && (endOn == null || !it.isAfter(endOn)) }

    companion object {
        /** With no payday set, a cycle is a calendar month (R28). */
        fun calendarMonth(day: LocalDate) = Cycle(day.withDayOfMonth(1), day.withDayOfMonth(day.lengthOfMonth()))
    }
}

/** What a cycle adds up to (08, "What counts as Spent and In"). Amounts are in [currency]'s minor units. */
data class Totals(
    val spent: Money,
    val inflow: Money,
    /** Inside Spent, on its own line (R40). */
    val familySupport: Money,
    /** Inside Spent, on its own line, never in a category (R22). */
    val notItemised: Money,
    /** Spent by category as counted (a category in Recently deleted counts as Other); every fee is under Fees (R17). Null = untagged. */
    val byCategory: Map<Long?, Money>,
    /** Put into savings, a DPS or an investment: out of your accounts, but not Spent. */
    val saved: Money = Money(0),
    /** Sent to people, and any other money that came in, not sorted yet: in neither Spent nor In ([waits]). */
    val sentWaiting: Money = Money(0),
    val gotWaiting: Money = Money(0),
)

/**
 * Adds up a cycle over live entries on your own accounts: Spent = spent amounts + every fee; In, "Earned" on screen, = in amounts.
 * Transfers, loans and "none" count for nothing (08), and neither does what [waits]. A refund makes Spent smaller. What you saved is on its own.
 */
fun totals(entries: List<Entry>, cycle: Cycle, own: Set<Long>, categories: Categories, currency: String = Money.BDT): Totals {
    val counted = entries.filter { it.live && it.accountId in own && cycle.holds(it.occurredAt) }
    counted.forEach { e -> require(e.amount.currency == currency && (e.fee == null || e.fee.currency == currency)) { "entry ${e.id} isn't in $currency" } }
    val (waiting, sorted) = counted.partition { it.waits }
    val (savedEntries, spentEntries) = sorted.filter { it.countAs == CountAs.SPENT }.partition { it.categoryId in categories.savings }
    val fees = counted.sumOf { it.fee?.minor ?: 0L }
    val notItemised = spentEntries.filter { it.kind == EntryKind.CASH_NOT_ITEMISED }
    val byCategory = (spentEntries - notItemised).groupBy { categories.countedAs(it.categoryId) }.mapValues { (_, l) -> l.sumOf { it.spentMinor } }
        .toMutableMap()
    if (fees != 0L) byCategory[categories.fees] = (byCategory[categories.fees] ?: 0L) + fees
    return Totals(
        spent = Money(spentEntries.sumOf { it.spentMinor } + fees, currency),
        inflow = Money(sorted.filter { it.countAs == CountAs.IN }.sumOf { it.amount.minor }, currency),
        familySupport = Money(byCategory[categories.family] ?: 0L, currency),
        notItemised = Money(notItemised.sumOf { it.amount.minor }, currency),
        byCategory = byCategory.mapValues { Money(it.value, currency) },
        saved = Money(savedEntries.sumOf { it.amount.minor }, currency),
        sentWaiting = Money(waiting.filter { it.direction == Direction.OUT }.sumOf { it.amount.minor }, currency),
        gotWaiting = Money(waiting.filter { it.direction == Direction.IN }.sumOf { it.amount.minor }, currency),
    )
}

/**
 * The Cash wallet (R22): its own entries, in minus out, plus the entries whose counterAccount is the wallet
 * (a cash out or ATM withdrawal adds, a cash in takes away). A cash in you marked as someone else's cash counts as In
 * and leaves your wallet alone. Hidden and deleted entries count for nothing.
 */
fun cashBalance(entries: List<Entry>, cashWallet: Long, currency: String = Money.BDT): Money = Money(entries.filter { it.live }.sumOf {
    when {
        it.accountId == cashWallet -> if (it.direction == Direction.IN) it.amount.minor else -it.amount.minor
        it.counterAccountId == cashWallet && it.countAs == CountAs.TRANSFER -> if (it.direction == Direction.OUT) it.amount.minor else -it.amount.minor
        else -> 0L
    }
}, currency)

/**
 * A cash count's difference (R22, 08 `cash_count`): less than expected is "Cash, not itemised" going out of the wallet
 * and counted as spent; more is "Cash from elsewhere" coming in and counted as nothing. Null when they match.
 */
fun cashCount(counted: Money, expected: Money): Pair<EntryKind, Money>? {
    require(counted.currency == expected.currency)
    val diff = expected.minor - counted.minor
    return when {
        diff > 0 -> EntryKind.CASH_NOT_ITEMISED to Money(diff, counted.currency)
        diff < 0 -> EntryKind.CASH_FROM_ELSEWHERE to Money(-diff, counted.currency)
        else -> null
    }
}

/** Recently deleted (R66): an item stays 60 days, counted in Dhaka days, then goes for good. */
object RecentlyDeleted {
    const val KEEP_DAYS = 60L

    fun removeOn(deletedAt: Instant): LocalDate = deletedAt.dhakaDate().plusDays(KEEP_DAYS)

    fun daysLeft(deletedAt: Instant, today: LocalDate): Long = KEEP_DAYS - ChronoUnit.DAYS.between(deletedAt.dhakaDate(), today)
}
