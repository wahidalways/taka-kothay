package io.github.wahidalways.takakothay.data

import android.database.sqlite.SQLiteDatabase
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.data.BackupProblem.Why
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private val key = BackupFile.key("rickshaw 60", ByteArray(16) { it.toByte() }, rounds = 1_000)
    private fun lock(plain: ByteArray) = ByteArrayOutputStream().also { BackupFile.write(ByteArrayInputStream(plain), it, key, madeAt = 1_800_000_000_000) }.toByteArray()
    private fun open(file: ByteArray, password: String = "rickshaw 60") = ByteArrayOutputStream().also { BackupFile.read(ByteArrayInputStream(file), password, it) }.toByteArray()
    private fun why(file: ByteArray, password: String = "rickshaw 60") = assertThrows(BackupProblem::class.java) { open(file, password) }.why

    @Test
    fun `R56 a file opens with its password only`() {
        for (size in listOf(0, 5, 1 shl 20, 2_500_000)) Random(size).nextBytes(size).let { assertArrayEquals(it, open(lock(it))) }
        val file = lock("Tk 640 SHWAPNO".toByteArray())
        assertEquals(1_800_000_000_000, BackupFile.madeAt(ByteArrayInputStream(file)))
        assertEquals(Why.WRONG_PASSWORD, why(file, "rickshaw 61"))
        assertEquals(Why.NOT_A_BACKUP, why("a photo, not a backup".repeat(20).toByteArray()))
        assertEquals(Why.NOT_A_BACKUP, why(file.copyOf(50)))
        assertEquals(Why.NEWER_APP, why(file.copyOf().also { it[3] = 2 }))
        assertFalse("SHWAPNO" in String(file, Charsets.ISO_8859_1))
    }

    @Test
    fun `R56 a changed or cut file is refused`() {
        val file = lock(Random(1).nextBytes(2_500_000))
        val (head, piece) = 92 to (1 shl 20) + 16
        // Every byte of the header but the marker, the format and the rounds, which would only take long
        for (i in listOf(5, 20, 40, 60)) assertEquals(Why.WRONG_PASSWORD, why(file.copyOf().also { it[i] = (it[i] + 1).toByte() }))
        assertEquals(Why.DAMAGED, why(file.copyOf().also { it[head + 100] = (it[head + 100] + 1).toByte() }))
        assertEquals(Why.DAMAGED, why(file.copyOf(file.size - 1)))
        assertEquals(Why.DAMAGED, why(file.copyOf(head + 2 * piece)))
        val swapped = file.copyOf(head) + file.copyOfRange(head + piece, head + 2 * piece) + file.copyOfRange(head, head + piece) + file.copyOfRange(head + 2 * piece, file.size)
        assertEquals(Why.DAMAGED, why(swapped))
        assertEquals(Why.DAMAGED, why(file.copyOf().also { it[12] = 127 })) // two billion rounds
    }

    @Test
    fun `the same input gives the same bytes on every phone`() {
        val out = ByteArrayOutputStream()
        BackupFile.write(ByteArrayInputStream("Tk 60".toByteArray()), out, key, 1_800_000_000_000) { n -> ByteArray(n) { 7 } }
        assertEquals("544b4201000001a3185c5000000003e8000102030405060708090a0b0c0d0e0f0707070707070707070707074f30a69b358cf4bd1c68bc838d2825a1e5f9f2268da31660e9996740bb685c87ba60179ad2a8cc47d4a8597dc9028f9964239956044dec1bdef263d8c1a8de6a6971533a3f", out.toByteArray().joinToString("") { "%02x".format(it) })
    }

    @Test
    fun `R48 a restore brings everything back`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val settings = ownSettings()
        var db = AppDb.open(app)
        val backups = Backups(app, db, settings) { SecretKeySpec(ByteArray(32) { 3 }, "AES") }
        assertNull(backups.key())
        backups.setPassword("rickshaw 60")
        val dao = db.dao()
        val cash = dao.insertAccount(AccountRow(kind = "cash", senderId = "", currency = "BDT"))
        fun spend(minor: Long, at: Long) = EntryRow(accountId = cash, direction = Direction.OUT, type = EntryKind.CASH_SPEND, amountMinor = minor, currency = "BDT", occurredAt = at, source = "hand")
        dao.insertEntry(spend(6_000, 1))
        fun sms(status: String) = SmsRow(fingerprint = status, sender = "bKash", senderId = "bkash", body = "body of $status", sentAt = 1, receivedAt = 1, status = status, statusAt = 1, readByVersion = "1")
        listOf("unread", "ignored", "fake").forEach { dao.insertSms(sms(it)) }
        dao.insertSms(sms("ignored").copy(fingerprint = "dropped", reason = EntryWriter.DISMISSED))
        settings.setMonthWay(MonthWay.PAYDAY)
        settings.setBank("nagad", false)
        settings.setPin("1111")
        settings.caughtUpTo(500_000_000)

        val file = ByteArrayOutputStream().also { backups.make(backups.key()!!, it, "bn") }.toByteArray()

        // Since then
        dao.insertEntry(spend(9_900, 2))
        settings.setMonthWay(MonthWay.CALENDAR)
        settings.setPin("2222")
        assertThrows(BackupProblem::class.java) { runBlocking { backups.open(ByteArrayInputStream(file), "wrong") } }
        assertEquals(2, dao.byHand().size)
        assertEquals(1, backups.open(ByteArrayInputStream(file), "rickshaw 60"))
        backups.restore("rickshaw 60")
        db.close()

        Backups.takeRestored(app, settings)
        db = AppDb.open(app)
        assertEquals(listOf(6_000L), db.dao().byHand().map { it.amountMinor })
        assertEquals(listOf(1, 1, 0), listOf("unread", "ignored", "fake").map { db.dao().smsWith(it).size })
        assertEquals(MonthWay.PAYDAY, settings.monthWay.first())
        assertEquals(setOf("nagad"), settings.banksOff.first())
        assertEquals(500_000_000L - 24 * 60 * 60_000, settings.smsCaughtUpTo())
        assertTrue("this phone's PIN stays", settings.tryPin("2222"))
        assertEquals("bn", settings.takeLanguage())
        assertNull(settings.takeLanguage())
        assertFalse(File(app.filesDir, "restore").exists())
        db.close()
    }

    @Test
    fun `R75 a restore keeps this phone's hidden accounts hidden, whatever the backup numbers them`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        suspend fun AppDb.own(sender: String, tail: String = "") = dao().insertAccount(AccountRow(kind = if (tail.isEmpty()) "wallet" else "bank", senderId = sender, numberTail = tail, currency = "BDT"))
        suspend fun AppDb.names(ids: Set<Long>) = dao().accounts().first().filter { it.id in ids }.map { it.senderId }.toSet()
        // The other phone: DBBL is 2 there and bKash 1
        var db = AppDb.open(app)
        val theirs = ownSettings()
        listOf(db.own("bkash"), db.own("dbbl", "3752"), db.own("upay")).let { theirs.hideAccount(it[2], true) }
        val file = ByteArrayOutputStream().also { Backups(app, db, theirs) { SecretKeySpec(ByteArray(32) { 3 }, "AES") }.run { dropPassword(); make(key()!!, it, "en") } }.toByteArray()
        db.close()
        app.deleteDatabase("taka-kothay.db")

        // This one: bKash is 2, and Nagad isn't in the backup
        db = AppDb.open(app)
        val here = ownSettings()
        db.own("dbbl", "3752")
        listOf(db.own("bkash"), db.own("nagad")).forEach { here.hideAccount(it, true) }
        val backups = Backups(app, db, here) { SecretKeySpec(ByteArray(32) { 4 }, "AES") }
        val part = File(app.filesDir, "restore.part")
        backups.open(ByteArrayInputStream(file), "")
        assertTrue(part.exists())
        Backups.takeRestored(app, here)
        assertFalse("a cancelled one leaves nothing", part.exists())

        backups.open(ByteArrayInputStream(file), "")
        backups.restore(null)
        db.close()
        Backups.takeRestored(app, here)
        db = AppDb.open(app)
        assertEquals(setOf("bkash", "nagad", "upay"), db.names(here.hiddenAccounts.first()))
        assertEquals("none twice", 4, db.dao().accounts().first().size)
        db.close()
    }

    @Test
    fun `R56 without a password anyone's phone opens it, and your receipt photos come along if you chose so`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val settings = ownSettings()
        val photos = Photos(app.filesDir)
        val name = "0f8fad5b-d9cb-469f-a165-70867728950e.jpg"
        photos.place(name)!!.writeText("a receipt")
        var db = AppDb.open(app)
        val backups = Backups(app, db, settings) { SecretKeySpec(ByteArray(32) { 3 }, "AES") }
        val cash = db.dao().insertAccount(AccountRow(kind = "cash", senderId = "", currency = "BDT"))
        db.dao().insertEntry(EntryRow(accountId = cash, direction = Direction.OUT, type = EntryKind.CASH_SPEND, amountMinor = 6_000, currency = "BDT", occurredAt = 1, source = "hand", photoFile = name))
        backups.setPassword("rickshaw 60")
        assertFalse(BackupFile.isOpen(ByteArrayInputStream(ByteArrayOutputStream().also { backups.make(backups.key()!!, it, "bn") }.toByteArray())))
        backups.dropPassword()
        assertNull("the old one is gone from this phone", settings.backupKey.first())
        suspend fun file() = ByteArrayOutputStream().also { backups.make(backups.key()!!, it, "bn") }.toByteArray()
        val without = file()
        settings.setBackupPhotos(true)
        val with = file()
        assertTrue(BackupFile.isOpen(ByteArrayInputStream(with)))
        assertEquals("a cut one is still caught", Why.DAMAGED, assertThrows(BackupProblem::class.java) { runBlocking { backups.open(ByteArrayInputStream(with.copyOf(with.size - 1)), "") } }.why)

        // On a new phone
        val fresh = ownSettings()
        for ((made, came) in listOf(without to false, with to true)) {
            photos.file(name)?.delete()
            val there = Backups(app, db, fresh) { SecretKeySpec(ByteArray(32) { 4 }, "AES") }
            there.open(ByteArrayInputStream(made), "")
            there.restore(null)
            db.close()
            Backups.takeRestored(app, fresh)
            db = AppDb.open(app)
            assertEquals(listOf(6_000L), db.dao().byHand().map { it.amountMinor })
            assertEquals(came, photos.file(name)?.readText() == "a receipt")
            assertTrue("it goes on without one", fresh.backupOpen.first())
        }
        assertNull("no name of ours", photos.place("../settings.jpg"))
        db.close()
    }

    @Test
    fun `a backup with a trigger or a view is refused, and nothing changes`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val db = AppDb.open(app)
        val backups = Backups(app, db, ownSettings()) { SecretKeySpec(ByteArray(32) { 3 }, "AES") }
        val cash = db.dao().insertAccount(AccountRow(kind = "cash", senderId = "", currency = "BDT"))
        db.dao().insertEntry(EntryRow(accountId = cash, direction = Direction.OUT, type = EntryKind.CASH_SPEND, amountMinor = 6_000, currency = "BDT", occurredAt = 1, source = "hand"))
        val made = open(ByteArrayOutputStream().also { backups.make(key, it, "en") }.toByteArray())
        /** The same backup, after someone ran [sql] in its database. */
        fun changed(vararg sql: String): ByteArray {
            val file = File(app.cacheDir, "changed.db")
            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { to ->
                ZipInputStream(ByteArrayInputStream(made)).use { z ->
                    generateSequence { z.nextEntry }.forEach { e ->
                        to.putNextEntry(ZipEntry(e.name))
                        if (e.name == "taka-kothay.db") {
                            file.writeBytes(z.readBytes())
                            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { d -> sql.forEach(d::execSQL) }
                            to.write(file.readBytes())
                        } else z.copyTo(to)
                    }
                }
            }
            return lock(out.toByteArray())
        }
        backups.open(ByteArrayInputStream(changed()), "rickshaw 60") // packed again it's still fine
        val trigger = "CREATE TRIGGER t AFTER INSERT ON entry BEGIN DELETE FROM entry; END"
        val renamed = arrayOf(trigger, "PRAGMA writable_schema = ON", "UPDATE sqlite_master SET type = 'Trigger' WHERE type = 'trigger'")
        for (sql in listOf(arrayOf(trigger), arrayOf("CREATE VIEW v AS SELECT * FROM entry"), renamed)) {
            val e = assertThrows(sql.last(), BackupProblem::class.java) { runBlocking { backups.open(ByteArrayInputStream(changed(*sql)), "rickshaw 60") } }
            assertEquals(Why.DAMAGED, e.why)
            assertEquals(listOf(6_000L), db.dao().byHand().map { it.amountMinor })
            assertFalse("nothing waits to be restored", File(app.filesDir, "restore.part").exists())
        }
        db.close()
    }
}
