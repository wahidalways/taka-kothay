package io.github.wahidalways.takakothay.core

import java.time.Duration
import java.time.Instant

enum class Direction { IN, OUT }

/** An entry's kind, stored as its lowercase name (08: kinds as words). R7's list, then the kinds you add and counts make. */
enum class EntryKind {
    PAYMENT, SEND_MONEY, CASH_OUT, CASH_IN, RECEIVED, BILL_PAY, MOBILE_RECHARGE, CARD_PURCHASE, CARD_BILL_PAYMENT,
    ATM_WITHDRAWAL, ADD_MONEY, TRANSFER,
    CASH_SPEND, CASH_GOT, CASH_NOT_ITEMISED, CASH_FROM_ELSEWHERE,
    ;

    val word: String get() = name.lowercase()

    companion object {
        fun of(word: String): EntryKind = valueOf(word.uppercase())
    }
}

/** How totals count an entry (08, "What counts as Spent and In"). */
enum class CountAs { SPENT, IN, TRANSFER, LOAN, NONE }

/** The countAs a new entry gets from its kind; you can change it from the entry (R20, R24, flows E2 to E5). */
fun EntryKind.defaultCountAs(): CountAs = when (this) {
    EntryKind.PAYMENT, EntryKind.BILL_PAY, EntryKind.MOBILE_RECHARGE, EntryKind.CARD_PURCHASE, EntryKind.SEND_MONEY,
    EntryKind.CASH_SPEND, EntryKind.CASH_NOT_ITEMISED,
    EntryKind.TRANSFER, // a bank transfer with no pair counts like send money until it pairs or you mark it (08)
    -> CountAs.SPENT
    EntryKind.RECEIVED, EntryKind.CASH_GOT -> CountAs.IN
    EntryKind.CASH_OUT, EntryKind.ATM_WITHDRAWAL, EntryKind.CASH_IN, EntryKind.CARD_BILL_PAYMENT, EntryKind.ADD_MONEY -> CountAs.TRANSFER
    EntryKind.CASH_FROM_ELSEWHERE -> CountAs.NONE
}

/** Only what counts as spent has a category, and "Cash, not itemised" keeps its own line instead (R13, R22). */
fun hasCategory(countAs: CountAs, kind: EntryKind): Boolean = countAs == CountAs.SPENT && kind != EntryKind.CASH_NOT_ITEMISED

/** What a cash count adds. It changes only by counting again, or the wallet would stop matching what you counted (08). */
val EntryKind.fromCount: Boolean get() = this == EntryKind.CASH_NOT_ITEMISED || this == EntryKind.CASH_FROM_ELSEWHERE

/** One money movement, as the money rules see it (08 `entry`; the database row adds the rest in M1.5). */
data class Entry(
    val id: Long,
    val accountId: Long,
    val direction: Direction,
    val kind: EntryKind,
    val amount: Money,
    val occurredAt: Instant,
    val countAs: CountAs = kind.defaultCountAs(),
    /** The Cash wallet for a cash out, ATM withdrawal or cash in (R22); the other own account of a transfer. */
    val counterAccountId: Long? = null,
    val fee: Money? = null,
    val receiverId: Long? = null,
    val categoryId: Long? = null,
    val categoryOneOff: Boolean = false,
    val fromSms: Boolean = false,
    val pairEntryId: Long? = null,
    val hiddenAt: Instant? = null,
    val deletedAt: Instant? = null,
    /** What its SMS said the account holds afterwards. */
    val balanceAfter: Money? = null,
) {
    /** Hidden and deleted entries count for nothing anywhere (R20, R66). */
    val live: Boolean get() = hiddenAt == null && deletedAt == null

    /** Only entries you added can be deleted; SMS entries are hidden instead, so they always match their SMS (R20). */
    val canDelete: Boolean get() = !fromSms && !kind.fromCount
}

/** R24: an Add Money and a debit of the same amount from another own account pair when this close. */
val PAIR_WITHIN: Duration = Duration.ofMinutes(30)

/**
 * Pairs own transfers by themselves (R24): only an Add Money and a debit of the same amount from another of your own
 * accounts, within 30 minutes. Both then count as transfer and point at each other. The closest debit wins, and the
 * Cash wallet never pairs, since Add Money comes from a bank or card *(my call)*. One of the two must be in [changed],
 * so a pair you took apart isn't joined again by the next SMS.
 */
fun pairOwnTransfers(entries: List<Entry>, own: Set<Long>, cashWallet: Long, changed: Set<Long> = entries.map { it.id }.toSet()): List<Entry> {
    val byId = entries.associateBy { it.id }.toMutableMap()
    fun open(e: Entry) = e.live && e.pairEntryId == null && e.accountId in own && e.countAs != CountAs.LOAN
    for (add in entries.filter { it.kind == EntryKind.ADD_MONEY && it.countAs == CountAs.TRANSFER }.sortedBy { it.occurredAt }) {
        if (!open(byId.getValue(add.id))) continue
        val debit = byId.values
            .filter { open(it) && it.canLoad() && it.accountId != add.accountId && it.accountId != cashWallet && it.amount == add.amount && (add.id in changed || it.id in changed) }
            .nearest(add) ?: continue
        byId[add.id] = add.copy(countAs = CountAs.TRANSFER, pairEntryId = debit.id)
        byId[debit.id] = debit.copy(countAs = CountAs.TRANSFER, pairEntryId = add.id)
    }
    return entries.map { byId.getValue(it.id) }
}

/** A debit an Add Money can come from. Cash out, ATM and card bills already say where the money went. */
private fun Entry.canLoad() = direction == Direction.OUT && kind.defaultCountAs() == CountAs.SPENT

private fun List<Entry>.nearest(to: Entry): Entry? {
    fun apart(e: Entry) = Duration.between(e.occurredAt, to.occurredAt).abs()
    return filter { apart(it) <= PAIR_WITHIN }.minWithOrNull(compareBy(::apart).thenBy { it.id })
}

/**
 * Marks [e] as moved between your own accounts by hand, or takes the mark off (R24, flow E2). Returns the entries that
 * change: [e], and the other side when there is one among [others]. Taken apart, each side counts as its kind does.
 *
 * Marked, it looks for its other side the way pairing does, and also joins a bank transfer with what another of your
 * banks received. Never one that already has a category or a mark of its own, and never from an Add Money's own page,
 * so "this top-up was mine, that debit wasn't" can be said *(my calls)*.
 */
fun ownTransfer(e: Entry, on: Boolean, others: List<Entry>, own: Set<Long>, cashWallet: Long): List<Entry> {
    if (!on) {
        val other = others.firstOrNull { it.id == e.pairEntryId } ?: return listOf(e.copy(countAs = if (e.direction == Direction.OUT) CountAs.SPENT else CountAs.IN, pairEntryId = null))
        return listOf(e, other).map { it.copy(countAs = it.kind.defaultCountAs(), pairEntryId = null) }
    }
    fun fits(o: Entry): Boolean {
        val (out, into) = if (e.direction == Direction.OUT) e to o else o to e
        return o.direction != e.direction && o.amount == e.amount && o.accountId != e.accountId && o.accountId in own && o.accountId != cashWallet &&
            o.pairEntryId == null && o.deletedAt == null && o.hiddenAt == e.hiddenAt && o.countAs == o.kind.defaultCountAs() &&
            (o.direction == Direction.IN || o.categoryId == null) &&
            (into.kind == EntryKind.ADD_MONEY && out.canLoad() || into.kind == EntryKind.RECEIVED && (out.kind == EntryKind.TRANSFER || out.kind == EntryKind.SEND_MONEY))
    }
    val other = if (e.kind == EntryKind.ADD_MONEY) null else others.filter(::fits).nearest(e)
    return listOfNotNull(e.copy(countAs = CountAs.TRANSFER, pairEntryId = other?.id), other?.copy(countAs = CountAs.TRANSFER, pairEntryId = e.id))
}

/** The Entries list shows a pair once, as its debit: "DBBL to bKash Tk 2,000" (R24). */
fun List<Entry>.pairsOnce(): List<Entry> = filterNot { it.pairEntryId != null && it.direction == Direction.IN }
