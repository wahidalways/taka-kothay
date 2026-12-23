package io.github.wahidalways.takakothay.data

import java.io.File
import java.io.IOException

/** Where the database waits while an update changes it (08, Q6). */
internal fun upgradeCopy(db: File) = File("${db.path}-before-upgrade")

/**
 * Copies the database aside before Room brings it up to [version]. A copy already there stays: it's from before an
 * upgrade that failed. The version in the file can lag behind the side file's, so at worst a copy is made for nothing.
 */
internal fun copyBeforeUpgrade(db: File, version: Int) {
    val copy = upgradeCopy(db)
    if (copy.exists() || !db.exists() || versionOf(db) !in 1 until version) return
    // Under another name until it's whole, so a phone that dies halfway doesn't leave half a copy
    val making = File("${copy.path}.part").apply { deleteRecursively() }
    if (!making.mkdirs()) throw IOException("no folder for the copy")
    for (end in listOf("", "-wal", "-shm")) File(db.path + end).let { if (it.exists()) it.copyTo(File(making, it.name)) }
    if (!making.renameTo(copy)) throw IOException("the copy wasn't kept")
}

/** SQLite keeps the database's version (user_version) in bytes 60 to 63 of the file; 0 for a file too short to have one. */
internal fun versionOf(db: File): Int = db.inputStream().use { file ->
    val head = ByteArray(64)
    if (file.read(head) < head.size) 0 else (60..63).fold(0) { sum, i -> sum shl 8 or (head[i].toInt() and 0xff) }
}
