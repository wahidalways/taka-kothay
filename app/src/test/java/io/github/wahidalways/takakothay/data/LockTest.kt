package io.github.wahidalways.takakothay.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** App lock (R43). */
@RunWith(RobolectricTestRunner::class)
class LockTest {
    private var now = 0L
    private val lock = Lock { now }

    @Test fun `a new start is locked`() {
        assertFalse(lock.isOpen(60))
        lock.back(60)
        assertFalse(lock.isOpen(60))
    }

    @Test fun `it locks after the time away, not before`() {
        lock.open()
        now = 500_000
        assertTrue("using it doesn't count as away", lock.isOpen(60))
        lock.left(); now += 59_999; assertTrue(lock.isOpen(60)); lock.back(60)
        now += 500_000
        assertTrue("a short time away is forgotten", lock.isOpen(60))
        lock.left(); now += 60_000; assertFalse(lock.isOpen(60)); lock.back(60)
        assertFalse("it stays locked once back", lock.isOpen(60))
        lock.open()
        assertTrue(lock.isOpen(60))
    }

    // One test: the phone's settings file is shared by every test in the class
    @Test fun `only the right PIN opens it, and guessing gets slow`() = runBlocking {
        val s = Settings(RuntimeEnvironment.getApplication())
        s.setPin("1234")
        s.setFingerprint(true)
        val hash = s.lock.first().pin!!
        assertFalse(hash.contains("1234"))
        assertNotEquals("the same PIN never looks the same twice", hash, Pin.hash("1234"))

        assertTrue(s.tryPin("1234", now = 1_000))
        repeat(4) { assertFalse(s.tryPin("0000", now = 1_000)) }
        assertTrue("four wrong ones cost nothing", s.tryPin("1234", now = 1_000))
        repeat(5) { assertFalse(s.tryPin("0000", now = 1_000)) }
        assertFalse("the right one waits too", s.tryPin("1234", now = 30_999))
        assertFalse(s.tryPin("0000", now = 31_000))
        assertFalse("every further one waits again", s.tryPin("1234", now = 60_999))
        assertTrue(s.tryPin("1234", now = 61_000))
        assertEquals(0L, s.pinWait.first())
        assertFalse("a clock set back doesn't lock you out", s.waiting(until = 10_000_000, now = 0))

        assertFalse("no code yet", s.tryCode("", now = 100_000))
        val code = s.newCode()
        assertTrue(s.lock.first().hasCode)
        assertTrue("however it's typed", s.tryCode(code.lowercase().replace(" ", "-"), now = 100_000))
        val newer = s.newCode()
        assertFalse("a new code takes the old one's place", s.tryCode(code, now = 100_000))
        assertTrue(s.tryCode(newer, now = 100_000))

        s.setHides(Secret.SALARY, true)
        s.setHides(Secret.ALL, true)
        s.fromBackup("""{"hideSalary":false,"hideBalances":false}""")
        assertEquals("a restore never shows what's hidden here", setOf(Secret.SALARY, Secret.ALL), s.hides.first())
        s.setHides(Secret.SALARY, false)
        s.setHides(Secret.ALL, false)

        s.setPin(null)
        assertTrue("with the PIN gone, My money asks again", s.noPinYet.first())
        assertFalse("the code goes with the PIN", s.lock.first().hasCode)
        assertNull(s.lock.first().pin)
        assertFalse("the fingerprint goes with the PIN", s.lock.first().fingerprint)

        // Balances start hidden (R65)
        s.fromBackup("{}")
        assertEquals("someone who already used the app keeps what they had", emptySet<Secret>(), s.hides.first())
        s.setSetupDone()
        assertEquals("after setup they start hidden", setOf(Secret.BALANCE), s.hides.first())
        assertTrue("nobody chose it, so Show anyway is remembered", s.noPinYet.first())
        s.setShownAnyway()
        assertEquals(emptySet<Secret>(), s.hides.first())
        assertFalse(s.noPinYet.first())
        s.setPin("1234")
        assertEquals("a PIN hides them again", setOf(Secret.BALANCE), s.hides.first())
        s.fromBackup("""{"hideBalances":false}""")
        assertEquals("a restore doesn't show them", setOf(Secret.BALANCE), s.hides.first())
        s.setHides(Secret.BALANCE, false)
        s.setPin(null)
        assertEquals("switched off, they stay off", emptySet<Secret>(), s.hides.first())
        s.setHides(Secret.BALANCE, true)
        assertFalse("hidden by choice, it warns each time", s.noPinYet.first())
    }
}
