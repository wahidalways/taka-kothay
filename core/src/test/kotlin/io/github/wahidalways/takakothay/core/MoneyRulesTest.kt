package io.github.wahidalways.takakothay.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** The Checks of R14, R15, R17, R22, R24, R25 and R66, with 08's example data. */
class MoneyRulesTest {
    private val bkash = 1L
    private val dbbl = 2L
    private val cash = 3L
    private val card = 4L
    private val parentsBank = 9L
    private val own = setOf(bkash, dbbl, cash, card)

    // R13's starter set, ids 1 to 11 in order
    private val categories = Categories(Category.STARTER.mapIndexed { i, k -> Category(i + 1L, builtInKey = k) })
    private val food = 1L
    private val groceries = 2L
    private val transport = 3L
    private val shopping = 6L
    private val family = 9L
    private val fees = 10L
    private val other = 11L

    private val cycle = Cycle(LocalDate.of(2026, 11, 25), LocalDate.of(2026, 12, 23))
    private fun at(s: String) = LocalDateTime.parse(s).atZone(DHAKA).toInstant()
    private fun tk(taka: Long) = Money(taka * 100)
    private var nextId = 1L
    private fun entry(account: Long, dir: Direction, kind: EntryKind, taka: Long, time: String, block: (Entry) -> Entry = { it }) =
        block(Entry(nextId++, account, dir, kind, tk(taka), at(time)))

    @Test
    fun `R22 cash wallet, with a count of Tk 0`() {
        val withdrawal = entry(dbbl, Direction.OUT, EntryKind.ATM_WITHDRAWAL, 5000, "2026-12-01T10:00") { it.copy(counterAccountId = cash) }
        val spends = listOf(
            entry(cash, Direction.OUT, EntryKind.CASH_SPEND, 2000, "2026-12-02T12:00") { it.copy(categoryId = groceries) },
            entry(cash, Direction.OUT, EntryKind.CASH_SPEND, 1200, "2026-12-03T13:00") { it.copy(categoryId = food) },
        )
        var all = listOf(withdrawal) + spends
        assertEquals(tk(5000), cashBalance(listOf(withdrawal), cash), "the withdrawal puts Tk 5,000 in the wallet")
        assertEquals(tk(0), totals(listOf(withdrawal), cycle, own, categories).spent, "and nothing in Spent")
        assertEquals(tk(1800), cashBalance(all, cash))

        val (kind, diff) = cashCount(counted = tk(0), expected = cashBalance(all, cash))!!
        assertEquals(EntryKind.CASH_NOT_ITEMISED to tk(1800), kind to diff)
        all = all + entry(cash, Direction.OUT, kind, 1800, "2026-12-04T20:00")

        val t = totals(all, cycle, own, categories)
        assertEquals(tk(5000), t.spent, "Tk 3,200 + Tk 1,800, not Tk 8,200")
        assertEquals(tk(1800), t.notItemised)
        assertEquals(mapOf<Long?, Money>(groceries to tk(2000), food to tk(1200)), t.byCategory)
        assertEquals(tk(0), cashBalance(all, cash))
    }

    @Test
    fun `a count that finds more is cash from elsewhere, counted as nothing`() {
        val (kind, diff) = cashCount(counted = tk(900), expected = tk(760))!!
        assertEquals(EntryKind.CASH_FROM_ELSEWHERE to tk(140), kind to diff)
        assertEquals(CountAs.NONE, kind.defaultCountAs())
        assertNull(cashCount(tk(760), tk(760)))
    }

    @Test
    fun `R24 a Tk 2,000 bank to bKash top-up shows once, as a transfer, and Spent doesn't change`() {
        val debit = entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 2000, "2026-12-19T11:19") { it.copy(fromSms = true) }
        val addMoney = entry(bkash, Direction.IN, EntryKind.ADD_MONEY, 2000, "2026-12-19T11:20") { it.copy(fromSms = true) }
        assertEquals(tk(2000), totals(listOf(debit), cycle, own, categories).spent, "unpaired, a bank transfer counts like send money")

        val paired = pairOwnTransfers(listOf(debit, addMoney), own, cash)
        assertEquals(listOf(CountAs.TRANSFER, CountAs.TRANSFER), paired.map { it.countAs })
        assertEquals(listOf(addMoney.id, debit.id), paired.map { it.pairEntryId })
        assertEquals(listOf(debit.id), paired.pairsOnce().map { it.id })
        val t = totals(paired, cycle, own, categories)
        assertEquals(tk(0), t.spent)
        assertEquals(tk(0), t.inflow)
    }

    @Test
    fun `R24 pairs only Add Money with a debit from another own account within 30 minutes`() {
        val late = listOf(
            entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 2000, "2026-12-19T11:19"),
            entry(bkash, Direction.IN, EntryKind.ADD_MONEY, 2000, "2026-12-19T11:50"),
        )
        assertTrue(pairOwnTransfers(late, own, cash).none { it.pairEntryId != null }, "31 minutes apart")

        val received = listOf(
            entry(bkash, Direction.OUT, EntryKind.PAYMENT, 500, "2026-12-19T11:00"),
            entry(dbbl, Direction.IN, EntryKind.RECEIVED, 500, "2026-12-19T11:01"),
        )
        assertTrue(pairOwnTransfers(received, own, cash).none { it.pairEntryId != null }, "a payment and a receipt never join")

        val fromCash = listOf(
            entry(cash, Direction.OUT, EntryKind.CASH_SPEND, 2000, "2026-12-19T11:19"),
            entry(bkash, Direction.IN, EntryKind.ADD_MONEY, 2000, "2026-12-19T11:20"),
        )
        assertTrue(pairOwnTransfers(fromCash, own, cash).none { it.pairEntryId != null }, "the Cash wallet never pairs")

        val notMine = listOf(
            entry(parentsBank, Direction.OUT, EntryKind.TRANSFER, 2000, "2026-12-19T11:19"),
            entry(bkash, Direction.IN, EntryKind.ADD_MONEY, 2000, "2026-12-19T11:20"),
        )
        assertTrue(pairOwnTransfers(notMine, own, cash).none { it.pairEntryId != null }, "an account that isn't yours")
    }

    @Test
    fun `R24 the closest debit pairs, and each debit only once`() {
        val far = entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 2000, "2026-12-19T11:00")
        val near = entry(card, Direction.OUT, EntryKind.CARD_PURCHASE, 2000, "2026-12-19T11:18")
        val add1 = entry(bkash, Direction.IN, EntryKind.ADD_MONEY, 2000, "2026-12-19T11:20")
        val add2 = entry(bkash, Direction.IN, EntryKind.ADD_MONEY, 2000, "2026-12-19T11:25")
        val p = pairOwnTransfers(listOf(far, near, add1, add2), own, cash).associateBy { it.id }
        assertEquals(near.id, p.getValue(add1.id).pairEntryId)
        assertEquals(far.id, p.getValue(add2.id).pairEntryId)
    }

    @Test
    fun `R25 Tk 10,000 of card purchases and a Tk 10,000 card bill payment make Spent Tk 10,000`() {
        val all = listOf(
            entry(card, Direction.OUT, EntryKind.CARD_PURCHASE, 6000, "2026-12-05T19:00") { it.copy(categoryId = shopping) },
            entry(card, Direction.OUT, EntryKind.CARD_PURCHASE, 4000, "2026-12-08T19:00") { it.copy(categoryId = food) },
            entry(dbbl, Direction.OUT, EntryKind.CARD_BILL_PAYMENT, 10000, "2026-12-15T10:00"),
        )
        assertEquals(tk(10000), totals(all, cycle, own, categories).spent)
    }

    @Test
    fun `R17 a cash out puts Tk 2,000 in the wallet and Tk 37 under Fees`() {
        val cashOut = entry(bkash, Direction.OUT, EntryKind.CASH_OUT, 2000, "2026-12-18T17:00") { it.copy(counterAccountId = cash, fee = Money(3700)) }
        val t = totals(listOf(cashOut), cycle, own, categories)
        assertEquals(Money(3700), t.spent, "Spent goes up by Tk 37 only")
        assertEquals(mapOf<Long?, Money>(fees to Money(3700)), t.byCategory)
        assertEquals(tk(2000), cashBalance(listOf(cashOut), cash))
    }

    @Test
    fun `In, family support, hidden entries and accounts that aren't yours`() {
        val all = listOf(
            entry(dbbl, Direction.IN, EntryKind.RECEIVED, 45000, "2026-11-25T18:00"),
            entry(bkash, Direction.OUT, EntryKind.SEND_MONEY, 6000, "2026-12-11T09:00") { it.copy(categoryId = family) },
            entry(bkash, Direction.OUT, EntryKind.PAYMENT, 2350, "2026-12-12T09:00") { it.copy(hiddenAt = at("2026-12-12T10:00")) },
            entry(parentsBank, Direction.OUT, EntryKind.PAYMENT, 9000, "2026-12-13T09:00"),
            entry(bkash, Direction.OUT, EntryKind.SEND_MONEY, 2000, "2026-12-14T09:00") { it.copy(countAs = CountAs.LOAN) },
            entry(bkash, Direction.OUT, EntryKind.PAYMENT, 100, "2026-12-24T00:10"), // the next cycle, Dhaka time
        )
        val t = totals(all, cycle, own, categories)
        assertEquals(tk(45000), t.inflow)
        assertEquals(tk(6000), t.spent)
        assertEquals(tk(6000), t.familySupport)
    }

    @Test
    fun `R13 a category in Recently deleted counts as Other, and Fees, Family support and Other can't be deleted`() {
        val gifts = Category(12, name = "Gifts", deletedAt = at("2026-12-20T09:00"))
        val cats = Categories(categories.byId.values + gifts)
        val e = entry(bkash, Direction.OUT, EntryKind.PAYMENT, 500, "2026-12-15T12:00") { it.copy(categoryId = 12) }
        assertEquals(mapOf<Long?, Money>(other to tk(500)), totals(listOf(e), cycle, own, cats).byCategory)
        assertEquals(12L, e.categoryId, "the entry keeps its category, so Restore has nothing to undo")
        assertEquals(setOf("fees", "family", "other"), cats.byId.values.filterNot { it.canDelete }.map { it.builtInKey }.toSet())
    }

    @Test
    fun `R14 tag Shwapno as Groceries once, and the next Shwapno payment arrives as Groceries`() {
        val shwapno = 7L
        val rules = emptyList<ReceiverRule>().tag(shwapno, groceries)
        assertEquals(groceries, rules.categoryFor(shwapno))
        assertNull(rules.categoryFor(8L), "another receiver stays untagged")

        val earlier = listOf(
            entry(bkash, Direction.OUT, EntryKind.PAYMENT, 640, "2026-12-01T13:30") { it.copy(receiverId = shwapno) },
            entry(bkash, Direction.OUT, EntryKind.PAYMENT, 300, "2026-12-02T13:30") { it.copy(receiverId = shwapno).oneOff(food) },
            entry(bkash, Direction.OUT, EntryKind.PAYMENT, 200, "2026-12-03T13:30") { it.copy(receiverId = shwapno, categoryId = groceries) },
        )
        assertEquals(listOf(earlier[0].id), earlier.earlierToTag(shwapno, groceries).map { it.id }, "Also tag the 1 earlier one?")
    }

    @Test
    fun `R15 a one-off change leaves the rule alone, and a rule in Recently deleted tags nothing until tagged again`() {
        val shwapno = 7L
        val rules = listOf(ReceiverRule(shwapno, groceries))
        val e = entry(bkash, Direction.OUT, EntryKind.PAYMENT, 640, "2026-12-01T13:30") { it.copy(receiverId = shwapno, categoryId = groceries) }
        assertEquals(food to true, e.oneOff(food).let { it.categoryId to it.categoryOneOff })
        assertEquals(groceries, rules.categoryFor(shwapno))

        val deleted = rules.map { it.copy(deletedAt = at("2026-12-20T09:00")) }
        assertNull(deleted.categoryFor(shwapno))
        assertEquals(listOf(ReceiverRule(shwapno, transport)), deleted.tag(shwapno, transport), "brought back with the new category")
    }

    @Test
    fun `R66 delete the Tk 60 rickshaw, restore it, or let it go for good on Thu 18 Feb 2027`() {
        val start = entry(cash, Direction.IN, EntryKind.CASH_FROM_ELSEWHERE, 820, "2026-12-01T09:00")
        val rickshaw = entry(cash, Direction.OUT, EntryKind.CASH_SPEND, 60, "2026-12-19T18:15") { it.copy(categoryId = transport) }
        assertTrue(rickshaw.canDelete)
        assertEquals(tk(760), cashBalance(listOf(start, rickshaw), cash))

        val deletedAt = at("2026-12-20T10:00")
        val deleted = rickshaw.copy(deletedAt = deletedAt)
        assertEquals(tk(820), cashBalance(listOf(start, deleted), cash), "the wallet goes back up by Tk 60")
        assertEquals(tk(0), totals(listOf(deleted), cycle, own, categories).spent)
        assertEquals(60L, RecentlyDeleted.daysLeft(deletedAt, LocalDate.of(2026, 12, 20)))

        assertEquals(46L, RecentlyDeleted.daysLeft(deletedAt, LocalDate.of(2027, 1, 3)))
        val restored = deleted.copy(deletedAt = null)
        assertEquals(tk(760), cashBalance(listOf(start, restored), cash))
        assertEquals(tk(60), totals(listOf(restored), cycle, own, categories).spent, "back in 25 Nov – 23 Dec")

        assertEquals(LocalDate.of(2027, 2, 18), RecentlyDeleted.removeOn(deletedAt))
        assertEquals(50L, RecentlyDeleted.daysLeft(at("2026-12-10T08:00"), LocalDate.of(2026, 12, 20)), "Tea and snacks, deleted Thu 10 Dec")
        assertFalse(rickshaw.copy(fromSms = true).canDelete, "SMS entries are only hidden (R20)")
    }

    @Test
    fun `R28 with no payday set, a cycle is a calendar month`() {
        assertEquals(Cycle(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28)), Cycle.calendarMonth(LocalDate.of(2027, 2, 10)))
        assertTrue(cycle.holds(at("2026-12-23T23:30")))
        assertFalse(cycle.holds(at("2026-12-24T00:10")))
        assertTrue(Cycle(LocalDate.of(2026, 12, 24), null).holds(at("2027-03-01T12:00")), "the open cycle has no end")
    }

    @Test
    fun `kinds are stored as words`() {
        assertEquals("card_bill_payment", EntryKind.CARD_BILL_PAYMENT.word)
        assertEquals(EntryKind.ATM_WITHDRAWAL, EntryKind.of("atm_withdrawal"))
    }
}
