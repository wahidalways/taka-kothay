package io.github.wahidalways.takakothay.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** How you count a month (R28): the calendar's with your salary in the next one, payday to payday, or just the calendar's. */
enum class MonthWay { SALARY_NEXT, PAYDAY, CALENDAR }

/** The month a salary is for: from the 16th on the next one, so 25 Nov and 2 Dec are both December's (owner, 23 Dec). */
fun salaryMonth(day: LocalDate): YearMonth = YearMonth.from(day).let { if (day.dayOfMonth >= 16) it.plusMonths(1) else it }

/** Your months by [way]. [salaries] is each one's day and the month it's for; payday to payday, those start the months. */
class Months(val way: MonthWay = MonthWay.CALENDAR, salaries: List<Pair<LocalDate, YearMonth>> = emptyList()) {
    // A second salary for the same month starts nothing
    private val starts = if (way != MonthWay.PAYDAY) emptyList() else salaries.sortedBy { it.first }.fold(emptyList<Pair<LocalDate, YearMonth>>()) { kept, s ->
        if (kept.isEmpty() || s.second > kept.last().second) kept + s else kept
    }

    /** The month [day] is in. Before the first payday that's the calendar's, and after the last it stays open until the next one (R50). */
    fun of(day: LocalDate): YearMonth {
        val first = starts.firstOrNull() ?: return YearMonth.from(day)
        return starts.lastOrNull { it.first <= day }?.second ?: minOf(YearMonth.from(day), first.second.minusMonths(1))
    }

    fun start(month: YearMonth): LocalDate = starts.firstOrNull { it.second == month }?.first ?: month.atDay(1)

    /** Empty while it's open, waiting for the next payday. */
    fun end(month: YearMonth): LocalDate? {
        val first = starts.firstOrNull()
        if (first == null || month < first.second.minusMonths(1)) return month.atEndOfMonth()
        return starts.firstOrNull { it.second > month }?.first?.minusDays(1)
    }

    fun before(month: YearMonth): YearMonth = of(start(month).minusDays(1))
}

/** Money that came in, as far as telling a salary needs it. [says] is that its SMS calls it one. */
data class Pay(val id: Long, val accountId: Long, val who: String?, val on: LocalDate, val minor: Long, val says: Boolean = false)

/** Whether [later] looks like the salary after [this]: into the same account from the same place, about a month on, within a fifth of it (my call). */
fun Pay.next(later: Pay): Boolean = accountId == later.accountId && who == later.who && ChronoUnit.DAYS.between(on, later.on) in 24..38 && about(later)

private fun Pay.about(other: Pay) = minOf(minor, other.minor) * 5 >= maxOf(minor, other.minor) * 4

/** Whether [other] is most likely the same salary told twice: into the same account within 10 days, about as much. Only you can say it's another one. */
fun Pay.again(other: Pay): Boolean = accountId == other.accountId && kotlin.math.abs(ChronoUnit.DAYS.between(on, other.on)) <= 10 && about(other)

/** [pay] with the ones before and after it that look like the same salary. */
fun List<Pay>.like(pay: Pay): List<Pay> {
    fun walk(step: (Pay) -> List<Pay>) = generateSequence(pay) { at -> step(at).minByOrNull { kotlin.math.abs(it.minor - at.minor) } }.drop(1).toList()
    return walk { at -> filter { it.next(at) } }.reversed() + pay + walk { at -> filter { at.next(it) } }
}

/**
 * What's likely your salary (R26): what its SMS calls one, or else the biggest amount that came twice running. Nothing
 * when the last one is over 45 days old, as that job may be over (my call).
 */
fun List<Pay>.likelySalary(today: LocalDate): List<Pay> {
    val now = filter { ChronoUnit.DAYS.between(it.on, today) in 0..45 }.sortedByDescending { it.minor }
    return now.firstOrNull { it.says }?.let { s -> (like(s) + filter { it.says && it.accountId == s.accountId }).distinct().sortedBy { it.on }.fold(emptyList<Pay>()) { got, p -> if (got.any { it.again(p) }) got else got + p } }
        ?: now.map { like(it) }.firstOrNull { it.size > 1 }.orEmpty()
}
