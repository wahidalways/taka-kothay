package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.Months
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.Checks
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.EventRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class EntryListTest {
    private val today = LocalDate.of(2026, 12, 20)
    private var next = 0L

    private fun line(on: String, taka: Long, who: String? = "Shwapno", kind: EntryKind = EntryKind.PAYMENT, fee: Long = 0, key: String? = who?.uppercase(), note: String = "", hidden: Boolean = false) =
        EntryLine(
            ++next, if (kind == EntryKind.RECEIVED) Direction.IN else Direction.OUT, kind, kind.defaultCountAs(), taka * 100, Money.BDT, fee * 100,
            LocalDate.parse(on).atTime(13, 30).atZone(DHAKA).toInstant().toEpochMilli(), 1, null, null, who, key, null, note, if (hidden) 1L else null,
        )

    @Test fun `R20 each cycle ends with how many are hidden and they're in no total`() {
        val lines = listOf(
            line("2026-12-20", 640), line("2026-12-20", 420, hidden = true), line("2026-12-18", 1150, hidden = true),
            line("2026-12-18", 2000, kind = EntryKind.CASH_OUT, fee = 37), line("2026-11-24", 164),
        )
        assertEquals(
            listOf("20 64000", "line", "18 3700", "line", "start 2026-12", "2 hidden", "24 16400", "line", "start 2026-11"),
            listRows(lines, Filter(), today, Months()).map {
                when (it) {
                    is ListRow.Day -> "${it.day.dayOfMonth} ${it.out.minor}"
                    is ListRow.Line -> "line"
                    is ListRow.CycleStart -> "start ${it.month}"
                    is ListRow.Hidden -> "${it.n} hidden"
                }
            },
        )
    }

    @Test fun `a cycle whose entries are all hidden still says so`() {
        val rows = listRows(listOf(line("2026-11-03", 10, hidden = true)), Filter(), today, Months())
        assertEquals(listOf(ListRow.CycleStart(YearMonth.of(2026, 11)), ListRow.Hidden(YearMonth.of(2026, 11), 1)), rows)
    }

    @Test fun `filters by time and kind`() {
        val lines = listOf(line("2026-12-20", 1), line("2026-12-14", 2), line("2026-12-13", 3), line("2026-11-30", 4), line("2026-11-01", 5, kind = EntryKind.RECEIVED), line("2026-10-31", 6))
        fun taka(f: Filter) = lines.filter { f.shows(it, today, Months()) }.map { it.amountMinor / 100 }
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), taka(Filter()))
        assertEquals(listOf(1L, 2L, 3L), lines.filter { Filter().counts(it, today, Months()) }.map { it.amountMinor / 100 })
        assertEquals(listOf(4L, 5L), taka(Filter(When.LAST)))
        assertEquals(listOf(1L, 2L), taka(Filter(When.WEEK)))
        assertEquals(listOf(3L, 4L), taka(Filter(When.DATES, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 13))))
        assertEquals("nobody said yet that 5 is income", emptyList<Long>(), taka(Filter(kinds = setOf(CountAs.IN))))
        assertEquals(listOf(5L), taka(Filter(waiting = Direction.IN)))
        assertEquals(listOf(5L), lines.map { it.copy(known = true) }.filter { Filter(kinds = setOf(CountAs.IN)).shows(it, today, Months()) }.map { it.amountMinor / 100 })
        val back = lines.map { if (it.type == EntryKind.RECEIVED) it.copy(known = true, backMinor = 400) else it }
        assertEquals("only what has your own money in it", listOf(5L), back.filter { Filter(back = true).shows(it, today, Months()) }.map { it.amountMinor / 100 })
        assertEquals("under that filter its row is your own money", 400L, back.first { it.backMinor != null }.ownPart().amountMinor)
        assertEquals("the list's sum is the profit", 100L, back.sums().inflow.minor)
    }

    @Test fun `R55 an event's total is its spending, by category, without loans and hidden ones`() {
        val rows = Category.STARTER.mapIndexed { i, key -> CategoryRow(i + 1L, key, colour = "other") }
        val food = rows.first { it.builtInKey == "food" }.id
        val bus = line("2026-12-12", 1200)
        val data = EntriesData(listOf(
            bus.copy(events = "7"), line("2026-11-30", 640).copy(events = "7,8", categoryId = food), line("2026-12-13", 500, fee = 10).copy(events = "7", countAs = CountAs.LOAN),
            line("2026-12-13", 90, hidden = true).copy(events = "7"), line("2026-12-13", 55).copy(events = "17"),
        ), emptyList(), rows, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR, events = listOf(EventRow(7, "Trip"), EventRow(8, "Eid")))
        val totals = data.eventTotals(7)
        assertEquals("with the loan's fee", 1850_00L, totals.spent.minor)
        assertEquals(mapOf<Long?, Long>(null to 1200_00L, food to 640_00L, rows.first { it.builtInKey == "fees" }.id to 10_00L), totals.byCategory.mapValues { it.value.minor })
        assertEquals(3, data.inEvent(7).size)
        assertEquals("the loan", 1, data.outsideTotal(7))
        assertEquals("Trip, Eid", data.eventsOf(data.lines[1]))
    }

    @Test fun `a receiver's page has this month and the last, with a refund, and not your own transfers`() {
        val data = EntriesData(listOf(
            line("2026-12-20", 1), line("2026-11-01", 2), line("2026-10-31", 3), line("2026-12-19", 4, who = "Other"),
            line("2026-12-18", 5).copy(countAs = CountAs.TRANSFER), line("2026-12-17", 6, hidden = true), line("2026-12-16", 7).copy(countAs = CountAs.LOAN),
        ), emptyList(), emptyList(), emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR)
        assertEquals(listOf(1L, 2L, 7L), data.toReceiver("SHWAPNO", today).map { it.amountMinor / 100 })
    }

    @Test fun `R21 search finds by name, number, amount and note`() {
        val shop = line("2026-12-20", 1320, note = "Eid বাজার")
        val number = line("2026-12-19", 500, who = "Ammu", key = "01711222482")
        assertTrue(shop.matches("shwap", "Shwapno"))
        assertTrue(shop.matches("eid", "Shwapno"))
        assertTrue(shop.matches("cox", "Shwapno", events = "Cox's Bazar trip"))
        assertTrue(shop.matches("বাজার", "Shwapno"))
        for (typed in listOf("1320", "1,320", "Tk 1,320", "৳১,৩২০", "1320.00")) assertTrue(typed, shop.matches(typed, "Shwapno"))
        assertFalse("a guess tells no hidden amount", shop.matches("1320", "Shwapno", amount = false))
        for (typed in listOf("132", "320", "1320.50", " ")) assertFalse(typed, shop.matches(typed, "Shwapno"))
        assertTrue(number.matches("ammu", "Ammu"))
        for (typed in listOf("01711", "482", "+8801711-222482", "০১৭১১", "500")) assertTrue(typed, number.matches(typed, "Ammu"))
        assertFalse(number.matches("50", "Ammu"))
        assertTrue(line("2026-12-18", 2000, who = null, kind = EntryKind.CASH_OUT).matches("cash", "Cash out"))
    }

    @Test fun `a day's bar, its square in the calendar and its head in the list say the same`() {
        val lines = listOf(
            line("2026-12-20", 640), line("2026-12-20", 100).copy(direction = Direction.IN), line("2026-12-18", 2000, kind = EntryKind.CASH_OUT, fee = 37),
            line("2026-12-18", 6000, kind = EntryKind.SEND_MONEY), line("2026-11-30", 50),
        )
        val days = lines.perDay(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        assertEquals(31, days.size)
        assertEquals("a refund, cash and money not sorted aren't the day's spending", mapOf(17 to 3_700L, 19 to 64_000L), days.withIndex().filter { it.value != 0L }.associate { it.index to it.value })
        val heads = listRows(lines, Filter(When.MONTH, month = YearMonth.of(2026, 12)), today, Months()).filterIsInstance<ListRow.Day>()
        assertEquals(heads.map { it.out.minor }, heads.map { days[it.day.dayOfMonth - 1] })
    }

    @Test fun `the calendar's weeks begin on Saturday and hold each day once`() {
        val december = weeks(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)) // a Tuesday
        assertEquals(listOf(null, null, null, 1, 2, 3, 4), december.first().map { it?.dayOfMonth })
        assertEquals((1..31).toList(), december.flatten().mapNotNull { it?.dayOfMonth })
        assertTrue(december.all { it.size == 7 })
        assertEquals("one that begins on Saturday", 1, weeks(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 7)).size)
    }

    @Test fun `one kind still says where each month starts, without the hidden ones`() {
        val lines = listOf(line("2026-12-20", 1), line("2026-12-19", 2, hidden = true), line("2026-11-30", 4))
        fun starts(f: Filter) = listRows(lines, f, today, Months()).filter { it is ListRow.CycleStart || it is ListRow.Hidden }
        assertEquals(listOf(12, 11).map { ListRow.CycleStart(YearMonth.of(2026, it)) }, starts(Filter(kinds = setOf(CountAs.SPENT))))
        assertEquals("days of your own aren't months", emptyList<ListRow>(), starts(Filter(When.WEEK)))
    }

    @Test fun `the month a filter shows`() {
        val (november, december) = YearMonth.of(2026, 11) to YearMonth.of(2026, 12)
        assertEquals(listOf(december, november, november, null, null), listOf(Filter(), Filter(When.LAST), Filter(When.MONTH, month = november), Filter(When.WEEK), Filter(When.DATES)).map { it.month(today, Months()) })
    }

    @Test fun `R77 a name says whose the money is, in Bangla by its last letter`() {
        assertEquals(listOf("রাফির", "আম্মুর", "করিমের", "জয়ের", "ভাইয়ের", "Rafi-এর"), listOf("রাফি", "আম্মু", "করিম", "জয়", "ভাই", "Rafi").map { whose(it, Lang.BN) })
        assertEquals("Rafi's", whose("Rafi", Lang.EN))
    }

    @Test fun `R37 a day with no money offers the nearest that had some`() {
        val days = listOf(3, 24, 20, 24).map { LocalDate.of(2026, 12, it) }
        fun near(day: Int) = days.around(LocalDate.of(2026, 12, day)).map { it.dayOfMonth }
        assertEquals(listOf(listOf(20, 24), listOf(3), listOf(24)), listOf(near(21), near(1), near(26)))
    }
}
