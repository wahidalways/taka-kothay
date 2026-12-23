package io.github.wahidalways.takakothay.ui

import android.os.Looper
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.EntryRow
import io.github.wahidalways.takakothay.sms.Sender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate
import java.time.LocalDateTime

/** What an entry's page says and where it leads (R20, design/mockups/04-entry-detail.html). */
@RunWith(RobolectricTestRunner::class)
class EntryPageTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val accounts = listOf(
        AccountRow(id = 1, kind = "wallet", senderId = "bkash", currency = Money.BDT), AccountRow(id = 2, kind = "bank", senderId = "dbbl", numberTail = "3752", currency = Money.BDT),
        AccountRow(id = 3, kind = "cash", senderId = "", currency = Money.BDT),
    )
    private val senders = mapOf("bkash" to Sender("bKash", "বিকাশ", emptyList()), "dbbl" to Sender("DBBL", "ডাচ্-বাংলা", emptyList()))
    private val categories = listOf(CategoryRow(id = 1, builtInKey = "food", name = "", colour = "food"), CategoryRow(id = 2, builtInKey = "groceries", name = "", colour = "groceries"))
    private val texts = EntryTexts(RuntimeEnvironment.getApplication().resources, Lang.EN, accounts, senders, categories)

    private fun at(s: String) = LocalDateTime.parse(s).atZone(DHAKA).toInstant().toEpochMilli()
    private fun row(kind: EntryKind, taka: Long, on: String, account: Long = 1, fee: Long? = null, balance: Long? = null, trx: String? = null, source: String = "sms", id: Long = 1) = EntryRow(
        id = id, accountId = account, direction = if (kind == EntryKind.RECEIVED || kind == EntryKind.ADD_MONEY || kind == EntryKind.CASH_IN) Direction.IN else Direction.OUT, type = kind,
        amountMinor = taka * 100, currency = Money.BDT, occurredAt = at(on), feeMinor = fee, balanceAfterMinor = balance, trxId = trx, smsId = if (source == "sms") id else null, source = source,
    )

    /** [e]'s list line; [other] is a pair's other side, or [wallet] the Cash wallet its cash went to or came from. */
    private fun line(e: EntryRow, who: String? = null, category: Long? = null, countAs: CountAs = e.type.defaultCountAs(), other: EntryRow? = null, wallet: Long? = null) = EntryLine(
        e.id, e.direction, e.type, countAs, e.amountMinor, e.currency, (e.feeMinor ?: 0) + (other?.feeMinor ?: 0), e.occurredAt, e.accountId, other?.accountId ?: wallet, other?.type,
        who, who?.uppercase(), category, "", null,
    )

    @Test fun `R20 a shop's slip has every part its SMS gave`() {
        val e = row(EntryKind.PAYMENT, 640, "2026-12-20T13:30", fee = 0, balance = 324_000, trx = "BLK8M2Q7RX")
        assertEquals(
            SlipText(
                "Shwapno", "Groceries, bKash", "groceries", Money(-64_000), false, null, "Sun 20 Dec, 1:30 pm",
                listOf("Type" to "Payment", "Fee" to "Tk 0", "bKash balance after" to "Tk 3,240", "Transaction ID" to "BLK8M2Q7RX"), balances = setOf("bKash balance after"),
            ),
            texts.slip(line(e, "Shwapno", 2), listOf(e), today),
        )
        // A part the SMS doesn't give is left out, a poisha shows, and another year says so
        val old = row(EntryKind.PAYMENT, 97, "2025-12-20T13:30").copy(amountMinor = 9_750)
        val slip = texts.slip(line(old, "Shwapno"), listOf(old), today)
        assertEquals(listOf("Type" to "Payment"), slip.rows)
        assertEquals("Not tagged yet, bKash", slip.under)
        assertEquals("Sat 20 Dec 2025, 1:30 pm", slip.at)
        assertEquals("−Tk 97.50", slip.money.exact(Lang.EN))
    }

    @Test fun `R24 a pair's slip is one transfer with both balances, the account it reached first`() {
        val debit = row(EntryKind.TRANSFER, 2000, "2026-12-19T11:19", account = 2, balance = 445_000)
        val top = row(EntryKind.ADD_MONEY, 2000, "2026-12-19T11:20", fee = 0, balance = 498_500, trx = "BLJ0N5V2HD", id = 2)
        val slip = texts.slip(line(debit, countAs = CountAs.TRANSFER, other = top), listOf(debit, top), today)
        assertEquals("Add money from DBBL" to "DBBL to bKash", slip.title to slip.under)
        assertEquals("Tk 2,000", slip.money.exact(Lang.EN))
        assertEquals(listOf("Type" to "Add money", "Fee" to "Tk 0", "bKash balance after" to "Tk 4,985", "DBBL balance after" to "Tk 4,450", "Transaction ID" to "BLJ0N5V2HD"), slip.rows)

        // Two banks joined by hand aren't an Add Money
        val into = row(EntryKind.RECEIVED, 2000, "2026-12-19T11:20", id = 2)
        assertEquals("Transfer", texts.title(line(debit, countAs = CountAs.TRANSFER, other = into)))
        // Alone it's still a bank's, and a wallet's isn't
        assertEquals("Bank transfer", texts.title(line(debit)))
        assertEquals("Transfer", texts.title(line(debit.copy(accountId = 1))))
        assertEquals("Shwapno", texts.title(line(debit, "Shwapno")))
    }

    @Test fun `R17 a cash out says its fee is spending, and who the agent was`() {
        val e = row(EntryKind.CASH_OUT, 2000, "2026-12-18T17:40", fee = 3_700)
        val slip = texts.slip(line(e, "01819000021", wallet = 3), listOf(e), today)
        assertEquals("Cash out" to "bKash to Cash wallet", slip.title to slip.under)
        assertEquals("The Tk 37 fee counts as spending, under Fees", slip.note)
        assertEquals(listOf("Type" to "Cash out", "Fee" to "Tk 37", "Who it went to" to "01819000021"), slip.rows)
        assertNull("hidden, it counts as nothing", texts.slip(line(e, wallet = 3).copy(hiddenAt = 1), listOf(e), today).note)
        assertNull("a payment's own fee needs no line", texts.slip(line(e.copy(type = EntryKind.PAYMENT)), listOf(e), today).note)
    }

    @Test fun `R20 cash you added says so`() {
        val e = row(EntryKind.CASH_SPEND, 60, "2026-12-19T18:15", account = 3, source = "hand")
        val slip = texts.slip(line(e, "Rickshaw", 1), listOf(e), today)
        assertEquals("Food, Cash", slip.under)
        assertEquals(listOf("Type" to "Cash spend", "Added" to "By you, no SMS", "Paid from" to "Cash wallet"), slip.rows)
        val count = row(EntryKind.CASH_NOT_ITEMISED, 1320, "2026-12-19T18:15", account = 3, source = "count")
        assertEquals("Cash, from your count", texts.slip(line(count), listOf(count), today).under)
    }

    @Test fun `the pad's first key replaces an amount, and an SMS's poisha stay until a key`() {
        assertEquals(100L, typeOn(9_750, "1", first = true))
        assertEquals(900L, typeOn(9_750, null))
        assertEquals(0L, typeOn(0, "000"))
        assertEquals(6_000L, typeOn(600, "0"))
        assertEquals(600_000L, typeOn(600, "000"))
        assertEquals("no ninth digit", 9_999_999_900L, typeOn(9_999_999_900L, "1"))
    }

    @Test fun `a page is in the stack once, and leaves it once`() {
        val stack = mutableListOf<NavKey>(EntriesPlace)
        stack.open(EntryPlace(5))
        stack.open(EntryPlace(5))
        stack.open(SearchPlace("Shwapno"))
        stack.open(EntryPlace(5))
        assertEquals(listOf(EntriesPlace, SearchPlace("Shwapno"), EntryPlace(5)), stack)
        // See all again opens a fresh search in place of the last one for that name; one you typed yourself stays
        stack.add(1, SearchPlace())
        stack.open(SearchPlace("Shwapno", 2))
        assertEquals(listOf(EntriesPlace, SearchPlace(), EntryPlace(5), SearchPlace("Shwapno", 2)), stack)
        stack.removeAt(1)
        stack.gone(EntryPlace(5))
        stack.gone(EntryPlace(5))
        assertEquals(listOf(EntriesPlace, SearchPlace("Shwapno", 2)), stack)
        stack.toTop()
        assertEquals(listOf<NavKey>(EntriesPlace), stack)
    }

    @Test fun `a new Undo bar takes the old one's place, and Undo runs only its own`() {
        val bar = UndoBar(CoroutineScope(SupervisorJob()))
        val done = mutableListOf<String>()
        fun wait() = shadowOf(Looper.getMainLooper()).idle()
        bar.run("Hidden", "Undo", { done += "hide" }) { done += "show" }
        wait()
        bar.run("Moved", "Undo", { done += "delete" }) { done += "restore" }
        wait()
        assertEquals("Moved", bar.host.currentSnackbarData?.visuals?.message)
        bar.host.currentSnackbarData!!.performAction()
        wait()
        assertEquals(listOf("hide", "delete", "restore"), done)
    }

    @Test
    fun `a hidden figure keeps only its unit`() {
        assertEquals(listOf("Tk ••••", "+Tk ••••", "৳••••", "USD ••••"), listOf("−Tk 1,02,640.50", "+Tk 45,000", "৳৪৫,০০০", "USD 12").map(String::dotted))
    }
}
