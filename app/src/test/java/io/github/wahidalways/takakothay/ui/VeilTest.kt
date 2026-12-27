package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class VeilTest {
    @Test fun `with all money hidden no amount shows, and nothing else changes`() {
        for (lang in Lang.entries) for (m in listOf(Money(-64_050), Money(1_00_000_00), Money(5), Money(1_234_56, "USD"))) for (exact in listOf(true, false)) {
            val shown = "Fee ${m.text(lang, exact)}, 2 entries".withoutMoney()
            assertEquals(shown, 1, Regex("""\p{Nd}+""").findAll(shown).count()) // only the 2
            assertEquals("Fee ", shown.substringBefore("••••").dropLast(if (m.currency != Money.BDT) 4 else if (lang == Lang.BN) 1 else 3))
            assertEquals(", 2 entries", shown.substringAfter("••••"))
        }
        assertEquals("1 – 31 Dec, 12:05 am, 01700000000", "1 – 31 Dec, 12:05 am, 01700000000".withoutMoney())
    }

    @Test fun `what you hide leaves no dots in an SMS, and the rest of it stays`() {
        assertEquals("Payment of Tk 640.00 to SHWAPNO is successful. TrxID TEST000001 at 19/12/2026 15:20", "Payment of Tk 640.00 to SHWAPNO is successful. Balance Tk ••••. TrxID TEST000001 at 19/12/2026 15:20".withoutDots())
        assertEquals("on 1 Dec.\nThank you", "Tk •••• credited, on 1 Dec. Balance Tk ••••\nThank you".withoutDots())
        assertEquals("", "Tk •••• came in".withoutDots())
    }

    /** Material's own would show an amount while everything's hidden. */
    @Test fun `every screen writes with our Text`() {
        val theirs = File("src/main/java").walk().filter { it.extension == "kt" && Regex("""import androidx\.compose\.material3\.(Text|\*)\s""").containsMatchIn(it.readText()) }.map { it.name }.toList()
        assertEquals(emptyList<String>(), theirs)
    }

    /** A tap on an entry would tell whoever holds the phone (R75). */
    @Test fun `only Lock and hiding shows the accounts you hide`() {
        val ways = File("src/main/java").walk().filter { it.extension == "kt" && Regex("""\b(away|LocalAway\.current)\.(reveal|show)\b""").containsMatchIn(it.readText()) }.map { it.name }.toList()
        assertEquals(listOf("LockScreen.kt"), ways)
    }

    /** The month's plan opens with your salary on it when it's a first guess. Reports asked for the PIN already. */
    @Test fun `every way to the month's plan asks first`() {
        val ways = File("src/main/java").walk().filter { it.extension == "kt" && "nav.open(SplitPlace())" in it.readText() }.map { it.name }.sorted().toList()
        assertEquals(listOf("PlanScreen.kt"), ways - "Reports.kt")
    }
}
