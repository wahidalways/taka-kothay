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

/** The midnight job (07 section 6): the clean-up, then the catch-up (R4). Then it plans the next night. */
class Midnight(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // First, so a night that fails doesn't end them all
        applicationContext.planMidnight()
        return try {
            val c = applicationContext.container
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

/** Clear of midnight itself, so a clock that's a little off doesn't still say yesterday. */
private val AFTER: Duration = Duration.ofMinutes(5)

fun Context.canReadSms(): Boolean = listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
    .all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
