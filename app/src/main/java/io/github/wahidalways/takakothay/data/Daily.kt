package io.github.wahidalways.takakothay.data

import androidx.room.withTransaction
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Daily
import io.github.wahidalways.takakothay.core.DailyCost
import io.github.wahidalways.takakothay.core.DailyPart
import io.github.wahidalways.takakothay.core.DayRange
import io.github.wahidalways.takakothay.core.DaysOff
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EVENING
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dailyDay
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.core.sameName
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** The daily costs you haven't stopped (R64), and the days off. */
fun AppDb.daily(): Flow<Daily> = combine(dao().dailyCosts(), dao().dailyParts(), dao().dailyDays(), dao().daysOff(), dao().holidayChoices()) { costs, parts, days, off, changed ->
    val by = days.groupBy { it.costId }
    val of = parts.groupBy { it.costId }
    Daily(
        costs.map { c ->
            DailyCost(
                c.id, c.name, Money(c.amountMinor, c.currency), c.categoryId, c.weekdays.split(",").map(DayOfWeek::valueOf).toSet(), c.asks, LocalDate.parse(c.startsOn),
                by[c.id].orEmpty().associate { LocalDate.parse(it.day) to it.entries },
                of[c.id].orEmpty().map { DailyPart(it.name, Money(it.amountMinor, c.currency), it.categoryId, it.sometimes) },
            )
        },
        DaysOff(off.map { DayRange(it.id, LocalDate.parse(it.fromOn), LocalDate.parse(it.toOn)) }, changed.associate { it.holidayKey to it.counted }),
    )
}

/** Adds each day whose evening has come and that nothing asks about, also the ones a phone that was off missed. Again changes nothing. */
suspend fun AppDb.addDaily(now: LocalDateTime = LocalDateTime.now(DHAKA), at: LocalTime = EVENING) = withTransaction {
    val daily = daily().first()
    val open = daily.costs.associateWith { it.open(it.startsOn, dailyDay(now, at), daily.off).filterNot(daily::asks) }.filterValues { it.isNotEmpty() }
    if (open.isEmpty()) return@withTransaction
    val (lines, categories) = dao().entryLines().first() to dao().categories().first()
    val made = made(daily).toMutableSet()
    open.forEach { (c, days) -> days.forEach { day ->
        val found = c.found(day, lines, categories, made)
        // One payment stands for one cost only: a rickshaw there and one back are two
        made += found.mapNotNull { it.second?.id }
        answerDaily(c, day, found.filter { it.second == null }.map { it.first })
    } }
}

/** The entries [daily] costs and bills added, which are nothing you wrote. */
private suspend fun AppDb.made(daily: Daily): Set<Long> = daily.added + bills().first().flatMap { b -> b.answers.values.mapNotNull { it.entryId } }

suspend fun AppDb.unpaid(cost: DailyCost, day: LocalDate) = cost.unpaid(day, dao().entryLines().first(), dao().categories().first(), made(daily().first()))

/**
 * Without the parts an SMS already told of that day (owner, 26 Dec): lunch paid by bKash isn't cash too. Nor the ones you
 * wrote down yourself, as much for the same or by its name. Each payment is for one part, and none is what the app [made].
 */
fun DailyCost.unpaid(day: LocalDate, lines: List<EntryLine>, categories: List<CategoryRow>, made: Set<Long> = emptySet()): List<DailyPart> = found(day, lines, categories, made).filter { it.second == null }.map { it.first }

/** Each part with the payment that was it, if there's one. */
private fun DailyCost.found(day: LocalDate, lines: List<EntryLine>, categories: List<CategoryRow>, made: Set<Long>): List<Pair<DailyPart, EntryLine?>> {
    val told = lines.filter { Instant.ofEpochMilli(it.occurredAt).dhakaDate() == day && it.hiddenAt == null && it.countAs == CountAs.SPENT && it.direction == Direction.OUT && it.id !in made && !it.type.fromCount && !it.paired && !it.saved && it.currency == Money.BDT }.toMutableList()
    val key = categories.associate { it.id to it.builtInKey }
    // Tea is a closer look at food, so either names the other
    fun kind(id: Long?): Any? = key[id]?.let { Category.WITHIN[it] ?: it } ?: id
    return each.map { p ->
        p to told.firstOrNull { e ->
            val off = abs(e.amountMinor - p.amount.minor)
            if (e.type == EntryKind.CASH_SPEND) off == 0L && kind(e.categoryId) == kind(p.categoryId) || off * 2 <= p.amount.minor && sameName(p.name, e.who.orEmpty())
            else if (e.categoryId == null || p.categoryId == null) e.amountMinor == p.amount.minor
            else kind(e.categoryId) == kind(p.categoryId) && off * 4 <= p.amount.minor
        }?.also(told::remove)
    }
}

/** One day's answer: what of it [did] happen, each its own entry, or none for not today. A day that has one keeps it. */
suspend fun AppDb.answerDaily(cost: DailyCost, day: LocalDate, did: List<DailyPart>) = withTransaction {
    if (dao().dailyDay(cost.id, day.toString()) != null) return@withTransaction
    // Asked earlier than that, it isn't later than now
    val at = minOf(day.atTime(EVENING).atZone(DHAKA).toInstant().toEpochMilli(), System.currentTimeMillis())
    val entries = did.map { p ->
        addCash(MadeEntry(CountAs.SPENT, p.amount.minor, p.name, p.categoryId, null, at), System.currentTimeMillis()).also { id ->
            // Which day of yours it's from
            if (cost.parts.isNotEmpty() || p.name != cost.name) dao().entry(id)?.let { dao().updateEntries(listOf(it.copy(note = cost.name))) }
        }
    }
    dao().saveDailyDay(DailyDayRow(cost.id, day.toString(), entries.firstOrNull(), entries.drop(1).joinToString(",")))
}

/** The same with one amount for all of it: [minor] was spent, or null for not today. */
suspend fun AppDb.answerDaily(cost: DailyCost, day: LocalDate, minor: Long?) = answerDaily(cost, day, if (minor == null) emptyList() else listOf(DailyPart(cost.name, Money(minor), cost.categoryId)))

/** Undo: the question is back, and what the answer added is gone. */
suspend fun AppDb.unanswerDaily(cost: DailyCost, day: LocalDate) = withTransaction {
    dao().dailyDay(cost.id, day.toString())?.entries?.forEach { setDeleted(it, System.currentTimeMillis()) }
    dao().removeDailyDay(cost.id, day.toString())
}
