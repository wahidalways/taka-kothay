package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.PaydayAnswer
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.sms.cutAmount
import io.github.wahidalways.takakothay.sms.cutBalance
import io.github.wahidalways.takakothay.sms.withoutAmount
import io.github.wahidalways.takakothay.sms.withoutAmounts
import io.github.wahidalways.takakothay.sms.withoutBalance
import java.time.LocalDate
import java.time.YearMonth

// What may be shown, as plain functions: the screens go by them, and so does what leaves the phone (13 section 5).

enum class See { SHOW, DOTS, GONE }

/** What may be shown to someone who hasn't proved it's you. [away] is every account you hide, and without [reports] you took those out of My money. */
data class Shown(val hides: Set<Secret> = emptySet(), val gone: Set<Secret> = emptySet(), val away: Set<Long> = emptySet(), val reports: Boolean = true) {
    fun of(secret: Secret?): See = if (secret in hides && secret in gone) See.GONE else if (hides.hide(secret)) See.DOTS else See.SHOW
}

/** [unwarned] is no PIN with "Show anyway" not chosen: your balances are then hidden even with the switch off (R65). */
fun shownOf(hides: Set<Secret>, gone: Set<Secret>, away: Set<Long>, unwarned: Boolean) = Shown(if (unwarned) hides + Secret.BALANCE else hides, gone, away)

/** Your own spending still left: [answer], out of the plan's [has], with [spent] of it gone. */
data class Pocket(val answer: PaydayAnswer, val has: Long, val spent: Long)

/** Left to spend, or null when "Spent so far" takes its place: there's no plan, or it would tell a hidden salary (R42). */
fun EntriesData.pocket(today: LocalDate, hides: Set<Secret>): Pocket? {
    val month = months.of(today)
    val money = monthMoney(month, today)
    if (plan == null || Secret.SALARY in hides && money.tellsIncome(plan)) return null
    val answer = monthAnswer(today) ?: return null
    val parts = parts(month, today)
    // What went past a part comes out of your own spending
    return Pocket(answer, money.toUse(plan) - parts.sumOf { it.planned }, money.spent - parts.sumOf { minOf(it.used, it.planned) })
}

/** What you have (R69): the accounts you [held], and [cash]. [lasts] is null too when it would tell of a hidden account. */
data class MoneyNow(val held: List<Held>, val cash: Long, val total: Long, val lasts: Long?)

/** My money without the accounts in [away]: one you hide leaves no trace, not even in the total (R75). */
fun EntriesData.moneyNow(away: Set<Long>, today: LocalDate): MoneyNow {
    val (hidden, held) = (if (own) emptyList() else held()).partition { it.account.id in away }
    val cash = checks.cashMinor.coerceAtLeast(0)
    val total = held.sumOf { it.balance?.now?.minor ?: 0 } + cash + (saved ?: savedCash ?: 0)
    // Some of it others gave you to send on (R77)
    return MoneyNow(held, cash, total, if (hidden.isEmpty()) lasts(total - theirs.sumOf { it.money.minor }, today) else null)
}

/** The amount a list shows: what you spent with a minus, and only your share of what you split. */
val EntryLine.shownMinor: Long get() = if (countAs == CountAs.SPENT) -spentMinor else if (countAs == CountAs.IN) earnedMinor else amountMinor - splitMinor

/** An SMS without what's [gone], and with dots for what of the rest is in [hides]. [salary] is its amount when that's a salary. */
fun smsShown(body: String, salary: Long?, hides: Set<Secret>, gone: Set<Secret>): String {
    val dots = hides - gone
    var text = body
    if (Secret.BALANCE in gone) text = text.cutBalance()
    if (salary != null && Secret.SALARY in gone) text = text.cutAmount(salary)
    if (Secret.ALL in dots) text = text.withoutAmounts() else if (Secret.BALANCE in dots) text = text.withoutBalance()
    return if (salary != null && dots.hide(Secret.SALARY)) text.withoutAmount(salary) else text
}

/** The three places [month]'s day to day money went to most (R72). Once is only a buy. */
fun EntriesData.topPlaces(month: YearMonth, name: (EntryLine) -> String?): List<Rank> =
    dayToDay(month).filter { it.who != null && it.countAs == CountAs.SPENT && !it.waits && !it.saved }.ranked(name) { it.spentMinor }.filter { it.count > 1 }.take(3)
