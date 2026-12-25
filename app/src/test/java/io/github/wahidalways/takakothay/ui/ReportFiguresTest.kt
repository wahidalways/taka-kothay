package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.Checks
import io.github.wahidalways.takakothay.data.EntryLine
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportFiguresTest {
    private val november = YearMonth.of(2026, 11)
    private val today = LocalDate.of(2026, 12, 2)
    private val food = 1L
    private val family = 2L
    private val fees = 3L
    private val bills = 4L
    private val ride = 5L
    private val rows = listOf("food", "family", "fees", "bills", "transport", "other", "saved").mapIndexed { i, key -> CategoryRow(i + 1L, key, colour = "other") }
    private val plan = MonthPlan(false, 21_000_00, mapOf(family to 8_000_00L))
    private var next = 0L

    private fun line(on: String, taka: Long, who: String?, category: Long? = null, kind: EntryKind = EntryKind.PAYMENT, fee: Long = 0) = EntryLine(
        ++next, if (kind == EntryKind.RECEIVED) Direction.IN else Direction.OUT, kind, kind.defaultCountAs(), taka * 100, Money.BDT, fee * 100,
        LocalDate.parse(on).atTime(13, 30).atZone(DHAKA).toInstant().toEpochMilli(), 1, null, null, who, who?.uppercase(), category, "", null,
    )

    private fun pay(on: String) = line(on, 40_000, "Office", kind = EntryKind.RECEIVED).copy(isSalary = true, known = true)

    private fun data(on: List<EntryLine>, plan: MonthPlan? = this.plan) =
        EntriesData(on.sortedByDescending { it.occurredAt }, listOf(AccountRow(1, "bank", "dbbl", currency = Money.BDT)), rows, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR, plan = plan)

    private val lines = listOf(
        pay("2026-10-01"), line("2026-10-03", 8_000, "Ammu", family), line("2026-10-04", 4_200, "DESCO", bills), line("2026-10-07", 3_200, "Foodpanda", food), line("2026-10-08", 3_000, "Pathao", ride),
        pay("2026-11-01"), line("2026-11-03", 8_000, "Ammu", family), line("2026-11-04", 4_200, "DESCO", bills),
        line("2026-11-06", 1_800, "Foodpanda", food), line("2026-11-13", 1_900, "Foodpanda", food), line("2026-11-17", 400, "Star Kabab", food, fee = 10),
        line("2026-11-08", 1_300, "Pathao", ride), line("2026-11-24", 1_300, "Pathao", ride), line("2026-11-28", 800, null, kind = EntryKind.CASH_NOT_ITEMISED),
    )

    @Test fun `R72 all that came in is kept, pocket money or a part, beside its plan`() {
        val went = data(lines).wentTo(november, today)
        assertEquals(listOf(8_000_00L to 8_000_00L), went.parts.map { it.used to it.planned })
        assertEquals("the bills, food, rides, the charge and the cash", 11_710_00L, went.pocket)
        assertEquals(20_290_00L, went.money.left)
        assertEquals("every taka has a place", went.money.income, went.money.left + went.pocket + went.parts.sumOf { it.used } + went.money.sent)
        assertEquals(listOf(13_000_00L, 0L, 19_000_00L), listOf(went.planned, went.over, went.toKeep))
        assertEquals(1_710_00L, data(lines, plan.copy(minor = 18_000_00)).wentTo(november, today).over)
        val none = data(lines, null).wentTo(november, today)
        assertEquals("family has its own line with no plan too", listOf(8_000_00L) to 11_710_00L, none.parts.map { it.used } to none.pocket)
        assertNull(none.planned)
        assertNull(none.toKeep)
        val limit = data(lines.filter { !it.isSalary }).wentTo(november, today)
        assertNull("a limit alone plans no savings", limit.toKeep)
    }

    @Test fun `R72 a month stands beside the plan it had`() {
        val old = plan.copy(minor = 25_000_00)
        val kept = data(lines).copy(plans = mapOf(november to old, november.plusMonths(1) to plan))
        assertEquals(old to true, kept.planOf(november))
        assertEquals("kept until it's changed", plan to true, kept.planOf(november.plusMonths(3)))
        assertEquals("before the first one kept", plan to false, kept.planOf(november.minusMonths(1)))
        assertEquals("taken away", null to true, kept.copy(plans = mapOf(november to null)).planOf(november))
        assertEquals(17_000_00L, kept.wentTo(november, today).planned)
    }

    @Test fun `R72 the days and the weekday that took the most`() {
        val data = data(lines)
        val each = data.daysOf(november, data.dayToDay(november))
        assertEquals("no bill, family or cash from a count", 30 to 6_710_00L, each.size to each.sum())
        assertEquals(BigDay(DayOfWeek.FRIDAY, 4, 3_700_00, 26, 3_010_00), each.bigDay(november.atDay(1)))
        assertNull("once is no habit", List(30) { if (it == 5) 900L else 0L }.bigDay(november.atDay(1)))
        assertNull("one big buy and a snack a week later", List(30) { if (it == 5) 4_983L else if (it == 12) 200L else 40L }.bigDay(november.atDay(1)))
        assertNull("every day the same", List(30) { 100L }.bigDay(november.atDay(1)))
        assertNull("nothing spent", List(30) { 0L }.bigDay(november.atDay(1)))
        assertNull(emptyList<Long>().bigDay(november.atDay(1)))
    }

    @Test fun `R72 what stood out beside a whole month before`() {
        assertEquals(listOf(Moved(food, 4_100_00, 3_200_00, DayOfWeek.FRIDAY)), data(lines).moved(november))
        assertEquals("a ride less, by a sixth", listOf(food, ride), data(lines.filter { it.categoryId != ride || it.day.dayOfMonth != 24 }).moved(november).map { it.category })
        assertEquals("the same Tk 400 is under a sixth of 3,000", 1, data(lines).moved(november).size)
        val part = data(lines.filter { it.day >= LocalDate.of(2026, 10, 7) })
        assertNull("October is only a part of a month", part.beside(november))
        assertEquals(emptyList<Moved>(), part.moved(november))
        assertEquals(1_900_00L, data(lines).biggestBuy(november)?.amountMinor)
        assertNull("nothing to pick from", data(lines.filter { it.categoryId != food }).biggestBuy(november))
    }

    @Test fun `R72 next month's plans keep the parts`() {
        val more = lines + pay("2026-12-01") + line("2026-09-05", 100, "Shwapno")
        val (usual, same) = data(more).nextPlans(today)
        assertEquals("10,400 and 11,710, to the nearest 500", Triple(11_000_00L, 19_000_00L, 2), Triple(usual.pocket, usual.plan.minor, usual.of))
        assertEquals(plan.parts, usual.plan.parts)
        assertEquals(Triple(13_000_00L, plan, 0), Triple(same.pocket, same.plan, same.of))
        assertEquals("already the same", listOf(0), data(more, plan.copy(minor = 19_000_00)).nextPlans(today).map { it.of })
        assertEquals("nothing to go by", listOf(0), data(listOf(pay("2026-12-01"))).nextPlans(today).map { it.of })
        assertEquals("no more than came in leaves", 2_000_00L, data(more.map { if (it.isSalary && it.day.monthValue == 12) it.copy(amountMinor = 10_000_00) else it }).nextPlans(today).first().pocket)
        assertEquals(emptyList<NextPlan>(), data(more, null).nextPlans(today))
    }

    @Test fun `R72 a month is just over for a week`() {
        assertEquals(november, data(lines).justOver(today))
        assertEquals(november, data(lines).justOver(LocalDate.of(2026, 12, 7)))
        assertNull(data(lines).justOver(LocalDate.of(2026, 12, 8)))
        assertNull("no entries in it", data(emptyList()).justOver(today))
    }
}
