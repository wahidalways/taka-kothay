package io.github.wahidalways.takakothay.sync

import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.SAMPLE_DAY
import io.github.wahidalways.takakothay.Sample
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.ui.widgetSays
import io.github.wahidalways.takakothay.words
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

internal fun JSONArray.objects() = (0 until length()).map(::getJSONObject)
internal fun List<Record>.one(kind: String, id: String = kind) = JSONObject(single { it.kind == kind && it.id == id }.json)
internal fun List<Record>.entries() = filter { it.kind == "entry" }.map { JSONObject(it.json) }

/** As a whole number: a time or a TrxID may hold the same digits by chance. */
internal fun has(text: String, amount: String) = Regex("""(?<![\p{Nd}])(?<!\p{Nd}[,.])""" + Regex.escape(amount) + """(?!\p{Nd})(?![,.]\p{Nd})""").containsMatchIn(text)

@RunWith(RobolectricTestRunner::class)
class RecordsTest {
    private lateinit var sample: Sample

    @Before fun open() { sample = runBlocking { Sample().fill() } }
    @After fun close() = sample.close()

    private fun records(language: String = "en") = runBlocking { sample.records(language = language) }

    @Test fun `the month has Home's and the report's figures`() {
        val m = records().one("month", "2026-12")
        val spent = runBlocking { m.getJSONArray("categories").objects().associate { it.getLong("id") to it.getString("spent") }.let { by -> listOf("food", "groceries", "family", "fees").map { by[sample.category(it)] } } }
        assertEquals("6,000 + 2,350 + 1,400 + 850 + 650 + 1,050 + 125 + 37 + 60", "1252200", m.getString("spent"))
        assertEquals(listOf("162500", "375000", "600000", "3700"), spent)
        val days = m.getJSONArray("days")
        assertEquals(31, days.length())
        assertEquals(listOf("600000", "3700", "0"), listOf(2, 18, 31).map { days.getString(it - 1) })
        val r = m.getJSONObject("report")
        assertEquals(listOf("4567800", "0", "500000", "0", "3315600"), listOf("income", "expected", "saved", "sent", "left").map(r::getString))
        assertEquals(listOf("Shwapno 375000 2", "KFC 150000 2"), r.getJSONArray("top").objects().map { "${it["name"]} ${it["spent"]} ${it["count"]}" })
        assertEquals("2026-12-01" to "2026-12-31", m.getString("from") to m.getString("to"))
    }

    @Test fun `now has what Home and My money show`() {
        val now = records().one("now")
        val p = now.getJSONObject("pocket")
        assertEquals(listOf("247800", "20000", "1500000", "1252200"), listOf("left", "aDay", "has", "spent").map(p::getString))
        assertEquals(12, p.getInt("days"))
        assertTrue("2,478" in runBlocking { sample.data() }.widgetSays(words("en"), SAMPLE_DAY, emptySet()).spoken)
        val money = now.getJSONObject("money")
        assertEquals("9078700" to "194000", money.getString("total") to money.getString("cash"))
        assertEquals(listOf("8445235", "324155", "115310"), money.getJSONArray("accounts").objects().map { it.getString("balance") })
        assertEquals("2026-12-20", now.getString("day"))
    }

    @Test fun `an entry has what its page shows`() {
        val e = records().entries().single { it.getString("title") == "Link3" }
        assertEquals(listOf("-105000", "BDT", "out", "spent", "bill_pay", "2026-12-08", "bKash"), listOf("amount", "currency", "way", "counts", "type", "day", "small").map(e::getString))
        val side = e.getJSONArray("sides").objects().single()
        assertEquals("358355", side.getString("balance"))
        assertTrue(side.getString("sms"), side.getString("trxId") in side.getString("sms") && "3,583.55" in side.getString("sms"))
        assertTrue("not sorted", records().entries().single { it.getString("title") == "01700000000" }.getBoolean("asks"))
        assertEquals("the fee is a figure of its own", "3700", records().entries().single { it.getString("type") == "cash_out" }.getString("fee"))
        assertFalse(records().entries().any { "37" in it.getString("small") })
    }

    @Test fun `what's never sent isn't there`() {
        val all = records().joinToString { it.json }
        assertEquals(14, records().entries().size)
        listOf("77777", "777.77", "88888", "888.88", "424242", "99999", "999.99").forEach { assertFalse(it, has(all, it)) }
        assertFalse("Demo Secret" in all || "Demo Gone" in all)
    }

    @Test fun `both sides of a pair are under one entry`() = runBlocking {
        val out = sample.told(sample.dbbl, "dutch-bangla-bank", "2026-12-16", 500, "Demo", EntryKind.TRANSFER, balance = 83_952_35)
        val into = sample.told(sample.bkash, "bkash", "2026-12-16", 500, "Demo", EntryKind.RECEIVED, balance = 5_778_55)
        val dao = sample.db.dao()
        dao.updateEntries(dao.entriesWith(setOf(out, into)).map { it.copy(countAs = CountAs.TRANSFER, pairEntryId = if (it.id == out) into else out) })
        val all = sample.records()
        assertFalse(all.any { it.kind == "entry" && it.id == "$into" })
        assertEquals(listOf("8395235", "577855"), all.one("entry", "$out").getJSONArray("sides").objects().map { it.getString("balance") })
    }

    @Test fun `names and look`() {
        val names = records("bn").one("names")
        assertEquals("only accounts with an entry that's sent", 4, names.getJSONArray("accounts").length())
        assertTrue(names.getJSONArray("categories").objects().any { it.optString("key") == "food" && it.getString("name") == words("bn").getString(R.string.cat_food) })
        assertEquals("bn" to "green", records("bn").one("look").run { getString("lang") to getString("accent") })
    }

    /** The web's own tests draw their pages from this file, so what's in it changes only on purpose. */
    @Test fun `the file for the web is as it was`() {
        val now = JSONArray(records().map { JSONObject().put("kind", it.kind).put("id", it.id).put("json", JSONObject(it.json)) }).toString(1)
        val file = File("src/test/resources/sample-records.json")
        if (now != file.takeIf { it.exists() }?.readText()?.replace("\r\n", "\n")) File("build/sample-records.json").writeText(now)
        assertEquals("see app/build/sample-records.json", file.takeIf { it.exists() }?.readText()?.replace("\r\n", "\n"), now)
    }
}
