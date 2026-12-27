package io.github.wahidalways.takakothay.reading

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.wahidalways.takakothay.MainActivity
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.DailyCost
import io.github.wahidalways.takakothay.core.DailyPart
import io.github.wahidalways.takakothay.core.Due
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.Sms
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.ui.EntryTexts
import io.github.wahidalways.takakothay.ui.exact
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** The fake-SMS warning (R59), a bill that's due (R34), going over this month (R46), a daily cost's question (R64), a day with nothing written, "Back up now?" (R61) and a month's report (R72). The payment notice with its category buttons (R45) comes later. */
class Alerts(private val appContext: Context) {
    private val manager = NotificationManagerCompat.from(appContext)

    /** In the app's own language (R47): outside a screen, Android 12 and older would use the phone's. */
    private val context get() = ContextCompat.getContextForLanguage(appContext)

    init {
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(FAKE, NotificationManagerCompat.IMPORTANCE_HIGH).setName(context.getString(R.string.channel_fake)).build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(BILL, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(context.getString(R.string.channel_bill)).build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(DAILY, NotificationManagerCompat.IMPORTANCE_LOW).setName(context.getString(R.string.daily_costs)).build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(EVENING, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(context.getString(R.string.tell_evening)).build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(OVER, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(context.getString(R.string.channel_over)).build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(REPORT, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(context.getString(R.string.reports)).build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(LIMIT, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(context.getString(R.string.tell_limit)).build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(GOAL, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(context.getString(R.string.tell_goal)).build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(WEEK, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(context.getString(R.string.tell_week)).build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(BACKUP, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(context.getString(R.string.channel_backup)).build(),
        )
    }

    // areNotificationsEnabled() is false while Android 13+ hasn't granted POST_NOTIFICATIONS
    @SuppressLint("MissingPermission")
    fun fake(brand: Sender, sms: Sms) {
        if (!manager.areNotificationsEnabled()) return
        val context = this.context
        val bn = context.resources.configuration.locales[0].language == "bn"
        val name = if (bn) brand.nameBn else brand.name
        val excerpt = sms.body.trim().let { if (it.length > EXCERPT) it.take(EXCERPT).trimEnd() + "…" else it }
        val from = sms.from.trim().let { if (it.length >= 8) it.take(5) + "•••" + it.takeLast(3) else it }
        val body = context.getString(R.string.fake_body, excerpt, from, name, brand.addresses.first())
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            (sms.from + sms.body).hashCode(), // one SMS, one warning, whichever way it was read
            NotificationCompat.Builder(context, FAKE)
                .setSmallIcon(R.drawable.ic_mark)
                .setContentTitle(context.getString(R.string.fake_title, name))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(open)
                // A lock screen that hides content shows the warning without the SMS's words or amount (07 section 9)
                .setPublicVersion(NotificationCompat.Builder(context, FAKE).setSmallIcon(R.drawable.ic_mark).setContentTitle(context.getString(R.string.fake_title, name)).build())
                .setAutoCancel(true)
                .build(),
        )
    }

    /** A tap opens Backup and restore. [last] is 0 when there's none yet. */
    @SuppressLint("MissingPermission")
    fun backUp(last: Long) {
        if (!manager.areNotificationsEnabled()) return
        val context = this.context
        val lang = context.lang
        val body = if (last == 0L) context.getString(R.string.remind_never) else context.getString(R.string.backup_last, Instant.ofEpochMilli(last).dhakaDate().dayMonth(lang))
        val open = opening(1) { putExtra(MainActivity.OPEN_BACKUP, true) }
        manager.notify(
            BACKUP.hashCode(),
            NotificationCompat.Builder(context, BACKUP).setSmallIcon(R.drawable.ic_mark).setContentTitle(context.getString(R.string.remind_title)).setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setContentIntent(open).setAutoCancel(true).build(),
        )
    }

    /** A tap opens the bill. The amount stays off a lock screen that hides content (07 section 9), and off the notice too with [noAmount] (R70). */
    @SuppressLint("MissingPermission")
    fun billDue(due: Due, noAmount: Boolean) {
        if (!manager.areNotificationsEnabled()) return
        val context = this.context
        val amount = due.bill.amount.exact(context.lang)
        fun notice() = NotificationCompat.Builder(context, BILL).setSmallIcon(R.drawable.ic_mark)
            .setContentTitle(context.getString(R.string.remind_bill, due.bill.name, due.on.shortText(context.lang)))
        manager.notify(
            "bill ${due.bill.id}".hashCode(),
            notice().setContentText(if (noAmount) null else if (due.bill.isAbout) context.getString(R.string.about_amount, amount) else amount)
                .setContentIntent(opening(FIRST_BILL + due.bill.id.toInt()) { putExtra(MainActivity.OPEN_BILL, due.bill.id) })
                .setPublicVersion(notice().build()).setAutoCancel(true).build(),
        )
    }

    /** You'd go over this month by about [by] (R46), empty when that would tell a hidden salary (R42). A tap opens the app. The amount stays off a lock screen that hides content. */
    @SuppressLint("MissingPermission")
    fun goingOver(by: Money?) {
        if (!manager.areNotificationsEnabled()) return
        val context = this.context
        val body = if (by == null) context.getString(R.string.pace_over) else context.getString(R.string.over_end, by.exact(context.lang))
        fun notice() = NotificationCompat.Builder(context, OVER).setSmallIcon(R.drawable.ic_mark).setContentTitle(context.getString(R.string.remind_over))
        manager.notify(
            OVER.hashCode(),
            notice().setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body)).setContentIntent(opening(2) {})
                .setPublicVersion(notice().build()).setAutoCancel(true).build(),
        )
    }

    /** [month]'s report is ready (R72), without a figure, as anyone may see the notice. A tap opens it, behind the PIN. */
    @SuppressLint("MissingPermission")
    fun reportReady(month: YearMonth) {
        if (!manager.areNotificationsEnabled()) return
        val context = this.context
        manager.notify(
            REPORT.hashCode(),
            NotificationCompat.Builder(context, REPORT).setSmallIcon(R.drawable.ic_mark).setContentTitle(context.getString(R.string.report_ready, month.month.text(context.lang, long = true)))
                .setContentText(context.getString(R.string.report_ready_body)).setContentIntent(opening(4) { putExtra(MainActivity.OPEN_REPORT, month.toString()) }).setAutoCancel(true).build(),
        )
    }

    /** A category's limit is nearly gone, or all of it (R35), with [days] left in the month. No amount, as anyone may see the notice. A tap opens the category. */
    @SuppressLint("MissingPermission")
    fun limit(category: Long, key: String?, name: String, month: YearMonth, gone: Boolean, days: Int) {
        if (!manager.areNotificationsEnabled()) return
        val context = this.context
        val what = EntryTexts.STARTER[key]?.let(context::getString) ?: name
        val left = context.resources.getQuantityString(R.plurals.days_to_end, days, days.toLong().lakh(context.lang))
        manager.notify(
            "limit $category".hashCode(),
            NotificationCompat.Builder(context, LIMIT).setSmallIcon(R.drawable.ic_mark).setContentTitle(context.getString(if (gone) R.string.limit_gone else R.string.limit_near, what))
                .setContentText(if (gone) left else context.getString(R.string.limit_near_body, left))
                .setContentIntent(opening(FIRST_LIMIT + category.toInt()) { putExtra(MainActivity.OPEN_LIMIT, category); putExtra(MainActivity.OPEN_MONTH, month.toString()) }).setAutoCancel(true).build(),
        )
    }

    /** The month's question about your goals (R36), or its last one at the [end]. No name or amount, as anyone may see the notice. A tap opens the Plan, where it's answered. */
    @SuppressLint("MissingPermission")
    fun goals(end: Boolean) {
        if (!manager.areNotificationsEnabled()) return
        val context = this.context
        manager.notify(
            GOAL.hashCode(),
            NotificationCompat.Builder(context, GOAL).setSmallIcon(R.drawable.ic_mark).setContentTitle(context.getString(if (end) R.string.goal_notice_end else R.string.goal_notice))
                .setContentText(context.getString(if (end) R.string.goal_notice_end_body else R.string.goal_notice_body)).setContentIntent(opening(7) { putExtra(MainActivity.OPEN_PLAN, true) }).setAutoCancel(true).build(),
        )
    }

    /** Last week's spending is ready (R58), without a figure. A tap opens it, behind the PIN as every report. */
    @SuppressLint("MissingPermission")
    fun weekReady(start: LocalDate) {
        if (!manager.areNotificationsEnabled()) return
        val context = this.context
        manager.notify(
            WEEK.hashCode(),
            NotificationCompat.Builder(context, WEEK).setSmallIcon(R.drawable.ic_mark).setContentTitle(context.getString(R.string.week_ready)).setContentText(context.getString(R.string.week_ready_body))
                .setContentIntent(opening(6) { putExtra(MainActivity.OPEN_WEEK, start.toString()) }).setAutoCancel(true).build(),
        )
    }

    /** "Was there office transport today?" (R64), of what of it is [left]. A part that's only there sometimes can be left out (owner, 26 Dec). The amount stays off a lock screen that hides content, and off the notice too with [noAmount] (R70). A tap opens the day's questions, where each cost can be changed (owner, 28 Dec). */
    @SuppressLint("MissingPermission")
    fun askDaily(cost: DailyCost, left: List<DailyPart>, day: LocalDate, noAmount: Boolean) {
        if (!manager.areNotificationsEnabled()) return
        val context = this.context
        fun answer(action: String, code: Int) = PendingIntent.getBroadcast(
            appContext, (cost.id * 3 + code).toInt(), Intent(appContext, Evening::class.java).setAction(action).putExtra(Evening.COST, cost.id).putExtra(Evening.DAY, day.toString()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun notice() = NotificationCompat.Builder(context, DAILY).setSmallIcon(R.drawable.ic_mark).setContentTitle(context.getString(R.string.daily_ask, cost.name))
        fun List<DailyPart>.sum() = Money(sumOf { it.amount.minor }).exact(context.lang)
        val (some, always) = left.partition { it.sometimes }
        val names = some.joinToString(", ") { it.name }.takeIf { some.isNotEmpty() && always.isNotEmpty() }
        val text = if (names == null) left.sum() else context.getString(R.string.daily_with, left.sum(), names, some.sum())
        val open = opening(3) { putExtra(MainActivity.OPEN_DAILY, true) }
        manager.notify(
            daily(cost),
            notice().setContentText(text.takeIf { !noAmount }).setContentIntent(open).setPublicVersion(notice().build()).setAutoCancel(true)
                .addAction(0, context.getString(R.string.daily_yes), answer(Evening.YES, 0)).apply { if (names != null) addAction(0, context.getString(R.string.daily_without, names), answer(Evening.WITHOUT, 2)) else addAction(0, context.getString(R.string.daily_change), open) }.addAction(0, context.getString(R.string.daily_no), answer(Evening.NO, 1)).build(),
        )
    }

    /** Nothing was written today. A tap opens the app. */
    @SuppressLint("MissingPermission")
    fun anythingToday() {
        if (!manager.areNotificationsEnabled()) return
        manager.notify(
            EVENING.hashCode(),
            NotificationCompat.Builder(context, EVENING).setSmallIcon(R.drawable.ic_mark).setContentTitle(context.getString(R.string.evening_ask)).setContentIntent(opening(5) {}).setAutoCancel(true).build(),
        )
    }

    fun answeredDaily(cost: DailyCost) = manager.cancel(daily(cost))

    private fun daily(cost: DailyCost) = "daily ${cost.id}".hashCode()

    /** Each kind as Settings lists it. */
    enum class Kind(internal val channel: String, @param:StringRes val title: Int) {
        BILL(Alerts.BILL, R.string.tell_bill), LIMIT(Alerts.LIMIT, R.string.tell_limit), GOAL(Alerts.GOAL, R.string.tell_goal), OVER(Alerts.OVER, R.string.tell_over), REPORT(Alerts.REPORT, R.string.tell_report),
        DAILY(Alerts.DAILY, R.string.tell_daily), WEEK(Alerts.WEEK, R.string.tell_week), EVENING(Alerts.EVENING, R.string.tell_evening), BACKUP(Alerts.BACKUP, R.string.tell_backup), FAKE(Alerts.FAKE, R.string.tell_fake)
    }

    /** Whether Android lets [kind] through. */
    fun isOn(kind: Kind): Boolean = manager.areNotificationsEnabled() && manager.getNotificationChannelCompat(kind.channel)?.importance != NotificationManagerCompat.IMPORTANCE_NONE

    /** Android's switch for one [kind], or for all of them while they're all off. */
    fun openSwitch(from: Context, kind: Kind) =
        if (!manager.areNotificationsEnabled()) openSwitches(from)
        else from.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, from.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, kind.channel))

    /** Android's page for the app's notifications, with a switch for each kind (R46). */
    fun openSwitches(from: Context) = from.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, from.packageName))

    private val Context.lang get() = if (resources.configuration.locales[0].language == "bn") Lang.BN else Lang.EN

    /** To the open screen, if there is one, which would otherwise only come to the front. */
    private fun opening(code: Int, what: Intent.() -> Unit) = PendingIntent.getActivity(
        appContext, code, Intent(appContext, MainActivity::class.java).apply(what).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val BILL = "bill"
        const val REPORT = "report"
        const val OVER = "over"
        const val DAILY = "daily"
        const val EVENING = "evening"
        const val LIMIT = "limit"
        const val WEEK = "week"
        const val GOAL = "goal"
        const val FIRST_BILL = 100
        const val FIRST_LIMIT = 100_000
        const val BACKUP = "backup"
        const val FAKE = "fake"
        const val EXCERPT = 40
    }
}
