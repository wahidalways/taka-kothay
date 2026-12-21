package io.github.wahidalways.takakothay.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency

/**
 * An amount in minor units (poisha for taka) with its ISO 4217 currency, never floating point (07 section 2).
 * Tk 640.00 is Money(64000, "BDT"). Every amount keeps its currency from M1 on (R63).
 */
data class Money(val minor: Long, val currency: String = BDT) {
    init {
        Currency.getInstance(currency) // refuses an unknown code
    }

    /** Digits after the point: 2 for taka and for every currency in R63's list. */
    val fractionDigits: Int get() = Currency.getInstance(currency).defaultFractionDigits

    /**
     * Tk 1,00,000 in English, ৳১,০০,০০০ in Bangla, with the minus in front: −Tk 640 (R47, the mockups).
     * Whole taka, rounded half up, unless [exact], which shows every poisha as an SMS does: Tk 640.00.
     */
    fun text(lang: Lang, exact: Boolean = false): String {
        val value = BigDecimal.valueOf(minor, fractionDigits).let { if (exact) it else it.setScale(0, RoundingMode.HALF_UP) }
        val plain = value.abs().toPlainString()
        val fraction = plain.substringAfter('.', "")
        val number = groupLakh(plain.substringBefore('.')) + if (fraction.isEmpty()) "" else ".$fraction"
        val text = (if (value.signum() < 0) "−" else "") + when {
            currency != BDT -> "$currency $number" // shortcut: code before the number; M3 (R63) gives each currency its own words
            lang == Lang.BN -> "৳$number"
            else -> "Tk $number"
        }
        return if (lang == Lang.BN) text.toBanglaDigits() else text
    }

    companion object {
        const val BDT = "BDT"

        /** "1,018.50" or "৮,০০০" from an SMS, exactly. More decimals than the currency has is an error, never rounded. */
        fun parse(amount: String, currency: String = BDT): Money {
            val decimal = BigDecimal(amount.toAsciiDigits().replace(",", "").trim())
            return Money(decimal.movePointRight(Currency.getInstance(currency).defaultFractionDigits).longValueExact(), currency)
        }
    }
}
