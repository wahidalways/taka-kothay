package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.Balance
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.BillAnswer
import io.github.wahidalways.takakothay.core.BillStatus
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Daily
import io.github.wahidalways.takakothay.core.DailyCost
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.Months
import io.github.wahidalways.takakothay.core.about
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.Checks
import io.github.wahidalways.takakothay.data.EntryLine
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeFiguresTest {
    private val december = YearMonth.of(2026, 12)
    private val today = LocalDate.of(2026, 12, 20)
    private val food = 1L
    private val family = 2L
    private val fees = 3L
    private val other = 4L
    private val gone = 5L
    private val saved = 6L
    private val rows = listOf(
        CategoryRow(food, "food", colour = "food"), CategoryRow(family, "family", colour = "family"), CategoryRow(fees, "fees", colour = "other"),
        CategoryRow(other, "other", colour = "other"), CategoryRow(gone, name = "Gifts", colour = "other", deletedAt = 1),
        CategoryRow(saved, "saved", colour = "other"),
    )
    private val categories = rows.toCore()
    private var next = 0L

    private fun line(
        on: String, taka: Long, who: String?, category: Long? = null, kind: EntryKind = EntryKind.PAYMENT, fee: Long = 0, hidden: Boolean = false,
        countAs: CountAs = kind.defaultCountAs(), currency: String = Money.BDT,
    ) = EntryLine(
        ++next, if (kind == EntryKind.RECEIVED) Direction.IN else Direction.OUT, kind, countAs, taka * 100, currency, fee * 100,
        LocalDate.parse(on).atTime(13, 30).atZone(DHAKA).toInstant().toEpochMilli(), 1, null, null, who, who?.uppercase(), category, "", if (hidden) 1L else null,
    )

    // Newest first, as the list has them
    private val lines = listOf(
        line("2026-12-20", 1320, null, kind = EntryKind.CASH_NOT_ITEMISED),
        line("2026-12-20", 420, "Foodpanda", food),
        line("2026-12-19", 6000, "Ammu", family, EntryKind.SEND_MONEY, fee = 10),
        line("2026-12-18", 2000, "Agent", kind = EntryKind.CASH_OUT, fee = 37),
        line("2026-12-17", 640, "Shwapno"),
        line("2026-12-16", 900, "Star Kabab", food),
        line("2026-12-15", 300, "Gift shop", gone),
        line("2026-12-14", 5000, "Hidden shop", hidden = true),
        line("2026-12-10", 47000, "Office", kind = EntryKind.RECEIVED),
        line("2026-12-09", 25, "Netflix", currency = "USD"),
        line("2026-12-01", 500, "Foodpanda", food),
        line("2026-11-30", 7000, "Shwapno", food),
    )

    @Test fun `R18 Home's totals are the Entries list's for the same month`() {
        val list = lines.filter { it.hiddenAt == null && Filter().counts(it, today, Months()) }.sums()
        val home = lines.totals(december, Months(), categories)
        assertEquals(list.out, home.spent)
        assertEquals(list.inflow, home.inflow)
        assertEquals(Money(1_012_700), home.spent)
        assertEquals("nobody said yet it was earned", Money(4_700_000), home.gotWaiting)
        val dps = line("2026-12-12", 3000, "DPS", saved).copy(saved = true)
        assertEquals("saved, so in no Spent", listOf(home.spent, Money(300_000)), (lines + dps).totals(december, Months(), categories).let { listOf(it.spent, it.saved) })
        assertEquals(home.spent, (lines + dps).filter { it.hiddenAt == null && Filter().counts(it, today, Months()) }.sums().out)
        assertEquals("the donut's parts are all of it", home.spent.minor, home.byCategory.values.sumOf { it.minor } + home.notItemised.minor)
    }

    @Test fun `R28 a salary moves to the month it is for and stays on its day in the list`() {
        val pay = line("2026-11-25", 45000, null, kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)
        val all = (lines + pay).sortedByDescending { it.occurredAt }
        fun came(way: MonthWay, month: YearMonth, e: List<EntryLine> = all) = way.months(e).let { m ->
            val home = e.totals(month, m, categories).inflow
            assertEquals("the list says the same", home, e.filter { it.hiddenAt == null && Filter(When.MONTH, month = month).counts(it, today, m) }.sums().inflow)
            home.minor / 100
        }
        val november = december.minusMonths(1)
        assertEquals(listOf(45_000L, 0L), listOf(december, november).map { came(MonthWay.SALARY_NEXT, it) })
        assertEquals(listOf(0L, 45_000L), listOf(december, november).map { came(MonthWay.CALENDAR, it) })
        assertEquals(listOf(45_000L, 0L), listOf(december, november).map { came(MonthWay.PAYDAY, it) })
        val said = all.map { if (it.isSalary) it.copy(salaryFor = "2026-11") else it }
        assertEquals(listOf(0L, 45_000L), listOf(december, november).map { came(MonthWay.SALARY_NEXT, it, said) })

        val rows = listRows(all, Filter(), today, MonthWay.SALARY_NEXT.months(all))
        assertEquals("days stay in order", rows.filterIsInstance<ListRow.Day>().map { it.day }.sortedDescending(), rows.filterIsInstance<ListRow.Day>().map { it.day })
        assertEquals(LocalDate.of(2026, 11, 25), (listRows(all, Filter(), today, MonthWay.PAYDAY.months(all)).filterIsInstance<ListRow.Day>()).last().day)
        assertEquals("spending on 30 Nov is December's from payday to payday", 700_000L + 1_012_700L, all.totals(december, MonthWay.PAYDAY.months(all), categories).spent.minor)
    }

    @Test fun `R54 this month so far stands beside the last one as far in`() {
        val november = listOf(line("2026-11-20", 100, "Shwapno", food), line("2026-11-21", 200, "Shwapno", food), line("2026-10-20", 400, "Shwapno", food), line("2026-11-05", 50, "Hidden", food, hidden = true))
        fun spent(today: LocalDate?) = november.before(december, Months(), today).sumOf { it.addsTo(food, categories) } / 100
        assertEquals("up to the 20th", 100L, spent(today))
        assertEquals("a past month against all of the one before", 300L, spent(null))
        assertEquals("the 31st has no day in November", 300L, spent(LocalDate.of(2026, 12, 31)))
    }

    @Test fun `R19 a category's page adds up to its row on Home`() {
        val home = lines.totals(december, Months(), categories)
        for (id in listOf(food, family, fees, other, null)) assertEquals("$id", home.byCategory[id]?.minor ?: 0, lines.counted(december, Months()).sumOf { it.addsTo(id, categories) })
        assertEquals("every fee is under Fees (R17)", 4700L, home.byCategory[fees]?.minor)
        assertEquals("a deleted category counts as Other (R66)", 30_000L, home.byCategory[other]?.minor)
        val where = lines.counted(december, Months()).ranked({ it.who }) { it.addsTo(food, categories) }
        assertEquals(listOf("Foodpanda 92000 2", "Star Kabab 90000 1"), where.map { "${it.name} ${it.money.minor} ${it.count}" })
    }

    @Test fun `flow A1 step 10 counts down the 5 biggest over every cycle`() {
        val five = lines.biggest()
        assertEquals(listOf("Shwapno", "Ammu", "Foodpanda", "Star Kabab", "Gift shop"), five.map { it.name })
        assertEquals("Shwapno's December one isn't tagged yet", listOf("Shwapno"), five.filter { it.newest != null }.map { it.name })
        assertEquals(Money(764_000), five[0].money)
    }

    @Test fun `R29 the month's answer goes by what you earned, not by your balances`() {
        val bills = CategoryRow(7, "bills", colour = "bills")
        fun pay(on: String) = line(on, 45_000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)
        val desco = line("2026-12-13", 3000, "DESCO", 7)
        val rich = Balance(Money(9_000_000), Instant.EPOCH, Money(9_000_000), Instant.EPOCH)
        val base = EntriesData(lines + desco + pay("2026-11-24"), listOf(AccountRow(1, "bank", "dbbl", currency = Money.BDT)), rows + bills, emptyList(), Checks(emptyList(), emptyList(), 0, balances = mapOf(1L to rich)), MonthWay.CALENDAR)
        fun EntriesData.left() = monthAnswer(today)!!.free.minor / 100

        val a = base.monthAnswer(today)!!
        assertEquals("December's salary isn't here yet, so November's again; Tk 13,127 is spent", 45_000L - 13_127, base.left())
        assertEquals(4_500_000L to 0L, base.monthMoney(december, today).let { it.expected to it.earned })
        assertEquals("Tk 4,117 in 20 days: family is no daily pace", 411_700L / 20, a.pace.minor)
        assertEquals("to the month's end", LocalDate.of(2027, 1, 1) to 12L, a.until to a.days)
        assertEquals("came, so nothing is expected", 0L, base.copy(lines = base.lines + pay("2026-12-19")).monthMoney(december, today).expected)
        assertEquals("next month's is no reason to expect this one", 0L, EntriesData(listOf(pay("2026-12-20")), base.accounts, base.categories, emptyList(), base.checks, MonthWay.SALARY_NEXT).monthMoney(december, today).expected)

        val tight = base.copy(plan = MonthPlan(save = false, 15_000_00))
        assertNull("on track", base.overBy(today, null))
        assertEquals("Tk 1,873 left, 12 days at Tk 205.85", Money(600_00), tight.overBy(today, YearMonth.of(2026, 11)))
        assertNull("said once a month", tight.overBy(today, december))

        val plan = base.copy(plan = MonthPlan(save = true, 8_000_00))
        assertEquals(23_873L, plan.left())
        val rent = Bill(1, "Rent", Money(100_000), false, LocalDate.of(2026, 12, 10), answers = mapOf(LocalDate.of(2026, 11, 10) to BillAnswer(BillStatus.PAID, Money(1), desco.id)))
        assertEquals("a late one and one by the 31st, not next month's", 21_873L, plan.copy(bills = listOf(rent, rent.copy(id = 2, firstDue = LocalDate.of(2026, 12, 31)), rent.copy(id = 3, firstDue = LocalDate.of(2027, 1, 1)))).left())
        val dps = rent.copy(id = 4, amount = Money(300_000), firstDue = LocalDate.of(2026, 12, 28), saving = true)
        assertEquals("a deposit is part of the 8,000", 23_873L, plan.copy(bills = listOf(dps)).left())
        assertEquals("with no plan it's kept on its own", 28_873L, base.copy(bills = listOf(dps)).left())

        fun loan(on: String, taka: Long, side: LoanSide, back: Boolean) = line(on, taka, "Rafi", kind = if ((side == LoanSide.LENT) == back) EntryKind.RECEIVED else EntryKind.SEND_MONEY, countAs = CountAs.LOAN).copy(loanId = 1, loanSide = side)
        fun with(vararg on: EntryLine) = plan.copy(lines = plan.lines + on).left()
        assertEquals("lent is owed to you, not gone", 23_873L, with(loan("2026-12-05", 5000, LoanSide.LENT, back = false)))
        assertEquals(23_873L, with(loan("2026-12-05", 5000, LoanSide.LENT, back = false), loan("2026-12-09", 2000, LoanSide.LENT, back = true)))
        assertEquals("borrowed money is no income", 23_873L, with(loan("2026-12-05", 5000, LoanSide.BORROWED, back = false)))
        assertEquals("borrowed and paid back in one month", 23_873L, with(loan("2026-12-05", 5000, LoanSide.BORROWED, back = false), loan("2026-12-09", 5000, LoanSide.BORROWED, back = true)))
        assertEquals("sent and not sorted", 21_873L, with(line("2026-12-11", 2000, "Karim", kind = EntryKind.SEND_MONEY)))

        val none = base.copy(lines = lines)
        assertNull("nothing earned and no limit", none.monthAnswer(today))
        assertEquals("a limit on its own", 15_000L - 10_127, none.copy(plan = MonthPlan(save = false, 15_000_00)).left())
        assertEquals("one big shop on the 1st isn't a pace", Money((50_000L + 700_000L) / 2), lines.pace(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), setOf(7L)))
    }

    @Test fun `R29 pocket money is what the plan's parts leave`() {
        val pay = line("2026-12-01", 45_000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)
        val home = line("2026-12-05", 10_000, "Ammu", family, EntryKind.SEND_MONEY).copy(known = true)
        val lunch = line("2026-12-10", 3_600, "Star Kabab", food)
        val base = EntriesData(listOf(lunch, pay), listOf(AccountRow(1, "bank", "dbbl", currency = Money.BDT)), rows, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR, plan = MonthPlan(save = false, 20_000_00, mapOf(family to 10_000_00L)))
        fun left(vararg more: EntryLine, of: EntriesData = base) = of.copy(lines = more.toList() + of.lines).monthAnswer(today)!!.free.minor / 100
        assertEquals("family's 10,000 is kept", 6_400L, left())
        assertEquals("and sending it changes nothing", 6_400L, left(home))
        assertEquals("nor before you say it was family's", 6_400L, left(home.copy(categoryId = null, known = false)))
        assertEquals("more than planned comes out of your pocket", 4_400L, left(home, line("2026-12-06", 2_000, "Ammu", family)))
        assertEquals("a cash out isn't spending", 6_400L, left(home, line("2026-12-11", 5_000, "Agent", kind = EntryKind.CASH_OUT)))
        assertEquals("family's is no daily pace", 3_600_00L / 20, base.copy(lines = listOf(home, lunch, pay)).monthAnswer(today)!!.pace.minor)
        assertEquals("what isn't in the plan is saved", 25_000_00L, base.monthMoney(december, today).aside(base.plan))
        assertEquals("a deleted category keeps nothing", 16_400L, left(of = base.copy(plan = MonthPlan(false, 20_000_00, mapOf(gone to 10_000_00L)))))
    }

    @Test fun `R72 the month's estimate adds up to what your pace leaves`() {
        val pay = line("2026-12-01", 45_000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)
        val home = line("2026-12-05", 4_000, "Ammu", family, EntryKind.SEND_MONEY).copy(known = true)
        val lunch = line("2026-12-10", 3_600, "Star Kabab", food)
        val data = EntriesData(listOf(lunch, home, pay), listOf(AccountRow(1, "bank", "dbbl", currency = Money.BDT)), rows, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR, plan = MonthPlan(save = false, 20_000_00, mapOf(family to 10_000_00L)))
        val e = data.estimate(today)!!
        // 12 days at Tk 180 on top of the Tk 3,600, and family's 10,000 whole
        assertEquals(listOf(family to 10_000_00L), e.parts)
        assertEquals(listOf(3_600_00L, 2_150_00L, 25_000_00L), listOf(e.pocket, e.ahead, e.aside))
        assertEquals(29_250_00L, e.left)
        assertEquals(31_400_00L, e.most)
        assertEquals("it's the plan's share and what Home says is left", e.aside + data.monthAnswer(today)!!.left.about().minor, e.left)
        val limit = data.copy(lines = listOf(lunch), plan = MonthPlan(save = false, 10_000_00)).estimate(today)!!
        assertEquals("with no income, what you'd spend", 5_750_00L, limit.out)
        assertNull(data.copy(lines = listOf(lunch), plan = null).estimate(today))
        assertEquals(listOf(YearMonth.of(2026, 11)), data.copy(lines = data.lines + line("2026-11-03", 100, "Pathao")).over(today))
    }

    @Test fun `R29 nothing is kept twice, and one big buy is no habit`() {
        val pay = line("2026-12-01", 45_000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)
        val meals = listOf(300L, 200, 400, 300, 300).mapIndexed { i, taka -> line("2026-12-1$i", taka, "Star Kabab", food) }
        val base = EntriesData(meals + pay, listOf(AccountRow(1, "bank", "dbbl", currency = Money.BDT)), rows, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR, plan = MonthPlan(false, 20_000_00, mapOf(other to 2_000_00L)))
        fun EntriesData.left() = monthAnswer(today)!!.free.minor / 100
        assertEquals("1,500 on food and 2,000 kept", 16_500L, base.left())
        val ride = DailyCost(1, "Bus", Money(100_00), other, DayOfWeek.entries.toSet(), asks = false, startsOn = today)
        assertEquals("12 days of Tk 100 come out of those 2,000", 16_500L, base.copy(daily = Daily(listOf(ride))).left())
        val tv = line("2026-12-15", 15_000, "Star Tech", gone)
        assertEquals("a day counts for 3 usual ones at most", (1_500_00L + 900_00) / 20, base.copy(lines = base.lines + tv).monthAnswer(today)!!.pace.minor)

        val dps = Bill(4, "DPS", Money(3_000_00), false, LocalDate.of(2026, 12, 5), saving = true)
        val free = base.copy(plan = null, bills = listOf(dps))
        val paid = line("2026-12-05", 3_000, "City Bank", saved).copy(saved = true)
        assertEquals(listOf(40_500L, 40_500L), listOf(free, free.copy(lines = free.lines + paid)).map { it.left() })
        val known = dps.copy(id = 5, answers = mapOf(LocalDate.of(2026, 12, 5) to BillAnswer(BillStatus.PAID, Money(3_000_00), paid.id)))
        assertEquals("one that paid another bill leaves this one due", 37_500L, free.copy(lines = free.lines + paid, bills = listOf(dps, known)).left())
    }

    @Test fun `a smaller salary and cash you didn't write down are asked about once`() {
        fun pay(on: String, taka: Long) = line(on, taka, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)
        fun data(vararg on: EntryLine, cash: Long = 5_000, counted: Long = 0) = EntriesData(on.sortedByDescending { it.occurredAt }, emptyList(), rows, emptyList(), Checks(emptyList(), emptyList(), 0, cashMinor = cash * 100, countedAt = counted), MonthWay.CALENDAR, plan = MonthPlan(false, 20_000_00))
        val less = data(pay("2026-12-01", 30_000), pay("2026-11-01", 45_000))
        assertEquals(Money(30_000_00) to Money(45_000_00), less.lessPay(today))
        assertNull("no plan to change", less.copy(plan = null).lessPay(today))
        assertNull("said OK", less.copy(noted = setOf(payNote(december))).lessPay(today))
        assertNull("about the same", data(pay("2026-12-01", 44_000), pay("2026-11-01", 45_000)).lessPay(today))
        assertNull("not here yet", data(pay("2026-11-01", 45_000)).lessPay(today))

        val atm = line("2026-12-16", 5_000, "ATM", kind = EntryKind.ATM_WITHDRAWAL)
        assertEquals(atm, data(atm).cashOut(today))
        assertNull("two days ago", data(line("2026-12-18", 5_000, "ATM", kind = EntryKind.ATM_WITHDRAWAL)).cashOut(today))
        assertNull("you write it down", data(atm, line("2026-12-17", 60, "Rickshaw", food, EntryKind.CASH_SPEND)).cashOut(today))
        assertNull("counted since", data(atm, counted = atm.occurredAt + 1).cashOut(today))
        assertNull("said not now", data(atm).copy(noted = setOf(cashNote(atm.id))).cashOut(today))
    }

    @Test fun `your own DPS category is part of the one Savings`() {
        val dps = CategoryRow(40, name = "DPS", colour = "other")
        val rows = rows + dps + CategoryRow(41, name = "ডিপিএস", colour = "other", deletedAt = 1) + CategoryRow(42, name = "Tea", colour = "other")
        val pay = line("2026-12-01", 45_000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)
        val paid = line("2026-12-05", 5_000, "City Bank", dps.id)
        val lines = listOf(line("2026-12-10", 600, "Star Kabab", food), line("2026-12-09", 100, "Mama", 42), paid, pay).saving(rows)
        assertEquals("only what went into it", listOf(paid.id), lines.filter { it.saved }.map { it.id })
        val data = EntriesData(lines, listOf(AccountRow(1, "bank", "dbbl", currency = Money.BDT)), rows, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR, plan = MonthPlan(save = false, 20_000_00))
        val money = data.monthMoney(december, today)
        assertEquals("not spent, but saved", 700_00L to 5_000_00L, money.spent to money.saved)
        assertEquals("so what's left stays", 19_300_00L, data.monthAnswer(today)!!.free.minor)
        assertEquals("inside the 25,000 the plan saves", 25_000_00L, money.aside(data.plan))
        assertEquals(listOf(dps.id to Money(5_000_00)), data.deposits(december))
        assertEquals("a deleted one counts as Other", setOf(saved, dps.id), rows.toCore().savings)
    }

    @Test fun `what you have lasts as long as your full months say`() {
        fun data(vararg on: EntryLine) = EntriesData(on.sortedByDescending { it.occurredAt }, emptyList(), rows, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR)
        val some = data(line("2026-09-28", 100, "Shwapno"), line("2026-10-05", 20_000, "Shwapno"), line("2026-11-05", 10_000, "Shwapno"), line("2026-12-05", 90_000, "Shwapno"))
        assertEquals("30,000 at 15,000 a month, not by September's few days nor by December", 60L, some.lasts(30_000_00, today))
        assertNull("nothing to last", some.lasts(0, today))
        assertNull("only a part of a month to go by", data(line("2026-11-28", 100, "Shwapno"), line("2026-12-05", 100, "Shwapno")).lasts(30_000_00, today))
        assertEquals("more spent than earned", -10_000_00L, some.leftIn(YearMonth.of(2026, 11), today))
    }

    @Test fun `splitting gives every taka a place`() {
        val guess = Split.of(null, 45_000_00, family to 10_000_00)
        assertEquals(listOf(9_000_00L, 26_000_00L, 10_000_00L), listOf(guess.savings, guess.pocket, guess.parts[family]))
        val split = guess.save(25_000_00)
        assertEquals(listOf(25_000_00L, 10_000_00L), listOf(split.savings, split.pocket))
        assertEquals("a bigger part comes out of pocket money", 8_000_00L to 25_000_00L, split.part(family, 12_000_00).let { it.pocket to it.savings })
        assertEquals("and then out of savings", 0L to 23_000_00L, split.part(family, 22_000_00).let { it.pocket to it.savings })
        assertEquals("less pocket money is more saved", 27_000_00L, split.copy(pocket = 8_000_00).savings)
        assertEquals(MonthPlan(false, 20_000_00, mapOf(family to 10_000_00L)), split.plan())
        assertEquals("it opens as it was", split, Split.of(split.plan(), 45_000_00, family to 1))
        assertEquals("an older plan to save 8,000", 37_000_00L, Split.of(MonthPlan(true, 8_000_00), 45_000_00, family to 1).pocket)
        assertEquals("no salary yet", 0L, Split.of(null, 0, family to 0).pocket)
    }

    @Test fun `money that came could be your salary until you say what it is`() {
        val came = line("2026-12-10", 60_000, "Office", kind = EntryKind.RECEIVED)
        assertEquals(true, came.maybeSalary)
        assertEquals("your salary, always", true, came.copy(known = true, isSalary = true).maybeSalary)
        assertEquals("other income", false, came.copy(known = true).maybeSalary)
        assertEquals("a loan", false, came.copy(countAs = CountAs.LOAN).maybeSalary)
        assertEquals("what you sent", false, line("2026-12-10", 500, "Ammu", kind = EntryKind.SEND_MONEY).maybeSalary)
    }
}
