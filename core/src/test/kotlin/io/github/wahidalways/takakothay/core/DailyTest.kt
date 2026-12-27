package io.github.wahidalways.takakothay.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DailyTest {
    private fun day(s: String) = LocalDate.parse(s)
    private val office = DailyCost(1, "Office transport", Money(150_00), null, DayOfWeek.entries.toSet() - DayOfWeek.FRIDAY - DayOfWeek.SATURDAY, asks = false, startsOn = day("2026-12-20"))

    @Test
    fun `R64 Tk 600 is set aside for the four days before payday, until each has its entry`() {
        fun aside(c: DailyCost) = Daily(listOf(c)).ahead(day("2026-12-01"), day("2026-12-23")).values.sum()
        assertEquals(600_00, aside(office))
        assertEquals(450_00, aside(office.copy(answered = mapOf(day("2026-12-20") to listOf(7L)))))
        assertEquals(450_00, aside(office.copy(answered = mapOf(day("2026-12-20") to emptyList()))), "not today")
        val a = PaydayAnswer(Money(1_000_00), Money(100_00), day("2026-12-20"), day("2026-12-24"), daily = Daily(listOf(office)).ahead(day("2026-12-20"), day("2026-12-23")))
        assertEquals(Money(400_00) to Money(0), a.free to a.left)
        assertEquals(day("2026-12-23"), a.after(Money(100_00)).shortOn)
    }

    @Test
    fun `R64 the 2027 holidays, less what you untick, and your own days off`() {
        assertEquals(29, HOLIDAYS.sumOf { ChronoUnit.DAYS.between(it.from, it.to).toInt() + 1 })
        fun march(off: DaysOff) = office.open(day("2027-03-06"), day("2027-03-15"), off).map { it.dayOfMonth }
        assertEquals(listOf(14, 15), march(DaysOff()))
        assertEquals(listOf(7, 14, 15), march(DaysOff(changed = mapOf("bd-2027-shab-e-qadr" to false))))
        assertEquals(listOf(15), march(DaysOff(own = listOf(DayRange(1, day("2027-03-13"), day("2027-03-14"))))))
        assertEquals(listOf(day("2027-04-13")), office.open(day("2027-04-13"), day("2027-04-14"), DaysOff()), "Chaitra Sankranti starts unticked")
        assertNull(holidaysMissing(day("2026-12-23")))
        assertEquals(2028, holidaysMissing(day("2027-12-01")))
    }

    @Test
    fun `R64 it asks from 9 pm on, for a week`() {
        fun asked(now: String) = Daily(listOf(office.copy(asks = true))).waiting(LocalDateTime.parse(now)).map { it.second.dayOfMonth }
        assertEquals(emptyList<Int>(), asked("2026-12-20T20:59"))
        assertEquals(listOf(20), asked("2026-12-20T21:00"))
        assertEquals(listOf(21, 20), asked("2026-12-22T08:00"))
        assertEquals(listOf(28, 27, 24, 23, 22), asked("2026-12-28T21:00"))
    }

    @Test
    fun `R64 it asks from the time you picked`() {
        fun asked(now: String) = Daily(listOf(office.copy(asks = true)), at = LocalTime.of(22, 30)).waiting(LocalDateTime.parse(now)).map { it.second.dayOfMonth }
        assertEquals(emptyList<Int>(), asked("2026-12-20T22:29"))
        assertEquals(listOf(20), asked("2026-12-20T22:30"))
        assertEquals(listOf(20), asked("2026-12-21T00:10"))
    }

    @Test
    fun `R64 a day with one that asks has them all asked`() {
        val bus = office.copy(id = 2, days = setOf(DayOfWeek.SUNDAY, DayOfWeek.FRIDAY))
        val lunch = office.copy(id = 3, days = setOf(DayOfWeek.SUNDAY), asks = true)
        val daily = Daily(listOf(bus, lunch))
        assertEquals(listOf(2L to 20, 3L to 20), daily.waiting(LocalDateTime.parse("2026-12-25T21:00")).map { it.first.id to it.second.dayOfMonth }.sortedBy { it.first }, "and Friday's comes by itself")
        assertEquals(listOf(true, false), listOf("2026-12-20", "2026-12-25").map { daily.asks(day(it)) })
    }

    @Test
    fun `a day in parts gives each category its own, and DPS money is locked away`() {
        val parts = listOf(DailyPart("Bus", Money(80_00), 1), DailyPart("Lunch", Money(120_00), 2), DailyPart("Rickshaw", Money(30_00), 1))
        val cost = DailyCost(1, "Office", Money(230_00), 1, setOf(DayOfWeek.SUNDAY), true, day("2026-12-20"), parts = parts)
        fun left(d: Daily) = d.ahead(day("2026-12-20"), day("2026-12-26")).values.sum()
        val daily = Daily(listOf(cost))
        assertEquals(listOf(230_00L, 110_00L, 120_00L, 0L), listOf(left(daily), left(daily.only { it == 1L }), left(daily.only { it == 2L }), left(daily.only { it == 3L })))
        assertEquals(listOf(true, true, true, false, false), listOf("DPS, City", "ব্যাংকের এফডিআর", "my fdr", "Emergency", "Adps").map(::locksAway))
    }
}
