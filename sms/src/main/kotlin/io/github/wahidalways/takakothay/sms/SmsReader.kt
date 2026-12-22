package io.github.wahidalways.takakothay.sms

import com.akuleshov7.ktoml.Toml
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.toAsciiDigits
import java.security.MessageDigest
import java.text.Normalizer
import java.util.regex.Matcher
import java.util.regex.Pattern

/** What one SMS turned out to be (07 section 3). */
sealed interface Reading {
    data class Entry(val sender: Sender, val rule: Int, val type: EntryType, val direction: Direction, val fields: Map<String, String>) : Reading {
        val amount: Money get() = money("amount")!!
        fun money(field: String): Money? = fields[field]?.let { Money.parse(it, sender.currency) }
    }

    /** A balance-only notice keeps its balance in [fields] for the account (R12). */
    data class Ignored(val sender: Sender, val why: String, val fields: Map<String, String> = emptyMap()) : Reading
    data class Unread(val sender: Sender) : Reading
    data class Fake(val brand: Sender) : Reading
    data object NotMoney : Reading
}

/**
 * Reads SMS with the rule files. [flags] are Java regex flags: the JVM tests pass UNICODE_CHARACTER_CLASS so
 * \d, \w, \b and (?i) work as on Android, and the app passes none, since Android works that way already (07 section 3).
 */
class SmsReader(files: List<RuleFile>, flags: Int = 0) {
    private class Rule<R>(val rule: R, match: String, flags: Int) {
        val pattern: Pattern = Pattern.compile(nfc(match), flags)
        val groups: List<String> = groupNames(match)
    }

    private class Known(val sender: Sender, val ignore: List<Rule<IgnoreRule>>, val entry: List<Rule<EntryRule>>)

    private val shared = files.filter { it.sender == null }.flatMap { f -> f.ignore.map { Rule(it, it.match, flags) } }
    private val known = files.mapNotNull { f -> f.sender?.let { s -> Known(s, f.ignore.map { Rule(it, it.match, flags) }, f.entry.map { Rule(it, it.match, flags) }) } }
    private val amount = Pattern.compile("""(?i)(?:\bTk|\bBDT|৳)\.?\s*\d""", flags)

    fun read(from: String, body: String): Reading {
        val text = clean(body)
        val address = from.trim()
        val k = known.firstOrNull { s -> s.sender.addresses.any { it.equals(address, ignoreCase = true) } }
            ?: return fake(address, text)
        for (r in shared + k.ignore) r.pattern.matcher(text).let { if (it.find()) return Reading.Ignored(k.sender, r.rule.why, fields(it, r.groups)) }
        k.entry.forEachIndexed { i, r ->
            val m = r.pattern.matcher(text)
            if (m.find()) {
                val entry = Reading.Entry(k.sender, i, r.rule.type, r.rule.direction, fields(m, r.groups))
                // Digits that aren't an amount ("1.234", 20 digits) go to Unread; an exception would stop the whole import
                return if (MONEY.all { runCatching { entry.money(it) }.isSuccess }) entry else Reading.Unread(k.sender)
            }
        }
        // Every SMS from a known sender lands somewhere (Q5)
        return if (amount.matcher(text).find()) Reading.Unread(k.sender) else Reading.Ignored(k.sender, NO_AMOUNT)
    }

    /** Entry rules of [sender] that match [body]; a sample matching two is a file error (07 section 3). */
    fun entryRulesMatching(sender: Sender, body: String): List<Int> =
        known.first { it.sender == sender }.entry.withIndex().filter { it.value.pattern.matcher(clean(body)).find() }.map { it.index }

    private fun fake(address: String, text: String): Reading {
        if (!PHONE.matcher(address).matches()) return Reading.NotMoney
        val brand = known.firstOrNull { k -> k.sender.fakeHints.any { text.contains(nfc(it), ignoreCase = true) } }
        return brand?.let { Reading.Fake(it.sender) } ?: Reading.NotMoney
    }

    private fun fields(m: Matcher, groups: List<String>): Map<String, String> =
        groups.mapNotNull { g -> m.group(g)?.let { g to it } }.toMap()

    companion object {
        const val NO_AMOUNT = "no amount"

        /**
         * Fields a rule may capture, R7's parts; any other group name is a typo (09 section 4.1). `who` is a person, shop
         * or number that a category can follow; `what` is the sender's own words when it names nobody ("SALARY FOR NOV 2026").
         * `card` is a debit card's number in an SMS that doesn't say which account it's for.
         */
        val FIELDS = setOf("amount", "who", "what", "fee", "balance", "trxid", "account", "card")

        private val MONEY = listOf("amount", "fee", "balance")

        /** An ordinary phone number, as opposed to a sender name or short code (my call: 10 to 15 digits). */
        val PHONE: Pattern = Pattern.compile("""\+?[0-9]{10,15}""")

        private val FIRST_AMOUNT = Regex("""(?i)(?:Tk|BDT|৳)\.?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")

        /** The first amount in an SMS no rule could read, to fill in "Make an entry" (flow F1). */
        fun firstAmount(body: String): Money? =
            FIRST_AMOUNT.find(clean(body))?.let { runCatching { Money.parse(it.groupValues[1]) }.getOrNull() }

        // Java 8 has no Matcher.namedGroups(), so names are read from the pattern itself
        fun groupNames(match: String): List<String> = Regex("""\(\?<([a-zA-Z][a-zA-Z0-9]*)>""").findAll(match).map { it.groupValues[1] }.toList()

        /** An SMS's identity (R11; 08 `sms_message.fingerprint`): its sender, the minute it was sent and its text, hashed. */
        fun fingerprint(from: String, sentAt: Long, body: String): String =
            MessageDigest.getInstance("SHA-256").digest("${from.trim()}\n${sentAt / 60_000}\n$body".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        private val LOCAL_NUMBER = Regex("""^(?:\+?88)?(01\d{9})$""")

        /**
         * What a receiver is filed under (08 `receiver.key`): a phone number in its 11-digit form, anything else in
         * capitals with single spaces. shortcut: a shop's branches stay apart ("SHWAPNO-MIRPUR 10"); a per-sender
         * clean-up when the samples show which part is the branch.
         */
        fun receiverKey(who: String): String {
            val w = who.trim().replace(Regex("""\s+"""), " ")
            return LOCAL_NUMBER.find(w.replace(Regex("""[\s-]"""), ""))?.groupValues?.get(1) ?: w.uppercase()
        }

        fun isNumber(key: String): Boolean = LOCAL_NUMBER.matches(key)

        // য় ড় ঢ় come as one code point or two; NFC makes both the two-point form, in rules and SMS alike
        private fun nfc(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC)

        /** Bangla digits read as 0–9 (07 section 3). */
        private fun clean(body: String): String = nfc(body).toAsciiDigits()

        fun parse(toml: String): RuleFile = Toml.decodeFromString(RuleFile.serializer(), toml)

        /** The rule files inside this module, by file name; senders/index.txt is written by the build. */
        fun bundled(): Map<String, RuleFile> = resource("senders/index.txt").lines().filter { it.isNotBlank() }.associateWith {
            try {
                parse(resource("senders/$it"))
            } catch (e: Exception) {
                throw IllegalStateException("$it: ${e.message}", e)
            }
        }

        private fun resource(path: String): String =
            (SmsReader::class.java.classLoader.getResourceAsStream(path) ?: error("missing resource $path")).reader(Charsets.UTF_8).use { it.readText() }
    }
}
