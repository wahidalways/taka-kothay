package io.github.wahidalways.takakothay.data

import androidx.room.withTransaction
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.RecentlyDeleted
import io.github.wahidalways.takakothay.core.dhakaDate
import java.time.Instant

/** Ignored and fake SMS stay this long (08 `sms_message`). */
const val KEEP_IGNORED = 30 * 24 * 60 * 60_000L

/**
 * The day's clean-up (07 section 6): what was deleted 60 days ago, and Ignored and fake SMS older than 30 days, go for
 * good. Of one you dismissed only the text goes. It goes by dates, so after days switched off one run does them all, and a second changes nothing.
 */
suspend fun AppDb.cleanUp(now: Long = System.currentTimeMillis()) = withTransaction {
    val dao = dao()
    val lastDay = Instant.ofEpochMilli(now).dhakaDate().minusDays(RecentlyDeleted.KEEP_DAYS)
    val before = lastDay.plusDays(1).atStartOfDay(DHAKA).toInstant().toEpochMilli()
    dao.removeEntriesDeleted(before)
    dao.removeSharesLeft()
    dao.removePutsLeft()
    dao.removeEventsLeft()
    dao.removeRulesDeleted(before)
    dao.removeBillsDeleted(before)
    dao.removeBillPaymentsLeft()
    dao.categoriesDeleted(before).forEach { dao.removeCategory(it) }

    dao.removeSms(now - KEEP_IGNORED)
    dao.clearDismissed(now - KEEP_IGNORED)
}
