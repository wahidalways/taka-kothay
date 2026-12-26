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

    // R13's starter set, ids 1 to 12 in order
    private val categories = Categories(Category.STARTER.mapIndexed { i, k -> Category(i + 1L, builtInKey = k) })
    private val food = 1L
    private val groceries = 2L
    private val transport = 3L
    private val shopping = 6L
    private val family = 9L
    private val fees = 10L
    private val other = 11L
    private val saved = 12L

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
        assertEquals(tk(2000), totals(listOf(debit), cycle, own, categories).sentWaiting, "unpaired, a bank transfer waits like send money")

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
    fun `R24 a card that loads a wallet is no spending, and a shop of the same amount stays spending`() {
        assertEquals(EntryKind.ADD_MONEY, EntryKind.CARD_PURCHASE.paidTo("bKash_AddMoney"))
        assertEquals(EntryKind.ADD_MONEY, EntryKind.CARD_PURCHASE.paidTo("NAGAD ADD MONEY"))
        assertEquals(EntryKind.CARD_PURCHASE, EntryKind.CARD_PURCHASE.paidTo("Shwapno"))
        val load = entry(card, Direction.OUT, EntryKind.ADD_MONEY, 500, "2026-12-19T11:10") { it.copy(countAs = EntryKind.ADD_MONEY.defaultCountAs()) }
        assertEquals(tk(0), totals(listOf(load), cycle, own, categories).spent, "alone, with no SMS from the wallet")
        val shop = entry(dbbl, Direction.OUT, EntryKind.PAYMENT, 500, "2026-12-19T11:19")
        val add = entry(bkash, Direction.IN, EntryKind.ADD_MONEY, 500, "2026-12-19T11:20")
        val p = pairOwnTransfers(listOf(load, shop, add), own, cash)
        assertEquals(load.id, p.last().pairEntryId, "the one that says so, though the shop is nearer")
        assertEquals(tk(500), totals(p, cycle, own, categories).spent)
        val sorted = shop.copy(categoryId = 1)
        assertEquals(null, pairOwnTransfers(listOf(sorted, add), own, cash).last().pairEntryId, "a debit with a category was spending")
    }

    @Test
    fun `R24 an ATM withdrawal never pairs with an Add Money of the same amount`() {
        val all = listOf(
            entry(dbbl, Direction.OUT, EntryKind.ATM_WITHDRAWAL, 2000, "2026-12-19T11:19") { it.copy(counterAccountId = cash) },
            entry(bkash, Direction.IN, EntryKind.ADD_MONEY, 2000, "2026-12-19T11:20"),
        )
        assertEquals(all, pairOwnTransfers(all, own, cash), "that cash is in the wallet")
        assertEquals(listOf(all[0]), ownTransfer(all[0], true, all, own, cash))
    }

    @Test
    fun `R24 a pair you take apart stays apart, and comes back when you say so`() {
        val pair = pairOwnTransfers(
            listOf(
                entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 2000, "2026-12-19T11:19"),
                entry(bkash, Direction.IN, EntryKind.ADD_MONEY, 2000, "2026-12-19T11:20"),
            ),
            own, cash,
        )
        val apart = ownTransfer(pair[0], false, pair, own, cash)
        assertEquals(listOf(CountAs.SPENT to null, CountAs.TRANSFER to null), apart.map { it.countAs to it.pairEntryId })
        assertEquals(tk(2000), totals(apart, cycle, own, categories).sentWaiting)
        assertEquals(tk(0), totals(apart, cycle, own, categories).inflow, "a top-up is never income by itself")

        val next = entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 2000, "2026-12-19T11:25")
        assertEquals(apart, pairOwnTransfers(apart, own, cash, setOf(99L)), "another SMS doesn't join them again")
        assertEquals(next.id, pairOwnTransfers(apart + next, own, cash, setOf(next.id))[1].pairEntryId, "a new debit still finds the top-up")
        assertEquals(pair, ownTransfer(apart[0], true, apart, own, cash))
    }

    @Test
    fun `R24 marked by hand, a bank transfer finds what your other bank received, from either side`() {
        val out = entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 2000, "2026-12-19T11:19")
        val into = entry(card, Direction.IN, EntryKind.RECEIVED, 2000, "2026-12-19T11:21")
        assertTrue(pairOwnTransfers(listOf(out, into), own, cash).none { it.pairEntryId != null }, "only joinMoves does that by itself")
        for ((e, other) in listOf(out to into, into to out)) {
            val joined = ownTransfer(e, true, listOf(out, into), own, cash)
            assertEquals(listOf(e.id to other.id, other.id to e.id), joined.map { it.id to it.pairEntryId })
            assertTrue(joined.all { it.countAs == CountAs.TRANSFER })
            assertEquals(setOf(out.copy(apart = true), into.copy(apart = true)), ownTransfer(joined[0], false, joined, own, cash).toSet(), "off again gives both back, and they stay apart")
        }

        val alone = listOf(
            "another amount" to into.copy(amount = tk(2001)),
            "over 3 days later" to into.copy(occurredAt = at("2026-12-22T11:20")),
            "an account that isn't yours" to into.copy(accountId = parentsBank),
            "the same account" to into.copy(accountId = dbbl),
            "the Cash wallet" to into.copy(accountId = cash),
            "hidden" to into.copy(hiddenAt = at("2026-12-20T09:00")),
            "already marked" to into.copy(countAs = CountAs.TRANSFER),
            "already in a pair" to into.copy(countAs = CountAs.TRANSFER, pairEntryId = 99L),
        )
        for ((why, o) in alone) assertEquals(listOf(out.copy(countAs = CountAs.TRANSFER)), ownTransfer(out, true, listOf(out, o), own, cash), why)
        val tagged = out.copy(categoryId = family)
        assertEquals(listOf(into.copy(countAs = CountAs.TRANSFER)), ownTransfer(into, true, listOf(tagged, into), own, cash), "a tagged debit was spending")
    }

    @Test
    fun `R24 a transfer between your banks joins days later, when only one match is possible`() {
        val out = entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 2000, "2026-12-17T15:23")
        val into = entry(card, Direction.IN, EntryKind.RECEIVED, 2000, "2026-12-19T14:18")
        val joined = joinMoves(listOf(out, into), own, cash)
        assertEquals(listOf(out.id to into.id, into.id to out.id), joined.map { it.id to it.pairEntryId })
        assertEquals(tk(0) to tk(0), totals(joined, cycle, own, categories).let { it.spent to it.inflow })

        val apart = ownTransfer(joined[0], false, joined, own, cash)
        assertEquals(emptyList<Entry>(), joinMoves(apart, own, cash), "taken apart, it stays apart")
        // To a number that's always your own: marked already, and still joined with what arrived
        val sent = out.copy(countAs = CountAs.TRANSFER, receiverId = 9)
        assertEquals(emptyList<Entry>(), joinMoves(listOf(sent, into), own, cash, setOf(9)))
        assertEquals(listOf(into.id, sent.id), joinMoves(listOf(sent, into), own, cash, setOf(9), setOf(9)).map { it.pairEntryId })
        assertEquals(emptyList<Move>(), possibleMoves(apart, own, cash), "and isn't asked about")

        val none = listOf(
            "too long after" to into.copy(occurredAt = at("2026-12-20T15:24")),
            "it came first" to into.copy(occurredAt = at("2026-12-17T14:52")),
            "another amount" to into.copy(amount = tk(2001)),
            "the same account" to into.copy(accountId = dbbl),
            "an account that isn't yours" to into.copy(accountId = parentsBank),
            "hidden" to into.copy(hiddenAt = at("2026-12-20T09:00")),
        )
        for ((why, o) in none) assertEquals(emptyList<Move>(), possibleMoves(listOf(out, o), own, cash), why)
        assertEquals(emptyList<Move>(), possibleMoves(listOf(out.copy(categoryId = family), into), own, cash), "a tagged debit was spending")
        assertEquals(emptyList<Move>(), possibleMoves(listOf(out.copy(kind = EntryKind.PAYMENT), into), own, cash), "a payment was too")
    }

    @Test
    fun `R24 what can be the other side, the same amount first, and a charge only offered`() {
        val out = entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 5000, "2026-12-17T15:23")
        val less = entry(card, Direction.IN, EntryKind.RECEIVED, 4990, "2026-12-17T15:24")
        val late = entry(card, Direction.IN, EntryKind.RECEIVED, 5000, "2026-12-19T15:23")
        val soon = entry(bkash, Direction.IN, EntryKind.RECEIVED, 5000, "2026-12-18T15:23")
        val no = listOf(less.copy(id = 91, amount = tk(4899)), less.copy(id = 92, amount = tk(5010)))
        assertEquals(listOf(soon, late, less), ownMatches(out, no + less + late + soon, own, cash))
        assertEquals(listOf(out), ownMatches(less, listOf(out), own, cash))
        assertEquals(emptyList<Move>(), possibleMoves(listOf(out, less), own, cash), "never by itself")
        assertEquals(listOf(out.copy(countAs = CountAs.TRANSFER)), ownTransfer(out, true, listOf(out, less), own, cash))
    }

    @Test
    fun `R24 more than one match is asked about, and so is send money`() {
        val out = entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 500, "2026-12-17T15:23")
        val out2 = entry(bkash, Direction.OUT, EntryKind.TRANSFER, 500, "2026-12-18T15:23")
        val into = entry(card, Direction.IN, EntryKind.RECEIVED, 500, "2026-12-19T14:18")
        val into2 = entry(card, Direction.IN, EntryKind.RECEIVED, 500, "2026-12-19T16:18")
        for (all in listOf(listOf(out, out2, into), listOf(out, into, into2), listOf(out.copy(kind = EntryKind.SEND_MONEY), into))) {
            assertEquals(emptyList<Entry>(), joinMoves(all, own, cash))
            assertEquals(all.filter { it.direction == Direction.IN }.map { it.id }, possibleMoves(all, own, cash).map { it.into.id })
        }
    }

    @Test
    fun `R24 an Add Money or a cash in that wasn't yours is other money in, and the wallet keeps its cash`() {
        val top = entry(bkash, Direction.IN, EntryKind.ADD_MONEY, 500, "2026-12-19T11:20")
        val gift = ownTransfer(top, false, emptyList(), own, cash).single()
        assertEquals(CountAs.IN, gift.countAs)
        assertEquals(listOf(top), ownTransfer(gift, true, listOf(gift, entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 500, "2026-12-19T11:19")), own, cash), "back on, it joins nothing by itself")

        val start = entry(cash, Direction.IN, EntryKind.CASH_FROM_ELSEWHERE, 760, "2026-12-01T09:00")
        val cashIn = entry(bkash, Direction.IN, EntryKind.CASH_IN, 500, "2026-12-19T11:20") { it.copy(counterAccountId = cash) }
        assertEquals(tk(260), cashBalance(listOf(start, cashIn), cash))
        val theirs = ownTransfer(cashIn, false, emptyList(), own, cash).single()
        assertEquals(tk(760), cashBalance(listOf(start, theirs), cash))
        assertEquals(tk(500), totals(listOf(start, theirs), cycle, own, categories).gotWaiting)
        assertEquals(cashIn, ownTransfer(theirs, true, listOf(theirs), own, cash).single())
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
            entry(dbbl, Direction.IN, EntryKind.RECEIVED, 45000, "2026-11-25T18:00") { it.copy(known = true) },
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
    fun `R13 a category in Recently deleted counts as Other, and one that came with the app can only be turned off`() {
        val gifts = Category(99, name = "Gifts", deletedAt = at("2026-12-20T09:00"))
        val cats = Categories(categories.byId.values + gifts)
        val e = entry(bkash, Direction.OUT, EntryKind.PAYMENT, 500, "2026-12-15T12:00") { it.copy(categoryId = 99) }
        assertEquals(mapOf<Long?, Money>(other to tk(500)), totals(listOf(e), cycle, own, cats).byCategory)
        assertEquals(99L, e.categoryId, "the entry keeps its category, so Restore has nothing to undo")
        assertEquals(listOf(gifts), cats.byId.values.filter { it.canDelete })
        assertEquals(Category.STARTER - setOf("fees", "other"), cats.byId.values.filter { it.canTurnOff }.map { it.builtInKey })
    }

    @Test
    fun `R12 the balance is the newest one an SMS gave, with what moved since in SMS that give none`() {
        val list = mutableListOf<Entry>()
        fun sms(dir: Direction, taka: Long, time: String, after: Long?, fee: Long? = null, kind: EntryKind = EntryKind.TRANSFER) {
            list += entry(dbbl, dir, kind, taka, time) { it.copy(balanceAfter = after?.let(::tk), fee = fee?.let(::tk)) }
        }
        assertNull(list.balance())
        sms(Direction.IN, 1000, "2026-07-01T13:40", 5000)
        assertEquals(tk(5000), list.balance()!!.now)
        // Three deposits sent together, the last one first
        sms(Direction.IN, 1000, "2026-07-01T13:48", 8000)
        sms(Direction.IN, 1000, "2026-07-01T13:49", 7000)
        sms(Direction.IN, 1000, "2026-07-01T13:50", 6000)
        assertEquals(Balance(tk(8000), at("2026-07-01T13:48"), tk(8000), at("2026-07-01T13:48")), list.balance())
        // The bank's app says nothing about the balance, and takes its fee too
        sms(Direction.OUT, 7000, "2026-07-07T11:30", null, fee = 10)
        assertEquals(Balance(tk(990), at("2026-07-07T11:30"), tk(8000), at("2026-07-01T13:48")), list.balance())
        // A debit card's SMS is as good as the account's own
        sms(Direction.OUT, 500, "2026-07-12T08:32", 480, kind = EntryKind.CARD_PURCHASE)
        assertEquals(tk(480), list.balance()!!.now)
        // Hidden from the totals, its money still moved
        list += entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 80, "2026-07-13T08:32") { it.copy(hiddenAt = at("2026-07-13T09:00")) }
        assertEquals(tk(400), list.balance()!!.now)
        // An SMS is missing: what the bank said, not a balance below zero
        sms(Direction.OUT, 900, "2026-07-14T08:32", null)
        assertEquals(tk(480), list.balance()!!.now)
    }

    @Test
    fun `R60 a gap is money that moved with no SMS, not SMS in another order or with the same balance`() {
        var list = listOf<Entry>()
        fun sms(dir: Direction, taka: Long, time: String, after: Long?, fee: Long? = null) =
            entry(dbbl, dir, EntryKind.TRANSFER, taka, time) { it.copy(balanceAfter = after?.let(::tk), fee = fee?.let(::tk)) }.also { list += it }
        fun gaps() = list.gaps().map { Triple(it.moved, it.from, it.to) }

        sms(Direction.IN, 1000, "2026-07-01T10:00", 5000)
        sms(Direction.OUT, 2000, "2026-07-02T10:00", 2963, fee = 37)
        // Made by hand from an SMS nobody could read, or sent by the bank's app: no balance
        sms(Direction.OUT, 63, "2026-07-03T10:00", null)
        // Sent together, the last one first
        sms(Direction.IN, 100, "2026-07-04T10:00", 3100)
        sms(Direction.IN, 100, "2026-07-04T10:01", 3000)
        // Both say what's left after both
        sms(Direction.OUT, 300, "2026-07-05T10:00", 2500)
        sms(Direction.OUT, 300, "2026-07-05T10:20", 2500)
        assertEquals(emptyList<Any>(), gaps())
        assertEquals(tk(2500), list.balance()!!.now)

        val after = sms(Direction.OUT, 100, "2026-07-08T10:00", 900)
        assertEquals(listOf(Triple(tk(-1500), at("2026-07-05T10:20"), at("2026-07-08T10:00"))), gaps())
        assertEquals(after.id, list.gaps().single().entryId)
        sms(Direction.OUT, 100, "2026-07-20T10:00", 1300)
        assertEquals(listOf(tk(-1500), tk(500)), gaps().map { it.first })
        // Adding a part of it leaves the rest, and adding the rest closes it
        sms(Direction.OUT, 1000, "2026-07-06T10:00", null)
        assertEquals(listOf(tk(-500), tk(500)), gaps().map { it.first })
        sms(Direction.OUT, 500, "2026-07-06T11:00", null)
        assertEquals(listOf(tk(500)), gaps().map { it.first })
        // Hidden, its money still moved; deleted, it never did
        list = list.map { if (it.amount == tk(1000)) it.copy(hiddenAt = at("2026-07-21T10:00")) else it }
        assertEquals(listOf(tk(500)), gaps().map { it.first })
        list = list.map { if (it.amount == tk(500)) it.copy(deletedAt = at("2026-07-21T10:00")) else it }
        assertEquals(listOf(tk(-500), tk(500)), gaps().map { it.first })
    }

    @Test
    fun `R60 the bKash SMS of 08's table, with Daraz read as Tk 50`() {
        fun chain(daraz: Long) = listOf(
            entry(bkash, Direction.IN, EntryKind.RECEIVED, 721, "2026-12-16T10:00") { it.copy(balanceAfter = tk(5721)) },
            entry(bkash, Direction.OUT, EntryKind.PAYMENT, daraz, "2026-12-17T16:12") { it.copy(balanceAfter = tk(5221)) },
            entry(bkash, Direction.OUT, EntryKind.PAYMENT, 199, "2026-12-18T10:05") { it.copy(balanceAfter = tk(5022)) },
            entry(bkash, Direction.OUT, EntryKind.CASH_OUT, 2000, "2026-12-18T17:40") { it.copy(balanceAfter = tk(2985), fee = tk(37)) },
            entry(bkash, Direction.IN, EntryKind.ADD_MONEY, 2000, "2026-12-19T11:20") { it.copy(balanceAfter = tk(4985)) },
        )
        assertEquals(listOf(tk(-450)), chain(50).gaps().map { it.moved })
        assertEquals(emptyList<Gap>(), chain(500).gaps())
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
        val hidden = earlier[0].copy(hiddenAt = at("2026-12-04T09:00"))
        val mine = earlier[0].copy(countAs = CountAs.TRANSFER)
        assertTrue(listOf(hidden, mine).earlierToTag(shwapno, groceries).isEmpty(), "hidden ones and your own transfers don't count")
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
        assertFalse(start.canDelete, "a count changes only by counting again")
    }

    @Test
    fun `R37 a loan paid back in parts, and more than was given turns nothing round`() {
        val (out, back) = Direction.OUT to Direction.IN
        assertEquals(1_000L, LoanSide.LENT.owed(listOf(out to 10_000L, back to 9_000L)))
        assertEquals(0L, LoanSide.LENT.owed(listOf(out to 10_000L, back to 9_000L, back to 1_000L)))
        assertEquals(2_000L, LoanSide.LENT.owed(listOf(back to 5_000L, out to 2_000L)), "5,000 back was for a loan from before the app")
        assertEquals(3_000L, LoanSide.BORROWED.owed(listOf(back to 4_000L, out to 1_000L)))
        assertEquals(-500L, LoanSide.HELD.owed(listOf(back to 6_000L, out to 6_500L)), "sent more of theirs than they gave (R77)")
    }

    @Test
    fun `R37 money back for one part of a loan, also when it came first`() {
        fun out(key: Long, taka: Long) = LoanPart(key, Direction.OUT, taka)
        fun back(key: Long, taka: Long, pays: Long? = null) = LoanPart(key, Direction.IN, taka, pays)
        fun sum(vararg parts: LoanPart) = LoanSide.LENT.sum(parts.toList())
        assertEquals(LoanSum(8_000, 8_000, mapOf(1L to 5_000L, 2L to 3_000L), emptyMap()), sum(out(1, 5_000), out(2, 3_000)))
        assertEquals(mapOf(1L to 2_000L, 2L to 3_000L), sum(out(1, 5_000), out(2, 3_000), back(3, 3_000)).rests, "the oldest first")
        assertEquals(mapOf(1L to 5_000L, 2L to 0L), sum(out(1, 5_000), out(2, 3_000), back(3, 3_000, 2)).rests)
        assertEquals(5_000L, sum(out(1, 5_000), out(2, 3_000), back(3, 3_000, 2)).owed)
        assertEquals(mapOf(1L to 4_000L, 2L to 0L), sum(out(1, 5_000), out(2, 3_000), back(3, 4_000, 2)).rests, "what's over goes to the oldest")
        // It came before what it's for
        val early = arrayOf(back(1, 3_000), out(2, 3_000))
        assertEquals(LoanSum(3_000, 3_000, mapOf(2L to 3_000L), mapOf(1L to 3_000L)), sum(*early))
        assertEquals(LoanSum(0, 3_000, mapOf(2L to 0L), mapOf(1L to 0L)), sum(back(1, 3_000, 2), out(2, 3_000)))
        assertEquals(LoanSum(1_000, 3_000, mapOf(2L to 1_000L), mapOf(1L to 0L)), sum(back(1, 2_000, 2), out(2, 3_000)))
        assertEquals(3_000L, sum(back(1, 3_000, 9), out(2, 3_000)).owed, "for one that's gone")
        // Without any that say, it's what owed() says
        val random = kotlin.random.Random(7)
        repeat(300) {
            val parts = List(8) { i -> if (random.nextBoolean()) out(i.toLong(), random.nextLong(1, 9)) else back(i.toLong(), random.nextLong(1, 9)) }
            assertEquals(LoanSide.LENT.owed(parts.map { it.way to it.minor }), LoanSide.LENT.sum(parts).owed, parts.toString())
        }
    }

    @Test
    fun `R38 what waits is in neither Spent nor In, but its fee is`() {
        assertTrue(waits(EntryKind.SEND_MONEY, CountAs.SPENT, sorted = false))
        assertTrue(waits(EntryKind.RECEIVED, CountAs.IN, sorted = false), "with or without a name on it")
        assertFalse(waits(EntryKind.RECEIVED, CountAs.IN, sorted = true), "your salary, or what you said you earned")
        assertFalse(waits(EntryKind.CASH_GOT, CountAs.IN, sorted = false), "you added it yourself")
        assertFalse(waits(EntryKind.PAYMENT, CountAs.SPENT, sorted = false), "a shop")
        val sent = entry(bkash, Direction.OUT, EntryKind.SEND_MONEY, 500, "2026-12-19T13:30") { it.copy(fee = tk(5)) }
        val t = totals(listOf(sent), cycle, own, categories)
        assertEquals(listOf(tk(5), tk(500)), listOf(t.spent, t.sentWaiting))
    }

    @Test
    fun `R68 Earned is the salary and what you approve, and money saved isn't Spent`() {
        val all = listOf(
            entry(dbbl, Direction.IN, EntryKind.RECEIVED, 15000, "2026-11-25T18:00") { it.copy(known = true) },
            entry(dbbl, Direction.IN, EntryKind.RECEIVED, 50000, "2026-12-02T12:00"),
            entry(dbbl, Direction.OUT, EntryKind.TRANSFER, 3000, "2026-12-05T12:00") { it.copy(categoryId = saved, fee = tk(10)) },
        )
        val t = totals(all, cycle, own, categories)
        assertEquals(listOf(tk(15000), tk(50000)), listOf(t.inflow, t.gotWaiting))
        assertEquals(listOf(tk(3000), tk(10)), listOf(t.saved, t.spent))
        assertEquals(mapOf<Long?, Money>(fees to tk(10)), t.byCategory)
        val back = entry(dbbl, Direction.IN, EntryKind.RECEIVED, 1000, "2026-12-08T12:00") { it.copy(countAs = CountAs.SPENT, categoryId = saved, known = true) }
        assertEquals(tk(2000), totals(all + back, cycle, own, categories).saved, "money back out of savings is saved no more")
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
