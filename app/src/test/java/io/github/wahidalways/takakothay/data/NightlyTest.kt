package io.github.wahidalways.takakothay.data

import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Duration
import java.time.Instant
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Android keeps one settings file per app, which tests in one run would share. */
internal fun ownSettings() = Settings(PreferenceDataStoreFactory.create { File.createTempFile("settings", ".preferences_pb").also { it.delete() } })

@RunWith(RobolectricTestRunner::class)
class NightlyTest {
    private class Drawer : Shelf {
        val files = mutableListOf<Pair<Copy, ByteArray>>()
        var full = false
        override fun copies() = files.map { it.first }.reversed()
        override suspend fun add(name: String, write: suspend (OutputStream) -> Unit) {
            val out = ByteArrayOutputStream().also { write(it) }
            if (full) throw IOException("full")
            files += Copy(Uri.EMPTY, name) to out.toByteArray()
        }
        override fun remove(copy: Copy) { files.removeAll { it.first === copy } }
    }

    @Test
    fun `R62 one copy a day, the last 7 kept`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val settings = ownSettings()
        val db = AppDb.open(app)
        val backups = Backups(app, db, settings) { SecretKeySpec(ByteArray(32) { 3 }, "AES") }
        val drawer = Drawer()
        val nightly = Nightly(settings, backups, app.filesDir) { drawer }
        // A copy is stamped with the real clock, so the days start now
        val now = Instant.now()
        fun day(n: Long) = now.plus(Duration.ofDays(n))

        assertFalse("no password yet", nightly.isOn())
        assertFalse(nightly.run(now = now))
        backups.setPassword("rickshaw 60")
        assertTrue(nightly.isOn())
        assertTrue(nightly.run(now = now))
        assertTrue(nightly.run(now = now))
        assertEquals("a second run the same day changes nothing", 1, drawer.files.size)
        backups.open(ByteArrayInputStream(drawer.files[0].second), "rickshaw 60")

        // A new password makes one at once, beside the day's
        assertTrue(nightly.run(again = true, now = now))
        assertEquals(2, drawer.files.map { it.first.name }.toSet().size)
        for (n in 1L..8) assertTrue(nightly.run(now = day(n)))
        assertEquals((2L..8).map { Backups.fileName(day(it)).replace("TakaKothay-", "TakaKothay-nightly-") }, drawer.files.map { it.first.name })

        // Only on your yes does one stand where Android's own backup takes it, and off takes it away
        val google = Nightly.googleCopy(app.filesDir)
        assertFalse(google.exists())
        nightly.setGoogleCopy(true)
        assertTrue(nightly.run(again = true, now = day(8)))
        assertArrayEquals(drawer.files.last().second, google.readBytes())
        nightly.setGoogleCopy(false)
        assertFalse(google.exists())
        // One without a password goes too: Android locks it with the screen lock before it leaves
        nightly.setGoogleCopy(true)
        backups.dropPassword()
        assertTrue(nightly.run(again = true, now = day(8)))
        assertArrayEquals(drawer.files.last().second, google.readBytes())
        nightly.setGoogleCopy(false)
        backups.setPassword("rickshaw 60")
        drawer.remove(drawer.files.last().first)
        assertFalse(File(app.filesDir, "nightly.part").exists())

        // The clock was 3 days ahead, and is right again
        settings.setLastBackup(day(11).toEpochMilli())
        assertTrue(nightly.run(now = day(8)))
        assertEquals(7, drawer.files.size)
        assertTrue(settings.lastBackup.first() < day(1).toEpochMilli())

        // A copy that fails takes no older one with it, and doesn't count as a backup
        val last = settings.lastBackup.first()
        drawer.full = true
        assertFalse(nightly.run(now = day(9)))
        assertEquals(7, drawer.files.size)
        assertEquals(last, settings.lastBackup.first())
        settings.setBackupDaily(false)
        assertTrue(nightly.run(now = day(9)))
        db.close()
    }

    @Test
    fun `R61 a reminder after 30 days, then every 30`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val settings = ownSettings()
        val db = AppDb.open(app)
        val nightly = Nightly(settings, Backups(app, db, settings), app.filesDir) { null }
        val day = 24 * 60 * 60_000L
        val start = 1_800_000_000_000
        assertFalse("the count starts", nightly.reminderDue(start))
        assertFalse(nightly.reminderDue(start + 29 * day))
        assertTrue(nightly.reminderDue(start + 30 * day))
        settings.setLastBackupReminder(start + 30 * day)
        assertFalse(nightly.reminderDue(start + 59 * day))
        settings.setLastBackup(start + 40 * day)
        assertFalse(nightly.reminderDue(start + 69 * day))
        assertTrue(nightly.reminderDue(start + 70 * day))
        db.close()
    }
}
