package io.github.wahidalways.takakothay.data

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** The lock as set in Settings (R43). [pin] is the PIN's salted hash, empty when the lock is off. */
data class LockSetup(val pin: String?, val fingerprint: Boolean, val afterSeconds: Int)

/** Whether the app is open now. Only in memory, so a new start is locked. */
class Lock(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private var opened by mutableStateOf(false)
    private var leftAt by mutableStateOf<Long?>(null)

    fun open() { opened = true; leftAt = null }

    /** The last screen left; the time away counts from here. */
    fun left() { leftAt = clock() }

    /** Read while drawing too, so coming back too late never shows a frame of the content. */
    fun isOpen(afterSeconds: Int): Boolean = opened && leftAt.let { it == null || clock() - it < afterSeconds * 1000L }

    fun back(afterSeconds: Int) { opened = isOpen(afterSeconds); leftAt = null }
}

/** A PIN scrambled one way: "rounds:salt:hash". Four digits can be guessed by trying them all, so it's the app's own folder that keeps the hash safe. */
object Pin {
    private const val ROUNDS = 120_000

    fun hash(pin: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return "$ROUNDS:${text(salt)}:${text(scramble(pin, salt, ROUNDS))}"
    }

    fun matches(pin: String, hash: String): Boolean {
        val (rounds, salt, was) = hash.split(':')
        return MessageDigest.isEqual(scramble(pin, bytes(salt), rounds.toInt()), bytes(was))
    }

    private fun scramble(pin: String, salt: ByteArray, rounds: Int) =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, rounds, 256)).encoded

    private fun text(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun bytes(s: String) = Base64.getDecoder().decode(s)
}
