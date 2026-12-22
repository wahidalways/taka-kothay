package io.github.wahidalways.takakothay.reading

import android.content.ContentResolver
import android.provider.Telephony
import io.github.wahidalways.takakothay.data.Sms

/** The phone's SMS inbox (R2, R4): only the columns needed, oldest first. */
class Inbox(private val resolver: ContentResolver) {
    fun since(from: Long): List<Sms> {
        val columns = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT, Telephony.Sms.SUBSCRIPTION_ID)
        val cursor = resolver.query(Telephony.Sms.Inbox.CONTENT_URI, columns, "${Telephony.Sms.DATE} >= ?", arrayOf(from.toString()), "${Telephony.Sms.DATE} ASC")
        return cursor?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val from = c.getString(0) ?: continue
                    val received = c.getLong(2)
                    // The sent time is what the live SMS carries too, so both give one fingerprint (07 section 12)
                    val sent = c.getLong(3).takeIf { it > 0 } ?: received
                    add(Sms(from, c.getString(1).orEmpty(), sent, received, if (c.isNull(4)) null else c.getInt(4).takeIf { it >= 0 }))
                }
            }
        }.orEmpty()
    }
}
