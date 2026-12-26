package io.github.wahidalways.takakothay.data

import androidx.room.withTransaction
import io.github.wahidalways.takakothay.core.CountAs

/** What [keepGoals] wrote, for its Undo. */
data class GoalsKept(val puts: List<Long>, val entries: List<Long>, val was: List<GoalMonthRow>, val said: List<GoalMonthRow>)

/**
 * Your answer for a month (R36): what went into each goal of [kept], and what [months] says about them from now on.
 * [saved] is how much of this month's own savings no goal has yet. Where the app knows what you've put by ([writes]),
 * what's above that is written as savings too, so the goals never hold more than there is.
 */
suspend fun AppDb.keepGoals(kept: Map<Long, Long>, months: List<GoalMonthRow>, month: String, saved: Long, writes: Boolean, now: Long): GoalsKept = withTransaction {
    val dao = dao()
    val was = months.flatMap { m -> dao.monthsOf(m.goalId).filter { it.month == m.month } }
    val puts = mutableListOf<Long>()
    val entries = mutableListOf<Long>()
    var there = saved.coerceAtLeast(0)
    kept.filterValues { it > 0 }.forEach { (goal, minor) ->
        val marked = if (writes) minOf(there, minor) else minor
        there -= minOf(there, marked)
        if (marked > 0) puts += dao.insertPut(GoalPutRow(goalId = goal, amountMinor = marked, at = now, month = month))
        if (minor > marked) {
            val entry = addCash(MadeEntry(CountAs.SPENT, minor - marked, "", dao.builtInCategory("saved"), null, now), now)
            entries += entry
            puts += dao.insertPut(GoalPutRow(goalId = goal, amountMinor = minor - marked, at = now, entryId = entry))
        }
    }
    dao.saveGoalMonths(months)
    GoalsKept(puts, entries, was, months)
}

suspend fun AppDb.unkeepGoals(kept: GoalsKept, now: Long) = withTransaction {
    kept.puts.forEach { dao().removePut(it) }
    kept.entries.forEach { setDeleted(it, now) }
    kept.said.forEach { dao().removeGoalMonth(it.goalId, it.month) }
    dao().saveGoalMonths(kept.was)
}

/** You bought it (R36): [entry] is what paid, or it's written now for [minor]. Your savings paid it either way, so no month did, and the goal is over. */
suspend fun AppDb.buyGoal(goal: GoalRow, minor: Long, entry: Long?, now: Long): Pair<GoalGone, Long> = withTransaction {
    val id = entry ?: addCash(MadeEntry(CountAs.SPENT, minor, goal.name, null, null, now), now, fromSaved = true)
    if (entry != null) dao().setFromSaved(entry, true)
    dao().removeGoal(goal) to id
}

suspend fun AppDb.unbuyGoal(gone: GoalGone, id: Long, made: Boolean, now: Long) = withTransaction {
    if (made) setDeleted(id, now) else dao().setFromSaved(id, false)
    dao().bringBack(gone)
}
