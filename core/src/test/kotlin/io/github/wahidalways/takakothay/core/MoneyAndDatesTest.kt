package io.github.wahidalways.takakothay.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class MoneyAndDatesTest {
    @Test
    fun `Tk 640 is 64000 BDT`() {
        assertEquals(Money(64000, "BDT"), Money.parse("640.00"))
        assertEquals(Money(101850), Money.parse("1,018.50"))
        assertEquals(Money(800000), Money.parse("৮,০০০"))
        assertEquals(Money(50000, "USD"), Money.parse("500", "USD"))
    }

    @Test
    fun `a third decimal or an unknown currency is refused, never rounded`() {
        assertThrows<ArithmeticException> { Money.parse("1.005") }
        assertThrows<IllegalArgumentException> { Money(100, "XYZ") }
    }

    @Test
    fun `lakh grouping in both languages`() {
        assertEquals("1,00,000", 100000L.lakh(Lang.EN))
        assertEquals("১,০০,০০০", 100000L.lakh(Lang.BN))
        assertEquals("4,95,570", 495570L.lakh(Lang.EN))
        assertEquals("38,640", 38640L.lakh(Lang.EN))
        assertEquals("640", 640L.lakh(Lang.EN))
        assertEquals("1,00,00,000", 10000000L.lakh(Lang.EN))
        assertEquals("−1,512", (-1512L).lakh(Lang.EN))
    }

    @Test
    fun `amounts as the mockups and glossary write them`() {
        assertEquals("Tk 1,00,000", Money(10000000).text(Lang.EN))
        assertEquals("৳১,০০,০০০", Money(10000000).text(Lang.BN))
        assertEquals("Tk 640.00", Money(64000).text(Lang.EN, exact = true))
        assertEquals("৳১,০১৮.৫০", Money(101850).text(Lang.BN, exact = true))
        assertEquals("−Tk 640", Money(-64000).text(Lang.EN))
        assertEquals("Tk 1,019", Money(101850).text(Lang.EN)) // half up
        assertEquals("Tk 0", Money(0).text(Lang.EN))
        assertEquals("USD 500", Money(50000, "USD").text(Lang.EN))
    }

    @Test
    fun `digits both ways`() {
        assertEquals("০১৭১২৩৪৫৬৭৮", "01712345678".toBanglaDigits())
        assertEquals("01712345678", "০১৭১২৩৪৫৬৭৮".toAsciiDigits())
        assertEquals("Tk 5,000", "Tk ৫,০০০".toAsciiDigits())
    }

    @Test
    fun `days are Dhaka days`() {
        // 7:30 pm UTC on Sat 19 Dec is 1:30 am on Sun 20 Dec in Dhaka (UTC+6)
        val moment = Instant.parse("2026-12-19T19:30:00Z")
        assertEquals(LocalDate.of(2026, 12, 20), moment.dhakaDate())
        assertEquals(LocalTime.of(1, 30), moment.dhakaTime())
    }

    @Test
    fun `day parts follow the glossary's hours`() {
        val cases = mapOf(
            "03:59" to "রাত ৩:৫৯", "04:00" to "সকাল ৪:০০", "09:10" to "সকাল ৯:১০", "12:00" to "দুপুর ১২:০০",
            "13:30" to "দুপুর ১:৩০", "16:20" to "বিকেল ৪:২০", "18:40" to "সন্ধ্যা ৬:৪০", "20:12" to "রাত ৮:১২", "00:14" to "রাত ১২:১৪",
        )
        cases.forEach { (time, bn) -> assertEquals(bn, LocalTime.parse(time).text(Lang.BN), time) }
        assertEquals("9:10 am", LocalTime.of(9, 10).text(Lang.EN))
        assertEquals("12:14 am", LocalTime.of(0, 14).text(Lang.EN))
        assertEquals("1:30 pm", LocalTime.of(13, 30).text(Lang.EN))
    }

    @Test
    fun `dates as the mockups and glossary write them`() {
        val sun = LocalDate.of(2026, 12, 20)
        assertEquals("Sun 20 Dec", sun.shortText(Lang.EN))
        assertEquals("রবি, ২০ ডিসে", sun.shortText(Lang.BN))
        assertEquals("Sunday, 20 December", sun.longText(Lang.EN))
        assertEquals("রবিবার, ২০ ডিসেম্বর", sun.longText(Lang.BN))
        assertEquals("বৃহস্পতি, ২৪ ডিসে", LocalDate.of(2026, 12, 24).shortText(Lang.BN))
        assertEquals("Sep", LocalDate.of(2026, 9, 1).month.text(Lang.EN))
    }
}
