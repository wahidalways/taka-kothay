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

private val ADD_MONEY_SHOP = Regex("add[\\W_]*money", RegexOption.IGNORE_CASE)

/** A card that pays "bKash AddMoney" buys nothing: it's your own money going into your wallet (R24; owner, 26 Dec). */
fun EntryKind.paidTo(who: String?): EntryKind =
    if ((this == EntryKind.CARD_PURCHASE || this == EntryKind.PAYMENT) && who != null && ADD_MONEY_SHOP.containsMatchIn(who)) EntryKind.ADD_MONEY else this

/**
 * Money no SMS explains: what you sent may be a loan, and what came in may be a refund or your own coming back. It stays
 * out of Spent and Earned until you say (owner, 23 Dec). [sorted] is a category for what went out, or that you called it
 * income or your salary. Cash you add yourself counts at once: you said so by adding it (my call).
 */
fun waits(kind: EntryKind, countAs: CountAs, sorted: Boolean): Boolean = !sorted && when (countAs) {
    CountAs.SPENT -> kind == EntryKind.SEND_MONEY || kind == EntryKind.TRANSFER
    CountAs.IN -> kind != EntryKind.CASH_GOT
    else -> false
}

/** Whose money a loan was: yours that you lent, or theirs that you borrowed (R37). [HELD] is no loan: someone gave it to you to send on (R77). */
enum class LoanSide(val given: Direction, val back: Direction) { LENT(Direction.OUT, Direction.IN), BORROWED(Direction.IN, Direction.OUT), HELD(Direction.IN, Direction.OUT) }

/**
 * What's still owed after a loan's [moves], the oldest first: given minus paid back. More back than was given, as with a
 * loan from before the app, leaves nothing owed and never turns the loan round. Money you [LoanSide.HELD] does turn: below
 * zero you sent more than they gave, and they owe you that.
 */
fun LoanSide.owed(moves: List<Pair<Direction, Long>>): Long = moves.fold(0L) { left, (way, minor) -> if (way == given) left + minor else if (this == LoanSide.HELD) left - minor else maxOf(0L, left - minor) }

/** One time a loan's money moved. [pays] is the [key] of the money given that it's back for; with none, or one that's gone, it pays the oldest first. */
data class LoanPart(val key: Long, val way: Direction, val minor: Long, val pays: Long? = null)

/** What a loan's parts come to: what's [owed], what was [given] since nothing was owed last, what each part given still waits for in [rests], and what of each part back paid nothing in [spare]. */
data class LoanSum(val owed: Long, val given: Long, val rests: Map<Long, Long>, val spare: Map<Long, Long>)

/**
 * A loan's [parts], the oldest first. One that says what it's for pays that, also when it came before (owner, 26 Dec: they
 * may pay first and you buy after), and what's over goes the usual way. Without any that say, this owes what [owed] does.
 */
fun LoanSide.sum(parts: List<LoanPart>): LoanSum {
    val rests = LinkedHashMap<Long, Long>()
    parts.filter { it.way == given }.forEach { rests.merge(it.key, it.minor, Long::plus) }
    fun take(key: Long, minor: Long): Long = minOf(rests.getValue(key), minor).also { rests[key] = rests.getValue(key) - it }
    val used = LongArray(parts.size)
    // What was back before the money it's for went
    val early = HashMap<Long, Long>()
    val before = LongArray(parts.size)
    parts.forEachIndexed { i, p ->
        if (p.way == given || p.pays == null || p.pays !in rests) return@forEachIndexed
        used[i] = take(p.pays, p.minor)
        if (parts.take(i).none { it.way == given && it.key == p.pays }) { before[i] = used[i]; early.merge(p.pays, used[i], Long::plus) }
    }
    val seen = LinkedHashSet<Long>()
    parts.forEachIndexed { i, p -> if (p.way == given) seen += p.key else seen.forEach { used[i] += take(it, p.minor - used[i]) } }
    var (left, all) = 0L to 0L
    parts.forEachIndexed { i, p ->
        if (p.way == given) {
            all = p.minor + if (left == 0L) 0 else all
            left += p.minor - (early.remove(p.key) ?: 0)
        } else left -= used[i] - before[i]
    }
    return LoanSum(rests.values.sum(), all, rests, parts.withIndex().filter { it.value.way != given }.associate { (i, p) -> p.key to p.minor - used[i] })
}

/** What each of [others] owes of [minor] when you all pay the same (R73), in whole taka. What doesn't divide is yours. */
fun evenShare(minor: Long, others: Int): Long = (minor / (others + 1)).let { if (it >= 100) it / 100 * 100 else it }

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
    /** You said it isn't between your own accounts, so it never joins by itself again (R24). */
    val apart: Boolean = false,
    /** You called it income. */
    val known: Boolean = false,
) {
    /** What it adds to Spent once it counts there: a refund takes its amount off (R68). */
    val spentMinor: Long get() = if (direction == Direction.IN) -amount.minor else amount.minor

    val waits: Boolean get() = waits(kind, countAs, if (direction == Direction.OUT) categoryId != null else known)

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
 * Cash wallet never pairs, since Add Money comes from a bank or card *(my call)*. A debit with a category was spending,
 * and one that says Add Money itself goes before any other. One of the two must be in [changed],
 * so a pair you took apart isn't joined again by the next SMS.
 */
fun pairOwnTransfers(entries: List<Entry>, own: Set<Long>, cashWallet: Long, changed: Set<Long> = entries.map { it.id }.toSet()): List<Entry> {
    val byId = entries.associateBy { it.id }.toMutableMap()
    fun open(e: Entry) = e.live && e.pairEntryId == null && e.accountId in own && e.countAs != CountAs.LOAN
    for (add in entries.filter { it.kind == EntryKind.ADD_MONEY && it.direction == Direction.IN && it.countAs == CountAs.TRANSFER }.sortedBy { it.occurredAt }) {
        if (!open(byId.getValue(add.id))) continue
        val debit = byId.values
            .filter { open(it) && it.canLoad() && it.categoryId == null && it.accountId != add.accountId && it.accountId != cashWallet && it.amount == add.amount && (add.id in changed || it.id in changed) && Duration.between(it.occurredAt, add.occurredAt).abs() <= PAIR_WITHIN }
            .nearest(add) ?: continue
        byId[add.id] = add.copy(countAs = CountAs.TRANSFER, pairEntryId = debit.id)
        byId[debit.id] = debit.copy(countAs = CountAs.TRANSFER, pairEntryId = add.id)
    }
    return entries.map { byId.getValue(it.id) }
}

/** How long a transfer between two banks can take, over a weekend (R24, owner's word, 23 Dec). */
val MOVE_WITHIN: Duration = Duration.ofDays(3)

/** Money one of your accounts received, and what left your others that it can be. */
data class Move(val into: Entry, val from: List<Entry>)

/**
 * What came into one of your accounts and may have come from another (R24): the same amount left it up to 3 days before.
 * A debit with a category was spending, and one you said wasn't between your accounts is left out. One with a receiver in
 * [mine], always your own account, is already marked and still looks for its other half.
 */
fun possibleMoves(entries: List<Entry>, own: Set<Long>, cashWallet: Long, mine: Set<Long> = emptySet()): List<Move> {
    fun open(e: Entry) = e.live && !e.apart && !e.known && e.pairEntryId == null && e.accountId in own && e.accountId != cashWallet && (e.countAs == e.kind.defaultCountAs() || e.countAs == CountAs.TRANSFER && e.receiverId in mine)
    val outs = entries.filter { open(it) && it.canMove() && it.categoryId == null }.groupBy { it.amount }
    return entries.filter { it.kind == EntryKind.RECEIVED && open(it) }.mapNotNull { into ->
        outs[into.amount].orEmpty().filter { it.accountId != into.accountId && it.inTimeFor(into) }.takeIf { it.isNotEmpty() }?.let { Move(into, it) }
    }
}

/**
 * The moves with only one match either way, joined; the rest are asked about. Send money is always asked, as it mostly
 * goes to someone else, and so is money to or from one of [numbers], the receivers that are a mobile number: that's a
 * person's wallet (my calls), unless it's in [mine]. Returns the entries that change.
 */
fun joinMoves(entries: List<Entry>, own: Set<Long>, cashWallet: Long, numbers: Set<Long> = emptySet(), mine: Set<Long> = emptySet()): List<Entry> {
    val moves = possibleMoves(entries, own, cashWallet, mine)
    val uses = moves.flatMap { it.from }.groupingBy { it.id }.eachCount()
    return moves.mapNotNull { m -> m.from.singleOrNull()?.takeIf { uses[it.id] == 1 && (it.receiverId in mine || m.into.receiverId in mine || it.kind == EntryKind.TRANSFER && it.receiverId !in numbers && m.into.receiverId !in numbers) }?.let { join(it, m.into) } }.flatten()
}

fun join(out: Entry, into: Entry): List<Entry> = listOf(
    out.copy(countAs = CountAs.TRANSFER, pairEntryId = into.id, apart = false), into.copy(countAs = CountAs.TRANSFER, pairEntryId = out.id, apart = false),
)

private fun Entry.canMove() = direction == Direction.OUT && (kind == EntryKind.TRANSFER || kind == EntryKind.SEND_MONEY)

/** The receiving bank's SMS can also come a little before the sending one's. */
private fun Entry.inTimeFor(into: Entry) = Duration.between(occurredAt, into.occurredAt).let { it >= PAIR_WITHIN.negated() && it <= if (into.kind == EntryKind.ADD_MONEY) PAIR_WITHIN else MOVE_WITHIN }

/** A debit an Add Money can come from. Cash out, ATM and card bills already say where the money went. */
private fun Entry.canLoad() = direction == Direction.OUT && (kind == EntryKind.ADD_MONEY || kind.defaultCountAs() == CountAs.SPENT)

private fun List<Entry>.nearest(to: Entry): Entry? {
    fun apart(e: Entry) = Duration.between(e.occurredAt, to.occurredAt).abs()
    return minWithOrNull(compareBy<Entry> { it.kind != EntryKind.ADD_MONEY }.thenBy(::apart).thenBy { it.id })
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
        val other = others.firstOrNull { it.id == e.pairEntryId } ?: return listOf(e.copy(countAs = if (e.direction == Direction.OUT) CountAs.SPENT else CountAs.IN, pairEntryId = null, apart = true))
        return listOf(e, other).map { it.copy(countAs = it.kind.defaultCountAs(), pairEntryId = null, apart = true) }
    }
    val other = ownMatches(e, others, own, cashWallet).firstOrNull { it.amount == e.amount }
    return if (other == null) listOf(e.copy(countAs = CountAs.TRANSFER, apart = false)) else join(e, other)
}

/**
 * What the other side of [e] can be when you mark it as your own (R24), the same amount first and then the nearest. Less
 * can arrive than left, when the bank took its charge on the way: such a one is only ever offered, never joined by itself.
 */
fun ownMatches(e: Entry, others: List<Entry>, own: Set<Long>, cashWallet: Long): List<Entry> {
    fun fits(o: Entry): Boolean {
        val (out, into) = if (e.direction == Direction.OUT) e to o else o to e
        return o.direction != e.direction && o.accountId != e.accountId && o.accountId in own && o.accountId != cashWallet &&
            o.pairEntryId == null && o.deletedAt == null && o.hiddenAt == e.hiddenAt && o.countAs == o.kind.defaultCountAs() &&
            (o.direction == Direction.IN || o.categoryId == null) &&
            (into.kind == EntryKind.ADD_MONEY && out.canLoad() || into.kind == EntryKind.RECEIVED && out.canMove()) && out.inTimeFor(into) &&
            out.amount.currency == into.amount.currency && out.amount.minor - into.amount.minor in 0..maxOf(MOVE_CHARGE, out.amount.minor / 50)
    }
    if (e.kind == EntryKind.ADD_MONEY && e.direction == Direction.IN) return emptyList()
    return others.filter(::fits).sortedWith(compareBy({ it.amount != e.amount }, { Duration.between(it.occurredAt, e.occurredAt).abs() }, { it.id }))
}

/** What a bank may take on the way: Tk 10, or 2% of a larger amount (my call). */
private const val MOVE_CHARGE = 10_00L

/** The Entries list shows a pair once, as its debit: "DBBL to bKash Tk 2,000" (R24). */
fun List<Entry>.pairsOnce(): List<Entry> = filterNot { it.pairEntryId != null && it.direction == Direction.IN }
