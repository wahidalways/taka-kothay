package io.github.wahidalways.takakothay.ui

import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.core.Balance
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
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthMoney
import io.github.wahidalways.takakothay.core.Months
import io.github.wahidalways.takakothay.core.Part
import io.github.wahidalways.takakothay.core.PaydayAnswer
import io.github.wahidalways.takakothay.core.Totals
import io.github.wahidalways.takakothay.core.WAITS
import io.github.wahidalways.takakothay.core.about
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dues
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.core.nextPayday
import io.github.wahidalways.takakothay.core.owed
import io.github.wahidalways.takakothay.core.totals
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.LoanLine
import io.github.wahidalways.takakothay.data.LoanNoteRow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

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
fun List<EntryLine>.totals(month: YearMonth, months: Months, categories: Categories): Totals {
    val entries = counted(month, months).map {
        Entry(
            it.id, it.accountId, it.direction, it.type, Money(it.amountMinor), Instant.ofEpochMilli(it.occurredAt), it.countAs,
            fee = Money(it.feeMinor).takeIf { fee -> fee.minor != 0L }, categoryId = it.categoryId, known = it.known,
        )
    }
    return totals(entries, ALL, entries.map { it.accountId }.toSet(), categories)
}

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

/** One time a loan's money moved: [line] or, round your accounts, [note]. */
data class LoanMove(val at: Long, val direction: Direction, val minor: Long, val line: EntryLine? = null, val note: LoanNoteRow? = null)

/**
 * Money between you and someone, on one [side] (R37). [who] is empty until you say. [given] is what was lent since
 * nothing was owed last, and [money] what's still owed of it. [moves] has the newest first.
 */
data class Debt(val id: Long, val who: String?, val side: LoanSide, val given: Long, val money: Money, val moves: List<LoanMove>) {
    val back: Long get() = given - money.minor
    val open: Boolean get() = money.minor > 0
}

/** Every loan with money in it, the most owed first and the settled ones last, the newest of those first. */
fun debts(loans: List<LoanLine>, lines: List<EntryLine>, notes: List<LoanNoteRow>): List<Debt> {
    val moved = lines.filter { it.loanId != null && it.hiddenAt == null && it.currency == Money.BDT }.sortedBy { it.id }.groupBy { it.loanId }
    val noted = notes.groupBy { it.loanId }
    return loans.mapNotNull { l ->
        val moves = (moved[l.id].orEmpty().map { LoanMove(it.occurredAt, it.direction, it.amountMinor, line = it) } + noted[l.id].orEmpty().map { LoanMove(it.occurredAt, it.direction, it.amountMinor, note = it) }).sortedBy { it.at }
        if (moves.isEmpty()) return@mapNotNull null
        var given = 0L
        var left = 0L
        moves.forEach { m ->
            if (m.direction == l.side.given) given = m.minor + if (left == 0L) 0 else given
            left = l.side.owed(listOf(l.side.given to left, m.direction to m.minor))
        }
        Debt(l.id, l.who, l.side, given, Money(left), moves.reversed())
    }.sortedWith(compareByDescending<Debt> { it.money.minor }.thenByDescending { it.moves.first().at })
}

/** A receiver on Home's first-time card. [newest] is its newest entry that isn't tagged, empty once all are. */
data class ToTag(val key: String, val name: String, val money: Money, val count: Int, val newest: EntryLine?)

/** The 5 who got the most in every cycle together, tagged or not, so the card can count down (R14, flow A1 step 10). */
fun List<EntryLine>.biggest(): List<ToTag> = filter { it.hiddenAt == null && it.currency == Money.BDT && it.receiverKey != null && !it.refund && hasCategory(it.countAs, it.type) }
    .groupBy { it.receiverKey.orEmpty() }
    .map { (key, on) -> ToTag(key, on.first().who ?: key, Money(on.sumOf { it.amountMinor }), on.size, on.firstOrNull { it.categoryId == null }) }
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
fun EntriesData.monthMoney(month: YearMonth, today: LocalDate): MonthMoney {
    val totals = lines.totals(month, months, categories.toCore())
    val pays = lines.filter { it.isSalary && it.hiddenAt == null && it.currency == Money.BDT }
    val open = month == months.of(today)
    val last = pays.maxByOrNull { it.occurredAt }?.takeIf { open && months.of(it) < month && ChronoUnit.DAYS.between(it.day, today) <= 45 && pays.none { p -> months.of(p) == month } }
    val due = if (open) duesBy(today).filter { it.bill.saving }.sumOf { it.bill.amount.minor } else 0
    val unknown = lines.counted(month, months).filter { it.saved && it.id !in billed }.sumOf { it.amountMinor }
    return MonthMoney(
        totals.inflow.minor, last?.amountMinor ?: 0, totals.spent.minor, totals.sentWaiting.minor, totals.saved.minor + (due - unknown).coerceAtLeast(0),
    )
}

/** What [month] left you, savings and all. A salary still expected isn't left over yet. */
fun EntriesData.leftIn(month: YearMonth, today: LocalDate): Long = monthMoney(month, today).let { it.left - it.expected }

/**
 * How many days [minor] lasts at what your last full months took, 3 at most: a month is 30 days. Null with none to go by.
 * The month your entries begin in is most likely only a part of one, so it doesn't count.
 */
fun EntriesData.lasts(minor: Long, today: LocalDate): Long? {
    val all = lastFull(today)
    val each = all.sumOf { m -> monthMoney(m, today).let { it.spent + it.sent } } / all.size.coerceAtLeast(1)
    return if (minor <= 0 || each <= 0) null else minor * 30 / each
}

/** Your last full months, 3 at most. */
private fun EntriesData.lastFull(today: LocalDate): List<YearMonth> {
    val now = months.of(today)
    return lines.filter { it.hiddenAt == null }.map { months.of(it.day) }.filter { it < now }.distinct().sortedDescending().dropLast(1).take(3)
}

/** What a month usually leaves you to put by, over your last full ones: deposits are gone already. 0 with none to go by. */
fun EntriesData.usuallyLeft(today: LocalDate): Long = lastFull(today).map { m -> monthMoney(m, today).let { it.left - it.expected - it.saved } }.ifEmpty { listOf(0L) }.average().toLong().coerceAtLeast(0)

/** The day after this month's last one. Payday to payday, the month is open until the salary comes. */
private fun EntriesData.until(today: LocalDate): LocalDate = months.of(today).let { m ->
    months.end(m)?.plusDays(1) ?: nextPayday(lines.filter { it.isSalary && it.hiddenAt == null }.map { it.day }, today) ?: YearMonth.from(today).plusMonths(1).atDay(1)
}

/** What paid a bill. */
private val EntriesData.billed: Set<Long> get() = bills.flatMap { b -> b.answers.values.mapNotNull { it.entryId } }.toSet()

/** What your daily costs still take this month, a day at a time, with the days still waiting for an answer. */
private fun EntriesData.dailyLeft(today: LocalDate, of: Daily = daily): Map<LocalDate, Long> =
    of.ahead(maxOf(months.start(months.of(today)), today.minusDays(WAITS)), maxOf(today, until(today).minusDays(1)))

/** The due dates left in this month, late ones too: those are still to pay (my call). */
private fun EntriesData.duesBy(today: LocalDate): List<Due> = bills.dues(maxOf(today, until(today).minusDays(1)))

/**
 * The plan's parts in [month]. What a part doesn't need any more stops being kept: what you used, and money sent to
 * people that isn't sorted yet is most likely family's, so it isn't taken off twice. The same goes for Bills and the bills still due, and for a daily cost of the same category.
 * shortcut: a bill has no category, so one that pays another part is kept twice, until bills get one.
 */
fun EntriesData.parts(month: YearMonth, today: LocalDate): List<Part> {
    val planned = plan?.parts.orEmpty()
    if (planned.isEmpty()) return emptyList()
    val totals = lines.totals(month, months, categories.toCore())
    return planned.mapNotNull { (id, on) ->
        val category = categories.firstOrNull { it.id == id && it.deletedAt == null } ?: return@mapNotNull null
        val used = totals.byCategory[id]?.minor ?: 0
        val gone = when (category.builtInKey) {
            "family" -> totals.sentWaiting.minor
            "bills" -> duesBy(today).filter { !it.bill.saving }.sumOf { it.bill.amount.minor }
            else -> 0
        } + dailyLeft(today, daily.copy(costs = daily.costs.filter { it.categoryId == id })).values.sum()
        Part(id, on, used, (on - used - gone).coerceAtLeast(0))
    }
}

/** What's left to spend this month (R29), your pocket money once the plan has parts, or null with nothing to start from: no income, and no limit you set. */
fun EntriesData.monthAnswer(today: LocalDate): PaydayAnswer? {
    val month = months.of(today)
    val m = monthMoney(month, today)
    if (m.income == 0L && plan?.save != false) return null
    val parts = parts(month, today)
    return PaydayAnswer(
        Money(m.toUse(plan) - m.spent - m.sent - parts.sumOf { it.kept }),
        lines.pace(months.start(month), today, categories.filter { it.builtInKey == "bills" || it.builtInKey == "family" }.map { it.id }.toSet() + parts.map { it.category }, billed + daily.costs.flatMap { it.answered.values.filterNotNull() }),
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
        m.income, parts.map { it.category to it.used + it.kept }, m.spent - parts.sumOf { it.used }, m.sent, a.dues.sumOf { it.bill.amount.minor } + a.daily.values.sum(),
        a.free.minor - end, m.aside(plan), a.days,
    )
}

/** The months that are over and have entries, the newest first. */
fun EntriesData.over(today: LocalDate): List<YearMonth> = months.of(today).let { now -> lines.filter { it.hiddenAt == null }.map { months.of(it) }.filter { it < now }.distinct().sortedDescending() }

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
    EntriesPlace.takeIf { look + asks(today) > 0 },
    PlanPlace.takeIf { bills.dues(today.minusDays(1)).isNotEmpty() || daily.waiting(LocalDateTime.now(DHAKA)).isNotEmpty() },
)

/** The questions above what needs a look: is this your salary, and what was the money you sent for. */
fun EntriesData.asks(today: LocalDate): Int = listOf(lines.likelySalary(accounts, today).isNotEmpty(), monthMoney(months.of(today), today).sent > 0, lessPay(today) != null, cashOut(today) != null).count { it }

/**
 * This month's salary and last month's, when it's over a twentieth less and you have a plan, until you say it's noted: a
 * plan keeps what you spend, so your savings would shrink without a word (owner, 25 Dec).
 */
fun EntriesData.lessPay(today: LocalDate): Pair<Money, Money>? {
    val month = months.of(today)
    if (plan == null || payNote(month) in noted) return null
    fun pay(m: YearMonth) = lines.filter { it.isSalary && it.hiddenAt == null && it.currency == Money.BDT && months.of(it) == m }.sumOf { it.amountMinor }
    val (now, last) = pay(month) to pay(months.before(month))
    return (Money(now) to Money(last)).takeIf { now > 0 && now * 20 < last * 19 }
}

fun payNote(month: YearMonth) = "pay $month"

/** The last cash you took out, 3 to 14 days ago with nothing written since and most of it still in your cash, to ask how much is left (owner, 25 Dec). */
fun EntriesData.cashOut(today: LocalDate): EntryLine? {
    val last = lines.firstOrNull { it.hiddenAt == null && (it.type == EntryKind.CASH_OUT || it.type == EntryKind.ATM_WITHDRAWAL) && it.countAs == CountAs.TRANSFER } ?: return null
    val written = lines.any { it.hiddenAt == null && (it.type == EntryKind.CASH_SPEND || it.type.fromCount) && it.occurredAt > last.occurredAt }
    return last.takeIf { ChronoUnit.DAYS.between(it.day, today) in 3..14 && !written && checks.countedAt < it.occurredAt && checks.cashMinor * 2 >= it.amountMinor && cashNote(it.id) !in noted }
}

fun cashNote(id: Long) = "cash $id"

/** What [refund] can be for (R68): what you bought up to 90 days before it for as much or more, the same shop first and then the newest. */
fun List<EntryLine>.boughtFor(refund: EntryLine): List<EntryLine> = filter {
    it.hiddenAt == null && !it.refund && it.countAs == CountAs.SPENT && !it.waits && !it.saved && !it.type.fromCount && it.currency == refund.currency && it.amountMinor >= refund.amountMinor &&
        ChronoUnit.DAYS.between(it.day, refund.day) in 0..90
}.sortedWith(compareByDescending<EntryLine> { it.receiverKey != null && it.receiverKey == refund.receiverKey }.thenByDescending { it.occurredAt }).take(6)

/** What went into each of your own savings categories in [month], the most first. */
fun EntriesData.deposits(month: YearMonth): List<Pair<Long, Money>> = lines.counted(month, months).filter { it.saved && it.categoryId != null && it.categoryId != categories.toCore().saved }
    .groupBy { it.categoryId ?: 0 }.map { (id, on) -> id to Money(on.sumOf { it.amountMinor }) }.sortedByDescending { it.second.minor }
