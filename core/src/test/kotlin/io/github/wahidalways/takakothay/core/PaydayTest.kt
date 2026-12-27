package io.github.wahidalways.takakothay.core

import java.time.LocalDate
import java.time.YearMonth
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
        assertEquals(tk(1_500), home.aDay)
        assertEquals(tk(20), PaydayAnswer(tk(100), tk(0), today, today.plusDays(5)).aDay, "Never about nothing")
    }

    @Test
    fun `R29 a month starts from what you earned, not from what you have`() {
        fun left(m: MonthMoney, plan: MonthPlan?) = (m.toUse(plan) - m.spent - m.sent) / 100
        val month = MonthMoney(earned = 40_000_00, spent = 12_000_00)
        assertEquals(20_000, left(month, MonthPlan(save = true, 8_000_00)))
        assertEquals(28_000, left(month, null))
        assertEquals(18_000, left(month, MonthPlan(save = false, 30_000_00)))
        assertEquals(10_000_00, month.aside(MonthPlan(save = false, 30_000_00)))
        assertEquals(28_000, left(month, MonthPlan(save = false, 50_000_00)), "never more than you earned")
        assertEquals(20_000, left(month.copy(saved = 3_000_00), MonthPlan(save = true, 8_000_00)), "a DPS is part of the 8,000")
        assertEquals(19_000, left(month.copy(saved = 9_000_00), MonthPlan(save = true, 8_000_00)), "saved more than planned")
        assertEquals(18_000, left(month.copy(sent = 2_000_00), MonthPlan(save = true, 8_000_00)))
        assertEquals(20_000, left(month.copy(earned = 0, expected = 40_000_00), MonthPlan(save = true, 8_000_00)), "the salary is still to come")
        assertEquals(3_000, left(MonthMoney(0, spent = 2_000_00), MonthPlan(save = false, 5_000_00)), "a limit works with no income")
        assertEquals(28_000_00, month.copy(saved = 3_000_00).left, "savings aren't gone")
        assertEquals(listOf(true, true, false), listOf("City Bank DPS", "ডিপিএস", "Adpsa").map(::soundsLikeSaving))
    }

    @Test
    fun `R29 a plan begun partway into a month has your own spending for the days left, and its parts from the next`() {
        val plan = MonthPlan(false, 13_000_00, mapOf(2L to 5_000_00L), day("2026-12-26"))
        assertEquals(plan, MonthPlan.of(plan.code()))
        val december = java.time.YearMonth.of(2026, 12)
        assertEquals(MonthPlan(false, 1_550_00), plan.on(december), "6 of 31 days of 8,000")
        assertEquals(plan, plan.on(december.plusMonths(1)))
        assertEquals(plan, plan.on(december.minusMonths(1)))
        assertEquals(8_000_00, plan.copy(since = day("2026-12-01")).on(december).run { minor - parts.values.sum() }, "a whole month")
        val months = Months(MonthWay.PAYDAY, listOf(day("2026-11-25") to december))
        assertEquals(MonthPlan(false, 4_000_00), plan.copy(since = day("2026-12-10")).on(december, months), "25 Nov to 24 Dec: 15 of 30 days of 8,000")
        assertEquals(MonthPlan(false, 7_200_00), plan.copy(since = day("2026-11-28")).on(december, months), "begun in the month's first days, before the 1st")
        assertEquals(16_12, MonthPlan(false, 500_00, since = day("2026-12-31")).on(december).minor, "too little to round")
    }

    @Test
    fun `R51 three ways to put by for a price`() {
        fun of(price: Int, usual: Int, can: Int, late: Boolean = false) = ways(price * 100L, usual * 100L, can * 100L, late).map { it.each.toInt() / 100 to it.ready }
        // design/mockups/afford-goal-note: January to August, June or April
        assertEquals(listOf(3_000 to 7, 4_000 to 5, 6_000 to 3), of(24_000, 3_000, 15_100))
        assertEquals(listOf(3_000 to 8, 4_000 to 6, 6_000 to 4), of(24_000, 3_000, 15_100, late = true), "a month later when this one is nearly over")
        assertEquals(listOf(3_000 to 7, 4_000 to 6, 6_000 to 4), of(24_000, 3_000, 3_500), "or when it can't pay the share")
        // Half a year, 9 months and 3, when nothing says what a month leaves
        assertEquals(listOf(7_500 to 6, 5_000 to 9, 15_000 to 3), of(45_000, 0, 0))
        assertEquals(36, of(3_000_000, 500, 0).first().second, "three years is the most it looks ahead")
        assertEquals(listOf(1_000 to 1, 500 to 2), of(1_000, 1_500, 0))
        assertEquals(0, of(0, 1_500, 0).size)
        for (price in listOf(23_990, 9_999, 45_050)) for (usual in listOf(2_999, 1_534)) ways(price * 100L, usual * 100L, 0, false).let { all ->
            assertTrue(all.first().each <= usual * 100L, "the first never takes more than there is")
            assertTrue(all.all { it.at(it.ready!!) >= it.price }, "$price")
        }
    }

    @Test
    fun `how it came to what's left adds up, and family's part takes what you sent first`() {
        // Of Tk 24,000 family has 4,000 and used 2,000, so 2,000 of the 3,000 sent is most likely its own
        val a = PaydayAnswer(tk(8_000), tk(0), today, today.plusDays(10), daily = mapOf(today.plusDays(1) to 500_00L))
        val family = Part(1, 4_000_00, 2_000_00, 0)
        fun own(spent: Long, sent: Long, part: Part?) = a.own(20_000_00, spent, sent, part).also { assertEquals(a.free.minor, it.plan - it.spent - it.pay - it.sent) }
        assertEquals(OwnMonth(20_000_00, 11_000_00, 500_00, 1_000_00, 0), own(11_000_00, 3_000_00, family))
        assertEquals(OwnMonth(20_000_00, 9_000_00, 500_00, 3_000_00, 0), own(9_000_00, 3_000_00, null))
        assertEquals(200_00L, own(12_200_00, 0, null).apart, "what a part pays of the bills isn't yours to pay")
    }

    @Test
    fun `R51 the first month that has the price`() {
        val tv = SaveUp(60_000_00, 5_000_00, 20_000_00)
        assertEquals(3, tv.ready)
        assertEquals(65_000_00, tv.at(3))
        assertEquals(listOf(0, 1, 2, 3), tv.shown)
        // Enough at this month's end already, or never with nothing put by
        assertEquals(0, tv.copy(price = 5_000_00).ready)
        assertEquals(null, tv.copy(each = 0).ready)
        // Far off, the months are picked, with the first and the ready one
        assertEquals(listOf(0, 2, 4, 7, 9, 11), tv.copy(each = 5_000_00).shown)
        // Three years is the most it looks ahead
        assertEquals(36, SaveUp(36, 0, 1).ready)
        assertEquals(null, SaveUp(37, 0, 1).ready)
    }

    @Test
    fun `R51 Can I afford it`() {
        val a = PaydayAnswer(tk(8_500), tk(700), today, today.plusDays(10)).after(tk(3_000))
        assertEquals(tk(1_500), a.left.about())
        assertEquals(tk(550), a.perDay)
        assertEquals(today.plusDays(7), a.shortOn, "7 days take Tk 4,900 of Tk 5,500, the 8th the rest")
        assertEquals(today, a.after(tk(9_000)).shortOn)
        assertEquals(tk(0), a.after(tk(9_000)).perDay)
        val month = MonthMoney(earned = 40_000_00, saved = 3_000_00)
        assertEquals(listOf(7_000_00L, 0L, 0L), listOf(month, month.copy(saved = 12_000_00), MonthMoney(0)).map { it.spare(MonthPlan(save = false, 30_000_00)) }, "a deposit can't pay for it")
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

    @Test fun `what's left tells your income unless a limit stands in for it`() {
        val m = MonthMoney(earned = 5_000_000, saved = 500_000)
        assertTrue(m.tellsIncome(null))
        assertTrue(m.tellsIncome(MonthPlan(save = true, 1_000_000)))
        assertFalse(m.tellsIncome(MonthPlan(save = false, 3_000_000)))
        assertTrue(m.tellsIncome(MonthPlan(save = false, 9_000_000)), "a limit above what there is falls back to the income")
        assertFalse(MonthMoney(earned = 0).tellsIncome(MonthPlan(save = false, 3_000_000)))
    }

    @Test
    fun `a plan is kept as text and older ones still read`() {
        val plan = MonthPlan(false, 20_000_00, mapOf(2L to 10_000_00L, 7L to 500_00L))
        assertEquals(plan, MonthPlan.of(plan.code()))
        assertEquals(MonthPlan(true, 8_000_00), MonthPlan.of("save 800000"))
        assertEquals(null, MonthPlan.of("save"))
        assertEquals(MonthPlan(false, 5), MonthPlan.of("spend 5 x=1 2="))
    }

    @Test fun `R29 one month's own plan is only that month's`() {
        val (january, february) = YearMonth.of(2027, 1) to YearMonth.of(2027, 2)
        val plan = MonthPlan(false, 32_000_00, mapOf(2L to 14_000_00L), only = OneMonth(january, 35_000_00, mapOf(2L to 14_000_00L)))
        assertEquals(plan, MonthPlan.of(plan.code()))
        assertEquals(MonthPlan(false, 32_000_00, mapOf(2L to 14_000_00L)), MonthPlan.of(plan.code().substringBefore(" only=")), "what an older version reads")
        assertEquals(listOf(35_000_00L, 32_000_00L), listOf(january, february).map { plan.on(it).minor })
        val begun = MonthPlan(false, 13_000_00, mapOf(2L to 5_000_00L), day("2026-12-26"), OneMonth(YearMonth.of(2026, 12), 14_000_00, mapOf(2L to 5_000_00L)))
        assertEquals(2_550_00, begun.on(YearMonth.of(2026, 12)).minor, "begun halfway: 1,550 for the days left, and the 1,000 on top")
    }

    @Test fun `R51 it says which money pays, the best first`() {
        // Tk 12,100 for 22 days at Tk 440 a day, Tk 3,000 of the month's savings for nothing else
        val a = PaydayAnswer(Money(12_100_00), Money(440_00), day("2027-01-10"), day("2027-02-01"))
        fun ways(price: Long, spare: Long = 3_000_00, saved: Long? = null, on: PaydayAnswer = a) = on.sources(price * 100, spare, saved).map { Triple(it.from, it.take / 100, it.short / 100) }
        assertEquals(listOf(Triple(PaidFrom.OWN, 0L, 0L), Triple(PaidFrom.MONTH, 2_200L, 0L), Triple(PaidFrom.SAVED, 0L, 0L)), ways(2_200, saved = 24_000_00), "all three")
        assertEquals(listOf(Triple(PaidFrom.BOTH, 3_000L, 0L), Triple(PaidFrom.OWN, 0L, 0L), Triple(PaidFrom.MONTH, 5_200L, 2_200L)), ways(5_200), "tight on its own")
        assertEquals(listOf(true, false), listOf(15_100L, 15_101L).map { ways(it).first().third == 0L }, "to the taka")
        assertEquals(listOf(PaidFrom.OWN), ways(500, spare = 0).map { it.first }, "with nothing else there's nothing to choose")
        val over = a.copy(money = Money(-2_000_00))
        assertEquals(listOf(Triple(PaidFrom.MONTH, 1_000L, 0L), Triple(PaidFrom.OWN, 0L, 1_000L)), ways(1_000, on = over), "what you're over by comes out of the savings first")
        assertEquals(1_000L, ways(2_000, on = over).first { it.first == PaidFrom.MONTH }.third)
    }
}
