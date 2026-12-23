package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.Months
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.data.EntryLine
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
    }

    @Test fun `R21 search finds by name, number, amount and note`() {
        val shop = line("2026-12-20", 1320, note = "Eid বাজার")
        val number = line("2026-12-19", 500, who = "Ammu", key = "01711222482")
        assertTrue(shop.matches("shwap", "Shwapno"))
        assertTrue(shop.matches("eid", "Shwapno"))
        assertTrue(shop.matches("বাজার", "Shwapno"))
        for (typed in listOf("1320", "1,320", "Tk 1,320", "৳১,৩২০", "1320.00")) assertTrue(typed, shop.matches(typed, "Shwapno"))
        for (typed in listOf("132", "320", "1320.50", " ")) assertFalse(typed, shop.matches(typed, "Shwapno"))
        assertTrue(number.matches("ammu", "Ammu"))
        for (typed in listOf("01711", "482", "+8801711-222482", "০১৭১১", "500")) assertTrue(typed, number.matches(typed, "Ammu"))
        assertFalse(number.matches("50", "Ammu"))
        assertTrue(line("2026-12-18", 2000, who = null, kind = EntryKind.CASH_OUT).matches("cash", "Cash out"))
    }
}
