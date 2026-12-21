package io.github.wahidalways.takakothay.core

/** The app's two languages (R47). */
enum class Lang { EN, BN }

private const val BN_ZERO = '০' // Bangla digits run ০ to ৯ in order, like 0 to 9

fun String.toBanglaDigits(): String = String(CharArray(length) { val c = this[it]; if (c in '0'..'9') BN_ZERO + (c - '0') else c })

/** SMS and typed amounts may use Bangla digits; rules and maths read 0 to 9. */
fun String.toAsciiDigits(): String = String(CharArray(length) { val c = this[it]; if (c in '০'..'৯') '0' + (c - BN_ZERO) else c })

/** Bangladeshi grouping: the last three digits, then twos, as in 1,00,000 (R47). */
fun groupLakh(digits: String): String {
    if (digits.length <= 3) return digits
    val head = digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    return "$head,${digits.takeLast(3)}"
}

/** A count or plain number: 1,00,000 in English, ১,০০,০০০ in Bangla. */
fun Long.lakh(lang: Lang): String {
    val text = (if (this < 0) "−" else "") + groupLakh(toString().removePrefix("-"))
    return if (lang == Lang.BN) text.toBanglaDigits() else text
}
