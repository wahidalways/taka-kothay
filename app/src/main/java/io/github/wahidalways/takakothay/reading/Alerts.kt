package io.github.wahidalways.takakothay.reading

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.wahidalways.takakothay.MainActivity
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Due
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.data.Sms
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.ui.exact
import java.time.Instant

/** The fake-SMS warning (R59), a bill that's due (R34) and "Back up now?" (R61). The payment notice with its category buttons (R45) comes later. */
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
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(context.getString(R.string.fake_title, name))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(open)
                // A lock screen that hides content shows the warning without the SMS's words or amount (07 section 9)
                .setPublicVersion(NotificationCompat.Builder(context, FAKE).setSmallIcon(R.drawable.ic_launcher_foreground).setContentTitle(context.getString(R.string.fake_title, name)).build())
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
            NotificationCompat.Builder(context, BACKUP).setSmallIcon(R.drawable.ic_launcher_foreground).setContentTitle(context.getString(R.string.remind_title)).setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setContentIntent(open).setAutoCancel(true).build(),
        )
    }

    /** A tap opens the bill. The amount stays off a lock screen that hides content (07 section 9). */
    @SuppressLint("MissingPermission")
    fun billDue(due: Due) {
        if (!manager.areNotificationsEnabled()) return
        val context = this.context
        val amount = due.bill.amount.exact(context.lang)
        fun notice() = NotificationCompat.Builder(context, BILL).setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.remind_bill, due.bill.name, due.on.shortText(context.lang)))
        manager.notify(
            "bill ${due.bill.id}".hashCode(),
            notice().setContentText(if (due.bill.isAbout) context.getString(R.string.about_amount, amount) else amount)
                .setContentIntent(opening(FIRST_BILL + due.bill.id.toInt()) { putExtra(MainActivity.OPEN_BILL, due.bill.id) })
                .setPublicVersion(notice().build()).setAutoCancel(true).build(),
        )
    }

    private val Context.lang get() = if (resources.configuration.locales[0].language == "bn") Lang.BN else Lang.EN

    /** To the open screen, if there is one, which would otherwise only come to the front. */
    private fun opening(code: Int, what: Intent.() -> Unit) = PendingIntent.getActivity(
        appContext, code, Intent(appContext, MainActivity::class.java).apply(what).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val BILL = "bill"
        const val FIRST_BILL = 100
        const val BACKUP = "backup"
        const val FAKE = "fake"
        const val EXCERPT = 40
    }
}
