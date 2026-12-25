package io.github.wahidalways.takakothay.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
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
        assertEquals(450_00, aside(office.copy(answered = mapOf(day("2026-12-20") to 7L))))
        assertEquals(450_00, aside(office.copy(answered = mapOf(day("2026-12-20") to null))), "not today")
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
}
