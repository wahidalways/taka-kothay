package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.Checks
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.GoalPutRow
import io.github.wahidalways.takakothay.data.GoalRow
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchFiguresTest {
    private val december = YearMonth.of(2026, 12)
    private val food = 1L
    private val ride = 2L
    private val tea = 3L
    private val saved = 4L
    private val rows = listOf(
        CategoryRow(food, "food", colour = "food", limitMinor = 1_000_00), CategoryRow(ride, "transport", colour = "other"),
        CategoryRow(tea, "snacks", colour = "other"), CategoryRow(saved, "saved", colour = "other"), CategoryRow(5, "other", colour = "other"), CategoryRow(6, "family", colour = "other"), CategoryRow(7, "fees", colour = "other"),
    )
    private var next = 0L

    private fun at(on: String) = LocalDate.parse(on).atTime(13, 30).atZone(DHAKA).toInstant().toEpochMilli()
    private fun line(on: String, taka: Long, category: Long?, kind: EntryKind = EntryKind.PAYMENT) = EntryLine(
        ++next, Direction.OUT, kind, kind.defaultCountAs(), taka * 100, Money.BDT, 0, at(on), 1, null, null, "Shop", "SHOP", category, "", null,
    )
    private fun data(vararg on: EntryLine) = EntriesData(on.sortedByDescending { it.occurredAt }, emptyList(), rows, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR)
    private fun part(vararg on: EntryLine) = data(*on).limits(december).single().let { it.used / 100 to it.part }

    @Test fun `R35 a limit counts this month's spending in its category, and what's a closer look at it`() {
        assertEquals("80% to the taka", listOf(799L to 0, 800L to 80, 1_000L to 100), listOf(799L, 800L, 1_000L).map { part(line("2026-12-05", it, food)) })
        assertEquals("tea is food, November and a ride aren't in it", 900L to 80, part(line("2026-12-05", 700, food), line("2026-12-06", 200, tea), line("2026-12-06", 500, ride), line("2026-11-30", 500, food)))
        assertEquals("what your savings paid is no month's money", 100L to 0, part(line("2026-12-05", 5_000, food).copy(fromSaved = true), line("2026-12-06", 100, food)))
        assertEquals(true to 200_00L, data(line("2026-12-05", 1_200, food)).limits(december).single().let { it.over to it.used - it.minor })
    }

    private fun goal(taka: Long, by: String, vararg puts: Pair<String, Long>) = Goal(GoalRow(1, "Phone", taka * 100, by, 0), puts.mapIndexed { i, (on, minor) -> GoalPutRow(i + 1L, 1, minor * 100, at(on)) })

    @Test fun `R36 what to keep a month to have it in time`() {
        val today = LocalDate.of(2026, 12, 20)
        assertEquals("this month's is in, so January to June", Pace(3_000_00, YearMonth.of(2027, 1), 6), goal(30_000, "2027-06", "2026-12-05" to 12_000).pace(today))
        assertEquals("nothing in yet, so December too", Pace(3_000_00, december, 6), goal(18_000, "2027-05").pace(today))
        assertEquals("the last month is this one", Pace(500_00, december, 1), goal(1_000, "2026-12", "2026-12-05" to 500).pace(today))
        assertEquals("never more than what's left", 5_00L, goal(1_005, "2026-12", "2026-12-05" to 1_000).pace(today)?.each)
        assertNull("it's all there", goal(1_000, "2027-06", "2026-12-05" to 1_000).pace(today))
        assertNull("its time is over", goal(1_000, "2026-11").pace(today))
        assertEquals("what you took out comes off, never below nothing", 300_00L to 0L, goal(1_000, "2027-06", "2026-12-05" to 500, "2026-12-06" to -200).has to goal(1_000, "2027-06", "2026-12-06" to -200).has)
    }

    @Test fun `R36 only money you save goes to a goal, and a DPS is locked away`() {
        val d = data().copy(goals = listOf(goal(1_000, "2027-06"), goal(100, "2027-06", "2026-12-05" to 100)))
        assertEquals("the one that's full isn't asked about", 1, d.goalsFor(saved, "City Bank").size)
        assertEquals(listOf(0, 0), listOf(d.goalsFor(food, "Shop").size, d.goalsFor(saved, "DPS").size))
    }

    @Test fun `R36 a goal takes nothing off your savings, only what's free of them`() {
        val before = data(line("2026-12-06", 5_000, saved)).copy(goals = listOf(goal(30_000, "2027-06", "2026-12-05" to 12_000)))
        assertNull("not known", before.freeSavings)
        val d = before.copy(savedMoney = 40_000_00L to at("2026-12-01"), own = true)
        assertEquals("what you saved since counts, and the goal only marks its part", 45_000_00L to 33_000_00L, d.saved to d.freeSavings)
        assertEquals("the goals hold more than there is", -7_000_00L, d.copy(savedMoney = 0L to at("2026-12-01")).freeSavings)
    }

    @Test fun `R58 a week goes from Friday to Thursday, beside the one before`() {
        val friday = LocalDate.of(2026, 12, 18)
        assertEquals(listOf(friday, friday, friday.minusDays(7)), listOf(friday, friday.plusDays(6), friday.minusDays(1)).map(::weekOf))
        val d = data(
            line("2026-12-25", 999, food), line("2026-12-24", 300, food), line("2026-12-18", 100, ride), line("2026-12-20", 400, null, EntryKind.SEND_MONEY),
            line("2026-12-19", 5_000, food).copy(fromSaved = true), line("2026-12-17", 200, food), line("2026-12-11", 50, ride),
        )
        val w = d.week(friday, LocalDate.of(2026, 12, 26))
        assertEquals(listOf(100L, 0L, 400L, 0L, 0L, 0L, 300L), w.days.map { it / 100 })
        assertEquals("the days, its categories and what isn't sorted add up", w.minor, w.parts.sumOf { it.minor } + w.sent + w.loose)
        assertEquals(800_00L to 250_00L, w.minor to w.before)
        assertEquals(listOf(WeekPart(food, 300_00, 200_00), WeekPart(ride, 100_00, 50_00)), w.parts)
        val open = d.week(friday, LocalDate.of(2026, 12, 19))
        assertEquals("one still running is beside the same days", LocalDate.of(2026, 12, 19) to 50_00L, open.end to open.before)
        assertNull("nothing that far back", d.week(friday.minusDays(7), LocalDate.of(2026, 12, 26)).before.takeIf { it == 0L })
        assertEquals(listOf(friday, friday.minusDays(7)), d.weeksOver(LocalDate.of(2026, 12, 26)))
    }
}
