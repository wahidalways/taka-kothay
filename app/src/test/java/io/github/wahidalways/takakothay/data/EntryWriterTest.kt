package io.github.wahidalways.takakothay.data

import android.database.sqlite.SQLiteDatabase
import io.github.wahidalways.takakothay.core.BillAnswer
import io.github.wahidalways.takakothay.core.BillStatus
import io.github.wahidalways.takakothay.core.Categories
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Cycle
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.Totals
import io.github.wahidalways.takakothay.core.cashBalance
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.core.totals
import io.github.wahidalways.takakothay.sms.SmsReader
import io.github.wahidalways.takakothay.ui.EntriesData
import io.github.wahidalways.takakothay.ui.addsTo
import io.github.wahidalways.takakothay.ui.boughtFor
import io.github.wahidalways.takakothay.ui.cameFirst
import io.github.wahidalways.takakothay.ui.debts
import io.github.wahidalways.takakothay.ui.maybeBack
import io.github.wahidalways.takakothay.ui.months
import io.github.wahidalways.takakothay.ui.sums
import io.github.wahidalways.takakothay.ui.toCore
import io.github.wahidalways.takakothay.ui.totals
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.regex.Pattern
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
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

    @Test fun `R14 a shop the app knows gets its category once, and yours is never changed`() = runBlocking {
        val w = writer()
        val groceries = dao.builtInCategory("groceries")!!
        val food = dao.builtInCategory("food")!!
        w.write(shwapno("BLK8M2Q7RX", sat19))
        db.knowShops()
        val first = rows().single()
        assertEquals(groceries, first.categoryId)
        // Yours from now on
        db.tag(first.receiverId!!, food)
        w.write(shwapno("BLK8M2Q7RY", sat19 + 20 * minute))
        db.knowShops()
        assertEquals(listOf(groceries, food), rows().sortedBy { it.id }.map { it.categoryId })
        // A rule you deleted stays deleted
        dao.setRuleDeleted(first.receiverId!!, 1)
        w.write(shwapno("BLK8M2Q7RZ", sat19 + 40 * minute))
        db.knowShops()
        assertNull(rows().maxByOrNull { it.id }!!.categoryId)
    }

    @Test fun `R14 a shop waits while its category is turned off`() = runBlocking {
        dao.setCategoryOff(dao.builtInCategory("groceries")!!, 1)
        writer().write(shwapno("BLK8M2Q7RX", sat19))
        db.knowShops()
        assertNull(rows().single().categoryId)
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

    @Test fun `R11 a bill in the bank's app sends two SMS and makes one entry, whichever comes first`() = runBlocking {
        val debit = dbbl("1,234.00", "420.00", sat19)
        val bill = bill("1,234.00", "DPDC Postpaid Meter Id 1234", "0000001234", sat19 + 1000)
        for (two in listOf(listOf(debit, bill), listOf(bill, debit))) {
            assertEquals(listOf(Written.ENTRY, Written.DUPLICATE), writer().writeAll(two))
            val e = rows().single()
            assertEquals(listOf(EntryKind.BILL_PAY, 123_400L, null, 42_000L, "0000001234"), listOf(e.type, e.amountMinor, e.feeMinor, e.balanceAfterMinor, e.trxId))
            assertEquals("DPDC Postpaid Meter Id 1234", dao.receiver(e.receiverId!!)!!.name)
            assertEquals(bill.body, dao.sms(e.smsId!!)!!.body)
            assertEquals(debit.body, dao.smsWith("ignored").single().body)
            // On the numbered account, and no second one is left over
            assertEquals(listOf("3752"), wallet("dutch-bangla-bank").map { it.account.numberTail })
            // Either SMS sent again changes nothing
            assertEquals(listOf(Written.DUPLICATE, Written.DUPLICATE), writer().writeAll(two.map { it.copy(body = it.body + " ") }))
            close()
            open()
        }
    }

    @Test fun `R17 what the debit took on top of the bill is a fee`() = runBlocking {
        val w = writer()
        w.write(dbbl("9,000.00", "4,200.00", sat19))
        w.write(bill("8,950.00", "UNIV Id 5678", "0000001235", sat19))
        val e = rows().single()
        assertEquals(895_000L to 5_000L, e.amountMinor to e.feeMinor)
        assertEquals(900_000L, spent())
        // Read again once its ignored copy is gone, as after a restore, it still isn't a second payment
        assertEquals(Written.DUPLICATE, w.write(dbbl("9,000.00", "4,200.00", sat19).let { it.copy(body = it.body + " ") }))
    }

    @Test fun `R11 a second bill of the same amount, and a transfer beside a bill, keep their own entries`() = runBlocking {
        val w = writer()
        w.write(dbbl("500.00", "4,000.00", sat19))
        w.write(dbbl("500.00", "3,500.00", sat19 + 30_000))
        w.write(bill("500.00", "DPDC Postpaid Meter Id 1234", "0000000001", sat19 + 31_000))
        w.write(bill("500.00", "DPDC Postpaid Meter Id 1234", "0000000002", sat19 + 32_000))
        assertEquals(2, rows().size)
        assertEquals(setOf(400_000L, 350_000L), rows().map { it.balanceAfterMinor }.toSet())
        // More than a charge apart, or minutes later: not the same payment
        w.write(dbbl("700.00", "2,800.00", sat19 + 60_000))
        w.write(bill("500.00", "UNIV Id 5678", "0000000003", sat19 + 61_000))
        w.write(bill("700.00", "UNIV Id 5678", "0000000004", sat19 + 10 * minute))
        assertEquals(5, rows().size)
        // A bill whose debit never came is still on the bank's own account
        assertEquals(1, wallet("dutch-bangla-bank").size)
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

    private fun brac(taka: String, balance: String, at: Long) = Sms("BRAC BANK", "Your BRAC Bank A/C#00000**0001 has been credited by TK $taka by EFT from other bank. A/C balance is TK $balance. Query:16221.", at)

    @Test fun `R24 a bank transfer that arrives a day later joins, and two that fit are asked about`() = runBlocking {
        val w = writer()
        w.write(dbbl("20,000.00", "4,450.00", sat19))
        assertEquals(2_000_000, spent())
        w.write(brac("20,000.00", "31,200.50", sat19 + day))
        assertEquals("your own money isn't spent", 0, spent())
        assertTrue(rows().all { it.pairEntryId != null && it.countAs == CountAs.TRANSFER })
        db.setTransfer(rows()[0].id, false)
        db.joinMoves()
        assertTrue("taken apart, it stays apart", rows().all { it.pairEntryId == null })

        w.write(dbbl("500.00", "3,950.00", sat19 + 2 * day))
        w.write(dbbl("500.00", "3,450.00", sat19 + 2 * day + 60 * minute))
        w.write(brac("500.00", "31,508.84", sat19 + 3 * day))
        suspend fun asked() = db.checks().first().moves
        val move = asked().single()
        assertEquals(2, move.from.size)
        db.answerMove(move.into.id, null)
        assertEquals("someone else's isn't asked again", 0, asked().size)
        db.unanswerMove(move.into.id)
        assertEquals(listOf(move), asked())
        db.answerMove(move.into.id, move.from[1].id)
        assertEquals(move.into.id, dao.entry(move.from[1].id)!!.pairEntryId)
        assertEquals(0, asked().size)
        db.unanswerMove(move.into.id)
        assertEquals(listOf(move), asked())
    }

    @Test fun `R24 one you pick joins, and what the bank kept on the way is a fee`() = runBlocking {
        val w = writer()
        w.write(dbbl("5,000.00", "4,450.00", sat19))
        w.write(brac("4,990.00", "31,200.50", sat19 + day))
        val apart = rows()
        assertEquals("not by itself", listOf(null, null), apart.map { it.pairEntryId })
        assertEquals(listOf(apart[1]), db.ownMatches(apart[0].id))
        val before = db.joinOwn(apart[0].id, apart[1].id)
        val line = dao.entryLines().first().single()
        assertEquals(499_000L to 1_000L, line.amountMinor to line.feeMinor)
        assertEquals("only the charge is spent", 1_000L, listOf(line).sums().out.minor)
        db.unjoin(before)
        assertEquals(apart, rows())

        // From the side that received it, and with none of them
        db.joinOwn(apart[1].id, apart[0].id)
        assertEquals(1, dao.entryLines().first().size)
        db.setTransfer(apart[0].id, false)
        assertEquals("apart, the SMS's own amounts are back", listOf(499_000L, 500_000L), dao.entryLines().first().map { it.amountMinor })
        db.unjoin(db.joinOwn(apart[0].id, null).also { assertEquals(0, spent()) })
        assertEquals(500_000, spent())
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

    private fun wallet(name: String = "bkash") = runBlocking { db.accountLines().filter { it.account.senderId == name } }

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
        ).let { it.sentWaiting.minor to it.inflow.minor }
        val bkash = wallet().single().account.id
        val bank = wallet("dutch-bangla-bank").single()
        assertEquals(445_000L, bank.balance?.now?.minor)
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
        db.setHidden(ids, sat19)
        assertEquals(0, spent())
        assertTrue(dao.entriesBetween(0, Long.MAX_VALUE).all { it.hiddenAt != null })
        assertEquals(2, dao.entryLines().first().count { it.hiddenAt != null })
        db.setHidden(ids, null)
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

    @Test fun `R24 two banks' SMS are one transfer, come apart from either one, and go back when you mark either`() = runBlocking {
        val w = writer()
        w.write(dbbl("5,000.00", "4,450.00", sat19))
        w.write(Sms("BRAC BANK", "TK 5,000.00 has been credited to your A/C# 00000**0001 on 19-12-26. Your A/C balance is TK 1,04,300.50. For Enquiry call: 16221", sat19 + minute))
        suspend fun list() = dao.entryLines().first().let { l -> Triple(l.size, l.sums().out.minor, l.sums().inflow.minor) }
        assertEquals("joined by itself", Triple(1, 0L, 0L), list())
        db.setTransfer(rows()[0].id, false)
        val apart = rows()
        assertEquals("both wait until you say what they were", Triple(2, 0L, 0L), list())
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
        db.setHidden(setOf(count.id), sat19 + day)
        assertEquals(20_000L to 30_000L, spent() to cashBalance(rows().map { it.toCore() }, dao.cashWalletId()!!).minor)
        // One hidden before this rule can still come back
        dao.updateEntries(listOf(count.copy(hiddenAt = sat19)))
        db.setHidden(setOf(count.id), null)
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
        assertEquals(1, db.setDeleted(rickshaw, at))
        assertEquals(82_000L to 0L, cash() to spent())
        assertTrue(dao.entryLines().first().none { it.id == rickshaw })
        assertTrue(dao.entryParts(rickshaw).isEmpty())
        assertEquals(1, db.setDeleted(rickshaw, null))
        assertEquals(76_000L to 6_000L, cash() to spent())

        // An SMS's entry, one made from an Unread SMS, and what a count added
        w.write(shwapno("BLK8M2Q7RX", at))
        w.write(Sms("bKash", "Dear Customer, SI executed for BDT 2,000.00 from A/C 1171 to DPS on 16-DEC-26.", at))
        w.make(dao.unreadSms().first().single().id, MadeEntry(CountAs.SPENT, 200_000, "DPS", null, null, at))
        val kept = rows().filter { it.id != rickshaw }
        assertEquals(listOf("count", "hand", "sms"), kept.map { it.source }.sorted())
        for (e in kept) assertEquals(e.source, 0, db.setDeleted(e.id, at))
        assertEquals(kept, rows().filter { it.id != rickshaw })
    }

    @Test fun `R16 a number named once keeps its name on another bank's transfer to it`() = runBlocking {
        val w = writer()
        w.write(Sms("bKash", "You have received Tk 500.00 from 01711000482. Fee Tk 0.00. Balance Tk 5,240.00. TrxID BKX4ZQ81PA at 21/12/2026 10:05", sat19))
        w.write(Sms("BRAC BANK", "Tk 2,000.00 has been transferred from your BBL A/C: 0**0001 to BKASH wallet: 01711000482. Available balance is Tk 64,200.50. Queries: call 16221.", sat19 + day))
        db.nameNumber(rows()[0].receiverId!!, "Rafi")
        assertEquals(listOf("Rafi", "Rafi"), dao.entryLines().first().map { it.who })
    }

    private fun withdraw(taka: String, at: Long) = Sms("16216", "Dear Sir, your A/C ***3752 debited (ATM Cash Withdrawal) by Tk$taka on 12-11-2026 06:20:10 PM C/B Tk7,300.00. NexusPay https://bit.ly/nexuspay", at)
    private fun spend(minor: Long, at: Long, name: String = "") = MadeEntry(CountAs.SPENT, minor, name, null, null, at)
    private suspend fun difference() = dao.cashCounts().first().entryId?.let { dao.entry(it) }?.let { it.type to it.amountMinor }
    private suspend fun state() = Triple(db.cashHeld().minor, difference(), spent())

    /** 05-add-cash: Tk 140 on Tuesday, Tk 2,000 out on Friday, the rickshaw on Saturday, Tk 760 counted on Sunday. */
    private suspend fun mockup() {
        db.countCash(14_000, sat19 - 4 * day)
        writer().write(withdraw("2,000.00", sat19 - day))
        db.addCash(spend(6_000, sat19, "Rickshaw"), sat19)
        assertEquals(208_000L, db.toCount(sat19 + day).expectedMinor)
        db.countCash(76_000, sat19 + day)
    }

    @Test fun `R22 cash from before a count goes into its difference, and the wallet keeps what you counted`() = runBlocking {
        mockup()
        val sun = sat19 + day
        assertEquals(Triple(76_000L, EntryKind.CASH_NOT_ITEMISED to 132_000L, 138_000L), state())
        db.addCash(spend(6_000, sat19, "Tea"), sun + minute)
        assertEquals(Triple(76_000L, EntryKind.CASH_NOT_ITEMISED to 126_000L, 138_000L), state())
        assertEquals(202_000L, dao.cashCounts().first().expectedMinor)
        // Moved to after the count, it does come out of the wallet
        val tea = rows().single { it.name == "Tea" }.id
        db.edit(tea, spend(6_000, sun + minute, "Tea"))
        assertEquals(Triple(70_000L, EntryKind.CASH_NOT_ITEMISED to 132_000L, 144_000L), state())
        // More than went missing: the rest came from elsewhere
        db.edit(tea, spend(140_000, sat19, "Tea"))
        assertEquals(Triple(76_000L, EntryKind.CASH_FROM_ELSEWHERE to 8_000L, 146_000L), state())
    }

    @Test fun `R22 what a count found missing goes to family once, told then or later`() = runBlocking {
        val family = dao.categories().first().first { it.builtInKey == "family" }.id
        val sun = sat19 + day
        db.countCash(1_500_000, sat19)
        db.countCash(200_000, sun, given = mapOf(family to 1_000_000))
        assertEquals(Triple(200_000L, EntryKind.CASH_NOT_ITEMISED to 300_000L, 1_300_000L), state())
        assertEquals(CashHeld(200_000, sun, 300_000), db.cashHeld())
        // Counted again at once: family's stays written, and only the rest changes
        val again = db.toCount(sun + minute)
        assertEquals(500_000L, again.expectedMinor)
        db.countCash(250_000, sun + minute, again.corrects?.id)
        assertEquals(Triple(250_000L, EntryKind.CASH_NOT_ITEMISED to 250_000L, 1_250_000L), state())

        // Remembered after a count: dated by it, it comes off what was missing, and undone it's back
        db.countCash(50_000, sun + day)
        val late = db.addCash(spend(150_000, db.cashHeld().countedAt), sun + day + minute)
        assertEquals(Triple(50_000L, EntryKind.CASH_NOT_ITEMISED to 50_000L, 1_450_000L), state())
        db.setDeleted(late, sun + day + 2 * minute)
        assertEquals(Triple(50_000L, EntryKind.CASH_NOT_ITEMISED to 200_000L, 1_450_000L), state())
    }

    @Test fun `R66 cash from before a count, deleted or hidden, changes that count and not the wallet, and so does bringing it back`() = runBlocking {
        mockup()
        val (atm, rickshaw) = rows().filter { it.source != "count" }.map { it.id }
        db.setDeleted(rickshaw, sat19 + 2 * day)
        assertEquals(Triple(76_000L, EntryKind.CASH_NOT_ITEMISED to 138_000L, 138_000L), state())
        // With the rest of the list picked too, the count's own entry stays as it is
        db.setHidden(rows().map { it.id }.toSet(), sat19 + 2 * day)
        assertEquals(Triple(76_000L, EntryKind.CASH_FROM_ELSEWHERE to 62_000L, 0L), state())
        db.countCash(70_000, sat19 + 3 * day)
        db.setHidden(setOf(atm), null)
        db.setDeleted(rickshaw, null)
        // Sunday's Tk 1,320 and the rickshaw, then Tk 60 on Tuesday
        assertEquals(Triple(70_000L, EntryKind.CASH_NOT_ITEMISED to 6_000L, 144_000L), state())
    }

    @Test fun `R24 a cash in that wasn't your own cash leaves the count it was in`() = runBlocking {
        db.countCash(76_000, sat19 - day)
        writer().write(Sms("bKash", "Cash In Tk 500.00 from 01800000620 successful. Fee Tk 0.00. Balance Tk 508.21. TrxID YNU9DS00I9 at 24/06/2026 20:32. Download App: https://bKa.sh/8app", sat19))
        db.countCash(76_000, sat19 + day)
        val yours = Triple(76_000L, EntryKind.CASH_FROM_ELSEWHERE to 50_000L, 0L)
        assertEquals(yours, state())
        val cashIn = rows().single { it.type == EntryKind.CASH_IN }.id
        db.setTransfer(cashIn, false)
        assertEquals(Triple(76_000L, null, 0L), state())
        db.setTransfer(cashIn, true)
        assertEquals(yours, state())
    }

    @Test fun `R22 cash from an account that isn't yours isn't in your wallet`() = runBlocking {
        db.startCashWallet(sat19 - 3 * day)
        db.addCash(spend(6_000, sat19 - 2 * day), sat19 - 2 * day)
        writer().write(withdraw("5,000.00", sat19 - day))
        val bank = wallet("dutch-bangla-bank").single().account.id
        db.setOwn(emptySet())
        assertEquals(-6_000L, db.cashHeld().minor)
        db.setOwn(setOf(bank))
        assertEquals(494_000L, db.cashHeld().minor)
        db.countCash(76_000, sat19)
        val yours = state()
        db.setOwn(emptySet())
        assertEquals(Triple(76_000L, EntryKind.CASH_FROM_ELSEWHERE to 82_000L, 6_000L), state())
        db.setOwn(setOf(bank))
        assertEquals(yours, state())
    }

    @Test fun `R22 a cash out read late was in the count already, and cash from before the wallet stays out of it`() = runBlocking {
        db.countCash(76_000, sat19)
        db.countCash(276_000, sat19 + day)
        assertEquals(EntryKind.CASH_FROM_ELSEWHERE to 200_000L, difference())
        writer().write(withdraw("2,000.00", sat19 + day - minute))
        assertEquals(Triple(276_000L, null, 0L), state())
        // October's gift isn't Tk 3,000 of "Cash, not itemised"
        db.addCash(MadeEntry(CountAs.IN, 300_000, "Gift", null, null, sat19 - 60 * day), sat19 + 2 * day)
        assertEquals(Triple(276_000L, null, 0L), state())
        assertEquals(EntryKind.CASH_GOT to Direction.IN, rows().single { it.name == "Gift" }.let { it.type to it.direction })
    }

    @Test fun `R22 a second count within minutes corrects the first`() = runBlocking {
        mockup()
        val typo = sat19 + day + 60 * minute
        db.countCash(7_600, typo)
        val to = db.toCount(typo + 3 * minute)
        assertEquals(76_000L to 76_000L, to.before!!.countedMinor to to.expectedMinor)
        db.countCash(76_000, typo + 3 * minute, to.corrects?.id)
        assertEquals(Triple(76_000L, null, 138_000L), state())
        assertEquals("the start, Tuesday, Sunday and the corrected one", 4, dao.cashCounts().size)
        assertNull("later, a count stands by itself", db.toCount(typo + 30 * minute).corrects)
        // Saturday's tea was in Sunday's count, not in the one after it
        db.addCash(spend(6_000, sat19, "Tea"), typo + day)
        assertEquals(Triple(76_000L, null, 138_000L), state())
    }

    @Test fun `R22 cash you write before you ever count says nothing about what's on you`() = runBlocking {
        db.addCash(spend(6_000, sat19), sat19)
        assertEquals(6_000L, spent())
        assertEquals(CashHeld(0, 0, started = false), db.cashHeld())
        assertEquals("no cash out goes in yet", emptyList<CashCountRow>(), dao.cashCounts())
        db.countCash(76_000, sat19 + day)
        assertEquals("what you wrote was gone before you counted", 76_000L to 6_000L, db.cashHeld().minor to spent())
        db.addCash(spend(6_000, sat19 + 2 * day), sat19 + 2 * day)
        assertEquals(70_000L, db.cashHeld().minor)
    }

    @Test fun `B3 more than you have, and the first spend`() = runBlocking {
        db.startCashWallet(sat19 - 1)
        db.addCash(spend(6_000, sat19), sat19)
        assertEquals(-6_000L to 6_000L, db.cashHeld().minor to spent())
        assertNull("the wallet's start is nobody's count", db.toCount(sat19 + minute).corrects)
        db.countCash(76_000, sat19 + day)
        // Right after a count, and still a count of its own
        val at = sat19 + day + minute
        db.addCash(spend(90_000, at, "Fish market"), at, onYou = 30_000)
        assertEquals(Triple(30_000L, EntryKind.CASH_FROM_ELSEWHERE to 44_000L, 96_000L), state())
        // Save anyway
        db.addCash(spend(40_000, at + day), at + day)
        assertEquals(-10_000L to 136_000L, db.cashHeld().minor to spent())
        // The fish and its count are of the same moment, so it stays Tk 300 that was on you
        db.edit(rows().single { it.name == "Fish market" }.id, spend(80_000, at, "Fish market"))
        assertEquals(-10_000L to 126_000L, db.cashHeld().minor to spent())
    }

    @Test fun `R20 Edit finds a transfer's other half and loses it again, and never touches an SMS's own entry`() = runBlocking {
        val w = writer()
        w.write(dbbl("50.00", "4,450.00", sat19 - day))
        val bank = rows().single()
        w.write(Sms("bKash", "Dear Customer, SI executed for BDT 2,000.00 from A/C 1171 to DPS on 16-DEC-26.", sat19))
        fun dps(minor: Long, name: String = "DPS") = MadeEntry(CountAs.SPENT, minor, name, null, bank.accountId, sat19)
        w.make(dao.unreadSms().first().single().id, dps(20_000))
        w.write(addMoney("2,000.00", sat19 + 5 * minute))
        val made = rows().single { it.source == "hand" }
        assertEquals(25_000L, spent())
        db.edit(made.id, dps(200_000))
        assertEquals(5_000L, spent())
        // As when the SMS came while the form was open: apart first, and the new amount fits nothing
        db.edit(made.id, dps(20_000))
        assertEquals(25_000L, spent())
        assertTrue(rows().all { it.pairEntryId == null })
        // Taken apart by hand, a new name doesn't join them again
        db.edit(made.id, dps(200_000))
        db.setTransfer(made.id, false)
        db.edit(made.id, dps(200_000, "DPS December"))
        assertEquals(205_000L, spent())
        assertEquals(made.smsId, dao.entry(made.id)!!.smsId)
        db.edit(bank.id, dps(100))
        assertEquals(bank, dao.entry(bank.id))
    }

    @Test fun `R20 Edit changes the kind, and money that came in still came in as a transfer`() = runBlocking {
        val w = writer()
        db.countCash(76_000, sat19 - day)
        w.write(Sms("bKash", "Dear Customer, SI executed for BDT 2,000.00 from A/C 1171 to DPS on 16-DEC-26.", sat19))
        fun form(countAs: CountAs, account: Long?) = MadeEntry(countAs, 200_000, "Refund", null, account, sat19)
        w.make(dao.unreadSms().first().single().id, form(CountAs.IN, dao.cashWalletId()))
        val made = rows().single { it.source == "hand" }
        assertEquals(276_000L, db.cashHeld().minor)
        // It was bKash's after all, which had no account yet
        db.edit(made.id, form(CountAs.TRANSFER, null))
        assertEquals(76_000L, db.cashHeld().minor)
        assertEquals(made.copy(accountId = wallet().single().account.id, countAs = CountAs.TRANSFER), dao.entry(made.id))
        db.setTransfer(made.id, false)
        assertEquals(CountAs.IN to 0L, dao.entry(made.id)!!.countAs to spent())

        db.addCash(spend(6_000, sat19), sat19)
        val got = rows().single { it.type == EntryKind.CASH_SPEND }
        db.edit(got.id, MadeEntry(CountAs.IN, 6_000, "", null, null, sat19))
        assertEquals(EntryKind.CASH_GOT to Direction.IN, dao.entry(got.id)!!.let { it.type to it.direction })
        assertEquals(82_000L to 0L, db.cashHeld().minor to spent())
    }

    @Test fun `R13 and R66 a deleted category's entries count as Other, and go back when it's restored`() = runBlocking {
        val w = writer()
        val other = dao.builtInCategory("other")!!
        val pets = dao.insertCategory(CategoryRow(name = "Pets", colour = "other"))
        w.write(shwapno("BLK8M2Q7R0", sat19))
        val shop = rows().single().receiverId!!
        db.tag(shop, pets, alsoEarlier = true)
        suspend fun shown() = dao.entryLines().first().map { it.categoryId }
        assertEquals(listOf(pets), shown())

        dao.setCategoryDeleted(pets, sat19)
        assertEquals(listOf(other), shown())
        // Nothing is moved yet, not even for one that arrives meanwhile, so Restore puts all of it back
        w.write(shwapno("BLK8M2Q7R1", sat19 + day))
        assertEquals(listOf(other, other), shown())
        assertEquals(64_000L * 2, spent())
        dao.setCategoryDeleted(pets, null)
        assertEquals(listOf(pets, pets), shown())

        dao.removeCategory(pets)
        assertEquals(listOf(other, other), rows().map { it.categoryId })
        assertEquals(other, dao.rule(shop)!!.categoryId)
        assertTrue(dao.categories().first().none { it.id == pets })
    }

    @Test fun `R13 a category that came with the app is turned off, not deleted, and its rule waits until it's on again`() = runBlocking {
        val w = writer()
        val (groceries, food) = dao.builtInCategory("groceries")!! to dao.builtInCategory("food")!!
        w.write(shwapno("BLK8M2Q7R0", sat19))
        val shop = rows().single().receiverId!!
        db.tag(shop, groceries, alsoEarlier = true)
        dao.setCategoryDeleted(groceries, sat19)
        dao.setCategoryOff(dao.builtInCategory("fees")!!, sat19)
        dao.setCategoryOff(dao.builtInCategory("other")!!, sat19)
        assertTrue(dao.categories().first().all { it.deletedAt == null && it.offAt == null })

        dao.setCategoryOff(groceries, sat19)
        w.write(shwapno("BLK8M2Q7R1", sat19 + day))
        assertEquals(listOf(groceries, null), dao.entryLines().first().reversed().map { it.categoryId })
        dao.setCategoryOff(groceries, null)
        w.write(shwapno("BLK8M2Q7R2", sat19 + 2 * day))
        assertEquals(listOf(groceries, null, groceries), rows().map { it.categoryId })

        // Another one picked while it's off becomes the shop's
        dao.setCategoryOff(groceries, sat19)
        db.pick(rows()[1].id, food)
        assertEquals(food to false, rows()[1].let { it.categoryId to it.categoryOneOff })
        assertEquals(food, dao.rule(shop)!!.categoryId)
    }

    @Test fun `a bank you turned off isn't read, and turned on again it reads what came meanwhile`() = runBlocking {
        val off = mutableSetOf("bkash")
        val w = EntryWriter(db, "test", flags = Pattern.UNICODE_CHARACTER_CLASS, off = { off })
        val sms = listOf(shwapno("BLK8M2Q7R0", sat19), dbbl("2,000.00", "4,450.00", sat19))
        assertEquals(listOf(Written.NOT_MONEY, Written.ENTRY), w.writeAll(sms))
        assertEquals(1, dao.smsCount())
        // Someone pretending to be it is still caught
        assertEquals(Written.FAKE, w.write(Sms("01800000000", "You have received Tk 5,000.00 from 01700000123. Fee Tk 0.00. Balance Tk 5,240.00. TrxID BKX4ZQ81PL at 21/12/2026 10:05", sat19)))
        off.clear()
        assertEquals(listOf(Written.ENTRY, Written.SEEN_BEFORE), w.writeAll(sms))
    }

    @Test fun `Q6 a phone with the first database keeps every row when the app updates`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val file = app.getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        // As that version made it, from the schema kept in the repo
        val old = JSONObject(File("schemas/${AppDb::class.java.name}/1.json").readText()).getJSONObject("database")
        fun JSONArray.objects() = List(length()) { getJSONObject(it) }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { sql ->
            for (table in old.getJSONArray("entities").objects()) for (it in listOf(table) + table.optJSONArray("indices")?.objects().orEmpty()) {
                sql.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
            }
            old.getJSONArray("setupQueries").let { q -> for (i in 0 until q.length()) sql.execSQL(q.getString(i)) }
            sql.execSQL("INSERT INTO category (id, builtInKey, name, colour) VALUES (2, 'groceries', 'Bazar', 'groceries')")
            sql.execSQL("INSERT INTO account (id, kind, senderId, name, numberTail, subId, currency, isOwn, noSalaryQuestion) VALUES (1, 'wallet', 'bkash', '', '', '', 'BDT', 1, 0)")
            // Money you sent that an older version called income with the rest from that number
            sql.execSQL("INSERT INTO entry (id, accountId, direction, type, countAs, amountMinor, currency, occurredAt, name, categoryOneOff, note, photoFile, source, isSalary, amountCheck, noRepaymentQuestion) VALUES (1, 1, 'out', 'send_money', 'in', 50000, 'BDT', 1, '', 0, '', '', 'sms', 0, '', 0)")
            sql.version = 1
        }
        val now = AppDb.open(app, "old.db")
        assertFalse("the copy goes after a good open", upgradeCopy(file).exists())
        assertEquals("and gets the categories that came later", listOf(CategoryRow(2, "groceries", "Bazar", "groceries"), CategoryRow(3, "saved", "", "other")) + Category.STARTER.drop(12).mapIndexed { i, k -> CategoryRow(4L + i, k, "", "other") }, now.dao().categories().first())
        assertEquals(listOf(1L), now.dao().ownAccountIds())
        assertEquals("what you sent waits for your answer again", CountAs.SPENT to true, now.dao().entry(1)!!.let { it.countAs to it.toCore().waits })
        now.close()
    }

    @Test fun `Q6 a failed update keeps a copy`() {
        val app = RuntimeEnvironment.getApplication()
        val file = app.getDatabasePath("stuck.db")
        AppDb.open(app, "stuck.db").close()
        fun sql(run: (SQLiteDatabase) -> Unit) = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use(run)
        // Says it's version 6 but already has the column 7 added, so that step fails
        sql { it.version = 6 }
        repeat(2) { assertTrue(runCatching { AppDb.open(app, "stuck.db") }.isFailure) }
        SQLiteDatabase.openDatabase(File(upgradeCopy(file), "stuck.db").path, null, SQLiteDatabase.OPEN_READWRITE).use { assertEquals(6, it.version) }
        sql {
            assertEquals(6, it.version)
            it.version = VERSION
        }
        AppDb.open(app, "stuck.db").close()
        assertFalse(upgradeCopy(file).exists())
    }

    private fun LocalDate.noon() = atTime(12, 0).atZone(DHAKA).toInstant().toEpochMilli()
    private suspend fun bill() = db.bills().first().single()

    @Test fun `R33 a payment's SMS marks the bill paid, and hiding the entry opens it again`() = runBlocking {
        val w = writer()
        w.write(shwapno("BLK8M2Q7RX", sat19 - 31 * day))
        val on = LocalDate.of(2026, 12, 20)
        dao.saveBill(BillRow(name = "Shwapno", amountMinor = 64_000, firstDueOn = "$on"))
        db.payBills()
        assertEquals("November's isn't December's", on, bill().next)

        w.write(shwapno("BLK8M2Q7RY", sat19))
        val e = dao.entryLines().first().first()
        assertEquals(BillAnswer(BillStatus.PAID, Money(e.amountMinor), e.id), bill().answers[on])
        assertEquals("it learned who it's paid to", e.receiverId, bill().receiverId)
        assertEquals(on.plusMonths(1), bill().next)

        db.setHidden(setOf(e.id), sat19)
        assertEquals("a hidden payment pays nothing", on, bill().next)
        db.setHidden(setOf(e.id), null)
        db.answerBill(bill(), on, BillStatus.OPEN)
        db.payBills()
        assertEquals("you said it isn't paid", on, bill().next)
        db.answerBill(bill(), on, BillStatus.PAID, e)
        assertEquals(1, bill().paid)

        // A deposit's payment is saved, not spent, and Undo puts it back
        dao.saveBill(BillRow(name = "Shwapno", amountMinor = 64_000, firstDueOn = "$on", saving = true))
        val dps = db.bills().first().last()
        val sort = suspend { dao.entryLines().first().first { it.id == e.id }.saved }
        assertFalse(sort())
        val done = db.answerBill(dps, on, BillStatus.PAID, e)!!
        assertTrue(sort())
        db.unanswerBill(done)
        assertFalse(sort())
    }

    @Test fun `R64 a daily cost adds each missed day once, a deleted day stays gone, and a question waits`() = runBlocking {
        dao.saveDailyCost(DailyCostRow(name = "Office transport", amountMinor = 150_00, categoryId = dao.builtInCategory("transport"), weekdays = "SUNDAY,MONDAY,TUESDAY", startsOn = "2026-12-20"))
        db.addDaily(LocalDateTime.parse("2026-12-20T20:59"))
        assertEquals(0, dao.entryLines().first().size)
        repeat(2) { db.addDaily(LocalDateTime.parse("2026-12-21T21:00")) }
        val on = dao.entryLines().first()
        assertEquals(listOf("2026-12-21", "2026-12-20"), on.map { it.day.toString() })
        assertEquals(listOf("Office transport", 150_00L, EntryKind.CASH_SPEND, dao.builtInCategory("transport")), on[0].let { listOf(it.who, it.amountMinor, it.type, it.categoryId) })
        db.setDeleted(on[0].id, sat19)
        db.addDaily(LocalDateTime.parse("2026-12-21T22:00"))
        assertEquals("not today", 1, dao.entryLines().first().size)

        val cost = db.daily().first().costs.single()
        val tuesday = LocalDate.of(2026, 12, 22)
        db.answerDaily(cost, tuesday, 300_00)
        db.answerDaily(cost, tuesday, null)
        assertEquals("the first answer stays", 300_00L, dao.entryLines().first().first().amountMinor)
        db.unanswerDaily(cost, tuesday)
        assertEquals(1, dao.entryLines().first().size)
        assertFalse(tuesday in db.daily().first().costs.single().answered)
    }

    @Test fun `a day in parts is an entry each, with the day's name, and one Undo takes them all`() = runBlocking {
        val (food, transport) = listOf("food", "transport").map { dao.builtInCategory(it) }
        val row = DailyCostRow(name = "Office day", amountMinor = 230_00, categoryId = transport, weekdays = "SUNDAY,MONDAY", startsOn = "2026-12-20")
        dao.saveDailyCost(row, listOf(DailyPartRow(costId = 0, name = "Bus", amountMinor = 110_00, categoryId = transport), DailyPartRow(costId = 0, name = "Lunch", amountMinor = 120_00, categoryId = food)))
        suspend fun cost() = db.daily().first().costs.single()
        db.addDaily(LocalDateTime.parse("2026-12-20T21:00"))
        assertEquals(setOf(listOf("Bus", 110_00L, transport, "Office day"), listOf("Lunch", 120_00L, food, "Office day")), dao.entryLines().first().map { listOf(it.who, it.amountMinor, it.categoryId, it.note) }.toSet())
        val sunday = LocalDate.of(2026, 12, 20)
        assertEquals("both are known as its own", dao.entryLines().first().map { it.id }.toSet(), db.daily().first().added)
        db.unanswerDaily(cost(), sunday)
        assertTrue(dao.entryLines().first().isEmpty())
        db.answerDaily(cost(), sunday, cost().parts.take(1))
        assertEquals("only what was ticked", listOf("Bus"), dao.entryLines().first().map { it.who })
        db.unanswerDaily(cost(), sunday)
        db.answerDaily(cost(), sunday, listOf(cost().parts[0].copy(name = "Uber", amount = Money(200_00)), cost().parts[1]))
        assertEquals("another way that day", setOf("Uber" to 200_00L, "Lunch" to 120_00L), dao.entryLines().first().map { it.who to it.amountMinor }.toSet())
        assertEquals("and the cost stays as it was", listOf("Bus" to 110_00L, "Lunch" to 120_00L), cost().parts.map { it.name to it.amount.minor })
        dao.saveDailyCost(row.copy(id = cost().id, amountMinor = 50_00), listOf(DailyPartRow(costId = 0, name = "Tea", amountMinor = 50_00)))
        assertEquals("a change takes the old parts' place", listOf("Tea"), cost().parts.map { it.name })
    }

    @Test fun `what your savings paid never leaves the wallet, unless it's money that came in after all`() = runBlocking {
        db.countCash(8_500_00, sat19)
        val id = db.addCash(MadeEntry(CountAs.SPENT, 12_000_00, "Laptop", null, null, sat19 + day), sat19 + day, fromSaved = true)
        assertEquals(8_500_00L, db.cashHeld().minor)
        assertTrue(dao.entryLines().first().first { it.id == id }.fromSaved)
        db.edit(id, MadeEntry(CountAs.IN, 500_00, "Laptop", null, null, sat19 + day))
        assertEquals(9_000_00L, db.cashHeld().minor)
    }

    @Test fun `SMS turned on later don't count what you typed again, and the wallet starts over`() = runBlocking {
        db.countCash(8_500_00, sat19)
        // Typed on the 20th. On the 21st only a daily cost came in by itself
        db.addCash(MadeEntry(CountAs.SPENT, 640_00, "Shwapno", null, null, sat19 + day), sat19 + day)
        dao.saveDailyCost(DailyCostRow(name = "Bus", amountMinor = 80_00, weekdays = "MONDAY", startsOn = "2026-12-21"))
        db.addDaily(LocalDateTime.parse("2026-12-21T21:00"))
        val w = writer()
        listOf(-1, 1, 2).forEach { w.write(shwapno("BLK8M2Q7R${it + 2}", sat19 + it * day)) }
        db.takeOverFromTyping(sat19, sat19 + 3 * day)
        val told = dao.entryLines().first().filter { it.type != EntryKind.CASH_SPEND && !it.type.fromCount }.sortedBy { it.occurredAt }
        assertEquals("before you began, a day you typed, and one you forgot", listOf(false, true, false), told.map { it.hiddenAt != null })
        assertEquals(1, dao.hiddenFromSms())
        assertFalse(db.cashHeld().started)
    }

    @Test fun `a bill for rent is rent however it's paid`() = runBlocking {
        val on = LocalDate.of(2026, 12, 10)
        val rent = dao.builtInCategory("rent")
        dao.saveBill(BillRow(name = "House", amountMinor = 900_000, firstDueOn = "$on", kindId = rent))
        db.answerBill(bill(), on, BillStatus.PAID, cash = true, now = on.noon())
        assertEquals(rent, dao.entryLines().first().single().categoryId)
    }

    @Test fun `R33 a bill paid in cash adds the spend, and Undo takes both back`() = runBlocking {
        val on = LocalDate.of(2026, 12, 10)
        dao.saveBill(BillRow(name = "Rent", amountMinor = 900_000, firstDueOn = "$on", total = 1))
        val before = db.answerBill(bill(), on, BillStatus.PAID, cash = true, now = LocalDate.of(2026, 12, 12).noon())!!
        val e = dao.entryLines().first().single()
        assertEquals(listOf("Rent", 900_000L, EntryKind.CASH_SPEND, dao.builtInCategory("bills")), listOf(e.who, e.amountMinor, e.type, e.categoryId))
        assertNull("the only payment", bill().next)
        db.unanswerBill(before)
        assertEquals(on, bill().next)
        assertTrue(dao.entryLines().first().isEmpty())

        dao.setBillDeleted(bill().id, 1)
        assertTrue(db.bills().first().isEmpty())
        db.cleanUp()
        assertTrue(dao.bills().first().isEmpty())
    }

    @Test fun `R55 an event holds entries, Undo brings it back whole, and an entry gone for good leaves it`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT))
        suspend fun put(deleted: Long? = null) = dao.insertEntry(EntryRow(accountId = 1, direction = Direction.OUT, type = EntryKind.CARD_PURCHASE, amountMinor = 900_00, currency = Money.BDT, occurredAt = sat19, source = "hand", deletedAt = deleted))
        suspend fun events() = dao.entryLines().first().sortedBy { it.id }.map { it.eventIds }
        val (bus, hotel) = put() to put()
        val trip = db.makeEvent("Cox")
        assertEquals("the same name is the same event", trip, db.makeEvent("cox"))
        val eid = db.makeEvent("Eid")
        dao.putInEvent(setOf(bus, hotel), trip)
        dao.putInEvent(setOf(bus), trip)
        dao.putInEvent(setOf(bus), eid)
        assertEquals(listOf(setOf(trip, eid), setOf(trip)), events())
        dao.takeOutOfEvent(setOf(bus), eid)
        assertEquals(listOf(setOf(trip), setOf(trip)), events())

        val row = dao.events().first().first { it.id == trip }
        val had = db.removeEvent(row)
        assertEquals(listOf(emptySet<Long>(), emptySet()), events())
        db.bringBack(row, had)
        assertEquals(listOf(setOf(trip), setOf(trip)), events())

        dao.putInEvent(setOf(put(deleted = 1)), trip)
        db.cleanUp()
        assertEquals(setOf(bus, hotel), dao.entriesInEvent(trip).toSet())
    }

    @Test fun `one buy written twice becomes one, and Undo makes it two again`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT))
        val food = dao.builtInCategory("food")!!
        suspend fun put(type: EntryKind, category: Long?) = dao.insertEntry(EntryRow(accountId = 1, direction = Direction.OUT, type = type, amountMinor = 900_00, currency = Money.BDT, occurredAt = sat19, categoryId = category, source = "sms"))
        val ids = listOf(put(EntryKind.CASH_SPEND, food), put(EntryKind.PAYMENT, null))
        suspend fun lines() = dao.entryLines().first().associateBy { it.id }
        val (hand, told) = ids.map { lines().getValue(it) }
        db.sameSpend(hand, told)
        assertEquals(mapOf(told.id to food), lines().mapValues { it.value.categoryId })
        db.twoSpends(hand, told)
        assertEquals(mapOf(hand.id to food, told.id to null), lines().mapValues { it.value.categoryId })
    }

    @Test fun `R26 one salary marked finds the others`() = runBlocking {
        suspend fun put(on: Long, taka: Long) = dao.insertEntry(EntryRow(accountId = 1, direction = Direction.IN, type = EntryKind.RECEIVED, amountMinor = taka * 100, currency = Money.BDT, occurredAt = on, source = "sms"))
        dao.insertAccount(AccountRow(kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT))
        val (old, other, now) = listOf(put(sat19 - 60 * day, 42_000), put(sat19 - 40 * day, 9_000), put(sat19 - 30 * day, 45_000))
        suspend fun marked() = dao.entryLines().first().filter { it.isSalary }.map { it.id }.toSet()

        val undo = db.setSalary(now)
        assertEquals(setOf(old, now), marked())
        db.putBack(undo)
        assertEquals(emptySet<Long>(), marked())
        db.findSalaries()
        assertEquals("nothing by itself before you said so", emptySet<Long>(), marked())

        db.setSalary(now)
        val next = put(sat19, 46_000)
        val bonus = put(sat19 + day, 20_000)
        db.findSalaries()
        assertEquals(setOf(old, now, next), marked())
        db.notSalary(next)
        db.findSalaries()
        assertEquals("a no stays a no", setOf(old, now), marked())
        assertTrue(listOf(other, bonus).none { it in marked() })
    }

    @Test fun `R38 money to and from people waits, and a loan comes back in parts`() = runBlocking {
        var n = 0
        fun got(taka: String, at: Long) = Sms("bKash", "You have received Tk $taka from 01800000321. Fee Tk 0.00. Balance Tk 1,275.50. TrxID BKX50TEST${n++} at 19/12/2026 15:20", at)
        suspend fun figures() = sums().let { listOf(it.spent, it.inflow, it.sentWaiting, it.gotWaiting).map { m -> m.minor / 100 } }
        suspend fun last() = dao.entriesBetween(0, Long.MAX_VALUE).maxBy { it.occurredAt }.id
        suspend fun owed() = debts().filter { it.open }.map { Triple(it.who, it.side, it.money.minor / 100) }
        val w = writer()

        w.write(dbbl("10,000.00", "4,150.00", sat19))
        assertEquals(listOf(0L, 0L, 10_000L, 0L), figures())
        db.setLoan(last(), LoanSide.LENT, "Rafi")
        assertEquals(listOf(0L, 0L, 0L, 0L), figures())
        assertEquals(listOf(Triple("Rafi", LoanSide.LENT, 10_000L)), owed())

        w.write(got("9,000.00", sat19 + day))
        assertEquals(listOf(0L, 0L, 0L, 9_000L), figures())
        val first = db.setLoan(last(), LoanSide.LENT, "rafi")
        assertEquals("the same person, however you write it", listOf(Triple("Rafi", LoanSide.LENT, 1_000L)), owed())
        db.putBack(first)
        assertEquals(listOf(0L, 0L, 0L, 9_000L), figures())
        db.setLoan(last(), LoanSide.LENT, "Rafi")

        // Income is remembered for the number, but not while they still owe you
        w.write(got("500.00", sat19 + 2 * day))
        db.setIncome(last())
        assertEquals(listOf(0L, 500L, 0L, 0L), figures())
        w.write(got("1,000.00", sat19 + 3 * day))
        assertEquals(listOf(0L, 500L, 0L, 1_000L), figures())
        db.setLoan(last(), LoanSide.LENT, null)
        assertEquals("all of it is back", emptyList<Any>(), owed())
        w.write(got("700.00", sat19 + 4 * day))
        assertEquals(listOf(0L, 1_200L, 0L, 0L), figures())
        db.setUncounted(last())
        assertEquals(listOf(0L, 500L, 0L, 0L), figures())

        // The same amount left your bank two days before, but a mobile number is someone's own wallet: asked, never joined
        w.write(dbbl("300.00", "3,850.00", sat19 + 4 * day))
        w.write(got("300.00", sat19 + 6 * day).let { it.copy(body = it.body.replace("0321", "0322")) })
        assertNull(dao.entry(last())!!.pairEntryId)
        assertEquals(1, db.checks().first().moves.size)
        db.setHidden(dao.entriesBetween(sat19 + 4 * day, Long.MAX_VALUE).filter { it.amountMinor == 30_000L }.map { it.id }.toSet(), 1)

        // A loan that was spending after all
        val sent = dao.entriesBetween(0, sat19).single().id
        db.pick(sent, 1)
        assertEquals(listOf(10_000L, 500L, 0L, 0L), figures())
        assertNull(dao.entry(sent)!!.loanId)
    }

    @Test fun `R68 an investment return earns its profit alone, and is asked about each time`() = runBlocking {
        suspend fun last() = dao.entriesBetween(0, Long.MAX_VALUE).maxBy { it.occurredAt }.id
        // Earned, waiting, and your own money back
        suspend fun figures() = dao.entryLines().first().let { l -> l.totals(YearMonth.of(2026, 12), MonthWay.CALENDAR.months(emptyList()), dao.categories().first().toCore()).let { listOf(it.inflow.minor, it.gotWaiting.minor, l.sumOf { e -> e.backMinor ?: 0 }).map { m -> m / 100 } } }
        var n = 0
        fun got(taka: String, at: Long) = Sms("bKash", "You have received Tk $taka from 01800000321. Fee Tk 0.00. Balance Tk 1,275.50. TrxID BKX60TEST${n++} at 19/12/2026 15:20", at)
        val w = writer()
        w.write(got("9,000.00", sat19))
        val id = last()
        db.setIncome(id)
        assertEquals(listOf(9_000L, 0L, 0L), figures())

        val before = db.setReturn(id, 800_000)
        assertEquals("only the profit is earned", listOf(1_000L, 0L, 8_000L), figures())
        w.write(got("500.00", sat19 + day))
        assertEquals("the next one is asked about, though money from there was income", listOf(1_000L, 500L, 8_000L), figures())
        db.setReturn(last(), 0)
        assertEquals("all profit", listOf(1_500L, 0L, 8_000L), figures())
        db.setReturn(id, 900_000)
        assertEquals("all your own", listOf(500L, 0L, 9_000L), figures())
        assertEquals(CountAs.NONE, dao.entry(id)!!.countAs)
        assertTrue("more than came changes nothing", db.setReturn(id, 900_001).rows.isEmpty())

        // Another answer leaves nothing of this one
        db.setIncome(id)
        assertEquals(listOf(9_500L, 0L, 0L), figures())
        db.putBack(before)
        assertEquals("Undo", listOf(9_500L, 0L, 0L), figures())
        db.setReturn(id, 900_000)
        db.setUncounted(id)
        assertEquals(listOf(500L, 0L, 0L), figures())
    }

    @Test fun `R37 one part of a loan settled by itself, or by money that came first`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT))
        val rafi = dao.insertReceiver(ReceiverRow(kind = "number", key = "01700000000"))
        suspend fun moved(taka: Long, way: Direction, at: Long) = dao.insertEntry(EntryRow(
            accountId = 1, direction = way, type = if (way == Direction.IN) EntryKind.RECEIVED else EntryKind.SEND_MONEY, amountMinor = taka * 100, currency = Money.BDT, occurredAt = at, source = "hand", receiverId = rafi,
        ))
        suspend fun debt() = debts().single()
        suspend fun data() = EntriesData(dao.entryLines().first(), dao.accounts().first(), dao.categories().first(), emptyList(), db.checks().first(), MonthWay.CALENDAR, debts = debts())
        val early = moved(3_000, Direction.IN, sat19 - day)
        val old = moved(5_000, Direction.OUT, sat19)
        db.setLoan(old, LoanSide.LENT, "Rafi")
        val new = moved(3_000, Direction.OUT, sat19 + day)
        db.setLoan(new, LoanSide.LENT, "Rafi")
        assertEquals(8_000_00L, debt().money.minor)
        assertEquals("theirs, and nobody said what for", early to old, data().cameFirst(debt())?.let { it.first.id to it.second.key })
        val before = db.setLoan(early, LoanSide.LENT, "Rafi", debt().id, new)
        assertEquals(5_000_00L to mapOf(old to 5_000_00L, new to 0L), debt().let { it.money.minor to it.rests })
        assertNull(data().cameFirst(debt()))
        db.putBack(before)
        assertEquals(null, dao.entry(early)!!.paysFor)
        dao.setPaysFor(early, 0)
        assertNull("no is asked once", data().cameFirst(debt()))

        val notes = db.settleParts(debt().id, setOf(new), sat19 + 2 * day)
        assertEquals(listOf(3_000_00L to new), notes.map { it.amountMinor to it.paysFor })
        assertEquals(5_000_00L, debt().money.minor)
        db.noteToCash(notes.single(), sat19 + 2 * day)
        assertEquals("in cash it's still for that one", mapOf(old to 5_000_00L, new to 0L), debt().rests)
        assertEquals(5_000_00L, db.settleLoan(debt().id, sat19 + 3 * day)!!.amountMinor)
        assertFalse(debt().open)
    }

    @Test fun `R67 what someone sent you is income, and what you sent them isn't`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT))
        val rafi = dao.insertReceiver(ReceiverRow(kind = "number", key = "01700000000"))
        suspend fun moved(taka: Long, way: Direction, at: Long) = dao.insertEntry(EntryRow(
            accountId = 1, direction = way, type = if (way == Direction.IN) EntryKind.RECEIVED else EntryKind.SEND_MONEY, amountMinor = taka * 100, currency = Money.BDT, occurredAt = at, source = "hand", receiverId = rafi,
        ))
        val sent = moved(300, Direction.OUT, sat19)
        moved(200, Direction.IN, sat19 + minute)
        val before = db.setIncome(moved(500, Direction.IN, sat19 + day))
        assertEquals("both that came, and what went still waits", listOf(700L, 300L, 0L), sums().let { listOf(it.inflow, it.sentWaiting, it.gotWaiting).map { m -> m.minor / 100 } })
        assertEquals(CountAs.SPENT, dao.entry(sent)!!.countAs)
        db.pick(sent, 1)
        assertEquals("so it can still be spending", 300L, sums().spent.minor / 100)
        db.putBack(before)
        assertEquals(listOf(0L, 0L, 700L), sums().let { listOf(it.inflow, it.sentWaiting, it.gotWaiting).map { m -> m.minor / 100 } })
    }

    @Test fun `R24 a number that's always your own is in no total, until you say otherwise`() = runBlocking {
        val w = writer()
        fun got(trx: String, at: Long) = Sms("bKash", "You have received Tk 500.00 from 01711000482. Fee Tk 0.00. Balance Tk 5,240.00. TrxID $trx at 21/12/2026 10:05", at)
        for (i in 0..1) w.write(got("BKX4ZQ81P$i", sat19 + i * day))
        val number = rows().first().receiverId!!
        val before = db.setAlwaysOwn(number, true)
        w.write(got("BKX4ZQ81P2", sat19 + 2 * day))
        assertEquals("the two that waited, and the next one", List(3) { CountAs.TRANSFER }, rows().map { it.countAs })
        db.putBack(before)
        assertEquals(null, dao.receiver(number)!!.own)
        assertEquals(2, rows().count { it.toCore().waits })
        // Asked, and only that once
        db.setAlwaysOwn(number, false)
        w.write(got("BKX4ZQ81P3", sat19 + 3 * day))
        assertEquals(3, rows().count { it.toCore().waits })
    }

    private suspend fun debts() = debts(dao.loans().first(), dao.entryLines().first(), dao.loanNotes().first())

    @Test fun `R37 a loan needs no name, and settles with one tap`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT))
        db.startCashWallet(0)
        val number = dao.insertReceiver(ReceiverRow(kind = "number", key = "01700000000"))
        suspend fun moved(taka: Long, at: Long, back: Boolean = false, from: Long? = null) = dao.insertEntry(EntryRow(
            accountId = 1, direction = if (back) Direction.IN else Direction.OUT, type = if (back) EntryKind.RECEIVED else EntryKind.SEND_MONEY, amountMinor = taka * 100, currency = Money.BDT, occurredAt = at, source = "hand", receiverId = from,
        ))
        suspend fun open() = debts().filter { it.open }.map { it.who to it.money.minor / 100 }

        val one = moved(6_000, sat19, from = number)
        db.setLoan(one, LoanSide.LENT)
        db.setLoan(moved(500, sat19 + 1), LoanSide.LENT)
        assertEquals("each on its own", listOf(null to 6_000L, null to 500L), open())
        val back = moved(1_000, sat19 + day, back = true, from = number)
        db.setLoan(back, LoanSide.LENT)
        assertEquals("the same number paid a part back", listOf(null to 5_000L, null to 500L), open())
        db.setPaidBack(back, null)
        assertEquals("or it was for one you never wrote down", listOf(null to 6_000L, null to 500L), open())
        assertEquals("which isn't earned", 0L, sums().let { it.inflow.minor + it.gotWaiting.minor })

        val note = db.settleLoan(debts().first().id, sat19 + 2 * day)!!
        assertEquals(listOf(null to 500L), open())
        assertNull("nothing left to settle", db.settleLoan(note.loanId, sat19 + 2 * day))
        dao.removeLoanNote(note.id)
        assertEquals("undone", listOf(null to 6_000L, null to 500L), open())
        db.noteToCash(db.settleLoan(note.loanId, sat19 + 2 * day)!!, sat19 + 2 * day)
        assertEquals("paid in cash", listOf(null to 500L) to 600_000L, open() to db.cashHeld().minor)

        val rafi = db.nameLoan(debts().first { it.open }.id, "Rafi")
        db.addToLoan(null, LoanSide.LENT, null, MadeEntry(CountAs.SPENT, 200_000, "", null, null, sat19 + 3 * day), sat19 + 3 * day, cash = false)
        assertEquals("round the wallet", 600_000L, db.cashHeld().minor)
        assertEquals("named later, it joins what Rafi owes", rafi, db.nameLoan(debts().first { it.open }.id, "rafi"))
        assertEquals(listOf<Pair<String?, Long>>("Rafi" to 2_500L), open())
        db.addToLoan(rafi, LoanSide.LENT, null, MadeEntry(CountAs.IN, 100_000, "", null, null, sat19 + 4 * day), sat19 + 4 * day, cash = true)
        assertEquals(listOf(2_500L, 1_000L, 1_500L, 7_000L), debts().first().let { listOf(it.given / 100, it.back / 100, it.money.minor / 100, db.cashHeld().minor / 100) })
        db.settleLoan(rafi, sat19 + 5 * day)
        db.setLoan(moved(300, sat19 + 6 * day), LoanSide.LENT, "Rafi")
        assertEquals("a new loan starts from nothing", listOf(300L, 0L), debts().first().let { listOf(it.given / 100, it.back / 100) })
    }

    @Test fun `cash that came in can be a loan back or someone else's, and Undo takes it all away`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "cash", senderId = "", currency = Money.BDT))
        suspend fun loans() = debts(dao.loans().first(), dao.entryLines().first(), dao.loanNotes().first()).map { Triple(it.who, it.side, it.money.minor / 100) }
        fun got(taka: Long, at: Long) = MadeEntry(CountAs.IN, taka * 100, "", null, null, at)
        db.addToLoan(null, LoanSide.LENT, "Rafi", MadeEntry(CountAs.SPENT, 3_000_00, "", null, null, sat19), sat19, cash = true)
        val back = db.addToLoan(null, LoanSide.LENT, "Rafi", got(1_000, sat19 + day), sat19 + day, cash = true)
        val held = db.addToLoan(null, LoanSide.HELD, "Mim", got(2_300, sat19 + day), sat19 + day, cash = true)
        assertEquals(setOf(Triple("Rafi", LoanSide.LENT, 2_000L), Triple("Mim", LoanSide.HELD, 2_300L)), loans().toSet())
        assertEquals("neither is earned", emptyList<Long>(), dao.entryLines().first().filter { it.countAs == CountAs.IN }.map { it.id })
        db.setDeleted(back, 1)
        db.setDeleted(held, 1)
        assertEquals(listOf(Triple("Rafi", LoanSide.LENT, 3_000L)), loans().filter { it.third > 0 })
    }

    @Test fun `R36 what you put in a goal goes with its entry, and Undo brings a goal back`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "cash", senderId = "", currency = Money.BDT))
        val entry = dao.insertEntry(EntryRow(accountId = 1, direction = Direction.OUT, type = EntryKind.CASH_SPEND, amountMinor = 5_000_00, currency = Money.BDT, occurredAt = sat19, source = "hand"))
        dao.addGoal(GoalRow(name = "Phone", targetMinor = 30_000_00, byMonth = "2027-06", createdAt = sat19), 7_000_00, sat19 - day)
        val id = dao.goals().first().single().id
        dao.insertPut(GoalPutRow(goalId = id, amountMinor = 5_000_00, at = sat19, entryId = entry))
        suspend fun puts() = dao.goalPuts().first().map { it.amountMinor / 100 }
        assertEquals("newest first", listOf(5_000L, 7_000L), puts())
        db.edit(entry, MadeEntry(CountAs.SPENT, 4_000_00, "", null, null, sat19))
        assertEquals("the entry's own amount", listOf(4_000L, 7_000L), puts())
        db.setDeleted(entry, 1)
        assertEquals(listOf(7_000L), puts())
        db.setDeleted(entry, null)
        assertEquals("back with it", listOf(4_000L, 7_000L), puts())
        val row = dao.goals().first().single()
        dao.addGoal(row.copy(name = "Eid"), 0, sat19)
        assertEquals("changed, not a second one", listOf("Eid"), dao.goals().first().map { it.name })
        dao.saveGoalMonths(listOf(GoalMonthRow(id, "2026-12", GoalMonthRow.SKIP)))
        val before = dao.removeGoal(row)
        assertEquals(emptyList<Long>() to 0, puts() to dao.goalMonths().first().size)
        dao.bringBack(before)
        assertEquals(listOf(4_000L, 7_000L) to 1, puts() to dao.goalMonths().first().size)
    }

    @Test fun `R36 a month's answer writes only the savings that aren't there, and Undo takes it all back`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "cash", senderId = "", currency = Money.BDT))
        dao.addGoal(GoalRow(name = "Phone", targetMinor = 30_000_00, byMonth = "2027-06", createdAt = sat19), 0, sat19)
        dao.addGoal(GoalRow(name = "Bike", targetMinor = 156_000_00, byMonth = "2027-12", createdAt = sat19), 0, sat19)
        val (phone, bike) = dao.goals().first().map { it.id }
        suspend fun saved() = dao.entryLines().first().filter { it.hiddenAt == null }.map { it.amountMinor / 100 }
        suspend fun put(id: Long) = dao.goalPuts().first().filter { it.goalId == id }.sumOf { it.amountMinor } / 100
        val said = listOf(GoalMonthRow(phone, "2026-12", GoalMonthRow.DONE), GoalMonthRow(bike, "2026-12", GoalMonthRow.DONE))
        val on = mapOf(phone to 3_000_00L, bike to 10_000_00L)
        val kept = db.keepGoals(on, said, "2026-12", saved = 5_000_00, writes = true, now = sat19)
        assertEquals("Tk 5,000 was saved already", listOf(8_000L) to listOf(3_000L, 10_000L), saved() to listOf(put(phone), put(bike)))
        db.unkeepGoals(kept, sat19)
        assertEquals(emptyList<Long>() to 0, saved() to dao.goalPuts().first().size + dao.goalMonths().first().size)
        db.keepGoals(on, said, "2026-12", saved = 0, writes = false, now = sat19)
        assertEquals("where the app can't know your savings it writes none", emptyList<Long>() to listOf(3_000L, 10_000L), saved() to listOf(put(phone), put(bike)))
    }

    @Test fun `R36 what you bought is paid by your savings, whether an SMS wrote it or not`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "cash", senderId = "", currency = Money.BDT))
        dao.addGoal(GoalRow(name = "Phone", targetMinor = 30_000_00, byMonth = "2027-06", createdAt = sat19), 30_000_00, sat19)
        val row = dao.goals().first().single()
        suspend fun paid() = dao.entryLines().first().filter { it.hiddenAt == null }.map { it.amountMinor / 100 to it.fromSaved }
        val (gone, id) = db.buyGoal(row, 28_000_00, null, sat19)
        assertEquals(listOf(28_000L to true) to 0, paid() to dao.goals().first().size)
        db.unbuyGoal(gone, id, true, sat19)
        assertEquals(emptyList<Pair<Long, Boolean>>() to 1, paid() to dao.goals().first().size)
        val sms = dao.insertEntry(EntryRow(accountId = 1, direction = Direction.OUT, type = EntryKind.PAYMENT, amountMinor = 29_000_00, currency = Money.BDT, occurredAt = sat19, source = "hand"))
        val (again, same) = db.buyGoal(row, 29_000_00, sms, sat19)
        assertEquals("not a second one", listOf(29_000L to true), paid())
        db.unbuyGoal(again, same, false, sat19)
        assertEquals(listOf(29_000L to false) to 1, paid() to dao.goalPuts().first().size)
    }

    @Test fun `R37 a payment you pick joins the loan, and is never counted twice`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT))
        val wallet = dao.insertAccount(AccountRow(kind = "cash", senderId = "", currency = Money.BDT))
        val number = dao.insertReceiver(ReceiverRow(kind = "number", key = "01700000000"))
        suspend fun moved(taka: Long, at: Long, way: Direction = Direction.IN, type: EntryKind = EntryKind.RECEIVED, from: Long? = null, account: Long = 1, salary: Boolean = false) = dao.insertEntry(EntryRow(
            accountId = account, direction = way, type = type, amountMinor = taka * 100, currency = Money.BDT, occurredAt = at, source = "hand", receiverId = from, isSalary = salary,
        ))
        db.addToLoan(null, LoanSide.LENT, "Rafi", MadeEntry(CountAs.SPENT, 4_000_000, "", null, null, sat19), sat19, cash = false)
        suspend fun rafi() = debts().single { it.who == "Rafi" }
        suspend fun maybe() = EntriesData(dao.entryLines().first(), dao.accounts().first(), emptyList(), emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR).maybeBack(rafi(), LocalDate.of(2026, 12, 25)).map { it.id }

        val old = moved(8_000, sat19 - 61 * day)
        val his = moved(8_000, sat19 + day, from = number)
        val newer = moved(1_500, sat19 + 2 * day)
        moved(50_000, sat19 + day, salary = true)
        moved(300, sat19 + day, account = wallet)
        moved(700, sat19 + day, Direction.OUT, EntryKind.SEND_MONEY)
        moved(900, sat19 + day, type = EntryKind.ADD_MONEY)
        assertEquals("no salary, cash, money out, add money or anything old", listOf(newer, his), maybe())
        assertFalse(old in maybe())

        val before = db.setLoan(his, LoanSide.LENT, "Rafi", rafi().id)
        assertEquals("what's left is less, and it can't be picked again", 32_000L to listOf(newer), rafi().money.minor / 100 to maybe())
        assertEquals("the number is Rafi's now", rafi().who, dao.receiver(number)!!.personId?.let { id -> dao.people().single { it.id == id }.name })
        db.putBack(before)
        assertEquals("undone", 40_000L to null, rafi().money.minor / 100 to dao.receiver(number)!!.personId)
        assertEquals(listOf(newer, his), maybe())
        db.nameNumber(number, "Rafi")
        assertEquals("his own come first", listOf(his, newer), maybe())

        // A loan with no name stays that one, whoever the number is
        db.addToLoan(null, LoanSide.LENT, null, MadeEntry(CountAs.SPENT, 200_000, "", null, null, sat19), sat19, cash = false)
        db.setLoan(newer, LoanSide.LENT, null, debts().single { it.who == null }.id)
        assertEquals(listOf("Rafi" to 40_000L, null to 500L), debts().map { it.who to it.money.minor / 100 })
    }

    @Test fun `R73 a split leaves only your share as spending, and the rest is owed to you`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT))
        // As the app adds it up, from the list's own lines
        suspend fun spent() = dao.entryLines().first().totals(YearMonth.of(2026, 12), MonthWay.CALENDAR.months(emptyList()), dao.categories().first().toCore()).spent.minor / 100
        suspend fun owed() = debts().filter { it.open }.map { it.who to it.money.minor / 100 }.toSet()
        val dinner = dao.insertEntry(EntryRow(accountId = 1, direction = Direction.OUT, type = EntryKind.PAYMENT, amountMinor = 180_000, currency = Money.BDT, occurredAt = sat19, source = "hand", name = "Kacchi Bhai", categoryId = 1))
        db.split(dinner, listOf("Rafi" to 60_000L, null to 60_000L))
        assertEquals(600L to setOf("Rafi" to 600L, null to 600L), spent() to owed())
        assertEquals("the list says your share, and the slip all of it", 60_000L to 180_000L, dao.entryLines().first().single().let { it.spentMinor to it.amountMinor })
        assertEquals("a tap on it opens what you paid", listOf(dinner, dinner), debts().map { it.moves.single().line!!.id })

        // The one with no name pays some back, and stays who they were when the split changes
        val nameless = dao.loans().first().single { it.who == null }.id
        db.addToLoan(nameless, LoanSide.LENT, null, MadeEntry(CountAs.IN, 10_000, "", null, null, sat19 + day), sat19 + day, cash = false)
        val before = db.split(dinner, listOf("Rafi" to 40_000L, null to 50_000L))
        assertEquals(900L to setOf("Rafi" to 400L, null to 400L), spent() to owed())
        db.putSharesBack(dinner, before)
        assertEquals(600L to setOf("Rafi" to 600L, null to 500L), spent() to owed())

        // Hidden or deleted, nobody owes for it, and back again they do
        db.setDeleted(dinner, sat19 + day)
        assertEquals(setOf<Any>(), owed())
        db.setDeleted(dinner, null)
        assertEquals(setOf("Rafi" to 600L, null to 500L), owed())
        assertTrue("never more than was paid", runCatching { db.split(dinner, listOf("Rafi" to 180_001L)) }.isFailure)
        db.split(dinner, emptyList())
        assertEquals(1_800L to setOf<Any>(), spent() to owed())

        db.split(dinner, listOf("Rafi" to 60_000L))
        db.setDeleted(dinner, sat19)
        dao.removeEntry(dinner)
        dao.removeSharesLeft()
        assertEquals(0, dao.sharesOf(dinner).size)
    }

    @Test fun `R77 someone's money you send on is neither earned nor spent, whether you send less or more`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT))
        val (rafis, other) = dao.insertReceiver(ReceiverRow(kind = "number", key = "01700000000")) to dao.insertReceiver(ReceiverRow(kind = "number", key = "01800000000"))
        suspend fun moved(taka: Long, at: Long, out: Boolean = true) = dao.insertEntry(EntryRow(
            accountId = 1, direction = if (out) Direction.OUT else Direction.IN, type = if (out) EntryKind.SEND_MONEY else EntryKind.RECEIVED, countAs = if (out) CountAs.SPENT else CountAs.IN,
            amountMinor = taka * 100, currency = Money.BDT, occurredAt = at, source = "hand", receiverId = if (out) other else rafis,
        ))
        // As the app adds it up, from the list's own lines
        suspend fun figures() = dao.entryLines().first().totals(YearMonth.of(2026, 12), MonthWay.CALENDAR.months(emptyList()), dao.categories().first().toCore()).let { listOf(it.inflow, it.spent, it.gotWaiting, it.sentWaiting).map { m -> m.minor / 100 } }
        suspend fun rafi() = debts().single().let { Triple(it.who, it.side, it.money.minor / 100) }
        val nothing = listOf(0L, 0L, 0L, 0L)

        val came = moved(6_000, sat19, out = false)
        db.setLoan(came, LoanSide.HELD)
        val loan = db.nameLoan(debts().single().id, "Rafi")
        assertEquals("the number it came from is Rafi's", "Rafi", dao.people().single { it.id == dao.receiver(rafis)!!.personId }.name)
        val sent = moved(5_500, sat19 + minute)
        db.setLoan(sent, LoanSide.HELD, on = loan)
        assertEquals("less: the rest is still his", nothing to Triple("Rafi", LoanSide.HELD, 500L), figures() to rafi())
        assertNull("and who it went to isn't Rafi", dao.receiver(other)!!.personId)

        // "It's mine now"
        val kept = db.takeRest(loan)!!
        assertEquals(listOf(500L, 0L, 0L, 0L) to 0L, figures() to rafi().third)
        assertEquals("both moves are still on his page", listOf(5_500L, 5_500L), debts().single().moves.map { it.minor / 100 })
        assertNull("nothing left to take", db.takeRest(loan))
        val again = db.setIncome(came)
        assertEquals("all of it was yours after all", 6_000L, figures()[0])
        db.putBack(again)
        assertEquals("undone", 500L, figures()[0])
        db.giveRestBack(kept)
        assertEquals(nothing to Triple("Rafi", LoanSide.HELD, 500L), figures() to rafi())

        // More than he gave, he owes you
        val more = moved(1_000, sat19 + 2 * minute)
        db.setLoan(more, LoanSide.HELD, on = loan)
        assertEquals(nothing to Triple("Rafi", LoanSide.LENT, 500L), figures() to rafi())
        val spent = db.takeRest(loan, 1)!!
        assertEquals("your own spending", listOf(0L, 500L, 0L, 0L) to 0L, figures() to rafi().third)
        val shares = db.split(more, listOf("Rafi" to 40_000L, "Sadia" to 10_000L))
        assertEquals("changed later, his part stays on his money", listOf(LoanSide.HELD to 100L, LoanSide.LENT to 100L), debts().map { it.side to it.money.minor / 100 })
        db.putSharesBack(more, shares)
        db.giveRestBack(spent)
        val back = moved(500, sat19 + 3 * minute, out = false)
        db.setLoan(back, LoanSide.LENT)
        assertEquals("what comes back from him evens it", nothing to 0L, figures() to debts().first { it.held }.money.minor)
        db.setPaidBack(back, null)
        val note = db.settleLoan(loan, sat19 + day)!!
        assertEquals("and so does one tap", Direction.IN to 0L, note.direction to debts().first { it.held }.money.minor)
    }

    @Test fun `R68 paid for someone else, a refund and a loan back in cash`() = runBlocking {
        dao.insertAccount(AccountRow(kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT))
        db.startCashWallet(0)
        suspend fun figures() = sums().let { listOf(it.spent, it.inflow, it.gotWaiting).map { m -> m.minor / 100 } }
        suspend fun owed() = debts().filter { it.open }.map { it.who to it.money.minor / 100 }
        fun shop(taka: Long, category: Long?, at: Long) = EntryRow(accountId = 1, direction = Direction.OUT, type = EntryKind.PAYMENT, amountMinor = taka * 100, currency = Money.BDT, occurredAt = at, source = "hand", name = "Star Tech", categoryId = category)
        fun came(taka: Long, at: Long) = shop(taka, null, at).copy(direction = Direction.IN, type = EntryKind.RECEIVED, countAs = CountAs.IN, name = "")

        val laptop = dao.insertEntry(shop(11_900, 1, sat19))
        val more = dao.insertEntry(shop(100, 1, sat19 + minute))
        assertEquals(listOf(12_000L, 0L, 0L), figures())
        listOf(laptop, more).forEach { db.setLoan(it, LoanSide.LENT, "Rafi") }
        assertEquals("theirs, not your spending", listOf(0L, 0L, 0L) to listOf("Rafi" to 12_000L), figures() to owed())
        assertEquals("it keeps the shop's name", setOf("Rafi" to "Star Tech"), dao.entryLines().first().map { it.who to it.shop }.toSet())
        val back = dao.insertEntry(came(11_000, sat19 + day))
        db.setLoan(back, LoanSide.LENT, "Rafi")
        assertEquals(listOf(0L, 0L, 0L) to listOf("Rafi" to 1_000L), figures() to owed())
        db.addCash(MadeEntry(CountAs.IN, 100_000, "Rafi", null, null, sat19 + 2 * day), sat19 + 2 * day, loan = dao.loans().first().single().id)
        assertEquals("the last of it in cash isn't earned", listOf(0L, 0L, 0L) to emptyList<Any>(), figures() to owed())
        assertEquals("but it's in your wallet", 100_000L, db.cashHeld().minor)
        db.notLoan(more)
        assertEquals("yours after all, in its old category", listOf(100L, 1L), listOf(figures()[0], dao.entry(more)!!.categoryId))

        val shoe = dao.insertEntry(shop(2_000, 6, sat19 + 3 * day))
        val refund = dao.insertEntry(came(500, sat19 + 4 * day))
        assertEquals(listOf(2_100L, 0L, 500L), figures())
        val lines = dao.entryLines().first()
        assertEquals("the newest that cost as much, not what was Rafi's", listOf(shoe), lines.boughtFor(lines.first { it.id == refund }).map { it.id })
        val before = db.setRefund(refund, 6)
        assertEquals(listOf(1_600L, 0L, 0L), figures())
        assertEquals("off its own category", 150_000L, dao.entryLines().first().sumOf { it.addsTo(6, dao.categories().first().toCore()) })
        db.putBack(before)
        assertEquals(listOf(2_100L, 0L, 500L), figures())
        assertNull(dao.entry(refund)!!.categoryId)
    }

    @Test fun `a debit card's SMS go to its bank's account, whichever came first`() = runBlocking {
        fun samples(file: String, type: String) = SmsReader.bundled().getValue(file).let { f -> f.sample.filter { it.expect.type == type }.map { Sms(f.sender!!.addresses.first(), it.text, sat19) }.take(2) }
        for ((bank, tail) in listOf("brac-bank" to "0001", "one-bank" to "7913")) {
            val (cards, others) = samples("$bank.toml", "card_purchase") to samples("$bank.toml", "received")
            for (sms in listOf(cards + others, others + cards)) {
                assertEquals(List(4) { Written.ENTRY }, writer().writeAll(sms.mapIndexed { i, it -> it.copy(sentAt = sat19 + i * day, receivedAt = sat19 + i * day, subId = i % 2) }))
                assertEquals(listOf(Triple("bank", tail, 4)), wallet(bank).map { Triple(it.account.kind, it.account.numberTail, it.sms) })
                close()
                open()
            }
        }
        // Two accounts: nothing says whose card it is
        val (a, b) = samples("brac-bank.toml", "received")
        writer().writeAll(listOf(a, b.copy(body = b.body.replace("0001", "0002")), samples("brac-bank.toml", "card_purchase")[0]))
        assertEquals(listOf("0001", "0002", "9691"), wallet("brac-bank").map { it.account.numberTail }.sorted())
    }

    private fun credited(tail: String, taka: String, balance: String, at: Long) =
        Sms("BRAC BANK", "Your BRAC Bank A/C#00000**$tail has been credited by TK $taka by EFT from other bank. A/C balance is TK $balance. Query:16221.", at)
    private fun swiped(card: String, taka: String, balance: String, at: Long) =
        Sms("BRAC BANK", "TK $taka transacted at ROBI.COM.BD 00 BD on 01-06-26 @12:46 PM using card#***$card. Balance TK $balance. BRAC Bank.", at)
    private suspend fun cards() = dao.cards().first().map { c -> Triple(c.tail, dao.account(c.accountId)!!.let { it.kind to it.numberTail }, c.settled) }

    @Test fun `R25 a card goes to the account whose balance it goes on from, and waits for you when nothing tells`() = runBlocking {
        val w = writer()
        w.write(credited("0001", "1,000.00", "10,000.00", sat19))
        // The bank's only account, though the balance doesn't follow
        w.write(swiped("9691", "100.00", "9,000.00", sat19 + day))
        assertEquals(listOf(Triple("9691", "bank" to "0001", false)), cards())
        w.write(credited("0002", "500.00", "5,000.00", sat19 + 2 * day))
        // A second card, on nobody's balance
        w.write(swiped("7777", "100.00", "3,000.00", sat19 + 3 * day))
        assertEquals(listOf(Triple("9691", "bank" to "0001", false), Triple("7777", "card" to "7777", false)), cards())
        // The next one goes on from the second account's balance, so what it paid before moves there too
        w.write(swiped("9691", "200.00", "4,800.00", sat19 + 4 * day))
        assertEquals(Triple("9691", "bank" to "0002", true), cards()[0])
        assertEquals(mapOf("0001" to 1, "0002" to 3, "7777" to 1), wallet("brac-bank").associate { it.account.numberTail to it.sms })

        // You say where the other one belongs; its account of its own goes
        val seven = dao.cards().first()[1].id
        db.setCard(seven, dao.accountsLike("brac-bank", "bank", "0001").single().id)
        assertEquals(mapOf("0001" to 2, "0002" to 3), wallet("brac-bank").associate { it.account.numberTail to it.sms })
        // Settled: no balance moves it any more
        w.write(swiped("7777", "100.00", "4,700.00", sat19 + 5 * day))
        assertEquals(Triple("7777", "bank" to "0001", true), cards()[1])
        // Or it's a credit card, on its own from now on
        db.setCard(seven, null)
        w.write(swiped("7777", "100.00", "4,600.00", sat19 + 6 * day))
        assertEquals(Triple("7777", "card" to "7777", true), cards()[1])
        assertEquals(mapOf("0001" to 1, "0002" to 3, "7777" to 3), wallet("brac-bank").associate { it.account.numberTail to it.sms })
    }

    @Test fun `R60 a gap asks once it's a day old, and goes when you add what it was or leave it`() = runBlocking {
        val w = writer()
        var now = sat19 + 30 * day
        suspend fun checks() = db.checks { now }.first()
        w.write(credited("0001", "1,000.00", "10,000.00", sat19))
        w.write(credited("0001", "1,000.00", "10,500.00", sat19 + 2 * day))
        db.countCash(0, sat19 + 3 * day)
        w.write(swiped("9691", "100.00", "9,900.00", sat19 + 4 * day))
        w.write(credited("0001", "1,000.00", "11,200.00", sat19 + 8 * day))
        // Before setup, then two since: Tk 500 left twice and Tk 300 came in
        assertEquals(listOf(300_00L, -500_00L, -500_00L), checks().gaps.map { it.moved.minor })
        assertEquals(listOf(300_00L, -500_00L), checks().newGaps.map { it.moved.minor })
        now = sat19 + 8 * day + 60 * minute
        assertEquals(listOf(-500_00L), checks().newGaps.map { it.moved.minor })
        now = sat19 + 30 * day

        // One waiting SMS may be what's missing
        assertEquals(Written.UNREAD, w.write(Sms("BRAC BANK", "Your BRAC Bank A/C#00000**0001 was adjusted for TK 300.00 today.", sat19 + 5 * day)))
        assertEquals(listOf(-500_00L), checks().newGaps.map { it.moved.minor })
        val waiting = dao.smsWith("unread").single().id
        w.make(waiting, MadeEntry(CountAs.IN, 300_00, "", null, wallet("brac-bank").single().account.id, sat19 + 5 * day))
        assertEquals(listOf(-500_00L), checks().newGaps.map { it.moved.minor })

        val gap = checks().newGaps.single()
        // Any day you pick lands between the two SMS
        db.fillGap(gap, spend(500_00, sat19 + 20 * day, "Rent"))
        assertEquals(emptyList<Any>(), checks().newGaps)
        val rent = rows().single { it.name == "Rent" }
        assertEquals(Triple(EntryKind.PAYMENT, gap.accountId, gap.to.toEpochMilli()), Triple(rent.type, rent.accountId, rent.occurredAt))
        // Yours to edit and delete, and it stays off the Cash wallet
        db.edit(rent.id, spend(400_00, rent.occurredAt - minute, "Rent"))
        assertEquals(EntryKind.PAYMENT to gap.accountId, dao.entry(rent.id)!!.let { it.type to it.accountId })
        assertEquals(listOf(-100_00L), checks().newGaps.map { it.moved.minor })
        db.setDeleted(rent.id, now)
        assertEquals(listOf(-500_00L), checks().newGaps.map { it.moved.minor })

        dao.setAmountCheck(gap.entryId, "confirmed")
        assertEquals(emptyList<Any>(), checks().newGaps)
        assertEquals(1, checks().gaps.size)
        // An account that isn't yours asks nothing
        db.setOwn(emptySet())
        assertEquals(emptyList<Any>(), checks().gaps)
    }

    @Test fun `the nightly clean-up takes 60-day-old deletions and 30-day-old Ignored SMS, once`() = runBlocking {
        val w = writer()
        val at = Instant.parse("2026-12-20T17:59:00Z").toEpochMilli() // Sun 20 Dec, 11:59 pm in Dhaka
        db.addCash(spend(60_00, at - day, "Rickshaw"), at - day)
        db.addCash(spend(70_00, at - day, "Tea"), at - day)
        db.setDeleted(rows().single { it.name == "Rickshaw" }.id, at)
        val gym = dao.insertCategory(CategoryRow(name = "Gym", colour = "other"))
        w.write(shwapno("BLK8M2Q7R0", at))
        val shop = rows().single { it.smsId != null }
        db.pick(shop.id, gym)
        dao.setCategoryDeleted(gym, at)
        dao.setRuleDeleted(shop.receiverId!!, at)
        suspend fun left() = Triple(rows().map { it.name }.count { it == "Rickshaw" }, dao.categories().first().count { it.id == gym }, dao.rule(shop.receiverId))

        db.cleanUp(Instant.parse("2027-02-17T17:59:00Z").toEpochMilli()) // Wed 17 Feb, 11:59 pm
        assertEquals("not before its day", 1 to 1, left().let { it.first to it.second })
        db.cleanUp(Instant.parse("2027-02-17T18:05:00Z").toEpochMilli()) // Thu 18 Feb, 12:05 am
        assertEquals(Triple(0, 0, null), left())
        assertEquals("its entries are under Other", dao.builtInCategory("other"), dao.entry(shop.id)!!.categoryId)
        assertEquals("what wasn't deleted stays", 1, rows().count { it.name == "Tea" })
        val after = rows()
        db.cleanUp(Instant.parse("2027-02-17T18:05:00Z").toEpochMilli())
        assertEquals(after, rows())
    }

    @Test fun `R60 the text of an SMS you dismissed goes after 30 days, and neither it nor its gap is asked about again`() = runBlocking {
        val w = writer()
        val now = System.currentTimeMillis()
        suspend fun gaps() = db.checks { now + 60 * day }.first().gaps.size
        w.write(credited("0001", "1,000.00", "10,000.00", sat19))
        val adjusted = Sms("BRAC BANK", "Your BRAC Bank A/C#00000**0001 was adjusted for TK 300.00 today.", sat19 + day)
        w.write(adjusted)
        w.write(credited("0001", "1,000.00", "11,300.00", sat19 + 2 * day))
        w.write(credited("0001", "1,000.00", "12,800.00", sat19 + 4 * day))
        dao.moveSms(dao.smsWith("unread").single().id, "ignored", EntryWriter.DISMISSED, now)
        assertEquals("only the one nobody explained", 1, gaps())
        db.cleanUp(now + KEEP_IGNORED)
        assertEquals(adjusted.body, dao.smsWith("ignored").single().body)
        db.cleanUp(now + KEEP_IGNORED + 1)
        assertEquals("", dao.smsWith("ignored").single().body)
        assertEquals("its bank off and on reads it again", Written.SEEN_BEFORE, w.write(adjusted))
        assertEquals(0, dao.smsWith("unread").size)
        assertEquals(1, gaps())
        assertEquals("entries keep their SMS", 3, dao.smsWith("entry").size)
    }

    @Test fun `R66 Delete now takes what's in Recently deleted, and nothing else`() = runBlocking {
        writer().write(shwapno("BLK8M2Q7R0", sat19))
        val shop = rows().single().receiverId!!
        db.tag(shop, dao.builtInCategory("groceries")!!)
        db.countCash(82_000, sat19)
        db.addCash(spend(6_000, sat19 + day, "Rickshaw"), now = sat19 + day)
        val rickshaw = rows().single { it.name == "Rickshaw" }.id
        dao.removeEntry(rickshaw)
        dao.removeRule(shop)
        assertEquals(true to true, (dao.entry(rickshaw) != null) to (dao.rule(shop) != null))

        db.setDeleted(rickshaw, sat19 + day)
        dao.setRuleDeleted(shop, sat19 + day)
        assertEquals(listOf(rickshaw), dao.deletedEntries().first().map { it.id })
        assertEquals(listOf(sat19 + day), dao.rules().first().map { it.deletedAt })
        dao.removeEntry(rickshaw)
        dao.removeRule(shop)
        assertEquals(true to true, (dao.entry(rickshaw) == null) to dao.rules().first().isEmpty())
        assertEquals(82_000L, db.cashHeld().minor)
    }

    @Test fun `R14 and R16 the rules list has every rule and every named number, the most used first`() = runBlocking {
        val w = writer()
        w.write(Sms("bKash", "You have received Tk 500.00 from 01711000482. Fee Tk 0.00. Balance Tk 5,240.00. TrxID BKX4ZQ81PA at 21/12/2026 10:05", sat19))
        for (i in 0..1) w.write(shwapno("BLK8M2Q7R$i", sat19 + (i + 1) * day))
        assertTrue(dao.rules().first().isEmpty())
        val (rafi, shop) = rows().map { it.receiverId!! }.distinct()
        val groceries = dao.builtInCategory("groceries")!!
        db.nameNumber(rafi, "Rafi")
        db.tag(shop, groceries)
        assertEquals(
            listOf(RuleLine(shop, "SHWAPNO-MIRPUR 10", "SHWAPNO-Mirpur 10", false, groceries, null, 2), RuleLine(rafi, "01711000482", "Rafi", true, null, null, 1)),
            dao.rules().first(),
        )
    }

    @Test fun `R8 an OTP is under Ignored, and goes to Unread when you say it's a money SMS`() = runBlocking {
        writer().write(Sms("bKash", "Your bKash OTP is 482913. Do not share it with anyone.", sat19))
        val otp = dao.ignoredSms(sat19).first().single()
        assertEquals("code", otp.reason)
        assertTrue(dao.ignoredSms(otp.statusAt + 1).first().isEmpty())
        dao.moveSms(otp.id, "unread", "", otp.statusAt)
        assertEquals(0 to listOf(otp.id), dao.ignoredSms(sat19).first().size to dao.unreadSms().first().map { it.id })
    }

    /** What left your accounts for good: spent, or sent to people and not sorted yet. */
    private suspend fun spent(): Long = sums().let { it.spent.minor + it.sentWaiting.minor }

    private suspend fun sums(): Totals {
        val categories = Categories(Category.STARTER.mapIndexed { i, key -> Category(i + 1L, key) })
        return totals(dao.entriesBetween(0, Long.MAX_VALUE).map { it.toCore() }, Cycle(LocalDate.of(2026, 1, 1), null), dao.ownAccountIds().toSet(), categories)
    }

    private fun shwapno(trx: String, at: Long) =
        Sms("bKash", "Payment of Tk 640.00 to SHWAPNO-Mirpur 10 is successful. Balance Tk 3,240.00. TrxID $trx at 20/12/2026 13:30", at)

    private fun bill(taka: String, who: String, trx: String, at: Long) = Sms("16216", "Tk$taka paid to $who Bill No 00001234 TxnId:$trx Date:19-DEC-26 04:15:21 pm.", at)

    private fun dbbl(taka: String, balance: String, at: Long, what: String = "Fund Transfer Debit") = Sms(
        "16216",
        "Dear Sir, your A/C ***3752 debited ($what) by Tk$taka on 19-12-2026 04:15:20 PM C/B Tk$balance. NexusPay https://bit.ly/nexuspay",
        at,
    )

    @Test fun `R33 a bill's cash and its SMS become one, the bill stays paid, and Undo makes it two again`() = runBlocking {
        val bank = dao.insertAccount(AccountRow(kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT))
        dao.saveBill(BillRow(name = "DESCO", amountMinor = 1_500_00, firstDueOn = "2026-12-19", isAbout = true))
        db.answerBill(db.bills().first().single(), LocalDate.of(2026, 12, 19), BillStatus.PAID, cash = true, now = sat19)
        val sms = dao.insertEntry(EntryRow(accountId = bank, direction = Direction.OUT, type = EntryKind.BILL_PAY, amountMinor = 1_480_00, currency = Money.BDT, occurredAt = sat19 + day, name = "DESCO", source = "sms"))
        suspend fun paid() = db.bills().first().single().answers.values.map { it.entryId to it.amount.minor }
        val hand = paid().single()
        val lines = dao.entryLines().first().associateBy { it.id }
        val moved = db.sameSpend(lines.getValue(hand.first!!), lines.getValue(sms))
        assertEquals(listOf(sms to 1_480_00L) to listOf(sms), paid() to dao.entryLines().first().map { it.id })
        db.twoSpends(lines.getValue(hand.first!!), lines.getValue(sms), moved)
        assertEquals(listOf(hand) to 2, paid() to dao.entryLines().first().size)
    }

    @Test fun `R64 a daily cost you wrote yourself isn't added again, and two of its kind both are`() = runBlocking {
        val transport = dao.builtInCategory("transport")
        fun row(name: String) = DailyCostRow(name = name, amountMinor = 100_00, categoryId = transport, weekdays = "SUNDAY", startsOn = "2026-12-20")
        dao.saveDailyCost(row("Rickshaw there"))
        dao.saveDailyCost(row("Rickshaw back").copy(startsOn = "2026-12-20"))
        db.addCash(MadeEntry(CountAs.SPENT, 100_00, "Rickshaw there", transport, null, sat19 + day), sat19 + day)
        db.addDaily(LocalDateTime.parse("2026-12-20T21:00"))
        assertEquals(listOf("Rickshaw back", "Rickshaw there"), dao.entryLines().first().mapNotNull { it.who }.sorted())
    }

    @Test fun `R64 beside one that asks, a daily cost waits too, and your order of them stays`() = runBlocking {
        fun row(name: String, days: String, asks: Boolean) = DailyCostRow(name = name, amountMinor = 100_00, weekdays = days, startsOn = "2026-12-20", asks = asks)
        dao.saveDailyCost(row("Bus", "SUNDAY,MONDAY", false), emptyList())
        dao.saveDailyCost(row("Lunch", "SUNDAY", true), listOf(DailyPartRow(costId = 0, name = "Tea", amountMinor = 100_00, sometimes = true)))
        db.addDaily(LocalDateTime.parse("2026-12-21T21:00"))
        assertEquals("only Monday's", listOf("2026-12-21"), dao.entryLines().first().map { it.day.toString() })
        val (bus, lunch) = db.daily().first().costs
        assertTrue(lunch.parts.single().sometimes)
        dao.orderDailyCosts(listOf(lunch.id, bus.id))
        dao.saveDailyCost(row("Rickshaw", "SUNDAY", false), emptyList())
        dao.saveDailyCost(row("Lunch out", "SUNDAY", true).copy(id = lunch.id), emptyList())
        assertEquals(listOf("Lunch out", "Bus", "Rickshaw"), db.daily().first().costs.map { it.name })
    }

    @Test fun `R63 a buy in dollars counts once you say its taka, and Undo takes that back`() = runBlocking {
        val card = dao.insertAccount(AccountRow(kind = "card", senderId = "dbbl", numberTail = "1111", currency = Money.BDT))
        val id = dao.insertEntry(EntryRow(accountId = card, direction = Direction.OUT, type = EntryKind.CARD_PURCHASE, amountMinor = 25_00, currency = "USD", feeMinor = 50, occurredAt = sat19, name = "Netflix", source = "sms"))
        suspend fun line() = dao.entryLines().first().single().let { listOf(it.amountMinor, it.currency, it.feeMinor, it.paidMinor, it.paidCurrency) }
        val before = line()
        assertEquals(0L, dao.entryLines().first().sums().out.minor)
        db.setTaka(id, 3_060_00)
        assertEquals(listOf(3_060_00L, Money.BDT, 0L, 25_00L, "USD"), line())
        assertEquals(3_060_00L, dao.entryLines().first().sums().out.minor)
        db.setTaka(id, 3_100_00)
        assertEquals("changed later", listOf(3_100_00L, 25_00L), line().let { listOf(it[0], it[3]) })
        assertEquals("the bank's own sums still go by dollars", Money(25_00, "USD"), dao.entry(id)!!.toCore().amount)
        db.setTaka(id, null)
        assertEquals(before, line())
    }
}
