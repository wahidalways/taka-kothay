package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.Balance
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.BillAnswer
import io.github.wahidalways.takakothay.core.BillStatus
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.Months
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.Checks
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.HomeFirst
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

    @Test fun `R19 a category's page adds up to its row on Home`() {
        val home = lines.totals(december, Months(), categories)
        for (id in listOf(food, family, fees, other, null)) assertEquals("$id", home.byCategory[id]?.minor ?: 0, lines.counted(december, Months()).sumOf { it.addsTo(id, categories) })
        assertEquals("every fee is under Fees (R17)", 4700L, home.byCategory[fees]?.minor)
        assertEquals("a deleted category counts as Other (R66)", 30_000L, home.byCategory[other]?.minor)
        val where = lines.counted(december, Months()).ranked({ it.who }) { it.addsTo(food, categories) }
        assertEquals(listOf("Foodpanda 92000 2", "Star Kabab 90000 1"), where.map { "${it.name} ${it.money.minor} ${it.count}" })
    }

    @Test fun `who got the most leaves out cash counts, cash outs and fees`() {
        assertEquals(
            listOf("Ammu 600000 2", "Foodpanda 92000 1", "Star Kabab 90000 1", "Shwapno 64000 null", "Gift shop 30000 5"),
            lines.counted(december, Months()).receivers().map { "${it.name} ${it.money.minor} ${it.categoryId}" },
        )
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
        assertEquals("Tk 10,127 in 20 days", 1_012_700L / 20, a.pace.minor)
        assertEquals("to the month's end", LocalDate.of(2027, 1, 1) to 12L, a.until to a.days)
        assertEquals("came, so nothing is expected", 0L, base.copy(lines = base.lines + pay("2026-12-19")).monthMoney(december, today).expected)
        assertEquals("next month's is no reason to expect this one", 0L, EntriesData(listOf(pay("2026-12-20")), base.accounts, base.categories, emptyList(), base.checks, MonthWay.SALARY_NEXT).monthMoney(december, today).expected)

        val tight = base.copy(plan = MonthPlan(save = false, 15_000_00))
        assertNull("on track", base.overBy(today, null))
        assertEquals("Tk 1,873 left, 12 days at Tk 506", Money(4_200_00), tight.overBy(today, YearMonth.of(2026, 11)))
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
        assertEquals(18_873L, with(loan("2026-12-05", 5000, LoanSide.LENT, back = false)))
        assertEquals(20_873L, with(loan("2026-12-05", 5000, LoanSide.LENT, back = false), loan("2026-12-09", 2000, LoanSide.LENT, back = true)))
        assertEquals("borrowed money is no income", 23_873L, with(loan("2026-12-05", 5000, LoanSide.BORROWED, back = false)))
        assertEquals("borrowed and paid back in one month", 23_873L, with(loan("2026-12-05", 5000, LoanSide.BORROWED, back = false), loan("2026-12-09", 5000, LoanSide.BORROWED, back = true)))
        assertEquals("sent and not sorted", 21_873L, with(line("2026-12-11", 2000, "Karim", kind = EntryKind.SEND_MONEY)))

        val none = base.copy(lines = lines)
        assertNull("nothing earned and no limit", none.monthAnswer(today))
        assertEquals("a limit on its own", 15_000L - 10_127, none.copy(plan = MonthPlan(save = false, 15_000_00)).left())
        assertEquals("one big shop on the 1st isn't a pace", Money((50_000L + 700_000L) / 2), lines.pace(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), 7))
    }

    @Test fun `whole percents`() {
        assertEquals(25L, Money(982_000).percentOf(Money(3_996_000)))
        assertEquals(1L, Money(1).percentOf(Money(3_996_000)))
        assertEquals(100L, Money(5).percentOf(Money(5)))
        assertEquals(0L, Money(0).percentOf(Money(0)))
    }

    @Test fun `Home picks until you choose, and what's left needs something to count from`() {
        assertEquals(HomeFirst.LEFT, homeFirst(null, canLast = true))
        assertEquals(HomeFirst.SPENT, homeFirst(null, canLast = false))
        assertEquals(HomeFirst.SPENT, homeFirst(HomeFirst.LEFT, canLast = false))
        assertEquals(HomeFirst.SPENT, homeFirst(HomeFirst.SPENT, canLast = true))
        assertEquals(HomeFirst.TOTAL, homeFirst(HomeFirst.TOTAL, canLast = false))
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
