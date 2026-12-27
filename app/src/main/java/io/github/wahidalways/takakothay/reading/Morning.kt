package io.github.wahidalways.takakothay.reading

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.wahidalways.takakothay.AppContainer
import io.github.wahidalways.takakothay.container
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.reminders
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.addDaily
import io.github.wahidalways.takakothay.data.bills
import io.github.wahidalways.takakothay.ui.EntriesData
import io.github.wahidalways.takakothay.ui.daysLeft
import io.github.wahidalways.takakothay.ui.goalAsks
import io.github.wahidalways.takakothay.ui.justOver
import io.github.wahidalways.takakothay.ui.limits
import io.github.wahidalways.takakothay.ui.monthMoney
import io.github.wahidalways.takakothay.ui.overBy
import io.github.wahidalways.takakothay.ui.week
import io.github.wahidalways.takakothay.ui.weekOf
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The 9 am reminders (07 section 6): bills due soon (R34), "Back up now?" (R61), a month's report (R72) and going over this month (R46). Its alarm calls it, and so does Android
 * after a restart or an update, only to set the alarm again. goAsync() gives 10 seconds.
 */
class Morning : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (intent.action == null) {
                    // First, so a morning that fails doesn't end them all, and waits for the next day
                    app.setMorning(nextMorning(Instant.now(), Instant.now().dhakaDate()))
                    app.container.remind()
                } else {
                    app.planMorning()
                    app.planEvening()
                    app.container.db.addDaily(at = app.container.settings.eveningAt.first())
                }
            } catch (e: Exception) {
                Log.w("TakaKothay", "morning: ${e.javaClass.name}")
            } finally {
                pending.finish()
            }
        }
    }
}

private suspend fun AppContainer.remind() {
    val now = Instant.now()
    val today = now.dhakaDate()
    val last = settings.morningPassOn()
    if (last == today) return
    val hides = settings.hides.first()
    db.bills().first().reminders(today, last).forEach { alerts.billDue(it, noAmount = Secret.ALL in hides) }
    if (nightly.reminderDue()) {
        alerts.backUp(settings.lastBackup.first())
        settings.setLastBackupReminder(now.toEpochMilli())
    }
    settings.setMorningPassOn(today)
    val data = entriesNow()
    // Out of sight, nothing speaks of them (R72)
    val done = data.justOver(today)
    // They don't open while your salary is hidden for good
    val reports = settings.reports.first().let { it.copy(away = it.away || Secret.SALARY in settings.gone.first()) }
    if (reports.tell && !reports.away && done != null && settings.reportToldFor() != done) {
        alerts.reportReady(done)
        settings.setReportToldFor(done)
    }
    // One the phone was off for comes with the next morning
    if (settings.weekly.first() && !reports.away && last != null && last < weekOf(today)) weekOf(today).minusDays(7).let { if (data.week(it, today).minor > 0) alerts.weekReady(it) }
    tellLimits(data)
    // Kept as a limit's are, with 0 where a category's number is
    data.goalAsks(today).forEach { if (settings.limitTold(data.months.of(today), 0, if (it.end) 2 else 1)) alerts.goals(it.end) }
    // Without a plan you didn't ask whether it lasts
    if (data.plan != null) data.overBy(today, settings.overToldIn())?.let {
        val tells = Secret.ALL in hides || Secret.SALARY in hides && data.monthMoney(data.months.of(today), today).tellsIncome(data.plan)
        alerts.goingOver(it.takeIf { !tells })
        settings.setOverToldIn(data.months.of(today))
    }
}

/** The limits that reached 80% or all of it since they were last looked at, each part once a month (R35). */
suspend fun AppContainer.tellLimits(data: EntriesData) {
    val today = Instant.now().dhakaDate()
    val month = data.months.of(today)
    data.limits(month).filter { it.tells && it.part > 0 }.forEach { l ->
        val row = data.categories.first { it.id == l.category }
        val near = settings.limitTold(month, l.category, 80)
        val gone = l.part == 100 && settings.limitTold(month, l.category, 100)
        if (near || gone) alerts.limit(l.category, row.builtInKey, row.name, month, l.part == 100, data.daysLeft(today))
    }
}

/** Sets the next 9 am alarm. One that this morning missed comes at once. */
suspend fun Context.planMorning() = setMorning(nextMorning(Instant.now(), container.settings.morningPassOn()))

/** Inexact, so it needs no permission, but it does come while the phone sleeps. */
private fun Context.setMorning(at: Instant) = getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
    AlarmManager.RTC_WAKEUP, at.toEpochMilli(),
    PendingIntent.getBroadcast(this, 0, Intent(this, Morning::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
)

/** 9 this morning unless it [ran] today, even when that's past: Android then calls at once. */
internal fun nextMorning(now: Instant, ran: LocalDate?): Instant =
    now.dhakaDate().let { if (ran == it) it.plusDays(1) else it }.atTime(9, 0).atZone(DHAKA).toInstant()
