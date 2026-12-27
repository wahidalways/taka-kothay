package io.github.wahidalways.takakothay.data

import android.os.SystemClock
import io.github.wahidalways.takakothay.core.MonthPlan
import java.time.LocalTime
import java.time.YearMonth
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

    @Test fun `right away locks as soon as you leave, not while you use it`() {
        lock.open()
        now += 500_000
        assertTrue(lock.isOpen(0))
        lock.left(); assertFalse(lock.isOpen(0)); lock.back(0)
        assertFalse(lock.isOpen(0))
    }

    @Test fun `opening it is enough for what's hidden, and once more for your reports, until it locks`() {
        lock.open()
        assertTrue(lock.yours)
        assertFalse(lock.proved)
        lock.prove()
        lock.left(); now += 59_999; lock.back(60)
        assertTrue("a short time away asks nothing", lock.proved)
        lock.back(60)
        assertTrue("nor does turning the phone", lock.proved)
        lock.left(); now += 60_000; lock.back(60)
        assertFalse(lock.yours || lock.proved)
    }

    @Test fun `hiding with the eye asks again`() {
        lock.open(); lock.prove(); lock.accounts = true
        lock.handOver()
        assertFalse(lock.yours || lock.proved || lock.accounts)
        assertTrue("the app itself stays open", lock.isOpen(60))
    }

    @Test fun `a PIN saved the old way still opens it, and is known as old`() {
        val old = Pin.hash("1234", rounds = 120_000)
        assertTrue(Pin.isOld(old))
        assertTrue(Pin.matches("1234", old))
        assertFalse(Pin.matches("1235", old))
        assertFalse(Pin.isOld(Pin.hash("1234")))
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
        assertFalse("a restart doesn't lock you out", s.waiting(until = 10_000_000, now = 0))
        val now = SystemClock.elapsedRealtime()
        assertTrue("it waits by the time since the phone started, which setting its clock doesn't change", s.waiting(until = now + 20_000))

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
        assertEquals("only dots", emptySet<Secret>(), s.gone.first())
        s.setHides(Secret.SALARY, true, gone = true)
        s.fromBackup("""{"hideSalary":false,"hideFully":[]}""")
        assertEquals("nor does it turn what isn't there into dots", setOf(Secret.SALARY), s.gone.first())
        s.setHides(Secret.SALARY, false)
        assertEquals(emptySet<Secret>(), s.gone.first())
        s.setHides(Secret.ALL, false)

        s.setPin(null)
        assertFalse("the code goes with the PIN", s.lock.first().hasCode)
        assertNull(s.lock.first().pin)
        assertFalse("the fingerprint goes with the PIN", s.lock.first().fingerprint)

        // The month's plan comes back with a backup, its parts too (R29)
        val plan = MonthPlan(save = false, 20_000_00, mapOf(2L to 10_000_00L))
        val november = YearMonth.of(2026, 11)
        s.setMonthPlan(plan, november)
        // The one said last in a month is that month's, and the ones before it stay for their reports (R72)
        val more = plan.copy(minor = 22_000_00)
        s.setMonthPlan(MonthPlan(save = false, 1), november.plusMonths(1))
        s.setMonthPlan(more, november.plusMonths(1))
        assertEquals(mapOf(november to plan, november.plusMonths(1) to more), s.plans.first())
        val kept = s.forBackup("en", 1)
        s.setMonthPlan(null, november.plusMonths(2))
        assertEquals("taken away, and known to be", null to true, s.plans.first().let { it[november.plusMonths(2)] to (november.plusMonths(2) in it) })
        assertNull(s.monthPlan.first())
        s.fromBackup(kept)
        assertEquals(more, s.monthPlan.first())
        assertEquals(setOf(november, november.plusMonths(1)), s.plans.first().keys)

        // Balances start hidden (R65)
        s.fromBackup("{}")
        assertEquals("someone who already used the app keeps what they had", emptySet<Secret>(), s.hides.first())
        assertFalse("nobody who already used the app gets setup's list", s.makeYours.first())
        assertFalse("or the tour", s.tourWaits.first())
        s.setSetupDone()
        assertTrue(s.tourWaits.first())
        s.tourDone()
        s.setSetupDone()
        assertFalse("allowing SMS later ends setup again, but the tour comes once", s.tourWaits.first())
        assertTrue(s.makeYours.first())
        s.closeMakeYours()
        assertFalse("closed for good", s.makeYours.first())
        assertEquals("after setup they start hidden", setOf(Secret.BALANCE), s.hides.first())
        s.setShownAnyway()
        assertTrue("the warning comes once", s.shownAnyway.first())
        assertEquals("and they stay dots", setOf(Secret.BALANCE), s.hides.first())
        s.setPin("1234")
        s.setPin(null)
        assertFalse("with the PIN gone, it warns again", s.shownAnyway.first())
        s.fromBackup("""{"hideBalances":false}""")
        assertEquals("a restore doesn't show them", setOf(Secret.BALANCE), s.hides.first())
        s.setHides(Secret.BALANCE, false)
        assertEquals("switched off, they stay off", emptySet<Secret>(), s.hides.first())

        // The week's spending is told from the start, and the evening's reminder once you type everything
        assertEquals(true to false, s.weekly.first() to s.evening.first())
        // Typing it all yourself comes back with a backup, and ends when SMS are allowed or set up
        s.setSetupDone(own = true)
        assertTrue(s.evening.first())
        s.setEvening(false)
        assertFalse("off stays off", s.evening.first())
        assertEquals(LocalTime.of(21, 0), s.eveningAt.first())
        s.setEveningAt(LocalTime.of(22, 30))
        assertEquals(LocalTime.of(22, 30), s.eveningAt.first())
        s.setEveningAt(LocalTime.of(3, 0))
        assertEquals("not an evening", LocalTime.of(21, 0), s.eveningAt.first())
        s.setSaidPay(45_000_00, 25)
        assertEquals(45_000_00L to 25, s.saidPay.first())
        val partway = MonthPlan(false, 13_000_00, mapOf(2L to 5_000_00L), java.time.LocalDate.of(2026, 12, 26))
        s.setMonthPlan(partway, YearMonth.of(2026, 12))
        assertTrue(s.ownWay.first() && s.setupDone() && s.smsAsked() && s.makeYours.first())
        val own = s.forBackup("en", 1)
        s.setSavedMoney(40_000_00, 5)
        val withSavings = s.forBackup("en", 1)
        s.endOwnWay()
        assertFalse(s.ownWay.first())
        s.tookOver()
        assertEquals("its SMS tell from now on", listOf(null, null, null), listOf(s.savedMoney.first(), s.ownSince(), s.saidPay.first()))
        s.fromBackup(withSavings)
        assertEquals(40_000_00L to 5L, s.savedMoney.first())
        assertTrue(s.ownSince()!! > 0)
        s.fromBackup(own)
        assertTrue(s.ownWay.first())
        s.tookOver()
        s.setSetupDone()
        assertFalse(s.ownWay.first())
        assertEquals("its SMS tell the whole month", partway.copy(since = null).let { it to it }, s.monthPlan.first() to s.plans.first()[YearMonth.of(2026, 12)])

        // One account hidden (R75)
        s.hideAccount(2, true)
        val two = s.forBackup("en", 1)
        s.hideAccount(2, false)
        s.hideAccount(5, true)
        s.fromBackup(s.alsoHiding(two, listOf(7)))
        assertEquals("the backup's, and this phone's by their ids there", setOf(2L, 7L), s.hiddenAccounts.first())
        s.fromBackup(s.alsoHiding("{}", listOf(7)))
        assertEquals("a backup from before it", setOf(7L), s.hiddenAccounts.first())
        assertEquals("it isn't one of the switches", emptySet<Secret>(), s.hides.first())
    }
}
