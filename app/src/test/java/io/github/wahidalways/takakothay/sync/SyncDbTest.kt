package io.github.wahidalways.takakothay.sync

import android.database.sqlite.SQLiteDatabase
import io.github.wahidalways.takakothay.SAMPLE_DAY
import io.github.wahidalways.takakothay.Sample
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.BackupFile
import io.github.wahidalways.takakothay.data.Backups
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.ownSettings
import io.github.wahidalways.takakothay.ui.Shown
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Which records changed since they were last sent (13 section 5). */
@RunWith(RobolectricTestRunner::class)
class SyncDbTest {
    private val app = RuntimeEnvironment.getApplication()
    private lateinit var sample: Sample
    private lateinit var sync: SyncDb

    @Before fun open() { sample = runBlocking { Sample().fill() }; sync = SyncDb.open(app, name = null) }
    @After fun close() { sync.close(); sample.close() }

    private fun Changes.keys() = new.map { it.kind to it.id }.toSet()
    private suspend fun sendAll() = sync.sent(sync.changes(sample.records()))
    private fun sql(text: String) = sample.db.openHelper.writableDatabase.execSQL(text)
    private suspend fun entry(name: String, day: String) = sample.records().single { it.kind == "entry" && JSONObject(it.json).run { getString("title") == name && getString("day") == day } }.id

    @Test fun `at first all is new, and then nothing`() = runBlocking {
        val all = sample.records()
        val first = sync.changes(all)
        assertEquals(all, first.new)
        assertTrue(first.gone.isEmpty() && !first.none)
        sync.sent(first)
        assertTrue(sync.changes(all).none)
    }

    @Test fun `until it's sent it stays new`() = runBlocking {
        val all = sample.records()
        assertEquals(sync.changes(all), sync.changes(all))
    }

    @Test fun `one changed note sends one entry`() = runBlocking {
        sendAll()
        val id = entry("KFC", "2026-12-05")
        sql("UPDATE entry SET note = 'with Ammu' WHERE id = $id")
        val changes = sync.changes(sample.records())
        assertEquals(setOf("entry" to "$id"), changes.keys())
        assertTrue(changes.gone.isEmpty())
    }

    @Test fun `a changed amount sends the entry, its month and now`() = runBlocking {
        sendAll()
        val id = entry("Rickshaw", "2026-12-19")
        sql("UPDATE entry SET amountMinor = 7000 WHERE id = $id")
        assertEquals(setOf("entry" to "$id", "month" to "2026-12", "now" to "now"), sync.changes(sample.records()).keys())
    }

    @Test fun `a deleted or hidden entry is gone`() = runBlocking {
        sendAll()
        val (deleted, hidden) = entry("KFC", "2026-12-05") to entry("KFC", "2026-12-09")
        sql("UPDATE entry SET deletedAt = 1 WHERE id = $deleted")
        sql("UPDATE entry SET hiddenAt = 1 WHERE id = $hidden")
        val changes = sync.changes(sample.records())
        assertEquals(setOf("entry" to "$deleted", "entry" to "$hidden"), changes.gone.map { it.kind to it.id }.toSet())
        sync.sent(changes)
        assertTrue("and told only once", sync.changes(sample.records()).none)
    }

    @Test fun `the next day only now and the open month may differ`() = runBlocking {
        sendAll()
        val changes = sync.changes(sample.records(today = SAMPLE_DAY.plusDays(1)))
        assertTrue("${changes.keys()}", "now" to "now" in changes.keys() && (changes.keys() - setOf("now" to "now", "month" to "2026-12")).isEmpty())
        assertTrue(changes.gone.isEmpty())
    }

    @Test fun `built twice from a fresh read, nothing changed`() = runBlocking {
        sendAll()
        assertTrue(sync.changes(sample.records()).none)
    }

    @Test fun `turning salary to dots sends every record that had it`() = runBlocking {
        sendAll()
        val had = listOf("Demo Ltd" to "2026-11-01", "Demo Ltd" to "2026-12-01", "01700000000" to "2026-12-15").map { (name, day) -> "entry" to "${entry(name, day)}" }
        assertEquals((had + listOf("month" to "2026-11", "month" to "2026-12", "look" to "look")).toSet(), sync.changes(sample.records(Shown(setOf(Secret.SALARY)))).keys())
    }

    @Test fun `a backup has no trace of it`() = runBlocking {
        val file = SyncDb.open(app)
        file.sent(file.changes(sample.records()))
        val db = AppDb.open(app)
        val out = ByteArrayOutputStream()
        Backups(app, db, ownSettings()) { SecretKeySpec(ByteArray(32) { 3 }, "AES") }.run { dropPassword(); make(key()!!, out, "en") }
        val zip = ByteArrayOutputStream().also { BackupFile.read(ByteArrayInputStream(out.toByteArray()), "", it) }.toByteArray()
        val copy = File(app.cacheDir, "look.db")
        val names = ZipInputStream(ByteArrayInputStream(zip)).use { z -> generateSequence { z.nextEntry }.map { e -> e.name.also { if (it == "taka-kothay.db") copy.writeBytes(z.readBytes()) } }.toList() }
        assertEquals(listOf("taka-kothay.db", "settings.json"), names)
        SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
            d.rawQuery("SELECT count(*) FROM sqlite_master WHERE name LIKE 'sync%'", null).use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        }
        file.close()
        db.close()
    }
}
