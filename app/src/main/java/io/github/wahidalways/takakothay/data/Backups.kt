package io.github.wahidalways.takakothay.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.app.LocaleManagerCompat
import io.github.wahidalways.takakothay.core.dhakaDate
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.time.Instant
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException

/** Makes and restores backups (R48, R56). [phoneKey] keeps the password's key safe on this phone. */
class Backups(private val context: Context, private val db: AppDb, private val settings: Settings, private val phoneKey: () -> SecretKey = ::phoneKey) {
    private val one = Mutex()

    /** Kept as a key only, never the password (07 section 7). */
    suspend fun setPassword(password: String) = withContext(Dispatchers.Default) {
        val key = BackupFile.key(password)
        val lock = Cipher.getInstance(AES).apply { init(Cipher.ENCRYPT_MODE, phoneKey()) }
        settings.setBackupKey(listOf(key.rounds.toString(), text(key.salt), text(lock.iv), text(lock.doFinal(key.secret))).joinToString(":"))
    }

    /** From now on none is asked for. */
    suspend fun dropPassword() = settings.setBackupOpen()

    /** Null until you chose a password or none, and when the phone lost its own key, so the app asks again. */
    suspend fun key(): BackupKey? = withContext(Dispatchers.Default) {
        val (rounds, salt, iv, locked) = settings.backupKey.first()?.split(':') ?: return@withContext if (settings.backupOpen.first()) BackupFile.openKey() else null
        try {
            val lock = Cipher.getInstance(AES).apply { init(Cipher.DECRYPT_MODE, phoneKey(), GCMParameterSpec(128, bytes(iv))) }
            BackupKey(lock.doFinal(bytes(locked)), bytes(salt), rounds.toInt())
        } catch (e: GeneralSecurityException) {
            null
        }
    }

    /** Your entries' receipt photos, those of Recently deleted's too. */
    suspend fun photos(): List<File> = db.dao().photos().mapNotNull(Photos(context.filesDir)::file)

    /** Everything R48 names, locked, into [to], and when. Receipt photos too if you chose so and [photos]. [language] is the app's own, or empty when it follows the phone. */
    suspend fun make(key: BackupKey, to: OutputStream, language: String = LocaleManagerCompat.getApplicationLocales(context).toLanguageTags(), photos: Boolean = true) = withContext(Dispatchers.IO) {
        one.withLock {
            val now = System.currentTimeMillis()
            val copy = File(context.cacheDir, "backup.db")
            val zip = File(context.cacheDir, "backup.zip")
            try {
                copyDb(copy)
                ZipOutputStream(zip.outputStream()).use { z ->
                    z.putNextEntry(ZipEntry(DB))
                    copy.inputStream().use { it.copyTo(z) }
                    z.putNextEntry(ZipEntry(SETTINGS))
                    z.write(settings.forBackup(language, now).toByteArray())
                    if (photos && settings.backupPhotos.first()) photos().forEach { f ->
                        z.putNextEntry(ZipEntry(PHOTOS + f.name))
                        f.inputStream().use { it.copyTo(z) }
                    }
                }
                zip.inputStream().use { BackupFile.write(it, to, key, now) }
                to.flush()
            } finally {
                SQLiteDatabase.deleteDatabase(copy)
                zip.delete()
            }
            now
        }
    }

    /** Only the main file is copied, so what SQLite keeps beside it goes in first, and nothing may be written meanwhile. */
    private fun copyDb(to: File) {
        SQLiteDatabase.deleteDatabase(to)
        val live = db.openHelper.writableDatabase
        val file = File(live.path ?: throw IOException("no database file"))
        val done = (1..20).any {
            live.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            live.beginTransactionNonExclusive()
            try {
                (File(file.path + "-wal").length() == 0L).also { if (it) file.copyTo(to, overwrite = true) }
            } finally {
                live.endTransaction()
            }
        }
        if (!done) throw IOException("the database stayed busy")
        // Codes and scam SMS have no place in a file that travels (08). A money SMS that's in no entry goes along, or it would be
        // read again and counted. VACUUM, as a deleted row's text stays in the file
        SQLiteDatabase.openDatabase(to.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("DELETE FROM sms_message WHERE status = 'fake' OR status = 'ignored' AND reason NOT IN (?, ?)", arrayOf(EntryWriter.DUPLICATE, EntryWriter.DISMISSED))
            it.execSQL("VACUUM")
        }
    }

    /**
     * Opens [from] and checks all of it, without touching what's in the app. Says how many entries you added by hand
     * aren't in it. Throws [BackupProblem], or [IOException] when the file can't be read. [restore] then takes it.
     */
    suspend fun open(from: InputStream, password: String): Int = withContext(Dispatchers.IO) {
        one.withLock {
            val part = part(context).apply { deleteRecursively(); if (!mkdirs()) throw IOException("no folder") }
            context.deleteDatabase(TRYING)
            try {
                val zip = File(part, "backup.zip")
                zip.outputStream().use { BackupFile.read(from, password, it) }
                val trying = context.getDatabasePath(TRYING).apply { parentFile?.mkdirs() }
                ZipInputStream(zip.inputStream()).use { z ->
                    generateSequence { z.nextEntry }.forEach { e ->
                        val to = when (e.name) { DB -> trying; SETTINGS -> File(part, SETTINGS); else -> photoIn(part, e.name) ?: return@forEach }
                        to.outputStream().use { z.copyTo(it) }
                    }
                }
                zip.delete()
                if (!trying.exists() || !File(part, SETTINGS).exists()) throw BackupProblem(BackupProblem.Why.DAMAGED)
                versionOf(trying).let { if (it > VERSION) throw BackupProblem(BackupProblem.Why.NEWER_APP) else if (it < 1) throw BackupProblem(BackupProblem.Why.DAMAGED) }
                if (runsItsOwn(trying)) throw BackupProblem(BackupProblem.Why.DAMAGED)
                try {
                    settings.read(File(part, SETTINGS).readText())
                } catch (e: JSONException) {
                    throw BackupProblem(BackupProblem.Why.DAMAGED)
                }
                val theirs = try {
                    // An older one goes through the same steps as an app update (Q6)
                    val old = AppDb.open(context, TRYING)
                    try {
                        old.query("PRAGMA quick_check", null).use { if (!it.moveToFirst() || it.getString(0) != "ok") throw BackupProblem(BackupProblem.Why.DAMAGED) }
                        old.dao().byHand()
                    } finally {
                        old.close()
                    }
                } catch (e: RuntimeException) {
                    throw BackupProblem(BackupProblem.Why.DAMAGED)
                }
                trying.copyTo(File(part, DB))
                (db.dao().byHand() - theirs.toSet()).size
            } catch (e: Throwable) {
                part.deleteRecursively()
                throw e
            } finally {
                context.deleteDatabase(TRYING)
            }
        }
    }

    /** Whether [db] has more than tables and indexes, or can't be read. The app makes no trigger and no view, so someone put them there, and they'd run once Room opens it. Not a search for those two: SQLite runs one filed as 'Trigger' as well. */
    private fun runsItsOwn(db: File): Boolean = try {
        SQLiteDatabase.openDatabase(db.path, null, SQLiteDatabase.OPEN_READWRITE).use { d ->
            d.rawQuery("SELECT 1 FROM sqlite_master WHERE type IS NULL OR type NOT IN ('table', 'index') OR sql NOT GLOB 'CREATE TABLE *' AND sql NOT GLOB 'CREATE INDEX *' AND sql NOT GLOB 'CREATE UNIQUE INDEX *'", null).use { it.moveToFirst() }
        }
    } catch (e: SQLiteException) {
        true
    }

    /**
     * What [open] checked takes the app's place the next time it starts, which must be now: see [takeRestored].
     * A phone without a backup password goes on with this one, or its nightly copies would stop unseen (my call). [password] is null for a file without one.
     */
    suspend fun restore(password: String?) {
        if (key() == null) if (password == null) dropPassword() else setPassword(password)
        val ready = ready(context).apply { deleteRecursively() }
        keepHidden(part(context))
        if (!part(context).renameTo(ready)) throw IOException("not kept")
    }

    /**
     * An account hidden on this phone stays hidden, or a restore would show it without the PIN (R75). The backup numbers
     * its accounts its own way, so it's found by sender and number, and one the backup hasn't got is added for its next SMS.
     */
    private suspend fun keepHidden(part: File) {
        val here = settings.hiddenAccounts.first()
        val rows = db.dao().accounts().first().filter { it.id in here }
        if (rows.isEmpty()) return
        val ids = SQLiteDatabase.openDatabase(File(part, DB).path, null, SQLiteDatabase.OPEN_READWRITE).use { theirs ->
            rows.map { a ->
                // The same SIM first: another phone numbers them anew
                theirs.rawQuery("SELECT id FROM account WHERE senderId = ? AND kind = ? AND numberTail = ? ORDER BY subId = ? DESC LIMIT 1", arrayOf(a.senderId, a.kind, a.numberTail, a.subId))
                    .use { if (it.moveToFirst()) it.getLong(0) else null }
                    ?: theirs.insertOrThrow("account", null, ContentValues().apply {
                        put("kind", a.kind); put("senderId", a.senderId); put("numberTail", a.numberTail); put("subId", a.subId)
                        put("name", a.name); put("currency", a.currency); put("isOwn", a.isOwn); put("noSalaryQuestion", a.noSalaryQuestion)
                    })
            }
        }
        File(part, SETTINGS).run { writeText(settings.alsoHiding(readText(), ids)) }
    }

    companion object {
        private const val AES = "AES/GCM/NoPadding"
        private const val DB = "taka-kothay.db"
        private const val SETTINGS = "settings.json"
        private const val PHOTOS = "receipts/"
        private const val TRYING = "restoring.db"

        /** Where a photo of the backup waits, or null when [name] isn't one of ours: a made-up name could lead out of the folder. */
        private fun photoIn(part: File, name: String): File? = name.takeIf { it.startsWith(PHOTOS) }?.removePrefix(PHOTOS)?.let { Photos(part).place(it) }

        fun fileName(now: Instant = Instant.now()) = "TakaKothay-${now.dhakaDate()}.tkb"

        private fun part(context: Context) = File(context.filesDir, "restore.part")
        private fun ready(context: Context) = File(context.filesDir, "restore")

        /**
         * Puts a restored backup in place, before anything opens the database. Copied, and the folder goes last, so a
         * phone that dies halfway does it all again. The lock and the backup password stay this phone's.
         * shortcut: Android numbers SIMs anew on another phone, so someone with two numbers at one sender gets new accounts there; ask which is which (07 decision 2) when that happens to someone.
         */
        suspend fun takeRestored(context: Context, settings: Settings) {
            part(context).deleteRecursively() // what a restore you cancelled had opened
            val from = ready(context)
            if (!from.exists()) return
            val db = context.getDatabasePath(DB)
            context.deleteDatabase(DB)
            upgradeCopy(db).deleteRecursively()
            db.parentFile?.mkdirs()
            File(from, DB).copyTo(db, overwrite = true)
            Photos(from).all().forEach { f -> Photos(context.filesDir).place(f.name)?.let { f.copyTo(it, overwrite = true) } }
            settings.fromBackup(File(from, SETTINGS).readText())
            from.deleteRecursively()
        }

        private fun text(b: ByteArray) = Base64.getEncoder().encodeToString(b)
        private fun bytes(s: String) = Base64.getDecoder().decode(s)
    }
}

/** A key that can't leave this phone. It works while the phone is locked, as the nightly backup needs. */
private fun phoneKey(): SecretKey = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey("backup", null) as? SecretKey
    ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
        init(
            KeyGenParameterSpec.Builder("backup", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build(),
        )
    }.generateKey()
