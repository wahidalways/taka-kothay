package io.github.wahidalways.takakothay.data

import androidx.room.withTransaction
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Daily
import io.github.wahidalways.takakothay.core.DailyCost
import io.github.wahidalways.takakothay.core.DayRange
import io.github.wahidalways.takakothay.core.DaysOff
import io.github.wahidalways.takakothay.core.EVENING
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dailyDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** The daily costs you haven't stopped (R64), and the days off. */
fun AppDb.daily(): Flow<Daily> = combine(dao().dailyCosts(), dao().dailyDays(), dao().daysOff(), dao().holidayChoices()) { costs, days, off, changed ->
    val by = days.groupBy { it.costId }
    Daily(
        costs.map { c ->
            DailyCost(
                c.id, c.name, Money(c.amountMinor, c.currency), c.categoryId, c.weekdays.split(",").map(DayOfWeek::valueOf).toSet(), c.asks, LocalDate.parse(c.startsOn),
                by[c.id].orEmpty().associate { LocalDate.parse(it.day) to it.entryId },
            )
        },
        DaysOff(off.map { DayRange(it.id, LocalDate.parse(it.fromOn), LocalDate.parse(it.toOn)) }, changed.associate { it.holidayKey to it.counted }),
    )
}

/** Adds each day whose evening has come, also the ones a phone that was off missed. Again changes nothing. */
suspend fun AppDb.addDaily(now: LocalDateTime = LocalDateTime.now(DHAKA)) = withTransaction {
    val daily = daily().first()
    daily.costs.filter { !it.asks }.forEach { c -> c.open(c.startsOn, dailyDay(now), daily.off).forEach { answerDaily(c, it, c.amount.minor) } }
}

/** One day's answer: [minor] was spent, or null for not today. A day that has one keeps it. */
suspend fun AppDb.answerDaily(cost: DailyCost, day: LocalDate, minor: Long?) = withTransaction {
    if (dao().dailyDay(cost.id, day.toString()) != null) return@withTransaction
    val at = day.atTime(EVENING, 0).atZone(DHAKA).toInstant().toEpochMilli()
    val entry = minor?.let { addCash(MadeEntry(CountAs.SPENT, it, cost.name, cost.categoryId, null, at), System.currentTimeMillis()) }
    dao().saveDailyDay(DailyDayRow(cost.id, day.toString(), entry))
}

/** Undo: the question is back, and what the answer added is gone. */
suspend fun AppDb.unanswerDaily(cost: DailyCost, day: LocalDate) = withTransaction {
    dao().dailyDay(cost.id, day.toString())?.entryId?.let { setDeleted(it, System.currentTimeMillis()) }
    dao().removeDailyDay(cost.id, day.toString())
}
