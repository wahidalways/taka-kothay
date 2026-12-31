package io.github.wahidalways.takakothay.sync

import io.github.wahidalways.takakothay.SAMPLE_DAY
import io.github.wahidalways.takakothay.Sample
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.data.Cell
import io.github.wahidalways.takakothay.data.EventRow
import io.github.wahidalways.takakothay.data.LoanNoteRow
import io.github.wahidalways.takakothay.data.LoanRow
import io.github.wahidalways.takakothay.data.PersonRow
import io.github.wahidalways.takakothay.data.Sheet
import io.github.wahidalways.takakothay.data.writeXlsx
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.YearMonth
import java.util.TimeZone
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

/** What's in the Excel file (R49), and what isn't. */
@RunWith(RobolectricTestRunner::class)
class WorkbookTest {
    private lateinit var sample: Sample

    @Before fun open() { sample = runBlocking { Sample().fill() } }
    @After fun close() = sample.close()

    private val december = ExcelChoice(month = YearMonth.of(2026, 12), salary = false, balances = false)
    private val all = december.copy(month = null)
    private fun dates(from: String, to: String) = all.copy(from = LocalDate.parse(from), to = LocalDate.parse(to))

    private fun book(choice: ExcelChoice, language: String = "en", away: Set<Long> = emptySet()) = runBlocking { sample.workbook(choice, language, away) }
    private fun List<Sheet>.sheet(name: String) = single { it.name == name }
    /** The cells under one heading. */
    private fun Sheet.under(heading: String): List<Cell?> = rows.first().indexOf(Cell.Text(heading)).let { at -> assertTrue("$heading in ${rows.first()}", at >= 0); rows.drop(1).map { it[at] } }
    private fun List<Cell?>.texts() = map { (it as Cell.Text?)?.text }
    private fun List<Cell?>.sum() = sumOf { (it as Cell.Amount?)?.minor ?: 0 }
    private fun List<Sheet>.text() = flatMap { it.rows.flatten() }.joinToString("\n") { c -> when (c) { is Cell.Text -> c.text; is Cell.Amount -> "${c.minor}"; else -> "" } }
    private fun nowhere(book: List<Sheet>, vararg minor: Long) = book.text().let { t -> minor.flatMap { ways(it) }.forEach { assertFalse(it, has(t, it)) } }
    private fun sql(text: String) = sample.db.openHelper.writableDatabase.execSQL(text)

    @Test fun `December's entries add up to what Home says`() {
        val book = book(december)
        assertEquals(listOf("Read me", "Entries", "Months", "Categories", "Accounts"), book.map { it.name })
        val entries = book.sheet("Entries")
        val (counts, went) = entries.under("Counts as").texts() to entries.under("Out").zip(entries.under("In"))
        val spent = counts.zip(went).filter { it.first == "Spending" || it.first == "A refund" }.sumOf { (_, o) -> listOf(o.first).sum() - listOf(o.second).sum() }
        assertEquals("12,522", 12_522_00, spent + entries.under("Fee").sum())
        assertEquals(12_522_00, book.sheet("Months").under("Spent").sum())
        assertEquals(12_522_00, book.sheet("Categories").under("Spent").sum())
        assertEquals(45_678_00, book.sheet("Months").under("Earned").sum())
        assertEquals(33_156_00, book.sheet("Months").under("Left over").sum())
        val days = entries.under("Date").map { (it as Cell.Day).day }
        assertEquals("the oldest first", days.sorted(), days)
        assertEquals(90_787_00, book.sheet("Accounts").under("Balance").sum())
    }

    @Test fun `only the days picked, from the first minute to the last`() {
        val home = TimeZone.getDefault()
        try {
            for (zone in listOf("Asia/Dhaka", "America/New_York")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                close()
                open()
                runBlocking {
                    for ((name, at) in listOf("Before" to sample.at("2026-12-05", 0) - 31 * 60_000, "First" to sample.at("2026-12-05", 0) - 30 * 60_000, "Last" to sample.at("2026-12-08", 23) + 29 * 60_000, "After" to sample.at("2026-12-08", 23) + 30 * 60_000))
                        sample.told(sample.nagad, "nagad", "2026-12-05", 11, name) { it.copy(occurredAt = at) }
                }
                assertEquals(zone, listOf("First", "KFC", "Link3", "Last"), book(dates("2026-12-05", "2026-12-08")).sheet("Entries").under("What").texts())
            }
        } finally {
            TimeZone.setDefault(home)
        }
    }

    @Test fun `a part of a month isn't in Months, and Categories has just those days`() {
        val part = book(dates("2026-11-01", "2026-12-08"))
        assertEquals(listOf("2026-11"), part.sheet("Months").under("Month").texts())
        // November's groceries, then Ammu, KFC, Link3 and December's first groceries
        assertEquals(3_000_00L + 6_000_00 + 850_00 + 1_050_00 + 2_350_00, part.sheet("Categories").under("Spent").sum())
        assertEquals("the open month up to today is whole", listOf("2026-11", "2026-12"), book(dates("2026-11-01", "$SAMPLE_DAY")).sheet("Months").under("Month").texts())
    }

    @Test fun `everything has both months, and nothing hidden or deleted`() {
        val book = book(all.copy(sms = true, numbers = true, trxIds = true))
        assertEquals(listOf("2026-11", "2026-12"), book.sheet("Months").under("Month").texts())
        assertEquals(15, book.sheet("Entries").rows.size)
        val text = book.text()
        for (gone in listOf("Demo Secret", "Demo Gone", "424242", "999.99", "777.77", "77777", "88888")) assertFalse(gone, gone in text)
    }

    @Test fun `without salary no figure tells it`() {
        for (language in listOf("en", "bn")) nowhere(book(all.copy(salary = true, sms = true, numbers = true, trxIds = true), language), 45_678_00, 44_321_00, 2_345_00, 33_156_00, 41_321_00, 40_678_00, 28_156_00)
        val months = book(december.copy(salary = true)).sheet("Months")
        assertEquals(listOf(null, null), listOf("Earned", "Left over").map { months.under(it).single() })
        assertEquals(12_522_00, months.under("Spent").sum())
        assertTrue("they'd be found", has(book(all).text(), "4567800"))
    }

    @Test fun `without balances none is left`() {
        val book = book(all.copy(balances = true, sms = true, numbers = true, trxIds = true))
        nowhere(book, 50_524_35, 47_524_35, 93_202_35, 84_452_35, 5_483_55, 3_241_55, 1_153_10, 1_940_00, 90_787_00)
        val accounts = book.sheet("Accounts")
        assertTrue("bKash" in accounts.under("Account").texts())
        assertEquals(0, accounts.under("Balance").count { it != null })
        assertTrue("they'd be found", has(book(all.copy(sms = true)).text(), "84,452.35"))
    }

    @Test fun `a hidden account has no balance, and Read me doesn't say so`() {
        val book = book(all.copy(sms = true), away = setOf(sample.dbbl))
        nowhere(book, 84_452_35, 93_202_35, 90_787_00)
        assertNull(book.sheet("Accounts").let { it.under("Balance")[it.under("Account").texts().indexOf("Dutch-Bangla Bank")] })
        assertEquals(book(all.copy(sms = true)).sheet("Read me"), book.sheet("Read me"))
        assertEquals("its entries stay", 15, book.sheet("Entries").rows.size)
    }

    @Test fun `SMS, numbers and transaction IDs are there only when switched on`() {
        val account = runBlocking { sample.account("dutch-bangla-bank", "bank", "5678") }
        runBlocking { sample.told(account, "dutch-bangla-bank", "2026-12-16", 77, "Demo Two", balance = 1_00) }
        sql("UPDATE sms_message SET body = 'A/C ***5678 to A/C No: 99012 card 4123 4567 8901 2345 acc 123456789012. Tk 77.00 paid. Ref: ZX81QQ TrxID ' || (SELECT trxId FROM entry WHERE smsId = sms_message.id) WHERE id = (SELECT smsId FROM entry WHERE name = 'Demo Two')")
        val trx = runBlocking { sample.db.dao().entryDetails() }.single { it.accountId == account }.trxId!!
        val none = book(december).also { assertFalse(it.sheet("Entries").rows.first().any { h -> h == Cell.Text("SMS") || h == Cell.Text("Transaction ID") }) }.text()
        for (gone in listOf(trx, "5678", "1234", "01700000000", "paid.")) assertFalse(gone, has(none, gone))
        assertTrue("two accounts of a bank stay apart", "Dutch-Bangla Bank 2" in none)

        val sms = book(december.copy(sms = true)).text()
        for (gone in listOf(trx, "5678", "99012", "4123", "2345", "123456789012", "ZX81QQ", "01700000000")) assertFalse("$gone in ${sms.lines().find { has(it, gone) }}", has(sms, gone))
        assertTrue("the rest of the SMS stays", "Tk 77.00 paid." in sms)

        val numbers = book(december.copy(sms = true, numbers = true)).text()
        for (there in listOf("5678", "99012", "123456789012", "01700000000")) assertTrue(there, has(numbers, there))
        assertFalse(trx in numbers)

        val ids = book(december.copy(trxIds = true))
        assertTrue(trx in ids.sheet("Entries").under("Transaction ID").texts().filterNotNull())
        assertFalse(has(ids.text(), "5678"))
    }

    @Test fun `a phone number is Number 1 wherever it comes`() {
        runBlocking {
            val dao = sample.db.dao()
            val person = dao.insertPerson(PersonRow(name = "Rafi 01700-000000"))
            val loan = dao.insertLoan(LoanRow(personId = person, side = LoanSide.LENT))
            dao.insertLoanNote(LoanNoteRow(loanId = loan, direction = Direction.OUT, amountMinor = 500_00, occurredAt = sample.at("2026-12-04")))
            dao.insertEvent(EventRow(name = "Trip +8801700000000")).let { event -> sql("INSERT INTO entry_tag (entryId, tagId) SELECT id, $event FROM entry WHERE name = 'Ammu'") }
        }
        sql("UPDATE entry SET note = 'call +880 1700-000000 or ০১৭০০০০০০০০, not 01811111111' WHERE name = 'Ammu'")
        val book = book(december.copy(sms = true))
        val entries = book.sheet("Entries")
        val at = entries.under("What").texts().indexOf("Ammu")
        assertEquals("call Number 1 or Number 1, not Number 2", entries.under("Note").texts()[at])
        assertEquals("Trip Number 1", entries.under("Events").texts()[at])
        assertTrue("its own entry", "Number 1" in entries.under("What").texts())
        assertEquals(listOf("Rafi Number 1"), book.sheet("Loans").under("Who").texts())
        assertEquals(500_00, book.sheet("Loans").under("Still owed").sum())
        assertFalse(Regex("""\p{Nd}{8,}""").containsMatchIn(book.text().lines().filterNot { l -> l.all(Char::isDigit) }.joinToString("\n")))
        assertTrue("Rafi 01700-000000" in book(december.copy(numbers = true)).text())
    }

    @Test fun `a shop named =1+1 is text`() {
        runBlocking { sample.told(sample.nagad, "nagad", "2026-12-16", 12, "=1+1") }
        val book = book(december)
        assertTrue("=1+1" in book.sheet("Entries").under("What").texts())
        assertTrue("and the whole file can be written", ByteArrayOutputStream().also { writeXlsx(book, it) }.size() > 2_000)
    }

    @Test fun `it's in Bangla when the app is`() {
        val book = book(december, "bn")
        assertEquals(listOf("আগে পড়ুন", "লেনদেন", "মাস", "ক্যাটাগরি", "অ্যাকাউন্ট"), book.map { it.name })
        assertEquals("the numbers stay numbers", 12_522_00, book.sheet("মাস").under("খরচ").sum())
        assertFalse("no heading is left in English", book.flatMap { it.rows.first() }.any { c -> (c as Cell.Text).text.any { it in 'a'..'z' } })
    }

    @Test fun `Read me names what's left out, by your choice only`() {
        fun left(choice: ExcelChoice) = book(choice).sheet("Read me").rows.mapNotNull { (it.single() as Cell.Text?)?.text }.singleOrNull { it.startsWith("Left out") }
        assertEquals("Left out, by your choice: salary, balances, SMS text, phone and account numbers, transaction IDs.", left(december.copy(salary = true, balances = true)))
        assertNull(left(december.copy(sms = true, numbers = true, trxIds = true)))
    }

    @Test fun `Read me has its days, with the year`() {
        fun days(choice: ExcelChoice) = (book(choice).sheet("Read me").rows[1].single() as Cell.Text).text
        assertEquals("Days: 1 – 31 Dec 2026. Made on Sun 20 Dec 2026.", days(december))
        assertEquals("Days: Sat 5 Dec 2026 – Tue 8 Dec 2026. Made on Sun 20 Dec 2026.", days(dates("2026-12-05", "2026-12-08")))
    }

    @Test fun `the file is named for its days`() {
        assertEquals("TakaKothay-2026-12.xlsx", excelName(december, SAMPLE_DAY))
        assertEquals("TakaKothay-2026-12-05-to-2026-12-18.xlsx", excelName(dates("2026-12-05", "2026-12-18"), SAMPLE_DAY))
        assertEquals("TakaKothay-all-2026-12-20.xlsx", excelName(all, SAMPLE_DAY))
    }
}
