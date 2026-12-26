package io.github.wahidalways.takakothay.reading

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import io.github.wahidalways.takakothay.container
import io.github.wahidalways.takakothay.data.Sms
import io.github.wahidalways.takakothay.data.Written
import io.github.wahidalways.takakothay.data.knowShops
import io.github.wahidalways.takakothay.ui.redrawWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Live capture (R3, 07 section 4): Android starts the app for each SMS, even after a swipe-away. goAsync() gives
 * 10 seconds to save it off the main thread. If anything fails, the catch-up finds the SMS on the next open (R4).
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        val from = parts.firstOrNull()?.displayOriginatingAddress ?: return
        val sms = Sms(
            from = from,
            body = parts.joinToString("") { it.displayMessageBody.orEmpty() },
            sentAt = parts.first().timestampMillis,
            receivedAt = System.currentTimeMillis(),
            subId = intent.getIntExtra("subscription", -1).takeIf { it >= 0 },
        )
        val pending = goAsync()
        val app = context.applicationContext
        // The container parses the rule files when the app was asleep, so even that happens off the main thread
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val c = app.container
                if (c.settings.ownWay.first()) return@launch
                if (c.writer.write(sms, c.alerts::fake) == Written.ENTRY) {
                    c.db.knowShops()
                    app.redrawWidgets()
                    c.tellLimits(c.entriesNow())
                }
            } catch (e: Exception) {
                Log.w("TakaKothay", "live SMS not saved: ${e.javaClass.name}") // the catch-up reads it again
            } finally {
                pending.finish()
            }
        }
    }
}
