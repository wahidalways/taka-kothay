package io.github.wahidalways.takakothay.data

import android.app.KeyguardManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import android.util.Log
import androidx.annotation.RequiresApi
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class Copy(val uri: Uri, val name: String)

/** The folder the nightly copies stand in. It lists only those, newest first, never a backup you saved yourself. */
interface Shelf {
    fun copies(): List<Copy>

    /** Leaves nothing behind when [write] fails: half a file would look like a backup. */
    suspend fun add(name: String, write: suspend (OutputStream) -> Unit)
    fun remove(copy: Copy)
}

/** The backup that makes itself (R62): once a day, the last 7 kept. */
class Nightly(private val settings: Settings, private val backups: Backups, private val files: File, private val shelf: suspend () -> Shelf?) {
    constructor(context: Context, settings: Settings, backups: Backups) : this(settings, backups, context.filesDir, { context.shelf(settings) })

    // The midnight job and an open app may both try
    private val one = Mutex()

    /** On, with a password or your word that none is needed, and a folder it can use. */
    suspend fun isOn() = settings.backupDaily.first() && backups.key() != null && hasFolder()

    /** Android 8 and 9 ask you for the folder, and you can take it back. */
    suspend fun hasFolder() = shelf() != null

    suspend fun copies(): List<Copy> = withContext(Dispatchers.IO) { runCatching { shelf()?.copies() }.getOrNull().orEmpty() }

    /** Makes today's copy unless there was a backup today; [again] makes one anyway. False when it should have and couldn't. */
    suspend fun run(again: Boolean = false, now: Instant = Instant.now()): Boolean = withContext(Dispatchers.IO) {
        one.withLock {
            if (!settings.backupDaily.first()) return@withLock true
            // A last backup in the future is from a clock that was wrong, and doesn't stop them
            if (!again && Instant.ofEpochMilli(settings.lastBackup.first()).dhakaDate() == now.dhakaDate()) return@withLock true
            try {
                val key = backups.key() ?: return@withLock false
                val shelf = shelf() ?: return@withLock false
                val before = shelf.copies()
                val name = "$NIGHTLY${now.dhakaDate()}.tkb"
                val whole = File(files, "nightly.part")
                try {
                    val at = whole.outputStream().use { backups.make(key, it) }
                    shelf.add(if (before.none { it.name == name }) name else "$NIGHTLY${now.dhakaDate()}-${now.dhakaTime().toString().take(5).replace(":", "")}.tkb") { to -> whole.inputStream().use { it.copyTo(to) } }
                    settings.setLastBackup(at)
                    // With no password too (owner, 26 Dec): Android takes it only where it locks it with the screen lock first
                    if (settings.googleCopy.first()) googleCopy(files).let { to ->
                        // Android carries up to 25 MB, so that one goes without receipt photos (R41)
                        if (settings.backupPhotos.first()) whole.outputStream().use { backups.make(key, it, photos = false) }
                        to.parentFile?.mkdirs()
                        if (!whole.renameTo(to)) throw IOException("no Google copy")
                    }
                } finally {
                    whole.delete()
                }
                // Only once the new one stands
                before.drop(KEEP - 1).forEach(shelf::remove)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("TakaKothay", "nightly: ${e.javaClass.name}")
                false
            }
        }
    }

    /** Off takes the file away too, so the next time Android backs up, Google's goes as well. */
    suspend fun setGoogleCopy(on: Boolean) {
        settings.setGoogleCopy(on)
        if (!on) one.withLock { googleCopy(files).delete() }
    }

    /** R61: 30 days without a backup, then once every 30 days. The first count starts the first time it's asked. */
    suspend fun reminderDue(now: Long = System.currentTimeMillis()): Boolean {
        val since = maxOf(settings.lastBackup.first(), settings.lastBackupReminder.first())
        if (since == 0L) settings.setLastBackupReminder(now)
        return since != 0L && now - since !in 0..<REMIND_AFTER
    }

    companion object {
        const val KEEP = 7

        /** The one file Android's own backup carries (res/xml/google_copy_*). On a new install it's here before the first open. */
        fun googleCopy(files: File) = File(files, "google-copy/latest")

        /** Only where Android locks its backups with the screen lock. Whether that backup is on at all, an app can't see. */
        fun canGoogleCopy(context: Context) = Build.VERSION.SDK_INT >= 28 && context.getSystemService(KeyguardManager::class.java).isDeviceSecure
        private const val REMIND_AFTER = 30 * 24 * 60 * 60_000L
    }
}

/** Not the name of a backup you save yourself, so clearing out old copies can never take one of those (my call). */
private const val NIGHTLY = "TakaKothay-nightly-"
private const val TYPE = "application/octet-stream"

private suspend fun Context.shelf(settings: Settings): Shelf? = if (Build.VERSION.SDK_INT >= 29) DocumentsShelf(this) else
    settings.backupFolder.first()?.let(Uri::parse)?.takeIf { folder -> contentResolver.persistedUriPermissions.any { it.uri == folder && it.isWritePermission } }?.let { ChosenShelf(this, it) }

/** `Documents/Taka Kothay`. Android shows an app only the files it made, so copies from before a reinstall stay until you delete them. */
@RequiresApi(29)
private class DocumentsShelf(context: Context) : Shelf {
    private val resolver = context.contentResolver
    private val all = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    override fun copies() = buildList {
        resolver.query(all, arrayOf(MediaColumns._ID, MediaColumns.DISPLAY_NAME), "${MediaColumns.RELATIVE_PATH} = ? AND ${MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf(PATH, "$NIGHTLY%"), "${MediaColumns._ID} DESC")
            ?.use { while (it.moveToNext()) add(Copy(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY, it.getLong(0)), it.getString(1))) }
    }

    override suspend fun add(name: String, write: suspend (OutputStream) -> Unit) {
        // Pending: other apps don't see it until it's whole
        val new = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, name)
            put(MediaColumns.MIME_TYPE, TYPE)
            put(MediaColumns.RELATIVE_PATH, PATH)
            put(MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(all, new) ?: throw IOException("no file")
        whole({ resolver.delete(uri, null, null) }) {
            (resolver.openOutputStream(uri, "w") ?: throw IOException("no stream")).use { write(it) }
            if (resolver.update(uri, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null) == 0) throw IOException("not kept")
        }
    }

    override fun remove(copy: Copy) { resolver.delete(copy.uri, null, null) }

    private companion object { const val PATH = "Documents/Taka Kothay/" }
}

/** The folder you chose, on Android 8 and 9. */
private class ChosenShelf(context: Context, private val tree: Uri) : Shelf {
    private val resolver = context.contentResolver
    private val id = DocumentsContract.getTreeDocumentId(tree)

    override fun copies(): List<Copy> = buildList {
        // This kind of query can't filter or sort
        resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_LAST_MODIFIED), null, null, null)?.use {
            while (it.moveToNext()) if (it.getString(1).startsWith(NIGHTLY)) add(it.getLong(2) to Copy(DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0)), it.getString(1)))
        }
    }.sortedByDescending { it.first }.map { it.second }

    override suspend fun add(name: String, write: suspend (OutputStream) -> Unit) {
        val uri = DocumentsContract.createDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id), TYPE, name) ?: throw IOException("no file")
        whole({ DocumentsContract.deleteDocument(resolver, uri) }) { (resolver.openOutputStream(uri, "w") ?: throw IOException("no stream")).use { write(it) } }
    }

    override fun remove(copy: Copy) { DocumentsContract.deleteDocument(resolver, copy.uri) }
}

private suspend fun whole(drop: () -> Unit, write: suspend () -> Unit) = try {
    write()
} catch (e: Throwable) {
    runCatching(drop)
    throw e
}
