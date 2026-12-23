package io.github.wahidalways.takakothay.core

import java.time.LocalDate
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue

class PaydayTest {
    private fun tk(taka: Long) = Money(taka * 100)
    private fun day(s: String) = LocalDate.parse(s)
    private val today = day("2026-12-14")

    @Test
    fun `R29 what's safe a day and what's left on payday`() {
        fun bill(taka: Long, on: Long) = Due(Bill(on, "", tk(taka), false, today.plusDays(on)), today.plusDays(on))
        val a = PaydayAnswer(tk(12_000), tk(700), today, today.plusDays(10), dues = listOf(bill(1_000, -3), bill(2_500, 8)))
        assertEquals(listOf(tk(850), tk(1_500)), listOf(a.perDay, a.left))
        assertNull(a.shortOn)
        assertEquals(today.plusDays(8), a.after(tk(3_000)).shortOn, "Tk 5,600 went in 8 days, and the bill is due on the 9th")
        val home = PaydayAnswer(tk(6_050), tk(1_336), day("2026-12-20"), day("2026-12-24"))
        assertEquals(listOf(tk(1_512), tk(700)), listOf(home.perDay, home.left.about()))
    }

    @Test
    fun `R51 Can I afford it`() {
        val a = PaydayAnswer(tk(8_500), tk(700), today, today.plusDays(10)).after(tk(3_000))
        assertEquals(tk(1_500), a.left.about())
        assertEquals(tk(550), a.perDay)
        assertEquals(today.plusDays(7), a.shortOn, "7 days take Tk 4,900 of Tk 5,500, the 8th the rest")
        assertEquals(today, a.after(tk(9_000)).shortOn)
        assertEquals(tk(0), a.after(tk(9_000)).perDay)
    }

    @Test
    fun `R26 payday is learned from the days the salary came`() {
        assertEquals(PaydayRule(25, before = true), paydayRule(listOf("2026-08-25", "2026-09-24", "2026-10-25", "2026-11-25").map(::day)), "25 Sep was a Friday, and it came the Thursday before")
        assertEquals(PaydayRule(25, before = false), paydayRule(listOf("2026-08-25", "2026-09-27", "2026-11-25").map(::day)))
        assertEquals(PaydayRule(24, before = false), paydayRule(listOf(day("2026-09-24"))), "one says only its own day")
        assertEquals(day("2026-12-31"), PaydayRule(31, before = false).on(java.time.YearMonth.of(2026, 12)))
        assertNull(paydayRule(emptyList()))
    }

    @Test
    fun `R50 payday stays where it was until the salary comes`() {
        val pays = listOf("2026-08-25", "2026-09-24", "2026-10-25", "2026-11-25").map(::day)
        assertEquals(day("2026-12-24"), nextPayday(pays, day("2026-11-25")))
        val late = PaydayAnswer(tk(5_000), tk(700), day("2026-12-26"), nextPayday(pays, day("2026-12-26"))!!)
        assertTrue(late.late)
        assertEquals(0L to tk(0), late.days to late.perDay)
        assertEquals(day("2027-01-25"), nextPayday(pays + day("2026-12-22"), day("2026-12-23")), "it came early, so the next one is January's")
        assertNull(nextPayday(pays, day("2027-01-10")), "no salary for 46 days")
        assertNull(nextPayday(emptyList(), today))
    }
}
