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
import io.github.wahidalways.takakothay.data.Sms
import io.github.wahidalways.takakothay.sms.Sender

/** The fake-SMS warning (R59). The payment notice with its category buttons (R45) comes later. */
class Alerts(private val appContext: Context) {
    private val manager = NotificationManagerCompat.from(appContext)

    /** In the app's own language (R47): outside a screen, Android 12 and older would use the phone's. */
    private val context get() = ContextCompat.getContextForLanguage(appContext)

    init {
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(FAKE, NotificationManagerCompat.IMPORTANCE_HIGH).setName(context.getString(R.string.channel_fake)).build(),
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

    private companion object {
        const val FAKE = "fake"
        const val EXCERPT = 40
    }
}
