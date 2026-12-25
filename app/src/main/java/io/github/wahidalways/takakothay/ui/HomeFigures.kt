package io.github.wahidalways.takakothay.ui

import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.core.Balance
import io.github.wahidalways.takakothay.core.Categories
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Cycle
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Due
import io.github.wahidalways.takakothay.core.Entry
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
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.core.nextPayday
import io.github.wahidalways.takakothay.core.owed
import io.github.wahidalways.takakothay.core.totals
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.EntryLine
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
    (if (hasCategory(countAs, type) && !waits && categories.countedAs(categoryId) == category) amountMinor else 0) + (if (category == categories.fees) feeMinor else 0)

/** One receiver with what it got. */
data class Rank(val name: String, val money: Money, val count: Int)

/** The biggest first. [name] null leaves an entry out, and so does [minor] 0. */
fun List<EntryLine>.ranked(name: (EntryLine) -> String?, minor: (EntryLine) -> Long): List<Rank> = filter { minor(it) > 0 }
    .groupBy(name).mapNotNull { (who, on) ->
        who?.let { Rank(it, Money(on.sumOf(minor)), on.size) }
    }.sortedByDescending { it.money.minor }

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
 * one is expected again. Paying back what you borrowed takes from the month, unless you borrowed it in the same one; the
 * borrowed money itself is never income.
 */
fun EntriesData.monthMoney(month: YearMonth, today: LocalDate): MonthMoney {
    val totals = lines.totals(month, months, categories.toCore())
    val pays = lines.filter { it.isSalary && it.hiddenAt == null && it.currency == Money.BDT }
    val open = month == months.of(today)
    val last = pays.maxByOrNull { it.occurredAt }?.takeIf { open && months.of(it) < month && ChronoUnit.DAYS.between(it.day, today) <= 45 && pays.none { p -> months.of(p) == month } }
    fun out(side: LoanSide) = lines.counted(month, months).filter { it.loanSide == side }.sumOf { if (it.direction == Direction.OUT) it.amountMinor else -it.amountMinor }
    return MonthMoney(
        totals.inflow.minor, last?.amountMinor ?: 0, totals.spent.minor, totals.sentWaiting.minor, out(LoanSide.LENT) + out(LoanSide.BORROWED).coerceAtLeast(0),
        totals.saved.minor + if (open) duesBy(today).filter { it.bill.saving }.sumOf { it.bill.amount.minor } else 0,
    )
}

/** The day after this month's last one. Payday to payday, the month is open until the salary comes. */
private fun EntriesData.until(today: LocalDate): LocalDate = months.of(today).let { m ->
    months.end(m)?.plusDays(1) ?: nextPayday(lines.filter { it.isSalary && it.hiddenAt == null }.map { it.day }, today) ?: YearMonth.from(today).plusMonths(1).atDay(1)
}

/** The due dates left in this month, late ones too: those are still to pay (my call). */
private fun EntriesData.duesBy(today: LocalDate): List<Due> = bills.dues(maxOf(today, until(today).minusDays(1)))

/**
 * The plan's parts in [month]. What a part doesn't need any more stops being kept: what you used, and money sent to
 * people that isn't sorted yet is most likely family's, so it isn't taken off twice. The same goes for Bills and the bills still due.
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
        }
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
        Money(m.toUse(plan) - m.spent - m.sent - m.lent - parts.sumOf { it.kept }),
        lines.pace(months.start(month), today, setOfNotNull(categories.firstOrNull { it.builtInKey == "bills" }?.id) + parts.map { it.category }, bills.flatMap { b -> b.answers.values.mapNotNull { it.entryId } }.toSet() + daily.costs.flatMap { it.answered.values.filterNotNull() }),
        today, until(today), duesBy(today).filter { !it.bill.saving },
        // Days still waiting for an answer too
        daily.ahead(maxOf(months.start(month), today.minusDays(WAITS)), maxOf(today, until(today).minusDays(1))),
    )
}

/** How much you'd go over by the end of this month at your pace, or null when it lasts or [told] says you know (R46). */
fun EntriesData.overBy(today: LocalDate, told: YearMonth?): Money? =
    if (told == months.of(today)) null else monthAnswer(today)?.left?.takeIf { it.minor < 0 }?.about()

/**
 * What you spend a day, without the categories that are [apart], like Bills and the plan's parts, and what [paid] a bill or was a daily cost (R29, R64). Since the month's [start], or while that's under a week ago over the last 30
 * days, as one big shop on the 1st says little (my call).
 */
fun List<EntryLine>.pace(start: LocalDate, today: LocalDate, apart: Set<Long>, paid: Set<Long> = emptySet()): Money {
    val first = minOfOrNull { it.day } ?: return Money(0)
    val from = if (ChronoUnit.DAYS.between(start, today) >= 6) start else maxOf(first, today.minusDays(29))
    val out = filter { it.hiddenAt == null && it.day in from..today && it.id !in paid && it.categoryId !in apart }.sums().out
    return Money(out.minor / (ChronoUnit.DAYS.between(from, today) + 1))
}

/** Where something waits for you, which its tab shows with a dot. */
fun EntriesData.waiting(today: LocalDate): Set<NavKey> = setOfNotNull(
    EntriesPlace.takeIf { look + asks(today) > 0 },
    PlanPlace.takeIf { bills.dues(today.minusDays(1)).isNotEmpty() || daily.waiting(LocalDateTime.now(DHAKA)).isNotEmpty() },
)

/** The questions above what needs a look: is this your salary, and what was the money you sent for. */
fun EntriesData.asks(today: LocalDate): Int = listOf(lines.likelySalary(accounts, today).isNotEmpty(), monthMoney(months.of(today), today).sent > 0).count { it }

/** What went into each of your own savings categories in [month], the most first. */
fun EntriesData.deposits(month: YearMonth): List<Pair<Long, Money>> = lines.counted(month, months).filter { it.saved && it.categoryId != null && it.categoryId != categories.toCore().saved }
    .groupBy { it.categoryId ?: 0 }.map { (id, on) -> id to Money(on.sumOf { it.amountMinor }) }.sortedByDescending { it.second.minor }
