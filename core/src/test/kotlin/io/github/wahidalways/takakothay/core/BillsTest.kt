package io.github.wahidalways.takakothay.core

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BillsTest {
    private fun tk(taka: Long) = Money(taka * 100)
    private fun day(s: String) = LocalDate.parse(s)
    private fun pay(id: Long, who: String, on: String, taka: Long, receiver: Long? = null, kind: EntryKind = EntryKind.PAYMENT) = Paying(id, receiver, who, day(on), taka * 100, kind)
    private fun paid(taka: Long, entry: Long? = null) = BillAnswer(BillStatus.PAID, tk(taka), entry)
    private val desco = Bill(1, "DESCO", tk(1_200), isAbout = true, firstDue = day("2026-12-05"))
    private val link3 = Bill(2, "Link3 internet", tk(1_050), isAbout = false, firstDue = day("2026-12-22"), receiverId = 9)

    @Test
    fun `R34 a reminder 2 days before, once, and the ones a phone that was off missed`() {
        fun on(today: String, last: String?, vararg bills: Bill = arrayOf(desco, link3)) = bills.toList().reminders(day(today), last?.let(::day)).map { it.bill.name to it.on.toString() }
        val internet = listOf("Link3 internet" to "2026-12-22")
        assertEquals(internet, on("2026-12-20", "2026-12-19"))
        assertEquals(emptyList<Any>(), on("2026-12-21", "2026-12-20"), "not again the day after")
        assertEquals(internet, on("2026-12-22", "2026-12-18"), "off for 3 days")
        assertEquals(emptyList<Any>(), on("2026-12-23", "2026-12-18"), "late ones are on Home")
        assertEquals(internet, on("2026-12-21", null), "the first time")
        assertEquals(internet, on("2026-12-20", "2027-01-30"), "the clock was ahead")
        assertEquals(emptyList<Any>(), on("2026-12-20", "2026-12-19", link3.copy(answers = mapOf(day("2026-12-22") to paid(1_050)))), "paid already")
        assertEquals(emptyList<Any>(), on("2026-12-20", "2026-12-19", link3.copy(remind = false)), "its switch is off")
    }

    @Test
    fun `R52 an installment of 12 with 7 paid ends after the 12th`() {
        val emi = Bill(1, "Phone EMI", tk(2_500), false, day("2026-12-23"), total = 12, paidBefore = 7)
        val dues = listOf("2026-12-23", "2027-01-23", "2027-02-23", "2027-03-23", "2027-04-23").map(::day)
        assertEquals(dues, emi.open(day("2030-01-01")))
        assertEquals(7, emi.paid)
        val done = emi.copy(answers = dues.associateWith { paid(2_500) })
        assertEquals(12, done.paid)
        assertNull(done.next)
        val skipped = emi.copy(answers = mapOf(dues[0] to BillAnswer(BillStatus.SKIPPED, tk(0))))
        assertEquals(day("2027-05-23"), skipped.open(day("2030-01-01")).last(), "the skipped one comes at the end")
        val moved = emi.copy(firstDue = day("2027-01-10"), answers = mapOf(dues[0] to paid(2_500)))
        assertEquals(4, moved.open(day("2030-01-01")).size, "its day changed after the 8th")
    }

    @Test
    fun `R31 the 31st is a shorter month's last day, and a yearly bill comes once a year`() {
        val rent = Bill(1, "Rent", tk(9_000), false, day("2027-01-31"))
        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31").map(::day), rent.open(day("2027-04-01")))
        assertEquals(listOf("2027-01-31", "2028-01-31").map(::day), rent.copy(everyMonths = 12).open(day("2028-06-01")))
    }

    @Test
    fun `R33 a payment to the bill's receiver pays the due date it's near`() {
        val by = listOf(desco, link3).matched(listOf(
            pay(1, "Desco Prepaid", "2026-12-03", 1_980, 4), pay(2, "Link3", "2026-12-20", 1_050, 9),
            pay(3, "Link3", "2026-12-21", 1_050, 9), pay(4, "Link3", "2027-01-24", 1_100, 9), pay(5, "Link3", "2027-02-20", 5_000, 9), pay(6, "Desco Prepaid", "2027-01-04", 900, 4),
        ))
        assertEquals(listOf("1 2026-12-05 1", "2 2026-12-22 2", "1 2027-01-05 6", "2 2027-01-22 4"), by.map { (due, p) -> "${due.bill.id} ${due.on} ${p.id}" })
        assertTrue(listOf(link3).matched(listOf(pay(1, "Link3", "2026-12-08", 1_050, 9))).isEmpty(), "two weeks before the first due date it's for an older one")
        assertTrue(listOf(link3).matched(listOf(pay(1, "Link3 internet", "2026-12-22", 1_050, 8))).isEmpty(), "it knows its receiver")
    }

    @Test
    fun `R33 a due date you never answered doesn't shift the rest, and one you reopened isn't matched again`() {
        assertEquals(day("2027-01-05"), desco.matchedOn("2027-01-04"))
        val open = desco.copy(answers = mapOf(day("2026-12-05") to BillAnswer(BillStatus.OPEN, tk(0), 1)))
        assertEquals(listOf(day("2026-12-05")), open.open(day("2026-12-20")))
        assertNull(open.matchedOn("2026-12-04"))
    }

    private fun Bill.matchedOn(on: String) = listOf(this).matched(listOf(pay(2, "DESCO", on, 1_200))).singleOrNull()?.first?.on

    @Test
    fun `R33 names match by whole words`() {
        assertTrue(sameName("DESCO", "Desco prepaid"))
        assertTrue(sameName("বাসা ভাড়া", "ভাড়া"))
        assertFalse(sameName("Rent", "Current bill"))
        assertFalse(sameName("Rent", ""))
    }

    @Test
    fun `R32 paid once a month twice running looks like a bill`() {
        val today = day("2026-12-23")
        val all = listOf(
            pay(1, "Link3", "2026-10-22", 1_050, 1), pay(2, "Link3", "2026-11-22", 1_050, 1), pay(3, "Link3", "2026-12-22", 1_050, 1),
            pay(4, "DPDC", "2026-11-06", 2_355, 2, EntryKind.BILL_PAY), pay(5, "DPDC", "2026-12-05", 1_100, 2, EntryKind.BILL_PAY),
            pay(6, "Shwapno", "2026-11-20", 640, 3), pay(7, "Shwapno", "2026-12-02", 640, 3), pay(8, "Shwapno", "2026-12-20", 640, 3),
            pay(9, "Aarong", "2026-11-10", 4_000, 4), pay(10, "Aarong", "2026-12-10", 900, 4),
            pay(11, "Old gym", "2026-08-01", 1_500, 5), pay(12, "Old gym", "2026-09-01", 1_500, 5),
            pay(13, "GP", "2026-11-20", 100, 6, EntryKind.MOBILE_RECHARGE), pay(14, "GP", "2026-12-20", 100, 6, EntryKind.MOBILE_RECHARGE),
        ).likelyBills(today)
        assertEquals(listOf(LikelyBill(2, "DPDC", tk(1_100), true, day("2027-01-05")), LikelyBill(1, "Link3", tk(1_050), false, day("2027-01-22"))), all)
    }
}
