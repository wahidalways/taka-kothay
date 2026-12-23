package io.github.wahidalways.takakothay.reading

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.wahidalways.takakothay.container
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.data.cleanUp
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** The midnight job (07 section 6): the clean-up, the catch-up (R4), then the backup (R62). It plans the next night too. */
class Midnight(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // First, so a night that fails doesn't end them all
        applicationContext.planMidnight()
        return try {
            val c = applicationContext.container
            // First of the three, so an SMS that can't be read doesn't end the backups; the day's SMS are in already, as they come live
            c.nightly.run()
            if (c.nightly.reminderDue()) applicationContext.planReminder()
            c.db.cleanUp()
            if (applicationContext.canReadSms()) c.sync.catchUp(c.alerts::fake)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only the error's kind: its message could quote an SMS. The next open or night does the same work
            Log.w("TakaKothay", "midnight: ${e.javaClass.name}")
            Result.failure()
        }
    }
}

/** Plans the coming night's job, once: its name is its date. Android may run it late, or when the phone is next on. */
fun Context.planMidnight(now: Instant = Instant.now()) {
    val night = now.dhakaDate().plusDays(1)
    val work = OneTimeWorkRequestBuilder<Midnight>().setInitialDelay(Duration.between(now, night.atStartOfDay(DHAKA).toInstant()).plus(AFTER)).build()
    WorkManager.getInstance(this).enqueueUniqueWork("midnight $night", ExistingWorkPolicy.KEEP, work)
}

/** "Back up now?" (R61), at 9 in the morning. */
class BackupReminder(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        // A backup may have been made since midnight
        if (c.nightly.reminderDue()) {
            c.alerts.backUp(c.settings.lastBackup.first())
            c.settings.setLastBackupReminder(System.currentTimeMillis())
        }
        return Result.success()
    }
}

/** shortcut: Android may show it hours late on a phone that lies still; move it to the 9 am alarm (07 section 6) when bills bring that. */
private fun Context.planReminder(now: Instant = Instant.now()) {
    val nine = now.dhakaDate().atTime(9, 0).atZone(DHAKA).toInstant()
    val work = OneTimeWorkRequestBuilder<BackupReminder>().setInitialDelay(Duration.between(now, nine).coerceAtLeast(Duration.ZERO)).build()
    WorkManager.getInstance(this).enqueueUniqueWork("backup reminder", ExistingWorkPolicy.KEEP, work)
}

/** Clear of midnight itself, so a clock that's a little off doesn't still say yesterday. */
private val AFTER: Duration = Duration.ofMinutes(5)

fun Context.canReadSms(): Boolean = listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
    .all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
