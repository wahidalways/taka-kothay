package io.github.wahidalways.takakothay.sms

import io.github.wahidalways.takakothay.core.toAsciiDigits
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.fail
import java.util.regex.Pattern

/** Every [[sample]] in every rule file is a test, plus the file checks of 09 section 4.1 (R6). */
class SampleTest {
    private val files = SmsReader.bundled()
    private val sharedSender = Sender("Shared samples", "", listOf("SHARED-SAMPLES"))

    // The JVM's regex works like Android's only with this flag (07 section 3)
    private val reader = SmsReader(files.values + RuleFile(sender = sharedSender), Pattern.UNICODE_CHARACTER_CLASS)
    private val senderFiles = files.filterValues { it.sender != null }

    private fun fromOf(file: RuleFile, s: Sample) = s.from ?: (file.sender ?: sharedSender).addresses.first()
    private fun RuleFile.read(s: Sample) = reader.read(fromOf(this, s), s.text)
    private fun label(name: String, i: Int, s: Sample) = "$name #${i + 1} ${s.text.trim().lineSequence().first().take(50)}"

    @TestFactory
    fun samples(): List<DynamicTest> = files.flatMap { (name, file) ->
        file.sample.mapIndexed { i, s ->
            dynamicTest(label(name, i, s)) {
                val r = file.read(s)
                assertEquals(s.expect.asMap(), describe(r))
                if (r is Reading.Fake) assertEquals(file.sender, r.brand)
                if (r is Reading.Entry) listOf("amount", "fee", "balance").forEach { r.money(it) } // each reads as exact money
            }
        }
    }

    /** R65: no sample's balance can still be read in it, and nothing else goes. R42: nor a salary's amount. */
    @TestFactory
    fun `a hidden balance is gone from its SMS`(): List<DynamicTest> = files.flatMap { (name, file) ->
        file.sample.mapIndexedNotNull { i, s ->
            val r = file.read(s) as? Reading.Entry ?: return@mapIndexedNotNull null
            val balance = r.fields["balance"] ?: return@mapIndexedNotNull null
            dynamicTest(label(name, i, s)) {
                val hidden = s.text.withoutBalance()
                assertEquals(1, hidden.split("••••").size - 1, hidden)
                assertEquals(s.text.toAsciiDigits(), hidden.replace("••••", balance).toAsciiDigits())
                val amount = r.fields.getValue("amount")
                val minor = amount.replace(",", "").toBigDecimal().movePointRight(2).toLong()
                assertTrue(Regex("(?<![\\d.,])" + Regex.escape(amount) + "(?!\\d)") !in hidden.withoutAmount(minor).toAsciiDigits(), hidden)
            }
        }
    }

    /** Hidden for good, only the balance goes: a whole DBBL message is one sentence, and all of it went once (owner, 27 Dec). */
    @Test
    fun `a balance is cut from its SMS and the rest stays`() {
        for ((said, left) in listOf(
            "Debit by Tk1,344.00 on 26-12-2026 02:39:57 PM C/B Tk731.00. NexusPay https://bit.ly/nexuspay" to "Debit by Tk1,344.00 on 26-12-2026 02:39:57 PM. NexusPay https://bit.ly/nexuspay",
            "Fee Tk 0.00. Balance Tk 96.00. TrxID QN at 20/11/2026 03:40" to "Fee Tk 0.00. TrxID QN at 20/11/2026 03:40",
            "to A/C: 0**3752. Available balance is Tk.634,843.56. Queries: call 16221." to "to A/C: 0**3752. Queries: call 16221.",
            "Booking of TD.Your acc balance is BDT 6104522.60.Thank you" to "Booking of TD.Thank you",
            "TxnID: 787K\nBalance: Tk 3190.39\n24/10/2023 19:21" to "TxnID: 787K\n24/10/2023 19:21",
            "Tk. 5,000.00 Withdrawal Tk. 21,000.00 Balance A/C: 99000**0042" to "Tk. 5,000.00 Withdrawal A/C: 99000**0042",
            "from Demo Branch and Current Balance is: BDT -200258.75" to "from Demo Branch",
            "No balance here  as it came ." to "No balance here  as it came .",
        )) assertEquals(left, said.cutBalance())
        assertEquals("You have received from 0180. Fee Tk 0.00.", "You have received Tk.45,000.00 from 0180. Fee Tk 0.00.".cutAmount(45_000_00))
        assertEquals("Tk.•••• from 0180", "Tk.45,000.00 from 0180".withoutAmount(45_000_00))
    }

    /** R70: every amount goes, and the date, the account and the TrxID stay (owner, 27 Dec: they were dots too). */
    @Test
    fun `with everything hidden only the amounts are dots`() {
        for ((said, left) in listOf(
            "your A/C ***3752 credited(EFT CR -By DEMO|505|C) by Tk6,200.00 on 08-12-2026 06:23:11 PM C/B Tk.00. NexusPay https://bit.ly" to "your A/C ***3752 credited(EFT CR -By DEMO|505|C) by Tk•••• on 08-12-2026 06:23:11 PM C/B Tk••••. NexusPay https://bit.ly",
            "Payment of Tk 420.00 to ROBI-RM9564 is successful. Balance Tk 0. TrxID JEU2CLRMW6 at 21/10/2026 03:06" to "Payment of Tk •••• to ROBI-RM9564 is successful. Balance Tk ••••. TrxID JEU2CLRMW6 at 21/10/2026 03:06",
            "sent 1,344 on 06.01.26, call 16221" to "sent •••• on 06.01.26, call 16221",
            "৫০০ টাকা on 7 Jan" to "•••• টাকা on 7 Jan",
        )) assertEquals(left, said.withoutAmounts())
    }

    @TestFactory
    fun `no sample's amount shows with everything hidden`(): List<DynamicTest> = files.flatMap { (name, file) ->
        file.sample.mapIndexedNotNull { i, s ->
            val r = file.read(s) as? Reading.Entry ?: return@mapIndexedNotNull null
            dynamicTest(label(name, i, s)) {
                val hidden = s.text.withoutAmounts().toAsciiDigits()
                for (field in listOf("amount", "fee", "balance")) r.fields[field]?.let { assertTrue(!Regex("(?<![\\d.,/:-])" + Regex.escape(it) + "(?![\\d/:-])").containsMatchIn(hidden), "$field $it: $hidden") }
                for (date in Regex("\\b\\d{1,2}[-/]\\w{2,3}[-/]\\d{2,4}\\b|\\b\\d{1,2}:\\d{2}\\b").findAll(s.text.toAsciiDigits())) assertTrue(date.value in hidden, "${date.value}: $hidden")
            }
        }
    }

    /** Nor does any sample lose more than its balance, or keep it. */
    @TestFactory
    fun `no sample's balance is left once it's cut`(): List<DynamicTest> = files.flatMap { (name, file) ->
        file.sample.mapIndexedNotNull { i, s ->
            val balance = (file.read(s) as? Reading.Entry)?.fields?.get("balance") ?: return@mapIndexedNotNull null
            dynamicTest(label(name, i, s)) {
                val cut = s.text.cutBalance()
                val dotted = s.text.withoutBalance()
                assertTrue(cut.length < s.text.length && cut.length > s.text.length - balance.length - 75, cut)
                fun figures(t: String) = Regex("[\\d,.]*\\d").findAll(t.toAsciiDigits()).map { it.value }.toList()
                val lost = figures(dotted) - figures(cut).toSet()
                assertTrue(lost.isEmpty() || "of your" in s.text, "$lost went from $cut")
                assertTrue(!Regex("(?i)\\b(balance|bal|C/B)\\b").containsMatchIn(cut), cut)
            }
        }
    }

    /** R9 Check: when a sender changes a word, the SMS lands in Unread instead of vanishing or misreading. */
    @TestFactory
    fun `changed wording lands in Unread`(): List<DynamicTest> = senderFiles.flatMap { (name, file) ->
        file.entry.indices.mapNotNull { ri ->
            val s = file.sample.firstOrNull { !it.madeUp && (file.read(it) as? Reading.Entry)?.rule == ri } ?: return@mapNotNull null
            dynamicTest("$name entry rule ${ri + 1} (${file.entry[ri].type.tomlName}) with a word changed") {
                val changed = changeAWord(file.entry[ri].match, s.text) ?: fail("rule ${ri + 1} has no fixed word of 3 or more letters to change")
                assertEquals(mapOf("result" to "unread"), describe(reader.read(fromOf(file, s), changed)), changed)
            }
        }
    }

    /** The sample with the first fixed word of the rule (outside every captured field) changed. */
    private fun changeAWord(match: String, text: String): String? {
        val ascii = text.toAsciiDigits()
        val m = Pattern.compile(match, Pattern.UNICODE_CHARACTER_CLASS).matcher(ascii)
        if (!m.find()) return null
        val captured = SmsReader.groupNames(match).filter { m.start(it) >= 0 }.map { m.start(it) until m.end(it) }
        val word = Regex("""\p{L}{3,}""").findAll(ascii, m.start()).map { it.range }
            .firstOrNull { w -> w.last < m.end() && captured.none { w.first in it } } ?: return null
        return ascii.substring(0, word.first) + "Xq" + ascii.substring(word.first + 1)
    }

    private fun describe(r: Reading): Map<String, String> = when (r) {
        is Reading.Entry -> mapOf("result" to "entry", "type" to r.type.tomlName) + r.fields
        is Reading.Ignored -> mapOf("result" to "ignored", "why" to r.why) + r.fields
        is Reading.Unread -> mapOf("result" to "unread")
        is Reading.Fake -> mapOf("result" to "fake")
        Reading.NotMoney -> mapOf("result" to "not_money")
    }

    @Test
    fun `every entry rule has a real sample`() = assertNone(senderFiles.flatMap { (name, file) ->
        val used = file.sample.filterNot { it.madeUp }.mapNotNull { (file.read(it) as? Reading.Entry)?.rule }.toSet()
        file.entry.indices.filterNot { it in used }.map { "$name: entry rule ${it + 1} (${file.entry[it].type.tomlName}) has no real sample" }
    })

    @Test
    fun `no sample matches two entry rules`() = assertNone(senderFiles.flatMap { (name, file) ->
        file.sample.mapIndexedNotNull { i, s ->
            reader.entryRulesMatching(file.sender!!, s.text).takeIf { it.size > 1 }?.let { "${label(name, i, s)} matches entry rules ${it.map { r -> r + 1 }}" }
        }
    })

    @Test
    fun `phone numbers are masked`() {
        // 10 section 2.3: 01, the operator digit, 00000, then 3 digits
        val phone = Regex("""(?<![0-9])(?:\+?88)?01[0-9]{9}(?![0-9])""")
        val masked = Regex("""(?:\+?88)?01[0-9]0{5}[0-9]{3}""")
        assertNone(files.flatMap { (name, file) ->
            file.sample.flatMapIndexed { i, s ->
                phone.findAll("${s.text} ${s.from.orEmpty()}".toAsciiDigits()).map { it.value }.filterNot { masked.matches(it) }
                    .map { "${label(name, i, s)}: $it is not masked" }.toList()
            }
        })
    }

    @Test
    fun `rules work on Android and on R59`() = assertNone(files.flatMap { (name, file) ->
        val addresses = file.sender?.addresses.orEmpty().filter { SmsReader.PHONE.matcher(it).matches() }
            .map { "$name: address $it is an ordinary phone number, which turns off the fake check (R59)" }
        val patterns = file.ignore.map { it.match } + file.entry.map { it.match }
        val braces = patterns.filter { hasLoneBrace(it) }.map { "$name: an unescaped } in '$it' breaks on Android" }
        val groups = patterns.flatMap { SmsReader.groupNames(it) }.filterNot { it in SmsReader.FIELDS }
            .map { "$name: unknown field '$it'; fields are ${SmsReader.FIELDS}" }
        val amounts = file.entry.filterNot { "amount" in SmsReader.groupNames(it.match) }.map { "$name: an entry rule has no (?<amount>…)" }
        addresses + braces + groups + amounts
    })

    @Test
    fun `the checks catch what they should`() {
        assertTrue(hasLoneBrace("""Tk \d+ }"""))
        assertTrue(!hasLoneBrace("""\d{2,3}\}"""))
        assertEquals(listOf("amount", "who"), SmsReader.groupNames("""(?<amount>\d+) to (?<who>.+)"""))
        assertTrue(SmsReader.PHONE.matcher("+8801700000482").matches() && !SmsReader.PHONE.matcher("16216").matches())
    }

    private fun assertNone(problems: List<String>) = assertTrue(problems.isEmpty(), problems.joinToString("\n"))

    /** Android's regex refuses a } that closes no {; the JVM's accepts it (07 section 3). */
    private fun hasLoneBrace(p: String): Boolean {
        var open = false
        var i = 0
        while (i < p.length) {
            when (p[i]) {
                '\\' -> i++
                '{' -> open = true
                '}' -> if (open) open = false else return true
            }
            i++
        }
        return false
    }
}
