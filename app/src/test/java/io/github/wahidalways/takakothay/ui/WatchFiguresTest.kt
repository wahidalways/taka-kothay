package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.core.share
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.Checks
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.GoalMonthRow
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

    /** Each put is of its own month, but one of "old" is from before the goal. */
    private fun goal(taka: Long, by: String, vararg puts: Pair<String, Long>, from: String? = null, said: GoalMonthRow? = null, id: Long = 1) = Goal(
        GoalRow(id, "Phone", taka * 100, by, 0, fromMonth = from), puts.mapIndexed { i, (on, minor) -> if (on == "old") GoalPutRow(i + 1L, id, minor * 100, at("2026-12-01")) else GoalPutRow(i + 1L, id, minor * 100, at(on), month = on.take(7)) },
        listOfNotNull(said).associateBy { YearMonth.parse(it.month) },
    )
    private fun said(way: String, taka: Long? = null, id: Long = 1, freed: Long = 0) = GoalMonthRow(id, "2026-12", way, taka?.times(100), freed * 100)
    private fun Goal.pace(d: EntriesData = data(), month: YearMonth = december) = d.pace(this, month)

    @Test fun `R36 what to keep a month to have it in time`() {
        val january = YearMonth.of(2027, 1)
        assertEquals("nothing in yet, so December too", Pace(3_000_00, december, 6, 3_000_00, 3_000_00), goal(18_000, "2027-05").pace())
        assertEquals("this month's is in, so January to June", Pace(3_000_00, january, 6, 3_000_00), goal(21_000, "2027-06", "2026-12-05" to 3_000).pace())
        assertEquals("a little of it doesn't settle the month", 3_000_00L to 2_900_00L, goal(21_000, "2027-06", "2026-12-05" to 100).pace()?.let { it.each to it.still })
        assertEquals("what was there before isn't this month's", Pace(3_000_00, december, 7, 3_000_00, 3_000_00), goal(33_000, "2027-06", "old" to 12_000).pace())
        assertEquals("the last month is this one", 500_00L to 1, goal(1_000, "2026-12", "2026-12-05" to 500).pace()?.let { it.still to it.months })
        assertNull("it's all there", goal(1_000, "2027-06", "2026-12-05" to 1_000).pace())
        assertNull("its time is over", goal(1_000, "2026-11").pace())
        assertEquals("what you took out comes off, never below nothing", 300_00L to 0L, goal(1_000, "2027-06", "2026-12-05" to 500, "2026-12-06" to -200).has to goal(1_000, "2027-06", "2026-12-06" to -200).has)
    }

    @Test fun `R36 a month's share is never far above what it takes`() {
        assertEquals(listOf(21_000_00L, 3_600_00L, 200_00L, 5_00L), listOf(share(126_000_00, 6), share(18_000_00, 5), share(1_000_00, 6), share(5_00, 1)))
    }

    @Test fun `R36 it starts when you say, and a month left out is shared by the rest`() {
        assertEquals("a bike in a year, from now or from January", listOf(12_000_00L, 13_000_00L), listOf(goal(156_000, "2027-12"), goal(156_000, "2027-12", from = "2027-01")).map { it.pace()?.each })
        assertEquals("not before it starts", 0L, goal(156_000, "2027-12", from = "2027-01").pace()?.still)
        assertEquals("Tk 18,000 by May: five months are left", Pace(3_600_00, YearMonth.of(2027, 1), 5, 3_000_00), goal(18_000, "2027-05", said = said(GoalMonthRow.SKIP)).pace())
        assertEquals("what you'd have kept, only for a month left out", listOf(3_000_00L, null), listOf(goal(18_000, "2027-05", said = said(GoalMonthRow.SKIP)), goal(18_000, "2027-05")).map { data().skipped(it, december) })
        assertEquals("answered with less, it isn't asked again", 0L, goal(18_000, "2027-05", "2026-12-05" to 500, said = said(GoalMonthRow.DONE)).pace()?.still)
        assertEquals("its own amount for this month", 1_000_00L, goal(18_000, "2027-05", said = said(GoalMonthRow.KEEP, 1_000)).pace()?.still)
        assertEquals("much of it now leaves less for each month after", 5_500_00L to 27_000_00L, goal(60_000, "2027-06", said = said(GoalMonthRow.KEEP, 27_000)).pace()?.let { it.each to it.still })
        assertEquals("all of it now leaves no month after", 1_000_00L, goal(1_000, "2026-12", said = said(GoalMonthRow.KEEP, 1_000)).pace()?.still)
    }

    @Test fun `R36 your own amount a month stays, and says the month`() {
        val january = YearMonth.of(2027, 1)
        assertEquals("37,900 at 5,430 is 7 months, though equal shares round up past it", YearMonth.of(2027, 7), doneBy(37_900_00, 5_430_00, january))
        assertEquals(5_430_00L, pace(37_900_00, YearMonth.of(2027, 7), january, own = 5_430_00)?.each)
        assertEquals("too little for the month takes the equal share", 6_400_00L, pace(37_900_00, YearMonth.of(2027, 6), january, own = 5_430_00)?.each)
        assertEquals("never more than what's left", 2_000_00L, pace(2_000_00, january, january, own = 5_430_00)?.each)
        assertNull("over three years", doneBy(37_900_00, 1_000_00, january))
        val phone = goal(37_900, "2027-06").let { it.copy(row = it.row.copy(ownMinor = 6_500_00)) }
        assertEquals("a month left out keeps it while there's time", listOf(6_500_00L, 7_600_00L), listOf(phone.pace()?.each, phone.copy(row = phone.row.copy(byMonth = "2027-05"), said = mapOf(december to said(GoalMonthRow.SKIP))).pace()?.each))
    }

    @Test fun `R36 it asks once a month, one card for them all, and once more at the end`() {
        val (phone, bike) = goal(18_000, "2027-05") to goal(156_000, "2027-12", id = 2)
        fun asks(day: Int, vararg on: Goal) = data().copy(goals = on.toList()).goalAsks(LocalDate.of(2026, 12, day)).map { a -> a.end to a.goals.map { (g, still) -> g.row.id to still / 100 } }
        assertEquals(listOf(false to listOf(1L to 3_000L, 2L to 12_000L)), asks(2, phone, bike))
        val unsure = goal(18_000, "2027-05", said = said(GoalMonthRow.UNSURE))
        assertEquals("only the bike, until the last 3 days", listOf(listOf(false to listOf(2L to 12_000L)), listOf(false to listOf(2L to 12_000L), true to listOf(1L to 3_000L))), listOf(asks(28, unsure, bike), asks(29, unsure, bike)))
        assertEquals("left out, kept, by hand only, or not begun", emptyList<Any>(), asks(29, goal(18_000, "2027-05", said = said(GoalMonthRow.SKIP)), goal(21_000, "2027-06", "2026-12-05" to 3_000), phone.copy(row = phone.row.copy(inPlan = false)), goal(1_000, "2027-06", from = "2027-01")))
    }

    @Test fun `R36 it waits for the salary, but not for a second one, nor past the last 3 days`() {
        fun pay(on: String, who: String) = line(on, 60_000, null, EntryKind.RECEIVED).copy(direction = Direction.IN, isSalary = true, who = who, receiverKey = who)
        fun asks(day: Int, vararg on: EntryLine) = data(*on).copy(goals = listOf(goal(18_000, "2027-05"))).goalAsks(LocalDate.of(2026, 12, day)).size
        val (office, coaching) = pay("2026-11-28", "Office") to pay("2026-11-27", "Coaching")
        assertEquals("not in yet, until the last 3 days", listOf(0, 1), listOf(asks(5, office), asks(29, office)))
        assertEquals("one of two is in", 1, asks(10, office, coaching, pay("2026-12-09", "Office")))
    }

    @Test fun `R51 what a month saves for no goal is the same before and after you keep a goal's share`() {
        val pay = line("2026-12-01", 40_000, null, EntryKind.RECEIVED).copy(direction = Direction.IN, countAs = CountAs.IN, isSalary = true, known = true, who = "Office", receiverKey = "Office")
        fun room(vararg on: Goal) = data(pay).copy(said = MonthPlan(false, 32_000_00), goals = on.toList()).goalRoom(LocalDate.of(2026, 12, 10))
        assertEquals("Tk 8,000 less the phone's 3,000", 5_000_00L, room(goal(18_000, "2027-05")))
        assertEquals("not taken off twice once it's kept", 5_000_00L, room(goal(18_000, "2027-05", "2026-12-05" to 3_000)))
        assertEquals("never below nothing", 0L, room(goal(156_000, "2027-12")))
        assertNull("no plan says nothing", data(pay).goalRoom(LocalDate.of(2026, 12, 10)))
    }

    @Test fun `R36 what a goal holds buys nothing else, and is never counted twice`() {
        val d = data(line("2026-12-06", 5_000, saved).copy(saved = true)).copy(goals = listOf(goal(21_000, "2027-06", "2026-12-07" to 3_000), goal(156_000, "2027-12", id = 2)))
        assertEquals("of Tk 5,000 written, Tk 3,000 is the phone's", 2_000_00L, d.looseSavings(december))
        assertEquals("so nothing was kept beside it, and only the bike's is still to come", 0L to 12_000_00L, d.keptUnwritten(december) to d.goalsHold(december))
        val bare = data().copy(goals = d.goals)
        assertEquals("with none written, what you kept counts itself", 3_000_00L to 15_000_00L, bare.keptUnwritten(december) to bare.goalsHold(december))
    }

    @Test fun `R36 what you leave out can go to your own spending, this month only`() {
        val d = data().copy(plan = MonthPlan(false, 18_000_00), goals = listOf(goal(18_000, "2027-05", said = said(GoalMonthRow.SKIP, freed = 3_000))))
        assertEquals(21_000_00L, d.freed(LocalDate.of(2026, 12, 29)).plan?.minor)
        assertEquals(18_000_00L, d.freed(LocalDate.of(2027, 1, 2)).plan?.minor)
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
