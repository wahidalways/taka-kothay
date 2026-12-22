package io.github.wahidalways.takakothay.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId

/** Every day and time shows in Bangladesh time (07 section 2). */
val DHAKA: ZoneId = ZoneId.of("Asia/Dhaka")

/** The calendar day in Dhaka, Java 8's way: LocalDate.ofInstant only came with Android 14. */
fun Instant.dhakaDate(): LocalDate = atZone(DHAKA).toLocalDate()

fun Instant.dhakaTime(): LocalTime = atZone(DHAKA).toLocalTime()

/** Everyday Bangla names the part of the day instead of am or pm (06 glossary, R47). */
enum class DayPart(val bn: String) {
    MORNING("সকাল"), MIDDAY("দুপুর"), AFTERNOON("বিকেল"), EVENING("সন্ধ্যা"), NIGHT("রাত");

    companion object {
        /** সকাল 4 am to noon, দুপুর noon to 3, বিকেল 3 to 6, সন্ধ্যা 6 to 8, রাত 8 pm to 4 am. */
        fun of(time: LocalTime): DayPart = when (time.hour) {
            in 4..11 -> MORNING
            in 12..14 -> MIDDAY
            in 15..17 -> AFTERNOON
            in 18..19 -> EVENING
            else -> NIGHT
        }
    }
}

/** 9:10 am in English, সকাল ৯:১০ in Bangla. */
fun LocalTime.text(lang: Lang): String {
    val clock = "${(hour + 11) % 12 + 1}:${minute.toString().padStart(2, '0')}"
    return if (lang == Lang.BN) "${DayPart.of(this).bn} ${clock.toBanglaDigits()}" else "$clock ${if (hour < 12) "am" else "pm"}"
}

// In java.time order: Monday first, January first
private val DAYS_EN = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val DAYS_BN = listOf("সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার", "শনিবার", "রবিবার")
private val MONTHS_EN = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private val MONTHS_BN = listOf("জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন", "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")
private val MONTHS_BN_SHORT = listOf("জানু", "ফেব্রু", "মার্চ", "এপ্রিল", "মে", "জুন", "জুলাই", "আগস্ট", "সেপ্টে", "অক্টো", "নভে", "ডিসে")

/** Sun or Sunday; রবি or রবিবার. */
fun DayOfWeek.text(lang: Lang, long: Boolean = false): String =
    if (lang == Lang.BN) DAYS_BN[ordinal].let { if (long) it else it.removeSuffix("বার") }
    else DAYS_EN[ordinal].let { if (long) it else it.take(3) }

/** Dec or December; ডিসে or ডিসেম্বর. */
fun Month.text(lang: Lang, long: Boolean = false): String =
    if (lang == Lang.BN) (if (long) MONTHS_BN else MONTHS_BN_SHORT)[ordinal]
    else MONTHS_EN[ordinal].let { if (long) it else it.take(3) }

/** 20 Dec; ২০ ডিসে. */
fun LocalDate.dayMonth(lang: Lang): String = "${dayOfMonth.toString().let { if (lang == Lang.BN) it.toBanglaDigits() else it }} ${month.text(lang)}"

/** Sun 20 Dec, as the mockups write it; রবি, ২০ ডিসে, as the glossary does. */
fun LocalDate.shortText(lang: Lang): String =
    "${dayOfWeek.text(lang)}${if (lang == Lang.BN) "," else ""} ${dayMonth(lang)}"

/** Sunday, 20 December; রবিবার, ২০ ডিসেম্বর. */
fun LocalDate.longText(lang: Lang): String {
    val day = if (lang == Lang.BN) dayOfMonth.toString().toBanglaDigits() else dayOfMonth.toString()
    return "${dayOfWeek.text(lang, long = true)}, $day ${month.text(lang, long = true)}"
}
