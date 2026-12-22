package io.github.wahidalways.takakothay.data

import io.github.wahidalways.takakothay.core.Categories
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Cycle
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.cashBalance
import io.github.wahidalways.takakothay.core.totals
import io.github.wahidalways.takakothay.sms.SmsReader
import io.github.wahidalways.takakothay.ui.sums
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Instant
import java.time.LocalDate
import java.util.regex.Pattern

/** The entry writer on a real Room database, run as Android 8.0 (M1.5's Done-when in docs/10-build-plan.md). */
@RunWith(RobolectricTestRunner::class)
class EntryWriterTest {
    private lateinit var db: AppDb
    private val dao get() = db.dao()

    // The JVM's regex needs this flag to work like Android's (07 section 3)
    private fun writer() = EntryWriter(db, "test", flags = Pattern.UNICODE_CHARACTER_CLASS)

    private val sat19 = Instant.parse("2026-12-19T10:00:00Z").toEpochMilli()
    private val minute = 60_000L
    private val day = 24 * 60 * minute

    @Before fun open() { db = AppDb.open(RuntimeEnvironment.getApplication(), name = null) }
    @After fun close() = db.close()

    /** Every sample in the rule files, one each 12 hours from 21 June: six months of SMS. */
    private fun sixMonths(): List<Sms> {
        val start = Instant.parse("2026-06-21T09:00:00Z").toEpochMilli()
        return SmsReader.bundled().values.flatMap { f -> f.sample.map { (it.from ?: f.sender?.addresses?.first() ?: "bKash") to it.text } }
            .mapIndexed { i, (from, text) -> Sms(from, text, start + i * 12 * 60 * minute) }
    }

    @Test fun `R11 reading the same 6 months twice keeps the count`() = runBlocking {
        val sms = sixMonths()
        sms.forEach { writer().write(it) }
        val entries = dao.entryCount()
        val kept = dao.smsCount()
        assertTrue("only $entries entries from ${sms.size} samples", entries > 150)

        val second = writer()
        // Personal SMS are never stored, so they read as not money again; everything else was seen before
        assertEquals(setOf(Written.SEEN_BEFORE, Written.NOT_MONEY), sms.map { second.write(it) }.toSet())
        assertEquals(entries, dao.entryCount())
        assertEquals(kept, dao.smsCount())
    }

    @Test fun `R11 the same transaction from another SMS is a duplicate`() = runBlocking {
        val w = writer()
        assertEquals(Written.ENTRY, w.write(shwapno("BLK8M2Q7RX", sat19)))
        // Same TrxID, another text (the catch-up may see a resent copy): kept under Ignored as a duplicate
        assertEquals(Written.DUPLICATE, w.write(Sms("bKash", shwapno("BLK8M2Q7RX", sat19).body + " ", sat19 + 2 * minute)))
        assertEquals(1, dao.entryCount())
        assertEquals(EntryWriter.DUPLICATE, dao.smsWith("ignored").single().reason)
    }

    @Test fun `R11 with no ID the same amount within 10 minutes is a duplicate unless the balances differ`() = runBlocking {
        val w = writer()
        // 08's example: DBBL sends Tk 2,000 twice a few minutes apart; Tk 4,450 then Tk 2,450 left, so both stay
        assertEquals(Written.ENTRY, w.write(dbbl("2,000.00", "4,450.00", sat19)))
        assertEquals(Written.ENTRY, w.write(dbbl("2,000.00", "2,450.00", sat19 + 3 * minute)))
        // The same debit sent again with the same balance is the same one
        assertEquals(Written.DUPLICATE, w.write(Sms("16216", dbbl("2,000.00", "2,450.00", sat19).body.replace("04:15:20", "04:16:27"), sat19 + 4 * minute)))
        // Outside 10 minutes it's a new debit
        assertEquals(Written.ENTRY, w.write(Sms("16216", dbbl("2,000.00", "2,450.00", sat19).body.replace("04:15:20", "04:32:00"), sat19 + 20 * minute)))
        assertEquals(3, dao.entryCount())
    }

    @Test fun `R11 a charge of the same amount as its transfer isn't a duplicate of it`() = runBlocking {
        val w = writer()
        assertEquals(Written.ENTRY, w.write(dbbl("10.00", "4,440.00", sat19, "NPSB Acc to Acc Txn")))
        assertEquals(Written.ENTRY, w.write(dbbl("10.00", "4,440.00", sat19, "Fund Transfer")))
        assertEquals(listOf(EntryKind.TRANSFER, EntryKind.PAYMENT), dao.entriesBetween(0, Long.MAX_VALUE).sortedBy { it.id }.map { it.type })
    }

    @Test fun `an amount that can't be a number goes to Unread and the import goes on`() = runBlocking {
        val good = shwapno("BLK8M2Q7RX", sat19)
        val huge = Sms("bKash", good.body.replaceFirst(Regex("Tk [\\d,.]+\\d"), "Tk 99999999999999999999.00"), sat19 + minute)
        assertEquals(listOf(Written.UNREAD, Written.ENTRY), writer().writeAll(listOf(huge, good)))
    }

    @Test fun `R14 after Shwapno is tagged once the next Shwapno payment arrives as Groceries`() = runBlocking {
        val w = writer()
        w.write(shwapno("BLK8M2Q7RX", sat19))
        val first = dao.entriesBetween(0, Long.MAX_VALUE).single()
        assertNull(first.categoryId)
        val groceries = dao.builtInCategory("groceries")!!

        db.tag(first.receiverId!!, groceries)
        w.write(shwapno("BLK9N3R8SY", sat19 + day))

        val second = dao.entriesBetween(sat19 + 1, Long.MAX_VALUE).single()
        assertEquals(first.receiverId, second.receiverId)
        assertEquals(groceries, second.categoryId)
        // Without "Also tag the earlier ones" the first stays untagged; with it, it moves too
        assertEquals(listOf(first.id), db.earlierToTag(first.receiverId!!, groceries).map { it.id })
        db.tag(first.receiverId!!, groceries, alsoEarlier = true)
        assertEquals(groceries, dao.entry(first.id)!!.categoryId)
    }

    @Test fun `R24 a DBBL debit and a bKash add money of the same amount within 30 minutes pair`() = runBlocking {
        val w = writer()
        w.write(dbbl("2,000.00", "4,450.00", sat19))
        w.write(Sms("bKash", "You have received deposit from iBanking of Tk 2,000.00 from BRAC Bank Internet Banking. Fee Tk 0.00. Balance Tk 2,710.00. TrxID QNI032VB8C at 19/12/2026 16:05", sat19 + 5 * minute))
        val (debit, add) = dao.entriesBetween(0, Long.MAX_VALUE).sortedBy { it.occurredAt }
        assertEquals(add.id, debit.pairEntryId)
        assertEquals(debit.id, add.pairEntryId)
        assertTrue(listOf(debit, add).all { it.countAs == CountAs.TRANSFER })
    }

    @Test fun `R16 a named number keeps its name for the next SMS`() = runBlocking {
        val w = writer()
        val received = { trx: String, at: Long -> Sms("bKash", "You have received Tk 500.00 from 01711000482. Fee Tk 0.00. Balance Tk 5,240.00. TrxID $trx at 21/12/2026 10:05", at) }
        w.write(received("BKX4ZQ81PA", sat19))
        val receiverId = dao.entriesBetween(0, Long.MAX_VALUE).single().receiverId!!
        assertEquals("number", dao.receiver(receiverId)!!.kind)
        db.nameNumber(receiverId, "Rafi")
        w.write(received("BKX4ZQ81PB", sat19 + day))
        assertTrue(dao.entriesBetween(0, Long.MAX_VALUE).all { it.receiverId == receiverId })
        assertEquals("Rafi", dao.receiverLabel(receiverId))
    }

    @Test fun `R8 and R59 an OTP is ignored with its code blacked out, and a fake makes no entry`() = runBlocking {
        val w = writer()
        assertEquals(Written.IGNORED, w.write(Sms("bKash", "Your bKash OTP is 482913. Do not share it with anyone.", sat19)))
        assertFalse(dao.smsWith("ignored").single().body.contains("482913"))
        assertEquals(Written.FAKE, w.write(Sms("01800000000", "You have received Tk 5,000.00 from 01700000123. Fee Tk 0.00. Balance Tk 5,240.00. TrxID BKX4ZQ81PL at 21/12/2026 10:05", sat19)))
        assertEquals(Written.NOT_MONEY, w.write(Sms("01700000123", "Ammu, can you send Tk 500 tonight?", sat19)))
        assertEquals(0, dao.entryCount())
        assertEquals(1, dao.smsWith("fake").size)
        assertEquals(2, dao.smsCount()) // the personal SMS isn't kept
    }

    @Test fun `an import keeps no old ignored or fake SMS, and a live fake names its brand`() = runBlocking {
        val w = writer()
        val otp = Sms("bKash", "Your bKash OTP is 482913. Do not share it with anyone.", sat19)
        val fake = Sms("01800000000", "You have received Tk 5,000.00 from 01700000123. Fee Tk 0.00. Balance Tk 5,240.00. TrxID BKX4ZQ81PL at 21/12/2026 10:05", sat19)
        assertEquals(listOf(Written.IGNORED, Written.FAKE), w.writeAll(listOf(otp, fake), keepIgnoredFrom = sat19 + day))
        assertEquals(0, dao.smsCount())

        val brands = mutableListOf<String>()
        w.write(fake) { brand, _ -> brands += brand.name }
        assertEquals(listOf("bKash"), brands)
        assertEquals(1, dao.smsWith("fake").size)
    }

    private fun wallet(name: String = "bkash") = runBlocking { dao.accountLines().filter { it.account.senderId == name } }

    @Test fun `two SIMs with the same wallet become two accounts once their SMS overlap`() = runBlocking {
        val w = writer()
        w.write(shwapno("BLK8M2Q7RA", sat19).copy(subId = 1))
        w.write(shwapno("BLK8M2Q7RB", sat19 + day).copy(subId = 2))
        // So far it could be one number on a replaced SIM
        assertEquals(listOf(2), wallet().map { it.sms })
        w.write(shwapno("BLK8M2Q7RC", sat19 + 2 * day).copy(subId = 1))
        assertEquals(mapOf("1" to 2, "2" to 1), wallet().associate { it.account.subId to it.sms })
        // From then on each SIM's SMS go to its own account; one that doesn't say its SIM makes no new account
        w.write(shwapno("BLK8M2Q7RD", sat19 + 3 * day).copy(subId = 2))
        w.write(shwapno("BLK8M2Q7RE", sat19 + 4 * day))
        assertEquals(mapOf("1" to 3, "2" to 2), wallet().associate { it.account.subId to it.sms })
    }

    @Test fun `a bank account is one account on any SIM`() = runBlocking {
        val w = writer()
        listOf(1, 2, 1).forEachIndexed { i, sim -> w.write(dbbl("2,00$i.00", "4,450.00", sat19 + i * day).copy(subId = sim)) }
        assertEquals(listOf(3), wallet("dutch-bangla-bank").map { it.sms })
    }

    @Test fun `R24 an account that isn't yours stays out of the totals, and its pair comes apart`() = runBlocking {
        val w = writer()
        w.write(dbbl("2,000.00", "4,450.00", sat19))
        w.write(Sms("bKash", "You have received deposit from iBanking of Tk 2,000.00 from BRAC Bank Internet Banking. Fee Tk 0.00. Balance Tk 2,710.00. TrxID QNI032VB8C at 19/12/2026 16:05", sat19 + 5 * minute))
        suspend fun sums() = totals(
            dao.entriesBetween(0, Long.MAX_VALUE).map { it.toCore() }, Cycle.calendarMonth(LocalDate.of(2026, 12, 1)), dao.ownAccountIds().toSet(),
            Categories(Category.STARTER.mapIndexed { i, key -> Category(i + 1L, key) }),
        ).let { it.spent.minor to it.inflow.minor }
        val bkash = wallet().single().account.id
        val bank = wallet("dutch-bangla-bank").single()
        assertEquals(445_000L, bank.balanceMinor)
        assertEquals(0L to 0L, sums())

        db.setOwn(setOf(bank.account.id))
        assertEquals(200_000L to 0L, sums()) // it went to someone else's bKash
        assertTrue(dao.entriesBetween(0, Long.MAX_VALUE).all { it.pairEntryId == null })
        db.setOwn(setOf(bank.account.id, bkash))
        assertEquals(0L to 0L, sums())
        assertTrue(dao.entriesBetween(0, Long.MAX_VALUE).all { it.pairEntryId != null })
    }

    @Test fun `R22 the Cash wallet starts at the count, and only later withdrawals go into it`() = runBlocking {
        val w = writer()
        val atm = { taka: String, at: Long -> Sms("16216", "Dear Sir, your A/C ***3752 debited (ATM Cash Withdrawal) by Tk$taka on 12-11-2026 06:20:10 PM C/B Tk7,300.00. NexusPay https://bit.ly/nexuspay", at) }
        suspend fun cash() = cashBalance(dao.entriesBetween(0, Long.MAX_VALUE).map { it.toCore() }, dao.cashWalletId()!!).minor
        w.write(atm("4,000.00", sat19 - day))
        db.countCash(76_000, sat19)
        assertEquals(76_000L, cash())
        // The start isn't income, and last month's withdrawal isn't "Cash, not itemised"
        assertEquals(listOf(EntryKind.CASH_FROM_ELSEWHERE), dao.entriesOn(dao.cashWalletId()!!).map { it.type })

        w.write(atm("5,000.00", sat19 + day))
        assertEquals(576_000L, cash())
        db.countCash(0, sat19 + 2 * day)
        assertEquals(0L, cash())
        assertEquals(576_000L, dao.entriesOn(dao.cashWalletId()!!).single { it.type == EntryKind.CASH_NOT_ITEMISED }.amountMinor)
        // Asked again, it changes nothing
        db.startCashWallet(sat19 + 3 * day)
        db.countCash(0, sat19 + 3 * day)
        assertEquals(2, dao.entriesOn(dao.cashWalletId()!!).size)
    }

    private suspend fun MoneyDao.entriesOn(accountId: Long) = entriesBetween(0, Long.MAX_VALUE).filter { it.accountId == accountId }

    @Test fun `R20 hidden entries leave every total, a pair goes as one, and Undo brings them back`() = runBlocking {
        val w = writer()
        w.write(shwapno("BLK8M2Q7RX", sat19 - day))
        w.write(dbbl("2,000.00", "4,450.00", sat19))
        w.write(Sms("bKash", "You have received deposit from iBanking of Tk 2,000.00 from BRAC Bank Internet Banking. Fee Tk 0.00. Balance Tk 2,710.00. TrxID QNI032VB8C at 19/12/2026 16:05", sat19 + 5 * minute))
        val lines = dao.entryLines().first()
        assertEquals(listOf(true, false), lines.map { it.paired })
        // The list adds up as the money rules do
        assertEquals(spent(), lines.sums().out.minor)
        assertEquals(64_000, spent())

        val ids = lines.map { it.id }.toSet()
        dao.setHidden(ids, sat19)
        assertEquals(0, spent())
        assertTrue(dao.entriesBetween(0, Long.MAX_VALUE).all { it.hiddenAt != null })
        assertEquals(2, dao.entryLines().first().count { it.hiddenAt != null })
        dao.setHidden(ids, null)
        assertEquals(64_000, spent())
    }

    @Test fun `R9 an Unread SMS becomes one entry by hand and leaves the list`() = runBlocking {
        val w = writer()
        val body = "Dear Customer, SI executed for BDT 2,000.00 from A/C 1171 to DPS on 16-DEC-26. Avl Bal BDT 6,450.00."
        assertEquals(Written.UNREAD, w.write(Sms("bKash", body, sat19)))
        val sms = dao.unreadSms().first().single()
        assertEquals(Money(200_000), SmsReader.firstAmount(sms.body))

        val made = MadeEntry(CountAs.SPENT, 200_000, " DPS ", dao.builtInCategory("bills"), accountId = null, occurredAt = sat19)
        assertTrue(w.make(sms.id, made))
        assertFalse("a second tap on Save makes nothing", w.make(sms.id, made))
        val line = dao.entryLines().first().single()
        assertEquals("DPS", line.who)
        assertEquals(200_000, spent())
        assertEquals(sms.id, dao.entry(line.id)!!.smsId)
        assertTrue(dao.unreadSms().first().isEmpty())
        assertEquals(Written.SEEN_BEFORE, w.write(Sms("bKash", body, sat19)))
    }

    private val addMoney = { taka: String, at: Long -> Sms("bKash", "You have received deposit from iBanking of Tk $taka from BRAC Bank Internet Banking. Fee Tk 0.00. Balance Tk 2,710.00. TrxID QNI032VB8C at 19/12/2026 16:05", at) }
    private suspend fun rows() = dao.entriesBetween(0, Long.MAX_VALUE).sortedBy { it.occurredAt }

    @Test fun `R24 a pair you take apart stays apart until you say so, and its page follows it`() = runBlocking {
        val w = writer()
        w.write(addMoney("2,000.00", sat19 + 5 * minute))
        val top = rows().single()
        assertEquals(1, dao.entryParts(top.id).size)
        w.write(dbbl("2,000.00", "4,450.00", sat19))
        val pair = rows()
        // Opened from either side, the page shows both, the earlier SMS first, and the list has one line
        for (e in pair) assertEquals(pair.map { it.id to it.smsId }, dao.entryParts(e.id).map { it.entry.id to it.sms?.id })
        assertEquals(EntryKind.ADD_MONEY, dao.entryLines().first().single().otherType)
        assertEquals(0, spent())

        db.setTransfer(pair[0].id, false)
        assertEquals(200_000, spent())
        assertEquals(1, dao.entryParts(top.id).size)
        // The next SMS and setup's "Which of these are yours?" leave it apart
        w.write(shwapno("BLK8M2Q7RX", sat19 + 6 * minute))
        db.setOwn(dao.ownAccountIds().toSet())
        assertEquals(264_000, spent())
        db.setTransfer(pair[0].id, true)
        assertEquals(pair, rows().take(2))
        assertEquals(64_000, spent())
    }

    @Test fun `R14 the first category picked for a shop tags the next ones, and the earlier ones when asked`() = runBlocking {
        val w = writer()
        val (groceries, food) = dao.builtInCategory("groceries")!! to dao.builtInCategory("food")!!
        for (i in 0..3) w.write(shwapno("BLK8M2Q7R$i", sat19 + i * day))
        val e = rows()
        val shop = e[0].receiverId!!
        db.pick(e[3].id, groceries)
        assertEquals(listOf(null, null, null, groceries), rows().map { it.categoryId })
        assertEquals(e.take(3).map { it.id }, db.earlierToTag(shop, groceries).map { it.id })
        // No, and later the same on one of them: only that one, and the others can still be asked about
        db.pick(e[2].id, groceries)
        assertEquals(listOf(null, null, groceries, groceries), rows().map { it.categoryId })
        assertEquals(e.take(2).map { it.id }, db.earlierToTag(shop, groceries).map { it.id })
        db.tag(shop, groceries, alsoEarlier = true)
        w.write(shwapno("BLK8M2Q7R4", sat19 + 4 * day))
        assertEquals(List(5) { groceries to false }, rows().map { it.categoryId to it.categoryOneOff })

        // Just this one (R15), then every one: the one-off keeps its own category
        db.pick(e[0].id, food)
        assertEquals(food to true, dao.entry(e[0].id)!!.let { it.categoryId to it.categoryOneOff })
        assertEquals(groceries, dao.rule(shop)!!.categoryId)
        val bills = dao.builtInCategory("bills")!!
        db.pick(e[1].id, bills, every = true)
        assertEquals(listOf(food, bills, bills, bills, bills), rows().map { it.categoryId })
        assertEquals(bills, dao.rule(shop)!!.categoryId)
        // Back to what the shop's others are, and it follows them again
        db.pick(e[0].id, bills)
        assertEquals(bills to false, dao.entry(e[0].id)!!.let { it.categoryId to it.categoryOneOff })
    }

    @Test fun `R14 a bank's own words name nobody, so a category stays on that one entry`() = runBlocking {
        val w = writer()
        w.write(dbbl("2,000.00", "4,450.00", sat19))
        w.write(dbbl("700.00", "3,750.00", sat19 + day))
        val (first, second) = rows()
        assertNull(first.receiverId)
        assertNull("its codes for how it went aren't a name either", dao.entryLines().first().last().who)
        val bills = dao.builtInCategory("bills")!!
        db.pick(first.id, bills)
        w.write(dbbl("900.00", "2,850.00", sat19 + 2 * day))
        assertEquals(listOf(bills, null, null), rows().map { it.categoryId })

        // Once it's between your own accounts it has no category to show, and it remembers it for when it's spending again
        db.setTransfer(first.id, true)
        assertNull(dao.entryLines().first().last().categoryId)
        db.pick(first.id, dao.builtInCategory("food")!!) // a sheet that was still open
        db.setTransfer(first.id, false)
        assertEquals(bills, dao.entryLines().first().last().categoryId)
        assertNull(second.categoryId)

        // What it says about a salary is worth keeping, though it's still nobody
        w.write(Sms("16216", "Dear Sir, your A/C ***3752 credited (SALARY FOR NOV 2026 ACME) by Tk38,000.00 on 19-12-2026 04:15:20 PM C/B Tk41,250.00. NexusPay https://bit.ly/nexuspay", sat19 + 3 * day))
        assertEquals("SALARY FOR NOV 2026 ACME" to null, dao.entryLines().first().first().let { it.who to it.receiverKey })
    }

    @Test fun `R14 the bank's charge on a transfer is tagged once, and the transfers aren't`() = runBlocking {
        val w = writer()
        val fees = dao.builtInCategory("fees")!!
        w.write(dbbl("10.00", "4,440.00", sat19, "Fund Transfer"))
        db.pick(rows().single().id, fees)
        w.write(dbbl("26,000.00", "1,450.00", sat19 + day, "NPSB Acc to Acc Txn"))
        w.write(dbbl("10.00", "1,440.00", sat19 + day + 1, "Fund Transfer"))
        assertEquals(listOf(EntryKind.PAYMENT to fees, EntryKind.TRANSFER to null, EntryKind.PAYMENT to fees), rows().map { it.type to it.categoryId })
    }

    @Test fun `R24 two banks' SMS become one transfer when you mark either one, and come apart the same`() = runBlocking {
        val w = writer()
        w.write(dbbl("5,000.00", "4,450.00", sat19))
        w.write(Sms("BRAC BANK", "TK 5,000.00 has been credited to your A/C# 00000**0001 on 19-12-26. Your A/C balance is TK 1,04,300.50. For Enquiry call: 16221", sat19 + minute))
        suspend fun list() = dao.entryLines().first().let { l -> Triple(l.size, l.sums().out.minor, l.sums().inflow.minor) }
        val apart = rows()
        assertEquals(Triple(2, 500_000L, 500_000L), list())
        for (e in apart) {
            db.setTransfer(e.id, true)
            assertEquals(Triple(1, 0L, 0L), list())
            db.setTransfer(e.id, false)
            assertEquals(apart, rows())
        }
    }

    @Test fun `R15 several at once change no rule, and Undo gives the same rows back`() = runBlocking {
        val w = writer()
        val (groceries, food) = dao.builtInCategory("groceries")!! to dao.builtInCategory("food")!!
        w.write(shwapno("BLK8M2Q7R0", sat19))
        db.pick(rows().single().id, groceries)
        w.write(dbbl("700.00", "3,750.00", sat19 + day))
        w.write(dbbl("900.00", "2,850.00", sat19 + 2 * day))
        val (shop, bank, own) = rows()
        db.setTransfer(own.id, true)
        val before = rows()

        val changed = db.categorise(before.map { it.id }.toSet(), food)
        assertEquals("a transfer has no category", before.take(2), changed)
        assertEquals(listOf(food to true, food to false, null to false), rows().map { it.categoryId to it.categoryOneOff })
        assertEquals(groceries, dao.rule(shop.receiverId!!)!!.categoryId)
        assertNull(bank.receiverId)
        db.uncategorise(changed, food)
        assertEquals(before, rows())

        // One you've picked again since stays as you picked it
        db.categorise(before.map { it.id }.toSet(), food)
        db.pick(bank.id, groceries)
        db.uncategorise(changed, food)
        assertEquals(listOf(groceries to false, groceries to false, null to false), rows().map { it.categoryId to it.categoryOneOff })
    }

    @Test fun `R20 a count's entry can't be hidden, or the wallet would no longer hold what you counted`() = runBlocking {
        db.countCash(50_000, sat19)
        db.countCash(30_000, sat19 + day)
        val count = rows().single { it.type == EntryKind.CASH_NOT_ITEMISED }
        dao.setHidden(setOf(count.id), sat19 + day)
        assertEquals(20_000L to 30_000L, spent() to cashBalance(rows().map { it.toCore() }, dao.cashWalletId()!!).minor)
        // One hidden before this rule can still come back
        dao.updateEntries(listOf(count.copy(hiddenAt = sat19)))
        dao.setHidden(setOf(count.id), null)
        assertEquals(count, dao.entry(count.id))
    }

    @Test fun `R66 a cash entry you added can be deleted and brought back, and nothing else can`() = runBlocking {
        val w = writer()
        val at = sat19 + day
        db.countCash(82_000, sat19)
        val wallet = dao.cashWalletId()!!
        suspend fun cash() = cashBalance(rows().map { it.toCore() }, wallet).minor
        val rickshaw = dao.insertEntry(EntryRow(accountId = wallet, direction = Direction.OUT, type = EntryKind.CASH_SPEND, amountMinor = 6_000, currency = Money.BDT, occurredAt = at, name = "Rickshaw", source = "hand"))
        assertEquals(76_000L to 6_000L, cash() to spent())
        assertEquals(1, dao.setDeleted(rickshaw, at))
        assertEquals(82_000L to 0L, cash() to spent())
        assertTrue(dao.entryLines().first().none { it.id == rickshaw })
        assertTrue(dao.entryParts(rickshaw).isEmpty())
        assertEquals(1, dao.setDeleted(rickshaw, null))
        assertEquals(76_000L to 6_000L, cash() to spent())

        // An SMS's entry, one made from an Unread SMS, and what a count added
        w.write(shwapno("BLK8M2Q7RX", at))
        w.write(Sms("bKash", "Dear Customer, SI executed for BDT 2,000.00 from A/C 1171 to DPS on 16-DEC-26.", at))
        w.make(dao.unreadSms().first().single().id, MadeEntry(CountAs.SPENT, 200_000, "DPS", null, null, at))
        val kept = rows().filter { it.id != rickshaw }
        assertEquals(listOf("count", "hand", "sms"), kept.map { it.source }.sorted())
        for (e in kept) assertEquals(e.source, 0, dao.setDeleted(e.id, at))
        assertEquals(kept, rows().filter { it.id != rickshaw })
    }

    @Test fun `R16 a number named once keeps its name on another bank's transfer to it`() = runBlocking {
        val w = writer()
        w.write(Sms("bKash", "You have received Tk 500.00 from 01711000482. Fee Tk 0.00. Balance Tk 5,240.00. TrxID BKX4ZQ81PA at 21/12/2026 10:05", sat19))
        w.write(Sms("BRAC BANK", "Tk 2,000.00 has been transferred from your BBL A/C: 0**0001 to BKASH wallet: 01711000482. Available balance is Tk 64,200.50. Queries: call 16221.", sat19 + day))
        db.nameNumber(rows()[0].receiverId!!, "Rafi")
        assertEquals(listOf("Rafi", "Rafi"), dao.entryLines().first().map { it.who })
    }

    private suspend fun spent(): Long {
        val categories = Categories(Category.STARTER.mapIndexed { i, key -> Category(i + 1L, key) })
        return totals(dao.entriesBetween(0, Long.MAX_VALUE).map { it.toCore() }, Cycle(LocalDate.of(2026, 1, 1), null), dao.ownAccountIds().toSet(), categories).spent.minor
    }

    private fun shwapno(trx: String, at: Long) =
        Sms("bKash", "Payment of Tk 640.00 to SHWAPNO-Mirpur 10 is successful. Balance Tk 3,240.00. TrxID $trx at 20/12/2026 13:30", at)

    private fun dbbl(taka: String, balance: String, at: Long, what: String = "Fund Transfer Debit") = Sms(
        "16216",
        "Dear Sir, your A/C ***3752 debited ($what) by Tk$taka on 19-12-2026 04:15:20 PM C/B Tk$balance. NexusPay https://bit.ly/nexuspay",
        at,
    )
}
