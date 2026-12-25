package io.github.wahidalways.takakothay.core

import java.time.LocalDate
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MonthsTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun m(s: String) = YearMonth.parse(s)
    private var n = 0L
    private fun pay(on: String, taka: Long, account: Long = 1, who: String? = null, says: Boolean = false) = Pay(++n, account, who, d(on), taka * 100, says)

    @Test
    fun `a salary from the 16th on is the next month's`() {
        assertEquals(listOf("2026-12", "2026-12", "2026-12", "2026-11", "2027-01"), listOf("2026-11-25", "2026-12-02", "2026-11-16", "2026-11-15", "2026-12-31").map { "${salaryMonth(d(it))}" })
    }

    @Test
    fun `by the calendar, salaries move no day`() {
        for (way in listOf(MonthWay.SALARY_NEXT, MonthWay.CALENDAR)) Months(way, listOf(d("2026-11-25") to m("2026-12"))).let {
            assertEquals(m("2026-11"), it.of(d("2026-11-25")))
            assertEquals(d("2026-12-01") to d("2026-12-31"), it.start(m("2026-12")) to it.end(m("2026-12")))
            assertEquals(m("2026-12"), it.before(m("2027-01")))
        }
    }

    @Test
    fun `payday to payday, each day is in one month and the last stays open`() {
        val months = Months(MonthWay.PAYDAY, listOf("2026-10-25", "2026-12-02", "2026-12-24", "2026-10-28").map { d(it) to salaryMonth(d(it)) })
        assertEquals(d("2026-10-25") to d("2026-12-01"), months.start(m("2026-11")) to months.end(m("2026-11")))
        assertEquals(d("2026-12-02") to d("2026-12-23"), months.start(m("2026-12")) to months.end(m("2026-12")))
        assertEquals(d("2026-12-24") to null, months.start(m("2027-01")) to months.end(m("2027-01")))
        assertEquals(d("2026-10-01") to d("2026-10-24"), months.start(m("2026-10")) to months.end(m("2026-10")))
        assertEquals(d("2026-09-30"), months.end(m("2026-09")))
        assertEquals(m("2027-01"), months.of(d("2027-03-01")), "no salary since, so it isn't over")
        assertEquals(m("2026-11"), months.before(m("2026-12")))
        generateSequence(d("2026-09-01")) { it.plusDays(1) }.take(150).forEach { day ->
            val month = months.of(day)
            assertEquals(true, day >= months.start(month) && months.end(month).let { it == null || day <= it }, "$day is in $month")
        }
        // Late by a day or more, the days before the first known payday are still the month before's
        assertEquals(m("2026-11"), Months(MonthWay.PAYDAY, listOf(d("2026-12-02") to m("2026-12"))).of(d("2026-12-01")))
    }

    @Test
    fun `R26 the salary is the biggest amount that comes each month, or what its SMS calls one`() {
        val today = d("2026-12-23")
        val salary = listOf(pay("2026-09-24", 42000), pay("2026-10-25", 45000), pay("2026-11-25", 45000))
        val rent = listOf(pay("2026-11-05", 8000), pay("2026-12-05", 8000))
        val once = pay("2026-12-10", 90000)
        assertEquals(salary, (salary + rent + once).shuffled().likelySalary(today))
        assertEquals(emptyList<Pay>(), listOf(pay("2026-11-25", 45000), pay("2026-12-24", 20000), pay("2026-12-22", 45000, account = 2), pay("2026-12-22", 45000, who = "RAFI")).likelySalary(d("2026-12-24")))
        assertEquals(emptyList<Pay>(), salary.likelySalary(d("2027-02-01")), "that job may be over")
        val said = pay("2026-11-26", 30000, says = true)
        assertEquals(listOf(said), (salary + said).likelySalary(today))
        assertEquals(listOf(said), listOf(said, pay("2026-11-27", 30000, says = true)).likelySalary(today), "told twice")
        assertEquals(listOf(true, false, false), listOf(pay("2026-11-27", 30000), pay("2026-11-27", 9000), pay("2026-12-26", 30000)).map(said::again))
    }
}
