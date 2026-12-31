package io.github.wahidalways.takakothay.sms

import io.github.wahidalways.takakothay.core.toAsciiDigits

// An SMS shown with its balance (R65) or your salary (R42) as dots. By its words, not by a rule: one no rule can read has a balance too.

private const val DOTS = "••••"
// ++, *+ and (?>…) never go back over what they took. Without them a very long SMS crashes the search or holds it for seconds
private const val NUMBER = """(?>[\p{Nd},]*\.?\p{Nd}+(?:,\p{Nd}+)*+)"""

// "C/B Tk1,000.00", "balance is TK 5", "Balance of your A/C:***1 as on 1/1 is BDT 5": the number right after, or else the next one with a currency.
// The dot of "Tk.500" is the currency's, that of "Tk.00" the number's
// "Bal: Cr 5" says whether you have it or owe it first
private val BALANCE = Regex("""((?<!$DOTS\s{1,3})(?:\bbal(?:ance)?\b|\bC/B|ব্যালেন্স|ব্যালান্স|স্থিতি)(?:[\s:]*(?:-|[CD]r\s*)?|.{0,80}?(?:\bTk|\bBDT|৳|টাকা)(?:\.(?!\p{Nd}{2}(?![\p{Nd},]))|[\s:-])*+))$NUMBER""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

// City Bank puts it the other way round: "Tk. 5 Balance A/C: 1"
private val BEFORE = Regex("""(\bTk[.\s]*)$NUMBER(?=\s+Balance\s+A/C\b)""", RegexOption.IGNORE_CASE)
// The dot of "Tk.500" isn't the number's
private const val WHOLE = """(?<![\p{Nd},])(?<!\p{Nd}\.)\p{Nd}++(?:,\p{Nd}++)*+(?:\.\p{Nd}++)?+"""
private val AMOUNT = Regex(WHOLE)

// Money by its currency, or by how it's written: 1,344 and 12.50. A date, a time, an account or a TrxID is none of it
private const val CURRENCY = """(?:Tk|BDT|Taka|USD|EUR|GBP|INR|AED|SAR|SGD|MYR|টাকা|৳|[$])"""
private val MONEY = Regex("""((?<!\p{L})$CURRENCY[.\s:-]*)$WHOLE|(?<![-/:])$WHOLE(?=\s?$CURRENCY(?!\p{L}|[.\s:]*\p{Nd}))|(?<![\p{Nd},.])(?:\p{Nd}{1,3}(?:,\p{Nd}{2,3})++(?:\.\p{Nd}+)?|\p{Nd}+\.\p{Nd}{2})(?!,?\.?\p{Nd})""", RegexOption.IGNORE_CASE)

// The same with the words that go with them: "and Current Balance is: BDT 5.", "Tk 5 "
private val CUT_BALANCE = Regex("""(?:\band\s+)?(?:\b(?:your|available|avl|current|closing|new|acc|A/C)\.?\s+){0,9}+${BALANCE.pattern}(\s*[.,;।])?""", BALANCE.options)
private val CUT_BEFORE = Regex("""\bTk[.\s]*$NUMBER\s+Balance\s+(?=A/C\b)""", RegexOption.IGNORE_CASE)
private val CUT_AMOUNT = Regex("""(?:(?:\bTk|\bBDT|৳)[.\s]*)?($WHOLE)\s?""", RegexOption.IGNORE_CASE)

fun String.withoutBalance(): String = replace(BEFORE) { it.groupValues[1] + DOTS }.replace(BALANCE) { it.groupValues[1] + DOTS }

/** With no amount left in it (R70), and everything else as it came. */
fun String.withoutAmounts(): String = withoutBalance().replace(MONEY) { it.groupValues[1] + DOTS }

/** Every number in it that's [minor] poisha, with or without commas and .00. */
fun String.withoutAmount(minor: Long): String = replace(AMOUNT) { if (it.value.says(minor)) DOTS else it.value }

private fun String.says(minor: Long) = replace(",", "").toAsciiDigits().toBigDecimalOrNull()?.compareTo(minor.toBigDecimal().movePointLeft(2)) == 0

/** [withoutBalance] with no dots left to tell of it (R65): the rest of the SMS stays as it came. */
fun String.cutBalance(): String = replace(CUT_BEFORE, "").let { sms ->
    // Its full stop goes too, unless it ends what's before it
    sms.replace(CUT_BALANCE) { m -> if (sms.take(m.range.first).trimEnd().lastOrNull().let { it == null || it in ".,;।!" } || sms.getOrNull(m.range.first - 1) == '\n') "" else m.groupValues.last().trim() }
}.tidy(this)

/** [withoutAmount] with no dots (R42). */
fun String.cutAmount(minor: Long): String = replace(CUT_AMOUNT) { if (it.groupValues[1].says(minor)) "" else it.value }.tidy(this)

private fun String.tidy(was: String) = if (this == was) this else replace(Regex("(?<! ) ++(?=[.,;।](?!\\p{Nd}))"), "").replace(Regex(" {2,}"), " ").lines().filter { it.isNotBlank() }.joinToString("\n").trim()
