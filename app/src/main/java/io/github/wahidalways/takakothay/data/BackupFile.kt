package io.github.wahidalways.takakothay.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Why a backup can't be opened. */
class BackupProblem(val why: Why) : IOException(why.name) {
    enum class Why { NOT_A_BACKUP, NEWER_APP, WRONG_PASSWORD, DAMAGED }
}

/** A password made into a key, with what makes the same one from it again. */
class BackupKey(val secret: ByteArray, val salt: ByteArray, val rounds: Int)

/**
 * The locked backup file (R56; 07 section 7): a header anyone can read, then what's inside in 1 MB pieces, each
 * encrypted and checked. The header is TKB, the format, when it was made, the rounds and salt that make the password's
 * key, and the file's own key locked with that one. A piece's nonce is its number and whether it's the last, so none
 * can be swapped, dropped or cut off.
 */
object BackupFile {
    const val ROUNDS = 600_000
    /** Of a file without a password. It's locked all the same, with a word everyone knows, so one that's changed or cut is still refused. */
    private const val OPEN_ROUNDS = 1
    private const val OPEN_WORD = "open"
    private const val FORMAT = 1
    private const val PIECE = 1 shl 20
    private const val TAG = 16
    private const val OPEN = 3 + 1 + 8 + 4 + 16 + 12
    private const val HEAD = OPEN + 32 + TAG
    /** A made-up file could ask for so many that the phone never finishes. */
    private const val MOST_ROUNDS = 10_000_000

    fun key(password: String, salt: ByteArray = random(16), rounds: Int = ROUNDS): BackupKey {
        // য় typed on another keyboard can be two letters instead of one
        val same = Normalizer.normalize(password, Normalizer.Form.NFC).toCharArray()
        return BackupKey(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(same, salt, rounds, 256)).encoded, salt, rounds)
    }

    /** For a file that anyone can open (owner, 26 Dec). */
    fun openKey(): BackupKey = key(OPEN_WORD, rounds = OPEN_ROUNDS)

    /** [random] is only given by the test that checks every byte. */
    fun write(from: InputStream, to: OutputStream, key: BackupKey, madeAt: Long, random: (Int) -> ByteArray = ::random) {
        val fileKey = random(32)
        val nonce = random(12)
        val open = ByteBuffer.allocate(OPEN).put("TKB".toByteArray()).put(FORMAT.toByte()).putLong(madeAt).putInt(key.rounds).put(key.salt).put(nonce).array()
        val head = open + cipher(Cipher.ENCRYPT_MODE, key.secret, nonce, open).doFinal(fileKey)
        to.write(head)
        pieces(from, PIECE) { bytes, n, last -> to.write(cipher(Cipher.ENCRYPT_MODE, fileKey, nonce(n, last), head).doFinal(bytes)) }
    }

    /** When it was made, which needs no password. */
    fun madeAt(from: InputStream): Long = head(from).getLong(4)

    /** Whether it opens without a password. */
    fun isOpen(from: InputStream): Boolean = head(from).getInt(12) == OPEN_ROUNDS

    /** Throws [BackupProblem]. What's written to [to] can be used only once this returns, as the last piece may be the bad one. */
    fun read(from: InputStream, password: String, to: OutputStream) {
        val head = head(from)
        val rounds = head.getInt(12)
        if (rounds !in 1..MOST_ROUNDS) throw BackupProblem(BackupProblem.Why.DAMAGED)
        val all = head.array()
        val key = key(if (rounds == OPEN_ROUNDS) OPEN_WORD else password, all.copyOfRange(16, 32), rounds)
        val fileKey = try {
            cipher(Cipher.DECRYPT_MODE, key.secret, all.copyOfRange(32, OPEN), all.copyOf(OPEN)).doFinal(all, OPEN, HEAD - OPEN)
        } catch (e: GeneralSecurityException) {
            throw BackupProblem(BackupProblem.Why.WRONG_PASSWORD)
        }
        pieces(from, PIECE + TAG) { bytes, n, last ->
            to.write(
                try {
                    cipher(Cipher.DECRYPT_MODE, fileKey, nonce(n, last), all).doFinal(bytes)
                } catch (e: GeneralSecurityException) {
                    throw BackupProblem(BackupProblem.Why.DAMAGED)
                },
            )
        }
    }

    private fun head(from: InputStream): ByteBuffer {
        val head = from.upTo(HEAD)
        if (head.size < HEAD || String(head, 0, 3, Charsets.ISO_8859_1) != "TKB") throw BackupProblem(BackupProblem.Why.NOT_A_BACKUP)
        if (head[3].toInt() != FORMAT) throw BackupProblem(BackupProblem.Why.NEWER_APP)
        return ByteBuffer.wrap(head)
    }

    /** One ahead, so the last one is known as the last. Nothing at all is one empty piece. */
    private fun pieces(from: InputStream, size: Int, each: (ByteArray, n: Int, last: Boolean) -> Unit) {
        var now = from.upTo(size)
        var n = 0
        while (true) {
            val next = from.upTo(size)
            each(now, n++, next.isEmpty())
            if (next.isEmpty()) return
            now = next
        }
    }

    /** [n] bytes, or fewer at the end. */
    private fun InputStream.upTo(n: Int): ByteArray {
        val out = ByteArrayOutputStream(minOf(n, PIECE + TAG))
        val buffer = ByteArray(64 * 1024)
        while (out.size() < n) {
            val got = read(buffer, 0, minOf(buffer.size, n - out.size()))
            if (got < 0) break
            out.write(buffer, 0, got)
        }
        return out.toByteArray()
    }

    private fun nonce(n: Int, last: Boolean) = ByteBuffer.allocate(12).putInt(7, n).put(11, if (last) 1 else 0).array()

    private fun cipher(mode: Int, key: ByteArray, nonce: ByteArray, alsoChecked: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG * 8, nonce))
        updateAAD(alsoChecked)
    }

    private fun random(n: Int) = ByteArray(n).also { SecureRandom().nextBytes(it) }
}
