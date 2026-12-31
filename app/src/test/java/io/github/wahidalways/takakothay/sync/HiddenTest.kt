package io.github.wahidalways.takakothay.sync

import io.github.wahidalways.takakothay.Sample
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.EventRow
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.ui.Shown
import io.github.wahidalways.takakothay.ui.shownOf
import io.github.wahidalways.takakothay.ui.smsShown
import io.github.wahidalways.takakothay.ui.withoutMoney
import java.time.YearMonth
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Nothing the phone hides may be anywhere in what leaves it (R42, R65, R70, R75; 13 section 5). */
@RunWith(RobolectricTestRunner::class)
class HiddenTest {
    private lateinit var sample: Sample

    @Before fun open() { sample = runBlocking { Sample().fill() } }
    @After fun close() = sample.close()

    private val salaryDots = Shown(setOf(Secret.SALARY))
    private val salaryGone = Shown(setOf(Secret.SALARY), setOf(Secret.SALARY))
    private val balanceDots = Shown(setOf(Secret.BALANCE))
    private val balanceGone = Shown(setOf(Secret.BALANCE), setOf(Secret.BALANCE))
    private val eye = Shown(setOf(Secret.ALL))

    private fun records(shown: Shown, language: String = "en") = runBlocking { sample.records(shown, language) }
    private fun List<Record>.bytes() = joinToString("\n") { it.json }

    /** Every form an amount could take: poisha, taka, with commas, with poisha after a dot, and in Bangla. */
    private fun ways(minor: Long): List<String> {
        val taka = (minor / 100).lakh(Lang.EN)
        val poisha = "%02d".format(java.util.Locale.ROOT, minor % 100)
        return (listOf("$minor", "$taka.$poisha", "${minor / 100}.$poisha") + if (minor % 100 == 0L) listOf(taka, "${minor / 100}") else emptyList()).flatMap { listOf(it, it.toBanglaDigits()) }
    }

    private fun nowhere(records: List<Record>, vararg minor: Long) = records.bytes().let { all -> minor.flatMap(::ways).forEach { assertFalse(it, has(all, it)) } }

    private val balances = longArrayOf(50_524_35, 47_524_35, 93_202_35, 90_852_35, 85_852_35, 84_452_35, 5_483_55, 4_633_55, 3_583_55, 2_933_55, 5_278_55, 3_241_55, 1_153_10, 1_940_00, 90_787_00)

    @Test fun `with nothing hidden these tests would find the amounts`() {
        val all = records(Shown()).bytes()
        (balances.toList() + listOf(45_678_00L, 33_156_00L, 2_345_00L, 44_321_00L)).forEach { assertTrue("$it", has(all, "$it")) }
        assertTrue("in an SMS too", has(all, "93,202.35") && has(all, "45,678"))
    }

    @Test fun `R42 a hidden salary is nowhere, nor what would give it away`() = listOf(salaryDots, salaryGone).forEach { shown ->
        // Both salaries, money that may be one, and what's left of them, with the savings and without
        listOf("en", "bn").forEach { nowhere(records(shown, it), 45_678_00, 44_321_00, 2_345_00, 33_156_00, 41_321_00, 40_678_00, 28_156_00) }
    }

    @Test fun `R42 on Hide the report is gone, on Dots it has marks`() {
        val dots = records(salaryDots)
        val gone = records(salaryGone)
        assertFalse(gone.one("month", "2026-12").has("report"))
        assertEquals(listOf("dots", "dots", "dots", "500000"), dots.one("month", "2026-12").getJSONObject("report").let { r -> listOf("income", "expected", "left", "saved").map(r::getString) })
        listOf(dots, gone).forEach { assertEquals("what you spent stays", "1252200", it.one("month", "2026-12").getString("spent")) }
        fun pay(all: List<Record>) = all.entries().filter { it.getString("title") == "Demo Ltd" }
        assertEquals(listOf("dots", "dots"), pay(dots).map { it.getString("amount") })
        assertTrue("the entry stays, with no amount", pay(gone).size == 2 && pay(gone).none { it.has("amount") })
        assertFalse("nor a word of it", "dots" in gone.bytes())
    }

    @Test fun `R42 a plan that tells the salary takes Left to spend away`() {
        runBlocking { sample.settings.setMonthPlan(MonthPlan(save = true, 10_000_00), YearMonth.of(2026, 12)) }
        assertTrue(records(Shown()).one("now").has("pocket"))
        listOf(salaryDots, salaryGone).forEach { shown ->
            assertFalse(records(shown).one("now").has("pocket"))
            nowhere(records(shown), 23_156_00, 35_678_00)
        }
    }

    @Test fun `R65 hidden balances are nowhere`() {
        listOf(balanceDots, balanceGone, shownOf(emptySet(), emptySet(), emptySet(), unwarned = true)).forEach { nowhere(records(it), *balances) }
        assertEquals("""{"total":"dots"}""", records(balanceDots).one("now").getJSONObject("money").toString())
        assertFalse(records(balanceGone).one("now").has("money"))
        assertFalse("dots" in records(balanceGone).bytes() || "••••" in records(balanceGone).bytes())
        assertEquals("what you spent stays in the SMS", 1, records(balanceGone).entries().count { "Tk 1,050" in it.optJSONArray("sides")?.toString().orEmpty() })
    }

    /** A bank may word its balance in a way the cutting doesn't know. */
    @Test fun `R65 a balance in words of its own is hidden all the same`() {
        runBlocking { sample.db.dao().let { dao -> val id = dao.insertSms(dao.smsWith("entry").first().copy(id = 0, fingerprint = "odd", body = "KFC 850 taken, you now have 4633.55 with us")); val kfc = dao.entriesWith((1L..40L).toSet()).first { it.balanceAfterMinor == 4_633_55L }; dao.updateEntries(listOf(kfc.copy(smsId = id))) } }
        assertTrue("4633.55" in records(Shown()).bytes())
        listOf(balanceDots, balanceGone).forEach { nowhere(records(it), 4_633_55) }
    }

    @Test fun `R75 a hidden account keeps its entries and loses its balance`() {
        val second = runBlocking { sample.account("dutch-bangla-bank", "bank", "5678").also { sample.told(it, "dutch-bangla-bank", "2026-12-16", 77, "Demo Shop", balance = 6_543_21) } }
        val all = records(Shown(away = setOf(sample.dbbl)))
        val now = all.one("now").getJSONObject("money")
        assertTrue("the salary isn't hidden", has(all.bytes(), "4567800"))
        nowhere(all, 84_452_35, 93_202_35, 90_852_35, 85_852_35, 97_330_21)
        assertEquals("3,241.55 + 1,153.10 + 6,543.21 + 1,940", "1287786", now.getString("total"))
        assertEquals(listOf("654321", "324155", "115310"), now.getJSONArray("accounts").objects().map { it.getString("balance") })
        assertFalse("its bank's other SMS lose it too", has(all.bytes(), "6,543.21"))
        assertEquals("but not that account's own figure", "654321", all.entries().single { it.getLong("account") == second }.getJSONArray("sides").getJSONObject(0).getString("balance"))
        assertFalse(now.has("lasts"))
        assertFalse("nothing says one is hidden", listOf("hidden", "away", "dots", "••••").any { it in all.bytes() })
    }

    @Test fun `R70 with the eye shut no amount is left`() {
        val all = records(eye)
        nowhere(all, *balances, 45_678_00, 44_321_00, 2_345_00, 33_156_00, 12_522_00, 2_478_00, 15_000_00, 6_000_00, 2_350_00, 1_400_00, 3_750_00, 1_625_00, 850_00, 650_00, 1_050_00, 125_00, 2_000_00, 5_000_00, 3_000_00)
        assertFalse(all.one("month", "2026-12").has("days"))
        assertFalse(all.one("now").getJSONObject("pocket").has("shortOn"))
        assertTrue(all.one("look").getBoolean("all"))
    }

    @Test fun `R70 with the eye shut an amount in a name goes too`() {
        runBlocking {
            val db = sample.db.openHelper.writableDatabase
            db.execSQL("INSERT INTO event_tag (name) VALUES ('Trip Tk 3,131')")
            db.execSQL("UPDATE account SET name = 'Card Tk 3,232' WHERE id = ${sample.bkash}")
            db.execSQL("UPDATE category SET name = 'Rent Tk 3,333' WHERE id = ${sample.category("food")}")
            db.execSQL("UPDATE entry SET name = 'Lunch Tk 3,434', note = 'paid Tk 3,535' WHERE name = 'Rickshaw'")
        }
        val amounts = listOf("3,131", "3,232", "3,333", "3,434", "3,535")
        val all = records(Shown()).bytes()
        amounts.forEach { assertTrue("$it is there without the eye", it in all) }
        val shut = records(eye).bytes()
        assertEquals(emptyList<String>(), amounts.filter { it in shut })
    }

    @Test fun `R72 reports you took away aren't sent`() {
        assertFalse(records(Shown(reports = false)).one("month", "2026-12").has("report"))
        nowhere(records(Shown(reports = false)), 33_156_00)
    }

    @Test fun `look says what's on dots, and nothing of what's gone`() {
        assertEquals("""{"lang":"en","accent":"green","salary":true}""", records(salaryDots).one("look").toString())
        assertEquals("""{"lang":"en","accent":"green"}""", records(Shown(setOf(Secret.SALARY, Secret.BALANCE), setOf(Secret.SALARY, Secret.BALANCE), setOf(sample.dbbl))).one("look").toString())
    }

    private val nasty = listOf("'); DROP TABLE entry;--", "<img src=x onerror=alert(1)>", "javascript:alert(1)", "\u202Eabc\u202C", "ক".repeat(10_000), "half \uD83D of one", "=1+1", "\" , \\ \u0000 \n")

    @Test fun `nasty texts stay plain text, and no table changes`() = runBlocking(Dispatchers.IO) {
        val dao = sample.db.dao()
        val made = nasty.map { text ->
            val event = dao.insertEvent(EventRow(name = text))
            val category = dao.insertCategory(CategoryRow(name = text, colour = "other"))
            val id = sample.told(sample.nagad, "nagad", "2026-10-10", 1, text) { it.copy(note = text, categoryId = category) }
            dao.putInEvent(setOf(id), event)
            val row = dao.entriesWith(setOf(id)).single()
            dao.updateEntries(listOf(row.copy(smsId = sample.sms("nagad", text, row.occurredAt))))
            Triple(id, category, event)
        }
        fun rows() = listOf("entry", "sms_message", "category", "event_tag", "entry_tag", "account").map { t -> sample.db.query("SELECT COUNT(*) FROM $t", null).use { it.moveToFirst(); it.getLong(0) } }
        val before = rows()
        val all = sample.records()
        fun sent(text: String) = text.toByteArray().decodeToString()
        val names = JSONObject(sent(all.single { it.kind == "names" }.json))
        nasty.zip(made).forEach { (typed, ids) ->
            // SQLite itself joins half a letter with the one after it, so what counts is what it kept
            val text = dao.entriesWith(setOf(ids.first)).single().note
            if ('\uD83D' !in typed) assertEquals(typed, text)
            val e = JSONObject(sent(all.single { it.kind == "entry" && it.id == "${ids.first}" }.json))
            assertEquals(List(3) { sent(text) }, listOf(e.getString("title"), e.getString("note"), e.getJSONArray("sides").getJSONObject(0).getString("sms")))
            assertEquals(sent(text), names.getJSONArray("categories").objects().single { it.getLong("id") == ids.second }.getString("name"))
            assertEquals(sent(text), names.getJSONArray("events").objects().single { it.getLong("id") == ids.third }.getString("name"))
        }
        assertEquals(before, rows())
        assertEquals("1252200", all.one("month", "2026-12").getString("spent"))
    }

    @Test(timeout = 60_000) fun `one thing 10,000 times over never crashes the cutting or hangs it`() {
        val secrets = setOf(Secret.SALARY, Secret.BALANCE)
        for (start in listOf("", "Tk ", "Balance Tk", "Balance ", "Tk 5 "))
            for (bit in listOf(" ", "- ", ":", ".", ",", "9", "9,", "9.", ",9", "your ", "Tk ", "Balance ", "\n", " .")) {
                val body = start + bit.repeat(10_000) + "x"
                try {
                    listOf(secrets to emptySet(), secrets to secrets, setOf(Secret.ALL) to emptySet()).forEach { (hides, gone) -> smsShown(body, 7_654_32, hides, gone) }
                    body.withoutMoney()
                } catch (e: StackOverflowError) {
                    throw AssertionError("'$start' and '$bit'", e)
                }
            }
        assertEquals("a balance after any number of spaces is still found", false, "7,654" in smsShown("Balance Tk" + " ".repeat(10_000) + "7,654.32", null, secrets, emptySet()))
    }

    @Test(timeout = 60_000) fun `10,000 odd SMS never crash it or hang, and keep nothing hidden`() {
        val random = Random(13)
        val bits = listOf("a", "ট", "1", "৭", ",", ".", " ", "Tk ", "৳", "Balance ", "ব্যালেন্স ", "BDT", "\n", "\uD83D", "\u202E", "-", ":", "/", "0", "9,", "A/C ")
        repeat(10_000) { n ->
            fun odd() = buildString { repeat(random.nextInt(0, 60).let { if (n % 100 == 0) it * 15 else it }) { append(bits.random(random)) } }
            val tail = " ${if (n % 2 == 0) "Balance Tk 7,654.32" else "Tk 7,654.32"} "
            val body = odd() + tail + odd()
            val which = setOf(if (n % 2 == 0) Secret.BALANCE else Secret.SALARY)
            listOf(smsShown(body, 7_654_32, which, emptySet()), smsShown(body, 7_654_32, which, which)).forEach { shown ->
                assertFalse("${body.take(300)} gave ${shown.take(300)}", "7,654.32" in shown)
                assertEquals(shown, JSONObject(JSONObject().put("sms", shown).toString()).getString("sms"))
            }
        }
    }
}
