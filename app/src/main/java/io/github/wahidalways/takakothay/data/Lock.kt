package io.github.wahidalways.takakothay.data

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.wahidalways.takakothay.core.toAsciiDigits
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** The lock as set in Settings (R43). [pin] is the PIN's salted hash, empty when the lock is off. */
data class LockSetup(val pin: String?, val fingerprint: Boolean, val afterSeconds: Int, val hasCode: Boolean = false)

/** Whether the app is open now. Only in memory, so a new start is locked. */
class Lock(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private var opened by mutableStateOf(false)
    private var leftAt by mutableStateOf<Long?>(null)

    /** You opened the app, so a tap shows what's hidden (R43). Hiding with an eye ends it: you may be handing the phone over. */
    var yours by mutableStateOf(false)
        private set

    /** You proved it again inside, so your reports and the accounts you hide ask no more either (R72). */
    var proved by mutableStateOf(false)
        private set

    /** Whether the accounts you hide show now. Leaving the app ends it. */
    var accounts by mutableStateOf(false)

    fun open() { opened = true; leftAt = null; yours = true }

    fun prove() { yours = true; proved = true }

    fun handOver() { yours = false; proved = false; accounts = false }

    /** The last screen left; the time away counts from here. */
    fun left() { leftAt = clock() }

    /** Read while drawing too, so coming back too late never shows a frame of the content. */
    fun isOpen(afterSeconds: Int): Boolean = opened && leftAt.let { it == null || clock() - it < afterSeconds * 1000L }

    fun back(afterSeconds: Int) {
        opened = isOpen(afterSeconds)
        // A turned screen comes back without having left
        if (!opened && leftAt != null) handOver()
        leftAt = null
    }
}

/** The code that lets you choose a new PIN when you forgot yours (R43): 12 letters and digits, none that look alike. Kept only as a hash, like the PIN. */
object RecoveryCode {
    private const val SIGNS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    fun new(): String = SecureRandom().let { r -> List(12) { SIGNS[r.nextInt(SIGNS.length)] } }.chunked(4).joinToString(" ") { it.joinToString("") }

    /** As it was made, however it was typed: small letters, no spaces, Bangla digits. */
    fun plain(typed: String): String = typed.toAsciiDigits().uppercase(Locale.ROOT).filter { it in SIGNS }
}

/** A PIN scrambled one way: "rounds:salt:hash". Four digits can be guessed by trying them all, so it's the app's own folder that keeps the hash safe. */
object Pin {
    /** Quick on a slow phone too. More wouldn't keep four digits safer, only make you wait (owner, 26 Dec). */
    private const val ROUNDS = 20_000

    fun hash(pin: String, rounds: Int = ROUNDS): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return "$rounds:${text(salt)}:${text(scramble(pin, salt, rounds))}"
    }

    /** Made with another number of rounds than now. */
    fun isOld(hash: String) = hash.substringBefore(':') != "$ROUNDS"

    fun matches(pin: String, hash: String): Boolean {
        val (rounds, salt, was) = hash.split(':')
        return MessageDigest.isEqual(scramble(pin, bytes(salt), rounds.toInt()), bytes(was))
    }

    private fun scramble(pin: String, salt: ByteArray, rounds: Int) =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, rounds, 256)).encoded

    private fun text(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun bytes(s: String) = Base64.getDecoder().decode(s)
}
