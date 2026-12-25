package io.github.wahidalways.takakothay.sms

import io.github.wahidalways.takakothay.core.toAsciiDigits

// An SMS shown with its balance (R65) or your salary (R42) as dots. By its words, not by a rule: one no rule can read has a balance too.

private const val DOTS = "••••"
private const val NUMBER = """[\p{Nd},]*\.?\p{Nd}+(?:,\p{Nd}+)*"""

// "C/B Tk1,000.00", "balance is TK 5", "Balance of your A/C:***1 as on 1/1 is BDT 5": the number right after, or else the next one with a currency.
// The dot of "Tk.500" is the currency's, that of "Tk.00" the number's
// "Bal: Cr 5" says whether you have it or owe it first
private val BALANCE = Regex("""((?<!$DOTS\s{1,3})(?:\bbal(?:ance)?\b|\bC/B|ব্যালেন্স|ব্যালান্স|স্থিতি)(?:[\s:]*(?:-|[CD]r\s*)?|.{0,80}?(?:\bTk|\bBDT|৳|টাকা)(?:\.(?!\p{Nd}{2}(?![\p{Nd},]))|[\s:])*))$NUMBER""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

// City Bank puts it the other way round: "Tk. 5 Balance A/C: 1"
private val BEFORE = Regex("""(\bTk[.\s]*)$NUMBER(?=\s+Balance\s+A/C\b)""", RegexOption.IGNORE_CASE)
private val AMOUNT = Regex("""(?<![\p{Nd}.,])$NUMBER""")

fun String.withoutBalance(): String = replace(BEFORE) { it.groupValues[1] + DOTS }.replace(BALANCE) { it.groupValues[1] + DOTS }

/** Every number in it that's [minor] poisha, with or without commas and .00. */
fun String.withoutAmount(minor: Long): String = replace(AMOUNT) { m ->
    val said = m.value.replace(",", "").toAsciiDigits().toBigDecimalOrNull()
    if (said != null && said.compareTo(minor.toBigDecimal().movePointLeft(2)) == 0) DOTS else m.value
}
