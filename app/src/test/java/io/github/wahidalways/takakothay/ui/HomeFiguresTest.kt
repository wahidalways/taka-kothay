package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.Balance
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.BillAnswer
import io.github.wahidalways.takakothay.core.BillStatus
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Daily
import io.github.wahidalways.takakothay.core.DailyCost
import io.github.wahidalways.takakothay.core.DailyPart
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Gap
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.Months
import io.github.wahidalways.takakothay.core.about
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.CashHeld
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.Checks
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.SmsRow
import io.github.wahidalways.takakothay.data.unpaid
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    @Test fun `Q3 a sum is worked out once, and afresh when anything changed`() {
        val data = EntriesData(lines, emptyList(), rows, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR)
        assertSame(data.monthMoney(december, today), data.monthMoney(december, today))
        assertEquals("another month is another sum", 7_000_00L, data.monthMoney(december.minusMonths(1), today).spent)
        val more = data.copy(lines = lines + line("2026-12-20", 100, "Tea stall", food))
        assertEquals(data.monthMoney(december, today).spent + 100_00, more.monthMoney(december, today).spent)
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

    @Test fun `flow A1 step 10 counts down the 5 biggest`() {
        val five = lines.biggest()
        assertEquals(listOf("Shwapno", "Ammu", "Foodpanda", "Star Kabab", "Gift shop"), five.map { it.name })
        assertEquals("Shwapno's December one isn't tagged yet", listOf("Shwapno"), five.filter { it.newest != null }.map { it.name })
        assertEquals(Money(764_000), five[0].money)
    }

    @Test fun `R14 asks for tags only from this month and the last one`() {
        val on = listOf(line("2026-12-02", 100, "Now"), line("2026-11-01", 200, "Last month"), line("2026-10-31", 9_000, "Long ago"))
        val data = EntriesData(on, listOf(AccountRow(1, "bank", "dbbl", currency = Money.BDT)), rows, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR)
        assertEquals(listOf("Last month", "Now"), data.toTag(today).map { it.name })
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
        fun wrote(taka: Long, category: Long) = line("2026-12-17", taka, null, category, EntryKind.CASH_SPEND)
        assertEquals("a little written down and most still there", atm, data(atm, wrote(60, food), cash = 4_940).cashOut(today))
        assertNull("most of it written down", data(atm, wrote(3_000, food), cash = 2_000).cashOut(today))
        val planned = MonthPlan(false, 20_000_00, mapOf(family to 3_000_00L))
        assertEquals("family's share says nothing about the rest", atm, data(atm, wrote(3_000, family), cash = 2_000).copy(plan = planned).cashOut(today))
        assertNull("counted since", data(atm, counted = atm.occurredAt + 1).cashOut(today))
        assertNull("said not now", data(atm).copy(noted = setOf(cashNote(atm.id))).cashOut(today))
    }

    private fun figures(on: List<EntryLine>, plan: MonthPlan?) =
        EntriesData(on.sortedByDescending { it.occurredAt }, emptyList(), rows, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR, plan = plan)

    @Test fun `R29 a limit stays whole when little comes in and there's no salary`() {
        val limit = MonthPlan(save = false, 8_000_00)
        fun left(vararg l: EntryLine) = figures(l.toList(), limit).monthAnswer(today)?.free?.minor
        val gift = line("2026-12-05", 500, "Friend", kind = EntryKind.RECEIVED).copy(known = true)
        assertEquals("nothing in, a gift, and more than the limit", listOf(8_000_00L, 8_000_00L, 8_000_00L), listOf(left(), left(gift), left(gift.copy(amountMinor = 9_000_00))))
        assertEquals("a salary smaller than the limit is all there is", 6_000_00L, left(gift.copy(amountMinor = 6_000_00, isSalary = true)))
    }

    @Test fun `R31 a bill the plan keeps money for is kept once, and paying it changes nothing`() {
        val pay = line("2026-12-01", 45_000, "Office", kind = EntryKind.RECEIVED).copy(known = true, isSalary = true)
        val rent = line("2026-12-19", 8_000, "Landlord", other, EntryKind.BILL_PAY)
        val plan = MonthPlan(save = false, 18_000_00, mapOf(food to 8_000_00L))
        val due = LocalDate.of(2026, 12, 18)
        val bill = Bill(7, "Rent", Money(8_000_00), false, due)
        val said = bill.copy(categoryId = food)
        fun left(bills: List<Bill>, vararg l: EntryLine) = figures(listOf(pay) + l, plan).copy(bills = bills).monthAnswer(today)!!.free.minor
        assertEquals("not said, said, paid", listOf(2_000_00L, 10_000_00L, 10_000_00L), listOf(
            left(listOf(bill)), left(listOf(said)), left(listOf(said.copy(answers = mapOf(due to BillAnswer(BillStatus.PAID, bill.amount, rent.id)))), rent),
        ))
        assertEquals("asked until you say", listOf(7L, null, null), listOf(bill, said, bill.copy(categoryId = Bill.POCKET)).map { figures(listOf(pay), plan).copy(bills = listOf(it)).billToPlace(today)?.id })
    }

    @Test fun `R29 says when the plan's money isn't in your accounts`() {
        val pay = line("2026-12-01", 45_000, "Office", kind = EntryKind.RECEIVED).copy(known = true, isSalary = true)
        val d = figures(listOf(pay), MonthPlan(save = false, 20_000_00))
        fun held(vararg taka: Long?, debts: List<Debt> = emptyList()) = d.copy(debts = debts, checks = d.checks.copy(balances = taka.mapIndexedNotNull { i, t -> t?.let { i + 1L to Balance(Money(it * 100), Instant.EPOCH, Money(it * 100), Instant.EPOCH) } }.toMap()), accounts = taka.indices.map { AccountRow(it + 1L, "bank", "dbbl", currency = Money.BDT) }).shortNow(today)
        assertEquals("enough, nearly, far less, one not known, no account", listOf(false, false, true, false, false), listOf(held(20_000), held(18_500), held(3_000), held(3_000, null), held()))
        fun rafis(side: LoanSide) = listOf(Debt(1, "Rafi", side, 6_000_00, Money(6_000_00), emptyList(), held = true))
        assertEquals("R77 Rafi's 6,000 isn't yours to spend, and what he owes you isn't there", listOf(true, false), listOf(held(20_000, debts = rafis(LoanSide.HELD)), held(20_000, debts = rafis(LoanSide.LENT))))
    }

    @Test fun `one buy written twice and a second salary are asked about`() {
        val hand = line("2026-12-18", 900, null, food, EntryKind.CASH_SPEND)
        val told = line("2026-12-19", 900, "Shwapno")
        fun pair(vararg l: EntryLine) = figures(l.toList(), null).twice(today)?.let { it.first.id to it.second.id }
        assertEquals(hand.id to told.id, pair(hand, told))
        assertNull("three days apart", pair(hand.copy(occurredAt = hand.occurredAt - 2 * 86_400_000L), told))
        assertNull("you said they're two", figures(listOf(hand, told), null).copy(noted = setOf(twiceNote(hand, told))).twice(today))
        assertNull("another amount", pair(hand, told.copy(amountMinor = 800_00)))

        val pay = line("2026-12-01", 45_000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true)
        val again = line("2026-12-02", 45_000, "Bank", kind = EntryKind.RECEIVED)
        assertEquals("the same one, a small extra, itself", listOf(true, false, false), listOf(again, again.copy(amountMinor = 9_000_00), pay).map { figures(listOf(pay, again), null).salaryAgain(it) })
        val late = line("2026-12-19", 45_000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true)
        assertEquals("two days on, which is another month's, and a month on", listOf(true, false), listOf("2026-12-21", "2027-01-19").map { figures(listOf(late), null).salaryAgain(line(it, 45_000, "Office", kind = EntryKind.RECEIVED)) })
    }

    @Test fun `each unsorted money sent this month is a look of its own, and none once it's sorted`() {
        val (one, two) = line("2026-12-18", 6_000, "01700000000", kind = EntryKind.SEND_MONEY) to line("2026-12-19", 500, "01800000000", kind = EntryKind.SEND_MONEY)
        val before = line("2026-11-18", 700, "01700000000", kind = EntryKind.SEND_MONEY)
        fun keys(vararg l: EntryLine) = figures(l.toList(), null).looks(today).map { it.key }
        assertEquals("the newest first, and not last month's", listOf("sent ${two.id}", "sent ${one.id}"), keys(one, two, before))
        assertEquals("one lent, one family's, one hidden", emptyList<String>(), keys(one.copy(countAs = CountAs.LOAN), two.copy(categoryId = family), two.copy(hiddenAt = 1)))
        val came = line("2026-12-19", 900, "01900000000", kind = EntryKind.RECEIVED)
        assertEquals("what came in is asked about after what went out", listOf("sent ${one.id}", "sent ${came.id}"), keys(one, came))
        assertEquals("and not once you said", listOf("sent ${one.id}"), keys(one, came.copy(known = true)))
    }

    @Test fun `only this month's things are asked about, and an older month's once you open it`() {
        fun at(day: String) = LocalDate.parse(day).atTime(13, 30).atZone(DHAKA).toInstant().toEpochMilli()
        fun sms(id: Long, day: String) = SmsRow(id, "$id", "bKash", "bkash", at(day), at(day), body = "", status = "unread", statusAt = 0, readByVersion = "")
        fun gap(id: Long, day: String) = Gap(1, id, Money(500_00), Instant.ofEpochMilli(at(day)), Instant.ofEpochMilli(at(day)))
        val old = line("2026-11-18", 700, "01700000000", kind = EntryKind.SEND_MONEY)
        val data = figures(listOf(old), null).copy(unread = listOf(sms(1, "2026-12-02"), sms(2, "2026-11-30")), checks = Checks(emptyList(), listOf(gap(3, "2026-12-01"), gap(4, "2026-11-30")), 0))
        assertEquals(listOf("sms 1", "gap 3"), data.looks(today).map { it.key })
        assertEquals(listOf("sent ${old.id}", "sms 2", "gap 4"), data.looks(today, true, YearMonth.of(2026, 11)).map { it.key })
    }

    @Test fun `R22 cash you took out offers what the plan still keeps, once`() {
        val pay = line("2026-12-01", 45_000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)
        val atm = line("2026-12-05", 15_000, "ATM", kind = EntryKind.ATM_WITHDRAWAL)
        fun cash(on: String, taka: Long, category: Long?, kind: EntryKind = EntryKind.CASH_SPEND) = line(on, taka, null, category, kind).copy(accountId = 9)
        fun data(vararg on: EntryLine, unwritten: Long = 0, counted: Long = 0) = EntriesData(
            (on.toList() + atm + pay).sortedByDescending { it.occurredAt }, listOf(AccountRow(1, "bank", "dbbl", currency = Money.BDT), AccountRow(9, "cash", "", currency = Money.BDT)), rows, emptyList(),
            Checks(emptyList(), emptyList(), 0, cashMinor = 15_000_00, countedAt = counted, unwrittenMinor = unwritten * 100), MonthWay.CALENDAR, plan = MonthPlan(false, 20_000_00, mapOf(family to 10_000_00L)),
        )
        fun offers(d: EntriesData, of: EntryLine = atm) = d.givenFrom(of, today)?.offers?.map { it.second / 100 }
        assertEquals(listOf(10_000L), offers(data()))
        val gave = cash("2026-12-06", 6_000, family)
        assertEquals("the rest of it", listOf(4_000L), offers(data(gave)))
        assertEquals(listOf(gave), data(gave, cash("2026-12-06", 60, food)).givenFrom(atm, today)?.given)
        assertEquals("all given", emptyList<Long>(), offers(data(cash("2026-12-06", 10_000, family))))
        val small = line("2026-12-10", 4_000, "ATM", kind = EntryKind.ATM_WITHDRAWAL)
        assertEquals("no more than you took out, and only from the last one", listOf(4_000L) to emptyList<Long>(), data(small).let { offers(it, small) to offers(it) })
        val lost = data(cash("2026-12-12", 3_000, null, EntryKind.CASH_NOT_ITEMISED), unwritten = 3_000, counted = atm.occurredAt + 5)
        assertEquals("counted since: from what was missing, dated by then", listOf(family to 3_000_00L) to atm.occurredAt + 5, lost.givenFrom(atm, today)!!.let { it.offers to it.at })
        assertNull("no plan of last month's", data().givenFrom(atm.copy(occurredAt = pay.occurredAt - 86_400_000), today))
        assertNull("not cash", data().givenFrom(pay, today))

        fun left(vararg on: EntryLine) = data(*on).monthAnswer(today)!!.free.minor / 100
        assertEquals("family told apart from what else is gone", 7_000L, left(cash("2026-12-12", 3_000, null, EntryKind.CASH_NOT_ITEMISED), cash("2026-12-12", 10_000, family)))
        val held = CashHeld(2_000_00, atm.occurredAt + 5, 13_000_00)
        fun late(minor: Long, category: Long?, h: CashHeld = held) = data().mayBeLate(h, minor * 100, category, today)
        assertEquals("family's, more than you have, a snack, nothing missing", listOf(true, true, false, false), listOf(late(1_000, family), late(3_000, null), late(100, food), late(1_000, family, held.copy(unwritten = 0))))
        assertEquals("last month's count", false, late(3_000, null, held.copy(countedAt = pay.occurredAt - 86_400_000)))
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
        assertNull("one full month may be nothing like the rest", data(line("2026-10-28", 100, "Shwapno"), line("2026-11-05", 900, "Shwapno")).lasts(30_000_00, today))
        assertEquals("more spent than earned", -10_000_00L, some.leftIn(YearMonth.of(2026, 11), today))
    }

    @Test fun `savings lately are the average of the full months`() {
        val d = figures(listOf(
            line("2026-12-10", 47000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true), line("2026-11-20", 10000, "Shwapno"), line("2026-11-10", 40000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true),
            line("2026-10-20", 20000, "Shwapno"), line("2026-10-10", 40000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true), line("2026-09-15", 100, "Shwapno"),
        ), null)
        assertEquals(25_000_00L to 2, d.savedLately(today))
        assertNull("nothing to go by", figures(emptyList(), null).savedLately(today))
    }

    @Test fun `a step lands on the next 500`() {
        assertEquals(listOf(500_00L, 1_500_00L, 1_500_00L), listOf(0L, 1_000_00L, 1_200_00L).map { stepped(it, true) })
        assertEquals(listOf(0L, 0L, 500_00L, 1_000_00L), listOf(0L, 5_00L, 1_000_00L, 1_200_00L).map { stepped(it, false) })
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

    // ---------- What you have now, and the closer categories (owner, 26 Dec) ----------

    private val bills = 7L
    private val snacks = 8L
    private val rent = 9L
    private val more = rows + listOf(CategoryRow(bills, "bills", colour = "other"), CategoryRow(snacks, "snacks", colour = "other"), CategoryRow(rent, "rent", colour = "other"))
    private fun at(on: String) = LocalDate.parse(on).atTime(9, 0).atZone(DHAKA).toInstant().toEpochMilli()

    /** Types everything: Tk [spend] in the wallet and Tk 40,000 put by on the 1st, with a plan of Tk 10,000 a month. */
    private fun own(lines: List<EntryLine>, spend: Long = 50_000, plan: MonthPlan? = MonthPlan(false, 10_000_00), daily: Daily = Daily(), bill: List<Bill> = emptyList()) = EntriesData(
        lines, listOf(AccountRow(1, "cash", "", currency = Money.BDT)), more, emptyList(), Checks(emptyList(), emptyList(), 0, cashMinor = spend * 100, countedAt = 1), MonthWay.CALENDAR,
        bills = bill, plan = plan, daily = daily, own = true, savedMoney = 40_000_00L to at("2026-12-01"),
    )

    @Test fun `a salary you only said counts until one is written down, whatever you called it`() {
        val base = own(emptyList()).copy(saidPay = 45_000_00L to 1)
        fun expected(vararg on: EntryLine) = base.copy(lines = on.toList()).monthMoney(december, today).let { it.expected / 100 to it.income / 100 }
        val came = line("2026-12-02", 45_000, "Cash", kind = EntryKind.CASH_GOT)
        assertEquals("said, called income, called a salary, and less than said", listOf(45_000L to 45_000L, 0L to 45_000L, 0L to 45_000L, 0L to 40_000L), listOf(expected(), expected(came), expected(came.copy(isSalary = true)), expected(came.copy(isSalary = true, amountMinor = 40_000_00))))
        assertEquals("an earlier month knows only what came", 0L, base.monthMoney(YearMonth.of(2026, 11), today).expected)
    }

    @Test fun `cash put by at home is known apart, and is never what an own way's savings are`() {
        val sms = own(emptyList()).copy(own = false)
        assertEquals(listOf(null, 40_000_00L), listOf(sms.saved, sms.savedCash))
        assertNull(own(emptyList()).savedCash)
    }

    @Test fun `what your savings paid is in no plan, no pace and no day to day`() {
        val lunch = line("2026-12-19", 400, "Shop", food, EntryKind.CASH_SPEND)
        val laptop = line("2026-12-18", 12_000, "Laptop", other, EntryKind.CASH_SPEND).copy(fromSaved = true)
        val (without, with) = own(listOf(lunch)) to own(listOf(lunch, laptop))
        assertEquals(without.monthAnswer(today), with.monthAnswer(today))
        assertEquals(without.dayToDay(december), with.dayToDay(december))
        assertEquals("but the savings are less", listOf(40_000_00L, 28_000_00L), listOf(without.saved, with.saved))
        assertEquals("and it was spent", 12_400_00L, with.lines.totals(december, with.months, with.categories.toCore()).spent.minor)
    }

    @Test fun `saving moves money to your savings, but DPS, a deposit that's a bill and an older one don't`() {
        fun put(on: String, who: String) = line(on, 5_000, who, saved, EntryKind.CASH_SPEND).copy(saved = true)
        assertEquals(45_000_00L, own(listOf(put("2026-12-10", "Bank"))).saved)
        assertEquals("locked away", 40_000_00L, own(listOf(put("2026-12-10", "DPS"))).saved)
        assertEquals("already in what you said", 40_000_00L, own(listOf(put("2026-11-30", "Bank"))).saved)
        val paid = put("2026-12-10", "Bank")
        val deposit = Bill(1, "Deposit", Money(5_000_00), false, firstDue = LocalDate.of(2026, 12, 10), answers = mapOf(LocalDate.of(2026, 12, 10) to BillAnswer(BillStatus.PAID, Money(5_000_00), paid.id)), saving = true)
        assertEquals(40_000_00L, own(listOf(paid), bill = listOf(deposit)).saved)
        assertNull("in your accounts once SMS tell", own(emptyList()).copy(own = false).saved)
    }

    @Test fun `a buy asks which money only when the month can't and your savings can`() {
        val d = own(listOf(line("2026-12-19", 4_000, "Shop", food, EntryKind.CASH_SPEND)))
        fun asks(taka: Long, category: Long? = other, on: LocalDate = today, data: EntriesData = d) = data.savingsCould(taka * 100, category, on, today)
        assertEquals("6,000 is left this month", listOf(false, true, true, false), listOf(asks(6_000), asks(6_001), asks(40_000), asks(40_001)))
        assertEquals("saving isn't buying, and an old day isn't this month's", listOf(false, false), listOf(asks(9_000, saved), asks(9_000, on = LocalDate.of(2026, 11, 3))))
        assertEquals("less in the wallet than in the plan", true, asks(3_000, data = own(d.lines, spend = 2_000)))
        val part = own(emptyList(), plan = MonthPlan(false, 10_000_00, mapOf(food to 7_000_00L)))
        assertEquals("a part has its own and what's free", listOf(false, true, true), listOf(asks(10_000, snacks, data = part), asks(10_001, food, data = part), asks(3_001, data = part)))
    }

    @Test fun `a salary due before you began isn't late`() {
        fun late(since: LocalDate?, day: Int) = own(emptyList(), plan = MonthPlan(false, 10_000_00, since = since)).copy(saidPay = 45_000_00L to day).salaryLate(today)
        assertEquals(listOf(true, false, true), listOf(late(null, 1), late(LocalDate.of(2026, 12, 10), 1), late(LocalDate.of(2026, 12, 10), 12)))
    }

    @Test fun `the day a salary is due comes from what you said, or the ones before it`() {
        fun pay(on: String) = line(on, 45_000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)
        val base = own(emptyList())
        assertEquals("nothing to tell it by", null, base.salaryDue(today))
        assertEquals("said, on a month's last day at most", LocalDate.of(2026, 12, 31), base.copy(saidPay = 45_000_00L to 31).salaryDue(today))
        assertEquals(LocalDate.of(2026, 12, 10), own(listOf(pay("2026-11-10"))).salaryDue(today))
        assertEquals("over 45 days on, that job may be over", null, own(listOf(pay("2026-11-01"))).salaryDue(today))
        assertEquals("one job's came, the other's didn't", listOf(false, true), listOf(own(listOf(pay("2026-11-10"))), own(listOf(pay("2026-11-10"), pay("2026-12-10")))).map { it.salaryCame(today) })
        assertEquals("this month's came", null, own(listOf(pay("2026-11-10"), pay("2026-12-10"))).salaryDue(today))
    }

    @Test fun `the plan can say more than you have when you type it all, too`() {
        assertEquals(listOf(true, false), listOf(own(emptyList(), spend = 5_000), own(emptyList(), spend = 10_000)).map { it.shortNow(today) })
        assertEquals("nothing said yet", false, own(emptyList(), spend = 0).let { it.copy(checks = it.checks.copy(countedAt = 0)) }.shortNow(today))
    }

    @Test fun `a closer category comes out of the part it belongs to, until it has one`() {
        val on = listOf(line("2026-12-19", 300, "Tea", snacks, EntryKind.CASH_SPEND), line("2026-12-18", 700, "Shop", food, EntryKind.CASH_SPEND), line("2026-12-02", 9_000, "Rent", rent, EntryKind.CASH_SPEND))
        fun used(vararg parts: Pair<Long, Long>) = own(on, plan = MonthPlan(false, 30_000_00, mapOf(*parts))).let { d -> d.parts(december, today).map { it.used / 100 } to d.monthAnswer(today)!!.pace.minor }
        val (home, pace) = used(food to 3_000_00L, bills to 9_000_00L)
        assertEquals(listOf(1_000L, 9_000L), home)
        assertEquals("nothing of it is day to day", 0L, pace)
        assertEquals("with its own part, only there", listOf(700L, 300L), used(food to 3_000_00L, snacks to 500_00L).first)
        assertEquals("rent is a bill of its own kind, whatever the plan has", 0L, used(food to 3_000_00L).second)
        val paid = Bill(1, "House", Money(9_000_00), false, firstDue = LocalDate.of(2027, 1, 2), kindId = rent)
        assertEquals("a bill for rent is kept in Bills once", bills, own(on, plan = MonthPlan(false, 30_000_00, mapOf(bills to 9_000_00L))).partOf(paid))
    }

    @Test fun `a day in parts keeps each part's money once`() {
        val office = DailyCost(1, "Office", Money(200_00), null, DayOfWeek.entries.toSet(), true, today.plusDays(1), parts = listOf(DailyPart("Lunch", Money(150_00), food), DailyPart("Tea", Money(50_00), snacks)))
        val plan = MonthPlan(false, 10_000_00, mapOf(food to 5_000_00L))
        val d = own(emptyList(), plan = plan, daily = Daily(listOf(office)))
        // 21 to 31 December: 11 days
        assertEquals(5_000_00L - 11 * 200_00L, d.parts(december, today).single().kept)
        assertEquals("the plan as a whole is the same", own(emptyList(), plan = plan).monthAnswer(today)!!.free, d.monthAnswer(today)!!.free)
    }

    @Test fun `a part an SMS told isn't added in cash again, and each payment is for one`() {
        val lunch = DailyPart("Lunch", Money(120_00), food)
        val tea = DailyPart("Tea", Money(30_00), snacks)
        val bus = DailyPart("Bus", Money(80_00), other)
        val office = DailyCost(1, "Office", Money(350_00), null, setOf(DayOfWeek.SUNDAY), true, today, parts = listOf(lunch, tea, bus, lunch.copy(name = "Second lunch")))
        fun left(vararg told: EntryLine) = office.unpaid(today, told.toList(), more).map { it.name }
        assertEquals(listOf("Lunch", "Tea", "Bus", "Second lunch"), left())
        assertEquals("about as much, in the same category", listOf("Tea", "Bus", "Second lunch"), left(line("2026-12-20", 130, "KFC", food)))
        assertEquals("not a dinner, nor yesterday's", 4, left(line("2026-12-20", 900, "KFC", food), line("2026-12-19", 120, "KFC", food)).size)
        assertEquals("the exact sum when nobody said what it was", listOf("Lunch", "Tea", "Second lunch"), left(line("2026-12-20", 80, "01700")))
        fun wrote(taka: Long, who: String?, category: Long?) = left(line("2026-12-20", taka, who, category, EntryKind.CASH_SPEND))
        assertEquals("cash you wrote yourself, as much for the same", listOf("Tea", "Bus", "Second lunch"), wrote(120, "KFC", food))
        assertEquals("or by its name", listOf("Lunch", "Tea", "Second lunch"), wrote(100, "bus", null))
        assertEquals("not other food, nor a far trip", listOf(4, 4), listOf(wrote(110, "Cake", food), wrote(800, "Bus to Cumilla", other)).map { it.size })
        val made = line("2026-12-20", 120, "Lunch", food, EntryKind.CASH_SPEND)
        assertEquals("nor what another daily cost or a bill added", 4, office.unpaid(today, listOf(made), more, setOf(made.id)).size)
    }

    @Test fun `R31 an older month's bill isn't taken off this month, and a late one of this month is`() {
        val pay = line("2026-12-01", 45_000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)
        val rent = Bill(1, "Rent", Money(8_000_00), false, LocalDate.of(2026, 10, 5))
        val a = figures(listOf(pay), null).copy(bills = listOf(rent)).monthAnswer(today)!!
        assertEquals(37_000_00L to listOf(LocalDate.of(2026, 12, 5)), a.free.minor to a.dues.map { it.on })
        val dps = figures(listOf(pay), null).copy(bills = listOf(rent.copy(saving = true)))
        assertEquals("a deposit too", 8_000_00L, dps.monthMoney(december, today).saved)
    }

    @Test fun `R26 two jobs are both expected, each until it comes, and a bonus isn't`() {
        fun pay(on: String, taka: Long, who: String) = line(on, taka, who, kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)
        val (job, tutor) = pay("2026-11-10", 30_000, "Office") to pay("2026-11-15", 15_000, "Coaching")
        val plan = MonthPlan(false, 20_000_00)
        fun money(vararg l: EntryLine) = figures(l.toList(), plan).let { d -> d.monthMoney(december, today).let { listOf(it.earned, it.expected).map { m -> m / 100_00 } } to (d.lessPay(today) != null) }
        assertEquals(listOf(0L, 450L) to false, money(job, tutor))
        assertEquals("the first came, and it's no smaller salary", listOf(300L, 150L) to false, money(job, tutor, pay("2026-12-12", 30_000, "Office")))
        assertEquals("the other one first", listOf(150L, 300L) to false, money(job, tutor, pay("2026-12-12", 15_000, "Coaching")))
        assertEquals(listOf(450L, 0L) to false, money(job, tutor, pay("2026-12-12", 30_000, "Office"), pay("2026-12-15", 15_000, "Coaching")))
        assertEquals("the first job's last one is 48 days old, and it came", listOf(300L, 150L), money(pay("2026-11-02", 30_000, "Office"), tutor, pay("2026-12-02", 30_000, "Office")).first)
        val bonus = pay("2026-11-20", 20_000, "Office")
        assertEquals("the salary, not the bonus after it", listOf(0L, 300L), money(job, bonus).first)
        assertEquals("a raise or a cut is still the same job", listOf(200L, 0L) to true, money(job, pay("2026-12-12", 20_000, "Office")))
        val twice = arrayOf(pay("2026-10-10", 30_000, "Office"), pay("2026-10-20", 15_000, "Office"), job, pay("2026-11-19", 15_000, "Office"))
        assertEquals("one office that pays twice each month", listOf(0L, 450L), money(*twice).first)
    }

    @Test fun `a buy written by hand and by its daily cost, or a bill's cash and its SMS, are asked about`() {
        val hand = line("2026-12-20", 100, "Rickshaw", other, EntryKind.CASH_SPEND)
        val auto = line("2026-12-20", 100, "Rickshaw", other, EntryKind.CASH_SPEND)
        val cost = DailyCost(1, "Rickshaw", Money(100_00), other, DayOfWeek.entries.toSet(), false, today, answered = mapOf(today to listOf(auto.id)))
        fun EntriesData.pair() = twice(today)?.let { it.first.id to it.second.id }
        val d = figures(listOf(hand, auto), null).copy(daily = Daily(listOf(cost)))
        assertEquals(hand.id to auto.id, d.pair())
        assertNull("another day's", d.copy(lines = listOf(hand.copy(occurredAt = hand.occurredAt - 86_400_000L), auto)).pair())
        assertNull("something else for as much", d.copy(lines = listOf(hand.copy(who = "Tea", categoryId = food), auto)).pair())

        val cash = line("2026-12-18", 1_500, "DESCO", other, EntryKind.CASH_SPEND)
        val told = line("2026-12-20", 1_480, "Desco prepaid", kind = EntryKind.BILL_PAY)
        val bill = Bill(1, "DESCO", Money(1_500_00), true, LocalDate.of(2026, 12, 20), answers = mapOf(LocalDate.of(2026, 12, 20) to BillAnswer(BillStatus.PAID, Money(1_500_00), cash.id)))
        val b = figures(listOf(cash, told), null).copy(bills = listOf(bill))
        assertEquals(cash.id to told.id, b.pair())
        assertNull("someone else's", b.copy(lines = listOf(cash, told.copy(who = "Wasa"))).pair())
        assertNull("it paid another month", b.copy(bills = listOf(bill.copy(answers = bill.answers + (LocalDate.of(2026, 11, 20) to BillAnswer(BillStatus.PAID, Money(1_480_00), told.id))))).pair())
    }

    @Test fun `R63 spending in another currency asks for its taka, once`() {
        val netflix = line("2026-12-09", 25, "Netflix", currency = "USD")
        val d = figures(listOf(netflix), null)
        fun EntriesData.asked() = looks(today).filterIsInstance<Look.Abroad>().map { it.entry.id }
        assertEquals(listOf(netflix.id), d.asked())
        assertEquals(emptyList<Long>(), d.copy(noted = setOf(abroadNote(netflix.id))).asked())
        assertEquals("nor an older month's", emptyList<Long>(), d.copy(lines = listOf(netflix.copy(occurredAt = netflix.occurredAt - 30 * 86_400_000L))).asked())
        assertEquals(emptyList<Long>(), d.copy(lines = listOf(netflix.copy(amountMinor = 3_060_00, currency = Money.BDT, paidMinor = 25_00, paidCurrency = "USD"))).asked())
    }
}
