package io.github.wahidalways.takakothay.reading

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.wahidalways.takakothay.container
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.dailyDay
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.addDaily
import io.github.wahidalways.takakothay.data.answerDaily
import io.github.wahidalways.takakothay.data.daily
import io.github.wahidalways.takakothay.data.unpaid
import io.github.wahidalways.takakothay.ui.redrawWidgets
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The day's costs in the evening, at 9 pm or when you said (R64): added by themselves, or asked about, and what you answer on the notification. And "Anything to add today?", if you want it, on a day with nothing written. */
class Evening : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val c = app.container
                if (intent.action == null) {
                    // First, so an evening that fails doesn't end them all
                    app.planEvening()
                    val now = LocalDateTime.now(DHAKA)
                    // Before the day's costs come in by themselves
                    if (c.settings.evening.first() && c.db.dao().entriesBetween(now.toLocalDate().atStartOfDay(DHAKA).toInstant().toEpochMilli(), Long.MAX_VALUE).none { it.deletedAt == null }) c.alerts.anythingToday()
                    val at = c.settings.eveningAt.first()
                    c.db.addDaily(now, at)
                    val noAmount = Secret.ALL in c.settings.hides.first()
                    c.db.daily().first().copy(at = at).waiting(now).filter { it.second == dailyDay(now, at) }.forEach { (cost, day) ->
                        // What an SMS told already isn't asked for again. Were that all of it, the app still asks
                        val left = c.db.unpaid(cost, day)
                        if (left.isNotEmpty()) c.alerts.askDaily(cost, left, day, noAmount)
                    }
                } else {
                    val day = LocalDate.parse(intent.getStringExtra(DAY))
                    c.db.daily().first().costs.firstOrNull { it.id == intent.getLongExtra(COST, 0) }?.let {
                        c.db.answerDaily(it, day, if (intent.action == NO) emptyList() else c.db.unpaid(it, day).filterNot { p -> p.sometimes && intent.action == WITHOUT })
                        c.alerts.answeredDaily(it)
                    }
                }
                app.redrawWidgets()
            } catch (e: Exception) {
                Log.w("TakaKothay", "evening: ${e.javaClass.name}")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val YES = "yes"
        const val NO = "no"

        /** Yes, but without what's only there sometimes. */
        const val WITHOUT = "without"
        const val COST = "cost"
        const val DAY = "day"
    }
}

/** Sets the next evening's alarms. */
suspend fun Context.planEvening(now: LocalDateTime = LocalDateTime.now(DHAKA)) {
    val at = container.settings.eveningAt.first()
    val next = dailyDay(now, at).plusDays(1).atTime(at).atZone(DHAKA).toInstant().toEpochMilli()
    fun alarm(code: Int) = PendingIntent.getBroadcast(this, code, Intent(this, Evening::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    getSystemService(AlarmManager::class.java).run {
        // The first gets through to a sleeping phone but may be an hour late, the other is near the time you picked. Whichever rings plans both again
        setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm(0))
        setWindow(AlarmManager.RTC_WAKEUP, next, 10 * 60_000L, alarm(SOON))
    }
}

/** Away from the answers' own codes. */
private const val SOON = -1
