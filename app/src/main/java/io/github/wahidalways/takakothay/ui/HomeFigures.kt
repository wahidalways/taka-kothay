package io.github.wahidalways.takakothay.ui

import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.core.Balance
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.Categories
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Cycle
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Daily
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Due
import io.github.wahidalways.takakothay.core.Entry
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Gap
import io.github.wahidalways.takakothay.core.LoanPart
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthMoney
import io.github.wahidalways.takakothay.core.Months
import io.github.wahidalways.takakothay.core.Move
import io.github.wahidalways.takakothay.core.Part
import io.github.wahidalways.takakothay.core.Pay
import io.github.wahidalways.takakothay.core.PaydayAnswer
import io.github.wahidalways.takakothay.core.Totals
import io.github.wahidalways.takakothay.core.WAITS
import io.github.wahidalways.takakothay.core.about
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dues
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.core.next
import io.github.wahidalways.takakothay.core.nextPayday
import io.github.wahidalways.takakothay.core.owed
import io.github.wahidalways.takakothay.core.salaryMonth
import io.github.wahidalways.takakothay.core.sum
import io.github.wahidalways.takakothay.core.sameName
import io.github.wahidalways.takakothay.core.totals
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.CardRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.LoanLine
import io.github.wahidalways.takakothay.data.LoanNoteRow
import io.github.wahidalways.takakothay.data.SmsRow
import io.github.wahidalways.takakothay.data.WITH_PEOPLE
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// What Home and a category's page show, worked out from the Entries list's own lines without any Android, so both
// always say the same and the PC tests cover it.

/** The lines [month] counts. shortcut: taka only, until other currencies come with their rates (R63, M3). */
fun List<EntryLine>.counted(month: YearMonth, months: Months): List<EntryLine> = filter { it.hiddenAt == null && it.currency == Money.BDT && months.of(it) == month }

fun List<CategoryRow>.toCore() = Categories(map { Category(it.id, it.builtInKey, it.name, it.deletedAt?.let(Instant::ofEpochMilli)) })

/** With what went into your own savings categories, like DPS, as saved too, which the database can't tell from their names. */
fun List<EntryLine>.saving(categories: List<CategoryRow>): List<EntryLine> {
    val savings = categories.toCore().savings
    return map { if (!it.saved && it.countAs == CountAs.SPENT && it.categoryId in savings) it.copy(saved = true) else it }
}

/** [month]'s Spent, In and categories (R18), by `:core`'s rules. */
fun List<EntryLine>.totals(month: YearMonth, months: Months, categories: Categories): Totals = counted(month, months).totals(categories)

/** The same for lines that are all counted. */
fun List<EntryLine>.totals(categories: Categories): Totals {
    val entries = map {
        Entry(
            it.id, it.accountId, it.direction, it.type, Money(it.earnedMinor), Instant.ofEpochMilli(it.occurredAt), it.countAs,
            fee = Money(it.feeMinor).takeIf { fee -> fee.minor != 0L }, categoryId = it.categoryId, known = it.known,
        )
    }
    return totals(entries, ALL, entries.map { it.accountId }.toSet(), categories)
}

/** Without what your savings paid: that's no month's money, so no plan knows of it (owner, 26 Dec). */
fun List<EntryLine>.ofMonth(): List<EntryLine> = if (none { it.fromSaved }) this else filter { !it.fromSaved }

/** The month before [month], only as far in as [today] is into this one, or all of it with no [today] (R54). */
fun List<EntryLine>.before(month: YearMonth, months: Months, today: LocalDate?): List<EntryLine> {
    val last = months.before(month)
    val until = today?.let { months.start(last).plusDays(ChronoUnit.DAYS.between(months.start(month), it)) }
    return counted(last, months).filter { until == null || !it.day.isAfter(until) }
}

/** Every day: which month an entry counts in is already settled by [counted]. */
private val ALL = Cycle(LocalDate.MIN, null)

/** What an entry adds to a category in [totals]: its amount, and under Fees its fee (R17). Null is what isn't tagged yet. */
fun EntryLine.addsTo(category: Long?, categories: Categories): Long =
    (if (hasCategory(countAs, type) && !waits && categories.countedAs(categoryId) == category) spentMinor else 0) + (if (category == categories.fees) feeMinor else 0)

/** One receiver with what it got. */
data class Rank(val name: String, val money: Money, val count: Int)

/** The biggest first. [name] null leaves an entry out, and so does [minor] 0. One whose refunds took it all back is gone. */
fun List<EntryLine>.ranked(name: (EntryLine) -> String?, minor: (EntryLine) -> Long): List<Rank> = filter { minor(it) != 0L }
    .groupBy(name).mapNotNull { (who, on) ->
        who?.let { Rank(it, Money(on.sumOf(minor)), on.count { e -> minor(e) > 0 }) }
    }.filter { it.money.minor > 0 }.sortedByDescending { it.money.minor }

/** One time a loan's money moved: [line] or, round your accounts, [note]. With both it's a share of what you paid there (R73). */
data class LoanMove(val at: Long, val direction: Direction, val minor: Long, val line: EntryLine? = null, val note: LoanNoteRow? = null) {
    /** What a part that's back calls it. */
    val key: Long get() = line?.id ?: note?.key ?: 0
    val pays: Long? get() = if (note != null) note.paysFor else line?.paysFor
}

/**
 * Money between you and someone, on one [side] (R37). [who] is empty until you say. [given] is what was lent since
 * nothing was owed last, and [money] what's still owed of it. [moves] has the newest first. With [held] they gave it to
 * you to send on (R77): once you sent more than that its [side] is lent, as they owe you the rest. [rests] is what each
 * part given still waits for, and [spare] what each part back was too much.
 */
data class Debt(val id: Long, val who: String?, val side: LoanSide, val given: Long, val money: Money, val moves: List<LoanMove>, val held: Boolean = false, val rests: Map<Long, Long> = emptyMap(), val spare: Map<Long, Long> = emptyMap()) {
    /** The parts given that aren't all back, the oldest first. */
    val waiting: List<LoanMove> get() = moves.filter { it.direction == side.given && (rests[it.key] ?: 0) > 0 }.reversed()
    /** The side it's kept on. */
    val kept: LoanSide get() = if (held) LoanSide.HELD else side
    val back: Long get() = given - money.minor
    val open: Boolean get() = money.minor > 0
}

/** Every payment through a bank or wallet that can be a part of [d] coming back: [d]'s own person's first, then the newest. */
fun EntriesData.everBack(d: Debt): List<EntryLine> {
    val cash = accounts.filter { it.kind == "cash" }.map { it.id }.toSet()
    return lines.filter { e ->
        e.hiddenAt == null && e.direction == d.side.back && e.currency == Money.BDT && e.accountId !in cash && e.type in WITH_PEOPLE && !e.paired && !e.isSalary && !e.saysSalary && e.splitMinor == 0L &&
            // One that's back already, for a loan you never wrote down or for another one, can still be this one's
            (e.countAs == CountAs.LOAN && (e.loanId == null || debts.any { it.id == e.loanId && it.id != d.id && !it.held && it.side.back == e.direction }) || e.countAs == if (e.direction == Direction.IN) CountAs.IN else CountAs.SPENT)
    }.sortedWith(compareByDescending<EntryLine> { d.who != null && it.who.equals(d.who, ignoreCase = true) }.thenByDescending { it.occurredAt })
}

/**
 * Money that came before what it's for (owner, 26 Dec): they gave it to you, or you paid them, and only then went what [d]
 * still waits for. With the part it may be for, and only until you say. Up to 60 days, as [maybeBack].
 */
fun EntriesData.cameFirst(d: Debt): Pair<EntryLine, LoanMove>? {
    if (d.held || !d.open || d.who == null) return null
    return lines.filter { e ->
        e.hiddenAt == null && e.direction == d.side.back && e.currency == Money.BDT && e.paysFor == null && !e.isSalary && !e.saysSalary && !e.paired &&
            (e.loanId == d.id && (d.spare[e.id] ?: 0) > 0 || e.loanId == null && (e.countAs == CountAs.LOAN || e.waits && e.type in WITH_PEOPLE) && e.who.equals(d.who, ignoreCase = true))
    }.firstNotNullOfOrNull { e -> d.waiting.firstOrNull { it.at > e.occurredAt && ChronoUnit.DAYS.between(e.day, it.day) <= 60 }?.let { e to it } }
}

/** Whether you said what [this] was, and it wasn't only "a loan": then it's asked before it becomes this one's. */
val EntryLine.said: Boolean get() = !waits && !(countAs == CountAs.LOAN && loanId == null)

/** The ones it most likely is: of the last 60 days, or since the loan. */
fun EntriesData.maybeBack(d: Debt, today: LocalDate): List<EntryLine> = minOf(today.minusDays(60), d.moves.last().day).let { since -> everBack(d).filter { it.day >= since && it.loanId == null } }

/** What's in your accounts and isn't yours: others gave it to you to send on (R77). */
val EntriesData.theirs: List<Debt> get() = owed.filter { it.side == LoanSide.HELD }

/** Every loan with money in it, the most owed first and the settled ones last, the newest of those first. */
fun debts(loans: List<LoanLine>, lines: List<EntryLine>, notes: List<LoanNoteRow>): List<Debt> {
    val paid = notes.mapNotNull { it.entryId }.toSet().let { ids -> lines.filter { it.id in ids }.associateBy { it.id } }
    val moved = lines.filter { it.loanId != null && it.hiddenAt == null && it.currency == Money.BDT }.sortedBy { it.id }.groupBy { it.loanId }
    val noted = notes.groupBy { it.loanId }
    return loans.mapNotNull { l ->
        val moves = (moved[l.id].orEmpty().map { LoanMove(it.occurredAt, it.direction, it.amountMinor, line = it) } + noted[l.id].orEmpty().map { LoanMove(it.occurredAt, it.direction, it.amountMinor, line = paid[it.entryId], note = it) }).sortedBy { it.at }
        if (moves.isEmpty()) return@mapNotNull null
        if (l.side == LoanSide.HELD) return@mapNotNull held(l, moves)
        val sum = l.side.sum(moves.map { LoanPart(it.key, it.direction, it.minor, it.pays) })
        Debt(l.id, l.who, l.side, sum.given, Money(sum.owed), moves.reversed(), rests = sum.rests, spare = sum.spare)
    }.sortedWith(compareByDescending<Debt> { it.money.minor }.thenByDescending { it.moves.first().at })
}

/** Someone's money you had to send on, by what came and went since it was even last (R77). */
private fun held(l: LoanLine, moves: List<LoanMove>): Debt {
    var (came, went) = 0L to 0L
    moves.forEach { m ->
        if (came == went) { came = 0; went = 0 }
        if (m.direction == Direction.IN) came += m.minor else went += m.minor
    }
    return Debt(l.id, l.who, if (went > came) LoanSide.LENT else LoanSide.HELD, maxOf(came, went), Money(abs(came - went)), moves.reversed(), held = true)
}

/** A receiver on Home's first-time card. [newest] is its newest entry that isn't tagged, empty once all are. */
data class ToTag(val key: String, val name: String, val money: Money, val count: Int, val newest: EntryLine?)

/** Who to tag first: from this month and the last one, as somebody you paid long ago is no help (owner, 26 Dec). */
fun EntriesData.toTag(today: LocalDate): List<ToTag> = once("toTag", today) { months.before(months.of(today)).let { last -> lines.filter { months.of(it) >= last }.biggest() } }

/** The 5 who got the most, tagged or not, so the card can count down (R14, flow A1 step 10). */
fun List<EntryLine>.biggest(): List<ToTag> = filter { it.hiddenAt == null && it.currency == Money.BDT && it.receiverKey != null && !it.refund && hasCategory(it.countAs, it.type) }
    .groupBy { it.receiverKey.orEmpty() }
    .map { (key, on) -> ToTag(key, on.first().who ?: key, Money(on.sumOf { it.spentMinor }), on.size, on.firstOrNull { it.categoryId == null }) }
    .sortedByDescending { it.money.minor }.take(5)

/** The account kinds whose balance is money you have. A credit card's is what you can still borrow. */
val HOLDS_MONEY = setOf("wallet", "bank")

/** One of your accounts with its balance, or null when no SMS gave one. */
data class Held(val account: AccountRow, val balance: Balance?) {
    /** How many days old the balance is, once that's over a week (R30). */
    fun stale(today: LocalDate): Long? = balance?.let { ChronoUnit.DAYS.between(it.at.dhakaDate(), today) }?.takeIf { it > 7 }
}

/** Your accounts in taka. shortcut: taka only, until other currencies come with their rates (R63, M3). */
fun EntriesData.held(): List<Held> = accounts.filter { it.isOwn && it.kind in HOLDS_MONEY && it.currency == Money.BDT }.map { Held(it, checks.balances[it.id]) }

/**
 * What [month] earned and where that went (R29, owner 23 Dec). In the month of [today], until its salary comes, the last
 * one is expected again. A deposit you made that no bill knows is most likely the one that's due, so it isn't kept twice.
 */
fun EntriesData.monthMoney(month: YearMonth, today: LocalDate): MonthMoney = once("monthMoney", month, today) { workMonthMoney(month, today) }

private fun EntriesData.workMonthMoney(month: YearMonth, today: LocalDate): MonthMoney {
    val totals = lines.ofMonth().totals(month, months, categories.toCore())
    val pays = lines.filter { it.isSalary && it.hiddenAt == null && it.currency == Money.BDT }
    val open = month == months.of(today)
    // What came in without being called a salary may be it all the same
    val expected = if (!open) 0 else if (pays.isEmpty()) ((saidPay?.first ?: 0) - totals.inflow.minor).coerceAtLeast(0) else stillToCome(pays, month, today)
    val due = if (open) duesBy(today).filter { it.bill.saving }.sumOf { it.bill.amount.minor } else 0
    val unknown = lines.counted(month, months).filter { it.saved && it.id !in billed }.sumOf { it.spentMinor }
    return MonthMoney(
        totals.inflow.minor, expected, totals.spent.minor, totals.sentWaiting.minor, totals.saved.minor + (due - unknown).coerceAtLeast(0),
        expected > 0 || pays.any { months.of(it) == month },
    )
}

/**
 * What of the last month's [pays] hasn't come in [month] yet: each job is expected until its own comes. A second one from
 * the same place may be a bonus, so it's expected only when it came the month before too (owner, 26 Dec).
 */
private fun EntriesData.stillToCome(pays: List<EntryLine>, month: YearMonth, today: LocalDate): Long {
    val last = pays.map { months.of(it) }.filter { it < month }.maxOrNull() ?: return 0
    fun pay(e: EntryLine) = Pay(e.id, e.accountId, e.receiverKey ?: e.who, e.day, e.amountMinor)
    fun from(e: EntryLine) = pay(e).let { it.accountId to it.who }
    val jobs = pays.filter { months.of(it) == last }.sortedByDescending { it.amountMinor }.fold(emptyList<EntryLine>()) { got, e ->
        if (got.none { from(it) == from(e) } || pays.any { pay(it).next(pay(e)) }) got + e else got
    }.toMutableList()
    val places = jobs.map(::from).toSet()
    pays.filter { months.of(it) == month }.forEach { came ->
        // From somewhere new, it's most likely one of them all the same
        jobs.filter { from(came) !in places || from(it) == from(came) }.minByOrNull { abs(it.amountMinor - came.amountMinor) }?.let(jobs::remove)
    }
    // Over 45 days on, that job may be over
    return jobs.filter { ChronoUnit.DAYS.between(it.day, today) <= 45 }.sumOf { it.amountMinor }
}

/** What [month] left you, savings and all. A salary still expected isn't left over yet. */
fun EntriesData.leftIn(month: YearMonth, today: LocalDate): Long = monthMoney(month, today).let { it.left - it.expected }

/**
 * How many days [minor] lasts at what your last full months took, 3 at most: a month is 30 days. Null with fewer than 2 to go by, as one alone may be nothing like the rest (owner, 26 Dec).
 * The month your entries begin in is most likely only a part of one, so it doesn't count.
 */
fun EntriesData.lasts(minor: Long, today: LocalDate): Long? {
    val all = lastFull(today)
    val each = all.sumOf { m -> monthMoney(m, today).let { it.spent + it.sent } } / all.size.coerceAtLeast(1)
    return if (minor <= 0 || each <= 0 || all.size < 2) null else minor * 30 / each
}

/** Your last full months, 3 at most. */
internal fun EntriesData.lastFull(today: LocalDate): List<YearMonth> = once("lastFull", today) {
    val now = months.of(today)
    lines.filter { it.hiddenAt == null }.map { months.of(it.day) }.filter { it < now }.distinct().sortedDescending().dropLast(1).take(3)
}

/** What a month usually leaves you to put by, over your last full ones: deposits are gone already. 0 with none to go by. */
fun EntriesData.usuallyLeft(today: LocalDate): Long = lastFull(today).map { m -> monthMoney(m, today).let { it.left - it.expected - it.saved } }.ifEmpty { listOf(0L) }.average().toLong().coerceAtLeast(0)

/** What your last full months put by, deposits and all, and how many they are. Null with none to go by. */
fun EntriesData.savedLately(today: LocalDate): Pair<Long, Int>? = lastFull(today).takeIf { it.isNotEmpty() }?.let { all ->
    all.map { m -> monthMoney(m, today).let { it.left - it.expected } }.average().toLong() to all.size
}

/** The day after this month's last one. Payday to payday, the month is open until the salary comes. */
private fun EntriesData.until(today: LocalDate): LocalDate = months.of(today).let { m ->
    months.end(m)?.plusDays(1) ?: nextPayday(lines.filter { it.isSalary && it.hiddenAt == null }.map { it.day }, today) ?: YearMonth.from(today).plusMonths(1).atDay(1)
}

/** The days left in this month, today too. */
fun EntriesData.daysLeft(today: LocalDate): Int = ChronoUnit.DAYS.between(today, until(today)).toInt().coerceAtLeast(1)

/** What paid a bill, and which. */
private val EntriesData.paidBy: Map<Long, Bill> get() = bills.flatMap { b -> b.answers.values.mapNotNull { a -> a.entryId?.let { it to b } } }.toMap()
internal val EntriesData.billed: Set<Long> get() = paidBy.keys

/**
 * The part of the plan [bill] comes out of: what you said, or else where its last payment went, or a part of the same name.
 * [Bill.POCKET] is none of them, and null is that nobody knows (owner, 25 Dec).
 */
fun EntriesData.partOf(bill: Bill): Long? {
    val parts = plan?.parts?.keys.orEmpty()
    bill.categoryId?.let { return if (it in parts) it else Bill.POCKET }
    bill.kindId?.let { homeOf(it) }?.takeIf { it in parts }?.let { return it }
    val paid = bill.answers.values.mapNotNull { it.entryId }.toSet()
    return lines.filter { it.id in paid && homeOf(it.categoryId) in parts }.maxByOrNull { it.occurredAt }?.let { homeOf(it.categoryId) }
        ?: categories.firstOrNull { it.id in parts && it.deletedAt == null && it.name.isNotEmpty() && sameName(it.name, bill.name) }?.id
}

/**
 * A bill due this month that may be one of the plan's parts too, which would keep its money twice, to ask which (owner, 25 Dec).
 * Family's and Bills' own say nothing about it.
 */
fun EntriesData.billToPlace(today: LocalDate): Bill? {
    val own = categories.filter { it.builtInKey == "family" || it.builtInKey == "bills" }.map { it.id }.toSet()
    return if (plan?.parts.orEmpty().keys.all { it in own }) null else duesBy(today).map { it.bill }.firstOrNull { !it.saving && partOf(it) == null }
}

/** What your daily costs still take this month, a day at a time, with the days still waiting for an answer. */
internal fun EntriesData.dailyLeft(today: LocalDate, of: Daily = daily): Map<LocalDate, Long> =
    of.ahead(maxOf(months.start(months.of(today)), today.minusDays(WAITS)), maxOf(today, until(today).minusDays(1)))

/** The due dates left in this month, its late ones too: those are still to pay (my call). An older month's was most likely paid and never marked, so the Plan asks and nothing is kept for it (owner, 26 Dec). */
private fun EntriesData.duesBy(today: LocalDate): List<Due> = months.start(months.of(today)).let { from -> bills.dues(maxOf(today, until(today).minusDays(1))).filter { it.on >= from } }

/**
 * The plan's parts in [month]. What a part doesn't need any more stops being kept: what you used, and money sent to
 * people that isn't sorted yet is most likely family's, so it isn't taken off twice. Tea counts in Food when only that is a part. The same goes for Bills and the bills still due, and for a daily cost of the same category.
 * A bill counts in the part it comes out of, whatever category its payment has.
 */
fun EntriesData.parts(month: YearMonth, today: LocalDate): List<Part> = once("parts", month, today) { workParts(month, today) }

private fun EntriesData.workParts(month: YearMonth, today: LocalDate): List<Part> {
    val planned = plan?.parts.orEmpty()
    if (planned.isEmpty()) return emptyList()
    val totals = lines.ofMonth().totals(month, months, categories.toCore())
    val bills = categories.firstOrNull { it.builtInKey == "bills" }?.id
    fun part(b: Bill) = partOf(b) ?: bills
    val dues = duesBy(today).filter { !it.bill.saving }
    val paid = paidBy.let { by -> lines.ofMonth().counted(month, months).mapNotNull { l -> by[l.id]?.takeIf { l.countAs == CountAs.SPENT && !l.waits && !l.saved && !it.saving && partOf(it) != null }?.let { l to part(it) } } }
    return planned.mapNotNull { (id, on) ->
        val category = categories.firstOrNull { it.id == id && it.deletedAt == null } ?: return@mapNotNull null
        fun mine(category: Long?) = homeOf(category, planned.keys) == id
        val used = totals.byCategory.filterKeys(::mine).values.sumOf { it.minor } + paid.sumOf { (l, part) -> if (part == id && !mine(l.categoryId)) l.spentMinor else if (part != id && mine(l.categoryId)) -l.spentMinor else 0 }
        val gone = (if (category.builtInKey == "family") totals.sentWaiting.minor else 0) + dues.filter { part(it.bill) == id }.sumOf { it.bill.amount.minor } + dailyLeft(today, daily.only(::mine)).values.sum()
        Part(id, on, used, (on - used - gone).coerceAtLeast(0))
    }
}

/** What's left to spend this month (R29), your own spending once the plan has parts, or null with nothing to start from: no income, and no limit you set. */
fun EntriesData.monthAnswer(today: LocalDate): PaydayAnswer? = once("monthAnswer", today) { workMonthAnswer(today) }

private fun EntriesData.workMonthAnswer(today: LocalDate): PaydayAnswer? {
    val month = months.of(today)
    val m = monthMoney(month, today)
    if (m.income == 0L && plan?.save != false) return null
    val parts = parts(month, today)
    return PaydayAnswer(
        Money(m.toUse(plan) - m.spent - m.sent - parts.sumOf { it.kept }),
        lines.ofMonth().pace(months.start(month), today, apart(parts.map { it.category }.toSet()), billed + daily.added),
        today, until(today), duesBy(today).filter { !it.bill.saving },
        dailyLeft(today),
    )
}

/**
 * How this month would end at your pace (R72). [income] is with a salary still expected, and 0 when only a limit is known.
 * [parts] is what each part of the plan used and still keeps, [pocket] what you spent besides, and [sent] what isn't sorted.
 * [due] is what bills and daily costs still take, and [ahead] what the days left would, about. [aside] is what stays by the plan.
 */
data class Estimate(val income: Long, val parts: List<Pair<Long, Long>>, val pocket: Long, val sent: Long, val due: Long, val ahead: Long, val aside: Long, val days: Long) {
    /** What it all takes. */
    val out: Long get() = parts.sumOf { it.second } + pocket + sent + due + ahead
    val left: Long get() = income - out

    /** Were not another taka spent. */
    val most: Long get() = left + ahead
}

/** Null with nothing to go by, as for [monthAnswer]. */
fun EntriesData.estimate(today: LocalDate): Estimate? {
    val a = monthAnswer(today) ?: return null
    val month = months.of(today)
    val m = monthMoney(month, today)
    val parts = parts(month, today)
    // To the nearest 50, as everywhere the pace is guessed, and what's ahead is what that leaves
    val end = a.left.about().minor * if (a.left.minor < 0) -1 else 1
    return Estimate(
        if (m.limitOnly(plan)) 0 else m.income, parts.map { it.category to it.used + it.kept }, m.spent - parts.sumOf { it.used }, m.sent, a.dues.sumOf { it.bill.amount.minor } + a.daily.values.sum(),
        a.free.minor - end, m.aside(plan), a.days,
    )
}

/** The months that are over and have entries, the newest first. */
fun EntriesData.over(today: LocalDate): List<YearMonth> = months.of(today).let { now -> lines.filter { it.hiddenAt == null }.map { months.of(it) }.filter { it < now }.distinct().sortedDescending() }

/**
 * Whether your accounts and cash hold less than the plan still counts on, a tenth or more (owner, 25 Dec): the salary is
 * late, or something was never written down. Not when an account's balance isn't known. No sum is said, as it would tell the total.
 */
fun EntriesData.shortNow(today: LocalDate): Boolean = once("shortNow", today) { workShortNow(today) }

/** Whether a salary this month is what's missing. One you said that was due before you began is in what you have already. */
fun EntriesData.salaryLate(today: LocalDate): Boolean {
    val month = months.of(today)
    val before = plan?.since?.takeIf { months.of(it) == month }?.let { began -> saidPay?.let { it.second < began.dayOfMonth } } ?: false
    return monthMoney(month, today).expected > 0 && (!before || lines.any { it.isSalary })
}

/** Whether a salary of this month is here. One still missing is then another job's. */
fun EntriesData.salaryCame(today: LocalDate): Boolean = lines.any { it.isSalary && it.hiddenAt == null && months.of(it) == months.of(today) }

/** The day a late or coming salary is due. Null when it can't be told, as when another job's has come this month. */
fun EntriesData.salaryDue(today: LocalDate): LocalDate? {
    val pays = lines.filter { it.isSalary && it.hiddenAt == null }
    if (pays.isEmpty()) return saidPay?.let { YearMonth.from(today).run { atDay(minOf(it.second, lengthOfMonth())) } }
    return if (salaryCame(today)) null else nextPayday(pays.map { it.day }, today)
}

private fun EntriesData.workShortNow(today: LocalDate): Boolean {
    val answer = monthAnswer(today) ?: return false
    val held = if (own) emptyList() else held()
    // Typed by yourself, what you have to spend is all in the wallet, once you said it
    if (if (own) checks.countedAt == 0L else held.isEmpty() || held.any { it.balance == null }) return false
    // What others gave you to send on buys you nothing (R77)
    val have = held.sumOf { it.balance?.now?.minor ?: 0 } + checks.cashMinor.coerceAtLeast(0) - theirs.sumOf { it.money.minor }
    val needs = answer.free.minor.coerceAtLeast(0) + answer.dues.sumOf { it.bill.amount.minor } + answer.daily.values.sum() + parts(months.of(today), today).sumOf { it.kept }
    return have * 10 < needs * 9
}

/**
 * Cash you wrote down and a payment an SMS told, of the same amount within a day: most likely one buy, counted twice
 * (owner, 25 Dec). Looked for over the last 30 days, until you say. So are the cash that paid a bill and an SMS about that
 * bill, and what you wrote yourself and its daily cost added the same day (owner, 26 Dec).
 */
fun EntriesData.twice(today: LocalDate): Pair<EntryLine, EntryLine>? {
    val spent = lines.filter { it.hiddenAt == null && it.countAs == CountAs.SPENT && it.direction == Direction.OUT && it.currency == Money.BDT && ChronoUnit.DAYS.between(it.day, today) in 0..30 }
    val (cash, rest) = spent.partition { it.type == EntryKind.CASH_SPEND }
    val told = rest.filter { !it.type.fromCount && !it.paired }
    val byAmount = told.groupBy { it.amountMinor }
    val (paid, added) = paidBy to daily.added
    return cash.firstNotNullOfOrNull { hand ->
        val bill = paid[hand.id]
        fun near(e: EntryLine, days: Int) = abs(ChronoUnit.DAYS.between(hand.day, e.day)) <= days
        val same = if (bill != null) told.filter { it.id !in paid && near(it, 10) && (it.receiverId != null && it.receiverId == bill.receiverId || sameName(bill.name, it.who.orEmpty())) && bill.fits(it.amountMinor) }
        else byAmount[hand.amountMinor].orEmpty().filter { near(it, 1) } +
            if (hand.id in added) emptyList() else cash.filter { it.id in added && it.day == hand.day && it.amountMinor == hand.amountMinor && (it.categoryId == hand.categoryId || sameName(it.who.orEmpty(), hand.who.orEmpty())) }
        same.firstOrNull { twiceNote(hand, it) !in noted }?.let { hand to it }
    }
}

fun twiceNote(hand: EntryLine, told: EntryLine) = "same ${hand.id} ${told.id}"

/** Whether the month [e] would be the salary of, or the 10 days around it, has one about as big already: two SMS for one salary would double what you earned (owner, 25 Dec). */
fun EntriesData.salaryAgain(e: EntryLine): Boolean = lines.any {
    it.id != e.id && it.isSalary && it.hiddenAt == null && it.currency == e.currency && (it.salaryMonth == salaryMonth(e.day) || abs(ChronoUnit.DAYS.between(it.day, e.day)) <= 10) && minOf(it.amountMinor, e.amountMinor) * 5 >= maxOf(it.amountMinor, e.amountMinor) * 4
}

/** How much you'd go over by the end of this month at your pace, or null when it lasts or [told] says you know (R46). */
fun EntriesData.overBy(today: LocalDate, told: YearMonth?): Money? =
    if (told == months.of(today)) null else monthAnswer(today)?.left?.takeIf { it.minor < 0 }?.about()

/**
 * What you spend a day, without the categories that are [apart], like Bills, family and the plan's parts, and what [paid]
 * a bill or was a daily cost (R29, R64). Since the month's [start], or while that's under a week ago over the last 30
 * days. A day counts for no more than 3 usual ones: one big buy is no habit (owner, 25 Dec).
 */
fun List<EntryLine>.pace(start: LocalDate, today: LocalDate, apart: Set<Long>, paid: Set<Long> = emptySet()): Money {
    val first = minOfOrNull { it.day } ?: return Money(0)
    val from = if (ChronoUnit.DAYS.between(start, today) >= 6) start else maxOf(first, today.minusDays(29))
    val each = filter { it.hiddenAt == null && it.day in from..today && it.id !in paid && it.categoryId !in apart }.groupBy { it.day }.values.map { it.sums().out.minor }.filter { it > 0 }.sorted()
    val usual = each.getOrElse(each.size / 2) { 0 }
    return Money(each.sumOf { minOf(it, usual * 3) } / (ChronoUnit.DAYS.between(from, today) + 1))
}

/** Where something waits for you, which its tab shows with a dot. */
fun EntriesData.waiting(today: LocalDate): Set<NavKey> = setOfNotNull(
    EntriesPlace.takeIf { looks(today).isNotEmpty() },
    PlanPlace.takeIf { bills.dues(today.minusDays(1)).isNotEmpty() || daily.waiting(LocalDateTime.now(DHAKA)).isNotEmpty() || goalAsks(today).isNotEmpty() },
)

/** One thing to take a look at. [key] stays the same while it waits. */
sealed class Look(val key: String) {
    data class Pay(val on: List<EntryLine>) : Look("salary")
    /** Money you sent, off what's left until you say what it was for, or money that came in, in no sum until then. */
    data class Sent(val entry: EntryLine) : Look("sent ${entry.id}")
    data class LessPay(val now: Money, val last: Money) : Look("pay")
    data class CashLeft(val out: EntryLine) : Look("cash")
    data class PlaceBill(val bill: Bill) : Look("bill")
    data class Twice(val hand: EntryLine, val told: EntryLine) : Look("twice")
    /** Spent in another currency, which counts once you say its taka (R63). */
    data class Abroad(val entry: EntryLine) : Look("abroad ${entry.id}")
    data class Tag(val biggest: List<ToTag>) : Look("tag")
    data class Card(val card: CardRow) : Look("card ${card.id}")
    data class Moved(val move: Move) : Look("move ${move.into.id}")
    data class Sms(val sms: SmsRow) : Look(key(sms.id)) {
        companion object {
            fun key(id: Long) = "sms $id"
        }
    }
    data class Missing(val gap: Gap) : Look("gap ${gap.entryId}")
}

/**
 * What needs a look, in the order it's asked: this month's money you sent (R68), what came in, cards whose account isn't known (R25),
 * money that may be your own (R24), SMS no rule could read (R9), balances that don't follow (R60). [tagging] adds the
 * first-time card. Nothing older is asked about, until you open [past], the earlier month it's in (owner, 26 Dec).
 */
fun EntriesData.looks(today: LocalDate, tagging: Boolean = false, past: YearMonth = months.of(today)): List<Look> = once("looks", today, tagging, past) { workLooks(today, tagging, past) }

private fun EntriesData.workLooks(today: LocalDate, tagging: Boolean, past: YearMonth): List<Look> = buildList {
    fun asked(at: Instant) = months.of(at.dhakaDate()) == past
    val salary = if (past == months.of(today)) lines.likelySalary(accounts, today) else emptyList()
    // What may be your own or your salary is asked about by itself
    val elsewhere = (checks.moves.map { it.into.id } + salary.map { it.id }).toSet()
    val sent = lines.counted(past, months).filter { it.waits && it.id !in elsewhere }.sortedBy { it.direction == Direction.IN }.map(Look::Sent)
    val rest = lines.filter { it.hiddenAt == null && it.currency != Money.BDT && it.countAs == CountAs.SPENT && it.direction == Direction.OUT && asked(Instant.ofEpochMilli(it.occurredAt)) && abroadNote(it.id) !in noted }.map(Look::Abroad) +
        checks.moves.filter { asked(it.into.occurredAt) }.map(Look::Moved) + unread.filter { asked(Instant.ofEpochMilli(it.sentAt)) }.map(Look::Sms) +
        checks.newGaps.filter { asked(it.to) }.map(Look::Missing)
    if (past != months.of(today)) {
        addAll(sent + rest)
        return@buildList
    }
    if (salary.isNotEmpty()) add(Look.Pay(salary))
    addAll(sent)
    lessPay(today)?.let { (now, last) -> add(Look.LessPay(now, last)) }
    cashOut(today)?.let { add(Look.CashLeft(it)) }
    billToPlace(today)?.let { add(Look.PlaceBill(it)) }
    twice(today)?.let { (hand, told) -> add(Look.Twice(hand, told)) }
    if (tagging) toTag(today).takeIf { all -> all.any { it.newest != null } }?.let { add(Look.Tag(it)) }
    cardsToAsk.forEach { add(Look.Card(it)) }
    addAll(rest)
}

/**
 * This month's salary and last month's, when it's over a twentieth less and you have a plan, until you say it's noted: a
 * plan keeps what you spend, so your savings would shrink without a word (owner, 25 Dec).
 */
fun EntriesData.lessPay(today: LocalDate): Pair<Money, Money>? {
    val month = months.of(today)
    if (plan == null || payNote(month) in noted) return null
    fun pay(m: YearMonth) = lines.filter { it.isSalary && it.hiddenAt == null && it.currency == Money.BDT && months.of(it) == m }.sumOf { it.amountMinor }
    // Another job's may still be on its way
    val (now, last) = pay(month).let { if (it > 0) it + monthMoney(month, today).expected else 0 } to pay(months.before(month))
    return (Money(now) to Money(last)).takeIf { now > 0 && now * 20 < last * 19 }
}

fun payNote(month: YearMonth) = "pay $month"

/** A line under Home's buttons you closed for that [month]. */
fun homeNote(line: String, month: YearMonth) = "home $line $month"

fun abroadNote(id: Long) = "abroad $id"

/** Cash you took out of an account, which isn't spent yet. */
val EntryLine.cashTaken: Boolean get() = hiddenAt == null && (type == EntryKind.CASH_OUT || type == EntryKind.ATM_WITHDRAWAL) && countAs == CountAs.TRANSFER && currency == Money.BDT

/**
 * The plan's parts that [upTo] of cash could have gone to this month, family first, each with what's still kept for it (R22).
 * Not bills: those are paid from their own page.
 */
fun EntriesData.cashParts(today: LocalDate, upTo: Long): List<Pair<Long, Long>> {
    val key = categories.associate { it.id to it.builtInKey }
    return if (upTo <= 0) emptyList() else parts(months.of(today), today).filter { it.kept > 0 && key[it.category] != "bills" }
        .sortedWith(compareByDescending<Part> { key[it.category] == "family" }.thenByDescending { it.kept }).take(3).map { it.category to minOf(it.kept, upTo) }
}

/**
 * What of the cash you took out was [given] to the plan's parts, and what most likely still can be: [offers] (R22, owner 25 Dec).
 * [at] is the count it was gone by, or null for now.
 */
data class CashGiven(val given: List<EntryLine>, val offers: List<Pair<Long, Long>>, val at: Long?)

/** Null for an earlier month's: its plan is over. Only the last withdrawal offers any, or two pages would offer the same money. */
fun EntriesData.givenFrom(out: EntryLine, today: LocalDate): CashGiven? {
    if (!out.cashTaken || months.of(out) != months.of(today)) return null
    val wallet = accounts.firstOrNull { it.kind == "cash" }?.id ?: return null
    val next = lines.filter { it.cashTaken && it.occurredAt > out.occurredAt }.minOfOrNull { it.occurredAt }
    val given = lines.filter {
        it.accountId == wallet && it.hiddenAt == null && it.countAs == CountAs.SPENT && it.direction == Direction.OUT && homeOf(it.categoryId) in plan?.parts.orEmpty() &&
            it.occurredAt >= out.occurredAt && (next == null || it.occurredAt < next)
    }
    val gone = checks.unwrittenMinor.takeIf { it > 0 && checks.countedAt > out.occurredAt }
    val left = out.amountMinor - given.sumOf { it.amountMinor }
    return CashGiven(given, if (next != null) emptyList() else cashParts(today, minOf(left, gone ?: left)), checks.countedAt.takeIf { gone != null })
}

/**
 * The last cash you took out, 3 to 14 days ago and most of it still in your cash, to ask how much is left (owner, 25 Dec).
 * What went to the plan's parts since doesn't count as still to spend, so writing family's down doesn't hide the rest.
 */
fun EntriesData.cashOut(today: LocalDate): EntryLine? {
    val last = lines.firstOrNull { it.cashTaken } ?: return null
    val given = lines.filter { it.hiddenAt == null && it.type == EntryKind.CASH_SPEND && homeOf(it.categoryId) in plan?.parts.orEmpty() && it.occurredAt > last.occurredAt }.sumOf { it.amountMinor }
    return last.takeIf {
        ChronoUnit.DAYS.between(it.day, today) in 3..14 && checks.countedAt < it.occurredAt && checks.cashMinor > 0 && it.amountMinor > given &&
            checks.cashMinor * 2 >= it.amountMinor - given && cashNote(it.id) !in noted
    }
}

fun cashNote(id: Long) = "cash $id"

/** What [refund] can be for (R68): what you bought up to 90 days before it for as much or more, the same shop first and then the newest. */
fun List<EntryLine>.boughtFor(refund: EntryLine): List<EntryLine> = filter {
    it.hiddenAt == null && !it.refund && it.countAs == CountAs.SPENT && !it.waits && !it.saved && !it.type.fromCount && it.currency == refund.currency && it.amountMinor >= refund.amountMinor &&
        ChronoUnit.DAYS.between(it.day, refund.day) in 0..90
}.sortedWith(compareByDescending<EntryLine> { it.receiverKey != null && it.receiverKey == refund.receiverKey }.thenByDescending { it.occurredAt }).take(6)

/** What went into each of your own savings categories in [month], the most first. */
fun EntriesData.deposits(month: YearMonth): List<Pair<Long, Money>> = lines.counted(month, months).filter { it.saved && it.categoryId != null && it.categoryId != categories.toCore().saved }
    .groupBy { it.categoryId ?: 0 }.map { (id, on) -> id to Money(on.sumOf { it.spentMinor }) }.sortedByDescending { it.second.minor }
