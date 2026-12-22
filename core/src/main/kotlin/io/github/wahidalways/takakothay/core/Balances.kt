package io.github.wahidalways.takakothay.core

import java.time.Duration
import java.time.Instant

/** What an account holds (R12): [now], counting everything up to [at]; and what its newest SMS with a balance [said], at [saidAt]. */
data class Balance(val now: Money, val at: Instant, val said: Money, val saidAt: Instant)

/** A bank may send a few SMS at once, in any order. */
private val SENT_TOGETHER: Duration = Duration.ofMinutes(10)

/** How an entry moved its account's balance. The fee leaves with the money, or comes out of what came in (R60). */
private val Entry.moved: Long get() = (fee?.minor ?: 0).let { if (direction == Direction.OUT) -(amount.minor + it) else amount.minor - it }

/**
 * One account's balance from its own SMS and its cards': the newest one given, and what moved since in SMS that give
 * none. Of a few sent together, the last is the one no other goes on from. Hidden entries count, since their money moved.
 */
fun List<Entry>.balance(): Balance? {
    val all = filter { it.deletedAt == null }.sortedWith(compareBy({ it.occurredAt }, { it.id }))
    val newest = all.lastOrNull { it.balanceAfter != null } ?: return null
    val together = all.filter { it.balanceAfter != null && Duration.between(it.occurredAt, newest.occurredAt) <= SENT_TOGETHER }
    val last = together.singleOrNull { a -> together.none { it !== a && it.balanceAfter!!.minor - it.moved == a.balanceAfter!!.minor } } ?: newest
    val said = checkNotNull(last.balanceAfter)
    val since = all.filter { it.balanceAfter == null && it.occurredAt > newest.occurredAt }
    val now = said.minor + since.sumOf { it.moved }
    // Below zero, an SMS about money that came in never arrived. What the bank said is then the better answer
    return if (since.isEmpty() || now < 0) Balance(said, last.occurredAt, said, last.occurredAt)
    else Balance(Money(now, said.currency), since.last().occurredAt, said, last.occurredAt)
}
