package io.github.wahidalways.takakothay.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** One thing of a day that takes several (owner, 26 Dec): the rickshaw, the bus, lunch. One that's only there [sometimes] can be left out of the answer. */
data class DailyPart(val name: String, val amount: Money, val categoryId: Long?, val sometimes: Boolean = false)

/**
 * Cash that goes out the same way on set days, like office transport (R64). Each day is added by itself at [EVENING], or
 * while it [asks] once you say so. [answered] are the days that have an answer, with their entries, none when you said not
 * today. With [parts] the [amount] is what they add up to. A day whose entry you delete stays answered.
 */
data class DailyCost(
    val id: Long, val name: String, val amount: Money, val categoryId: Long?, val days: Set<DayOfWeek>, val asks: Boolean, val startsOn: LocalDate,
    val answered: Map<LocalDate, List<Long>> = emptyMap(), val parts: List<DailyPart> = emptyList(),
) {
    /** What a day is made of: its parts, or the one amount. */
    val each: List<DailyPart> get() = parts.ifEmpty { listOf(DailyPart(name, amount, categoryId)) }

    /** Its days in [from]..[to] with no answer yet, without the days [off]. */
    fun open(from: LocalDate, to: LocalDate, off: DaysOff): List<LocalDate> =
        generateSequence(maxOf(from, startsOn)) { it.plusDays(1) }.takeWhile { it <= to }.filter { it.dayOfWeek in days && it !in answered && it !in off }.toList()
}

data class DayRange(val id: Long, val from: LocalDate, val to: LocalDate)

/** The days nothing is added or asked: your [own], and the government holidays but for what you [changed] by their key. */
data class DaysOff(val own: List<DayRange> = emptyList(), val changed: Map<String, Boolean> = emptyMap()) {
    fun counts(h: Holiday): Boolean = changed[h.key] ?: h.ticked

    operator fun contains(day: LocalDate): Boolean = own.any { day in it.from..it.to } || HOLIDAYS.any { day in it.from..it.to && counts(it) }
}

/** Your daily costs, the days off they share, and when they come or ask. */
data class Daily(val costs: List<DailyCost> = emptyList(), val off: DaysOff = DaysOff(), val at: LocalTime = EVENING) {
    /** Every entry they added. */
    val added: Set<Long> get() = costs.flatMap { it.answered.values.flatten() }.toSet()

    /** Whether [day]'s costs wait for your answer: when one of them asks they all do, never some added and some asked (owner, 26 Dec). */
    fun asks(day: LocalDate): Boolean = costs.any { it.asks && day >= it.startsOn && day.dayOfWeek in it.days }

    /** Only what goes to the categories that [match], a day's other parts left out. */
    fun only(match: (Long?) -> Boolean): Daily = copy(costs = costs.mapNotNull { c -> c.each.filter { match(it.categoryId) }.takeIf { it.isNotEmpty() }?.let { on -> c.copy(amount = Money(on.sumOf { it.amount.minor }), parts = on) } })

    /** What [from]..[to] still takes, a day at a time. */
    fun ahead(from: LocalDate, to: LocalDate): Map<LocalDate, Long> =
        costs.flatMap { c -> c.open(from, to, off).map { it to c.amount.minor } }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }

    /** The questions waiting at [now], the newest first. One left for a week isn't asked any more (my call). */
    fun waiting(now: LocalDateTime): List<Pair<DailyCost, LocalDate>> = dailyDay(now, at).let { last ->
        costs.flatMap { c -> c.open(last.minusDays(WAITS), last, off).filter(::asks).map { c to it } }.sortedByDescending { it.second }
    }
}

/** 9 pm (owner, 21 Dec), until you pick another time. */
val EVENING: LocalTime = LocalTime.of(21, 0)

/** The hours to pick from: in the day the costs are for, and late enough that most of it is over. */
val EVENINGS = 17..23

/** The last day whose evening has come. */
fun dailyDay(now: LocalDateTime, at: LocalTime = EVENING): LocalDate = now.toLocalDate().let { if (now.toLocalTime() >= at) it else it.minusDays(1) }

const val WAITS = 6L

/** A government holiday. One that [moves] goes by the moon; one that isn't [ticked] is for some districts only. */
data class Holiday(val key: String, val en: String, val bn: String, val from: LocalDate, val to: LocalDate, val moves: Boolean = false, val ticked: Boolean = true) {
    fun name(lang: Lang) = if (lang == Lang.BN) bn else en
}

/** The Cabinet Division's list, gazette of 5 Nov 2026. Each November's goes in with an update (11). */
val HOLIDAYS: List<Holiday> = listOf(
    day("shab-e-barat", "Shab-e-Barat", "শবে বরাত", "2027-01-24"),
    day("language-day", "International Mother Language Day", "আন্তর্জাতিক মাতৃভাষা দিবস", "2027-02-21"),
    day("jumatul-bida", "Jumatul Bida", "জুমাতুল বিদা", "2027-03-05"),
    day("shab-e-qadr", "Shab-e-Qadr", "শবে কদর", "2027-03-07"),
    day("eid-ul-fitr", "Eid-ul-Fitr", "ঈদুল ফিতর", "2027-03-08", "2027-03-12", moves = true),
    day("independence-day", "Independence Day", "স্বাধীনতা দিবস", "2027-03-26"),
    day("chaitra-sankranti", "Chaitra Sankranti", "চৈত্র সংক্রান্তি", "2027-04-13", ticked = false),
    day("bangla-new-year", "Bangla New Year", "বাংলা নববর্ষ", "2027-04-14"),
    day("may-day", "May Day", "মে দিবস", "2027-05-01"),
    day("eid-ul-azha", "Eid-ul-Azha", "ঈদুল আজহা", "2027-05-15", "2027-05-20", moves = true),
    day("buddha-purnima", "Buddha Purnima", "বুদ্ধ পূর্ণিমা", "2027-05-20"),
    day("ashura", "Ashura", "আশুরা", "2027-06-16"),
    day("july-uprising-day", "July Uprising Day", "জুলাই গণঅভ্যুত্থান দিবস", "2027-08-05"),
    day("eid-e-miladunnabi", "Eid-e-Miladunnabi", "ঈদে মিলাদুন্নবী", "2027-08-15"),
    day("janmashtami", "Janmashtami", "জন্মাষ্টমী", "2027-08-25"),
    day("durga-puja", "Durga Puja", "দুর্গাপূজা", "2027-10-09", "2027-10-10"),
    day("solidarity-day", "National Revolution and Solidarity Day", "জাতীয় বিপ্লব ও সংহতি দিবস", "2027-11-07"),
    day("victory-day", "Victory Day", "বিজয় দিবস", "2027-12-16"),
    day("christmas", "Christmas", "বড়দিন", "2027-12-25"),
)

private fun day(name: String, en: String, bn: String, from: String, to: String = from, moves: Boolean = false, ticked: Boolean = true) =
    LocalDate.parse(from).let { Holiday("bd-${it.year}-$name", en, bn, it, LocalDate.parse(to), moves, ticked) }

/** The year whose list isn't in the app yet: this one, or from December the next. */
fun holidaysMissing(today: LocalDate): Int? = today.plusMonths(1).year.takeIf { y -> HOLIDAYS.none { it.from.year == y } }
