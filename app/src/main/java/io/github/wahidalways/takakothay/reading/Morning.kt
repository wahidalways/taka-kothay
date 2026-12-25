package io.github.wahidalways.takakothay.reading

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.wahidalways.takakothay.ui.monthMoney
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.AppContainer
import io.github.wahidalways.takakothay.container
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.reminders
import io.github.wahidalways.takakothay.data.addDaily
import io.github.wahidalways.takakothay.data.bills
import io.github.wahidalways.takakothay.ui.over
import io.github.wahidalways.takakothay.ui.overBy
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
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
                    app.container.db.addDaily()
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
    val data = entries.filterNotNull().first()
    // In a month's first week, or an update would tell of one long past. Out of sight, nothing speaks of them (R72)
    val month = data.months.of(today)
    val done = data.months.before(month)
    val reports = settings.reports.first()
    if (reports.tell && !reports.away && ChronoUnit.DAYS.between(data.months.start(month), today) < 7 && done in data.over(today) && settings.reportToldFor() != done) {
        alerts.reportReady(done)
        settings.setReportToldFor(done)
    }
    // Without a plan you didn't ask whether it lasts
    if (data.plan != null) data.overBy(today, settings.overToldIn())?.let {
        val tells = Secret.ALL in hides || Secret.SALARY in hides && data.monthMoney(data.months.of(today), today).tellsIncome(data.plan)
        alerts.goingOver(it.takeIf { !tells })
        settings.setOverToldIn(data.months.of(today))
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
