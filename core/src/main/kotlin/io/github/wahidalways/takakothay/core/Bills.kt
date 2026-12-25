package io.github.wahidalways.takakothay.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** What a due date came to. OPEN is one you said isn't paid after all, so no payment is matched to it by itself again. */
enum class BillStatus { PAID, SKIPPED, OPEN }

data class BillAnswer(val status: BillStatus, val amount: Money, val entryId: Long? = null)

/**
 * A bill (R31), or with a [total] an installment or DPS that ends after so many payments (R52): 7 of 12 paid is
 * [paidBefore] and the paid [answers]. [amount] is what's usual while it [isAbout].
 */
data class Bill(
    val id: Long, val name: String, val amount: Money, val isAbout: Boolean, val firstDue: LocalDate, val everyMonths: Int = 1,
    val total: Int? = null, val paidBefore: Int = 0, val receiverId: Long? = null, val answers: Map<LocalDate, BillAnswer> = emptyMap(),
    /** A DPS or another deposit: it fills what you plan to save, and isn't Spent. */
    val saving: Boolean = false,
    /** The part of the plan it comes out of, [POCKET] for none of them, or empty until you say. */
    val categoryId: Long? = null,
    val remind: Boolean = true,
    /** What its payments are for, like rent, or empty for Bills. */
    val kindId: Long? = null,
) {
    val paid: Int get() = paidBefore + answers.values.count { it.status == BillStatus.PAID }

    /** In order. A skipped payment of an installment comes after the others. The 31st is a shorter month's last day. */
    private fun dues(): Sequence<LocalDate> {
        val all = generateSequence(0L) { it + 1 }.map { firstDue.plusMonths(it * everyMonths) }
        if (total == null) return all
        val before = answers.count { (on, a) -> on < firstDue && a.status == BillStatus.PAID }
        val skipped = answers.count { (on, a) -> on >= firstDue && a.status == BillStatus.SKIPPED }
        return all.take((total - paidBefore - before + skipped).coerceAtLeast(0))
    }

    private fun isOpen(on: LocalDate) = answers[on].let { it == null || it.status == BillStatus.OPEN }

    /** Every due date up to [to] that's neither paid nor skipped, late ones too. */
    fun open(to: LocalDate): List<LocalDate> = dues().takeWhile { it <= to }.filter(::isOpen).toList()

    /** The first due date that isn't answered, or null once the last payment is made. */
    val next: LocalDate? get() = dues().firstOrNull(::isOpen)

    /**
     * The due date a payment on [day] is for: the last one up to 10 days after it, if nobody answered that one yet. So a
     * payment is for one due date only, and one you never answered doesn't shift the rest (my call).
     */
    fun dueFor(day: LocalDate): LocalDate? = dues().takeWhile { it <= day.plusDays(10) }.lastOrNull()?.takeIf { it !in answers }

    companion object {
        /** Paid from your own spending, so no part of the plan keeps it. */
        const val POCKET = 0L
    }

    /** Within 20% (R33), or any amount for one that changes each time. */
    fun fits(minor: Long): Boolean = isAbout || near(minor, amount.minor)
}

private fun near(a: Long, b: Long) = abs(a - b) * 5 <= b

/** One due date of a bill. */
data class Due(val bill: Bill, val on: LocalDate)

/** The due dates that aren't answered, up to [to], the oldest first. */
fun List<Bill>.dues(to: LocalDate): List<Due> = flatMap { b -> b.open(to).map { Due(b, it) } }.sortedBy { it.on }

/**
 * The bills to remind you of on [today]: due in [REMIND_BEFORE] days (R34), and what a day without a reminder since
 * [last], the last one that sent them, would have named. The first time that's everything due from today on.
 */
fun List<Bill>.reminders(today: LocalDate, last: LocalDate?): List<Due> {
    val to = today.plusDays(REMIND_BEFORE)
    val from = maxOf(today, minOf(last?.plusDays(REMIND_BEFORE + 1) ?: today, to))
    return filter { it.remind }.dues(to).filter { it.on >= from }
}

private const val REMIND_BEFORE = 2L

/** Money that left you, as far as a bill can tell: who got it, by [receiverId] or by the name [who]. */
data class Paying(val id: Long, val receiverId: Long?, val who: String, val day: LocalDate, val minor: Long, val kind: EntryKind = EntryKind.PAYMENT)

/**
 * Which payment paid which due date (R33). A bill knows its receiver, or until it does goes by its name. Payments a bill
 * already has aren't looked at again.
 */
fun List<Bill>.matched(payments: List<Paying>): List<Pair<Due, Paying>> {
    val bills = associateBy { it.id }.toMutableMap()
    val used = flatMap { b -> b.answers.values.mapNotNull { it.entryId } }.toSet()
    return payments.filter { it.id !in used }.sortedBy { it.day }.mapNotNull { p ->
        val bill = bills.values.filter { b -> (if (b.receiverId != null) b.receiverId == p.receiverId else sameName(b.name, p.who)) && b.fits(p.minor) && b.dueFor(p.day) != null }
            .minByOrNull { abs(it.amount.minor - p.minor) } ?: return@mapNotNull null
        val on = bill.dueFor(p.day) ?: return@mapNotNull null
        bills[bill.id] = bill.copy(receiverId = bill.receiverId ?: p.receiverId, answers = bill.answers + (on to BillAnswer(BillStatus.PAID, Money(p.minor), p.id)))
        Due(bill, on) to p
    }
}

/** Whole words, so "Rent" isn't in "Current": "DESCO" is "Desco prepaid" and the other way round. */
fun sameName(a: String, b: String): Boolean {
    fun words(s: String) = WORD.findAll(s.lowercase()).map { it.value }.toSet()
    val (x, y) = words(a) to words(b)
    return x.isNotEmpty() && y.isNotEmpty() && (x.containsAll(y) || y.containsAll(x))
}

/** Whether the [name] of a bill or a category says it's a deposit. */
fun soundsLikeSaving(name: String): Boolean = SAVING.containsMatchIn(name.lowercase())

/** Money put away that can't be taken out when you like: it can't pay for anything today. */
fun locksAway(name: String): Boolean = LOCKED.containsMatchIn(name.lowercase())

private val LOCKED = Regex("""(?<![a-z])(dps|fdr)(?![a-z])|ডিপিএস|এফডিআর""")

private val SAVING = Regex("""(?<![a-z])(dps|fdr|savings?)(?![a-z])|ডিপিএস|এফডিআর|সঞ্চয়|সঞ্চয়""")

private val WORD = Regex("""[\p{L}\p{M}\p{N}]+""")

/** "Looks like a monthly bill" (R32). */
data class LikelyBill(val receiverId: Long, val name: String, val amount: Money, val isAbout: Boolean, val next: LocalDate)

/**
 * Who got paid once a month, at least twice running, about the same each time, and lately (R32). A shop you go to more
 * often isn't one, nor is a recharge. A bill payment may change more, as electricity does.
 */
fun List<Paying>.likelyBills(today: LocalDate): List<LikelyBill> = filter { it.receiverId != null && it.kind != EntryKind.MOBILE_RECHARGE }.groupBy { it.receiverId }.values.mapNotNull { all ->
    val on = all.sortedBy { it.day }
    val newest = on.last()
    val last = on.filter { ChronoUnit.DAYS.between(it.day, newest.day) < 80 }
    val monthly = last.size >= 2 && last.zipWithNext().all { (a, b) -> ChronoUnit.DAYS.between(a.day, b.day) in 20..40 }
    if (!monthly || ChronoUnit.DAYS.between(newest.day, today) > 45) return@mapNotNull null
    if (newest.kind != EntryKind.BILL_PAY && !last.all { near(it.minor, newest.minor) }) return@mapNotNull null
    val next = (1L..3L).map { newest.day.plusMonths(it) }.first { it >= today }
    LikelyBill(newest.receiverId ?: 0, newest.who, Money(newest.minor), last.any { it.minor != newest.minor }, next)
}.sortedByDescending { it.amount.minor }
