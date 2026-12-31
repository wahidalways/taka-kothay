package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.Balance
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.Checks
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.Secret
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShownTest {
    private val today = LocalDate.of(2026, 12, 20)
    private var next = 0L

    private fun at(on: String) = LocalDate.parse(on).atTime(13, 30).atZone(DHAKA).toInstant()

    private fun line(on: String, taka: Long, who: String, kind: EntryKind = EntryKind.PAYMENT) = EntryLine(
        ++next, if (kind == EntryKind.RECEIVED) Direction.IN else Direction.OUT, kind, kind.defaultCountAs(), taka * 100, Money.BDT, 0,
        at(on).toEpochMilli(), 1, null, null, who, who.uppercase(), 1, "", null,
    )

    private val lines = listOf(
        line("2026-12-01", 45_678, "Demo Ltd", EntryKind.RECEIVED).copy(isSalary = true, known = true),
        line("2026-12-03", 12_000, "Shwapno"), line("2026-12-05", 500, "Shwapno"), line("2026-12-20", 22, "KFC"),
        // The first month may be a part of one, so it takes three to say how long the money lasts
        line("2026-09-01", 3_000, "Shwapno"), line("2026-10-01", 3_000, "Shwapno"), line("2026-11-05", 3_000, "Shwapno"),
    ).sortedByDescending { it.occurredAt }

    private fun data(plan: MonthPlan? = null) = EntriesData(
        lines, listOf("bkash", "dbbl", "nagad").mapIndexed { i, s -> AccountRow(i + 1L, if (s == "dbbl") "bank" else "wallet", s, currency = Money.BDT) },
        listOf(CategoryRow(1, "groceries", colour = "other"), CategoryRow(2, "other", colour = "other"), CategoryRow(3, "fees", colour = "other"), CategoryRow(4, "family", colour = "family"), CategoryRow(5, "saved", colour = "other")), emptyList(),
        Checks(
            emptyList(), emptyList(), 0, cashMinor = 760_00, countedAt = 1,
            balances = listOf(3_241_55L, 4_452_35L, 1_153_10L).mapIndexed { i, m -> i + 1L to Balance(Money(m), at("2026-12-19"), Money(m), at("2026-12-19")) }.toMap(),
        ),
        MonthWay.CALENDAR, plan = plan,
    )

    @Test fun `dots, hide and show`() {
        val s = Shown(hides = setOf(Secret.SALARY, Secret.BALANCE), gone = setOf(Secret.BALANCE))
        assertEquals(See.DOTS, s.of(Secret.SALARY))
        assertEquals(See.GONE, s.of(Secret.BALANCE))
        assertEquals(See.SHOW, s.of(null))
        assertEquals("the eye hides plain amounts too", See.DOTS, Shown(hides = setOf(Secret.ALL)).of(null))
        assertEquals("left over from before the switch went back to Show", See.SHOW, Shown(gone = setOf(Secret.SALARY)).of(Secret.SALARY))
    }

    @Test fun `R65 with no PIN and no Show anyway, balances are hidden`() {
        assertEquals(See.DOTS, shownOf(emptySet(), emptySet(), emptySet(), unwarned = true).of(Secret.BALANCE))
        assertEquals(See.SHOW, shownOf(emptySet(), emptySet(), emptySet(), unwarned = false).of(Secret.BALANCE))
    }

    @Test fun `R42 what's left goes when it would tell a hidden salary`() {
        val hidden = setOf(Secret.SALARY)
        val save = MonthPlan(save = true, 10_000_00)
        assertNull("the salary less what's saved and spent", data(save).pocket(today, hidden))
        assertNotNull(data(save).pocket(today, emptySet()))
        val limit = data(MonthPlan(save = false, 15_000_00)).pocket(today, hidden)!!
        assertEquals(2_478_00L, limit.answer.free.minor)
        assertEquals(15_000_00L to 12_522_00L, limit.has to limit.spent)
        assertNull("no plan, so what you spent", data().pocket(today, emptySet()))
    }

    @Test fun `R75 a hidden account isn't in the total, and then nothing says how long it lasts`() {
        assertEquals(9_607_00L, data().moneyNow(emptySet(), today).total)
        assertNotNull(data().moneyNow(emptySet(), today).lasts)
        val m = data().moneyNow(setOf(2L), today)
        assertEquals(5_154_65L, m.total)
        assertNull(m.lasts)
        assertEquals(listOf(1L, 3L), m.held.map { it.account.id })
    }

    @Test fun `an SMS loses what's hidden`() {
        val sms = "Cash In Tk 45,678.00 from 01700000000 successful. Balance Tk 50,130.35. TrxID ABC1"
        val dots = smsShown(sms, 45_678_00, setOf(Secret.SALARY, Secret.BALANCE), emptySet())
        assertFalse(dots, "45,678" in dots || "50,130" in dots)
        assertTrue(dots, "TrxID ABC1" in dots)
        val cut = smsShown(sms, null, emptySet(), setOf(Secret.BALANCE))
        assertTrue(cut, "45,678.00" in cut)
        assertFalse(cut, "50,130" in cut || "••••" in cut)
        assertFalse("the eye", smsShown(sms, null, setOf(Secret.ALL), emptySet()).let { "45,678" in it || "50,130" in it })
        assertEquals("nothing hidden", sms, smsShown(sms, 45_678_00, emptySet(), emptySet()))
    }

    @Test fun `a list shows what was spent with a minus, and only your share of it`() {
        val e = lines.first { it.who == "KFC" }
        assertEquals(-22_00L, e.shownMinor)
        assertEquals(-12_00L, e.copy(splitMinor = 10_00).shownMinor)
        assertEquals(45_678_00L, lines.first { it.isSalary }.shownMinor)
        assertEquals("lent", 22_00L, e.copy(countAs = CountAs.LOAN).shownMinor)
    }

    @Test fun `R72 the places you went to most, twice or more`() =
        assertEquals(listOf(Rank("Shwapno", Money(12_500_00), 2)), data().topPlaces(YearMonth.of(2026, 12)) { it.who })
}
