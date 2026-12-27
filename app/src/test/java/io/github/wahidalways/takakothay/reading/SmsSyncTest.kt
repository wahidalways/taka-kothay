package io.github.wahidalways.takakothay.reading

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryWriter
import io.github.wahidalways.takakothay.data.ownSettings
import io.github.wahidalways.takakothay.sms.SmsReader
import java.util.regex.Pattern
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
class SmsSyncTest {
    /** A phone's inbox with one bKash payment in it. */
    private class Phone(val at: Long) : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?) = MatrixCursor(columns!!).apply {
            if (at >= args!!.single().toLong()) addRow(arrayOf<Any?>("bKash", "Payment of Tk 640.00 to SHWAPNO is successful. Balance Tk 360.00. TrxID TEST000001 at 19/12/2026 15:20", at, at, null))
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
    }

    @Test fun `R4 an SMS that couldn't be saved is read again, and counted once`() = runBlocking {
        val now = System.currentTimeMillis()
        val (before, came) = now - 60 * 60_000L to now - 30 * 60_000L
        val app = RuntimeEnvironment.getApplication()
        ShadowContentResolver.registerProviderInternal("sms", Phone(came))
        val db = AppDb.open(app, name = null)
        val files = SmsReader.bundled()
        val settings = ownSettings().apply { firstImportDone(before, files.mapNotNull { (file, rules) -> rules.sender?.let { file.removeSuffix(".toml") } }.toSet()) }
        val sync = SmsSync(Inbox(app.contentResolver), db, EntryWriter(db, "test", flags = Pattern.UNICODE_CHARACTER_CLASS), settings, files)
        suspend fun saved() = db.dao().smsWith("entry").size

        val disk = db.openHelper.writableDatabase
        disk.execSQL("CREATE TRIGGER full BEFORE INSERT ON sms_message BEGIN SELECT RAISE(ABORT, 'full'); END")
        assertThrows(Exception::class.java) { runBlocking { sync.catchUp { _, _ -> } } }
        assertEquals("the mark waits for the SMS", 0 to before, saved() to settings.smsCaughtUpTo())

        disk.execSQL("DROP TRIGGER full")
        repeat(2) { sync.catchUp { _, _ -> } }
        assertEquals(1 to came, saved() to settings.smsCaughtUpTo())
        db.close()
    }
}
