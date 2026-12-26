package io.github.wahidalways.takakothay.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Receipt photos (R41), small ones, in a folder only the app sees. An entry keeps the name of its own. */
class Photos(files: File) {
    private val folder = File(files, "receipts")

    /** The photo of this [name], or null when there's none here: a backup can come without them. */
    fun file(name: String): File? = name.takeIf(NAME::matches)?.let { File(folder, it) }?.takeIf { it.isFile }

    /** Where one of this [name] goes, or null when that's no name of ours. */
    fun place(name: String): File? = name.takeIf(NAME::matches)?.let { folder.mkdirs(); File(folder, it) }

    fun all(): List<File> = folder.listFiles { f -> NAME.matches(f.name) }.orEmpty().toList()

    /** A small copy of [from], the right way up, and its name. It carries nothing of where or when it was taken. */
    suspend fun keep(resolver: ContentResolver, from: Uri): String = withContext(Dispatchers.IO) {
        fun <T> read(use: (java.io.InputStream) -> T): T = (resolver.openInputStream(from) ?: throw IOException("no stream")).use(use)
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read { BitmapFactory.decodeStream(it, null, size) }
        val long = max(size.outWidth, size.outHeight)
        if (long <= 0) throw IOException("no picture")
        val options = BitmapFactory.Options().apply { inSampleSize = generateSequence(1) { it * 2 }.first { long / (it * 2) < SIDE } }
        val big = read { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("no picture")
        val turn = when (runCatching { read { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrDefault(1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val less = (SIDE.toFloat() / max(big.width, big.height)).coerceAtMost(1f)
        val small = Bitmap.createBitmap(big, 0, 0, big.width, big.height, Matrix().apply { setScale(less, less); postRotate(turn) }, true)
        val name = "${UUID.randomUUID()}.jpg"
        val to = place(name) ?: throw IOException("no place")
        try {
            to.outputStream().use { if (!small.compress(Bitmap.CompressFormat.JPEG, 80, it)) throw IOException("not kept") }
        } catch (e: IOException) {
            to.delete()
            throw e
        }
        name
    }

    /** Takes away what no entry has any more. One from the last day may be waiting for its entry to be saved. */
    fun clear(kept: Collection<String>, now: Long = System.currentTimeMillis()) = all().filter { it.name !in kept && now - it.lastModified() > DAY }.forEach { it.delete() }

    private companion object {
        /** The words on a long receipt can still be read. */
        const val SIDE = 1600
        const val DAY = 24 * 60 * 60_000L
        val NAME = Regex("""[0-9a-f-]{36}\.jpg""")
    }
}
