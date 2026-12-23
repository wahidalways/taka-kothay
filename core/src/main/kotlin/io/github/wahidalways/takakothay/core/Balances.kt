package io.github.wahidalways.takakothay.core

import java.time.Duration
import java.time.Instant

/** What an account holds (R12): [now], counting everything up to [at]; and what its newest SMS with a balance [said], at [saidAt]. */
data class Balance(val now: Money, val at: Instant, val said: Money, val saidAt: Instant)

/**
 * Money that moved with no SMS to say so (R60): the balance before [entryId]'s SMS isn't the one after the SMS before it.
 * [moved] is below zero when money left, some time between [from] and [to].
 */
data class Gap(val accountId: Long, val entryId: Long, val moved: Money, val from: Instant, val to: Instant)

/** A bank may send a few SMS at once, in any order. */
private val SENT_TOGETHER: Duration = Duration.ofMinutes(10)

/** Two that both say the balance after both look like Tk 500 too much and then Tk 500 too little: no money is missing. */
private val EVENS_OUT: Duration = Duration.ofDays(1)

/** How an entry moved its account's balance. The fee leaves with the money, or comes out of what came in (R60). */
private val Entry.moved: Long get() = (fee?.minor ?: 0).let { if (direction == Direction.OUT) -(amount.minor + it) else amount.minor - it }

/** An entry whose SMS gave a balance, and what [missed] moved before it with no SMS, since the one placed before it. */
private class Placed(val entry: Entry, val after: Long, val missed: Long)

/**
 * The ones that gave a balance, in the order the money moved: of a few sent together, the next is the one that goes on
 * from the balance so far, or else one that goes on from none of the others.
 */
private fun List<Entry>.inMoneyOrder(): List<Placed> {
    val left = filter { it.balanceAfter != null }.toMutableList()
    val silent = ArrayDeque(filter { it.balanceAfter == null })
    val placed = mutableListOf<Placed>()
    while (left.isNotEmpty()) {
        val together = left.takeWhile { Duration.between(left[0].occurredAt, it.occurredAt) <= SENT_TOGETHER }
        fun Entry.before() = balanceAfter!!.minor - moved
        fun expected(e: Entry) = placed.last().after + silent.takeWhile { it.occurredAt <= e.occurredAt }.sumOf { it.moved }
        val next = together.firstOrNull { placed.isNotEmpty() && it.before() == expected(it) }
            ?: together.firstOrNull { a -> together.none { it !== a && it.balanceAfter!!.minor == a.before() } }
            ?: together[0]
        placed += Placed(next, next.balanceAfter!!.minor, if (placed.isEmpty()) 0 else next.before() - expected(next))
        while (silent.isNotEmpty() && silent[0].occurredAt <= next.occurredAt) silent.removeFirst()
        left.remove(next)
    }
    return placed
}

/** Hidden entries count, since their money moved. */
private fun List<Entry>.kept() = filter { it.deletedAt == null }.sortedWith(compareBy({ it.occurredAt }, { it.id }))

/** One account's balance from its own SMS and its cards': the newest one given, and what moved since in SMS that give none. */
fun List<Entry>.balance(): Balance? {
    val all = kept()
    val last = all.inMoneyOrder().lastOrNull()?.entry ?: return null
    val said = checkNotNull(last.balanceAfter)
    val newest = all.last { it.balanceAfter != null }.occurredAt
    val since = all.filter { it.balanceAfter == null && it.occurredAt > newest }
    val now = said.minor + since.sumOf { it.moved }
    // Below zero, an SMS about money that came in never arrived. What the bank said is then the better answer
    return if (since.isEmpty() || now < 0) Balance(said, last.occurredAt, said, last.occurredAt)
    else Balance(Money(now, said.currency), since.last().occurredAt, said, last.occurredAt)
}

/** Where one account's balances don't follow from each other (R60), oldest first. A few that even out within a day are none. */
fun List<Entry>.gaps(): List<Gap> {
    val placed = kept().inMoneyOrder()
    val gaps = placed.zipWithNext().filter { (_, b) -> b.missed != 0L }.map { (a, b) ->
        val (from, to) = listOf(a.entry.occurredAt, b.entry.occurredAt).sorted()
        Gap(b.entry.accountId, b.entry.id, Money(b.missed, b.entry.amount.currency), from, to)
    }
    val real = mutableListOf<Gap>()
    var i = 0
    while (i < gaps.size) {
        val near = gaps.drop(i).takeWhile { Duration.between(gaps[i].to, it.to) <= EVENS_OUT }
        val even = near.indices.firstOrNull { n -> near.take(n + 1).sumOf { it.moved.minor } == 0L }
        if (even == null) real += gaps[i]
        i += (even ?: 0) + 1
    }
    return real
}
