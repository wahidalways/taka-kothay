package io.github.wahidalways.takakothay.data

import android.database.sqlite.SQLiteDatabase
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.EntryKind
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class UpgradeTest {
    /** A database as version 14 left it, from the schema Room wrote down then. */
    private fun old(name: String, fill: SQLiteDatabase.() -> Unit) {
        val app = RuntimeEnvironment.getApplication()
        val file = app.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/${AppDb::class.java.name}/14.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            fun List<JSONObject>.run(table: String) = forEach { db.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", table)) }
            fun JSONObject.all(key: String) = optJSONArray(key)?.let { a -> (0 until a.length()).map(a::getJSONObject) }.orEmpty()
            schema.all("entities").forEach { listOf(it).run(it.getString("tableName")); it.all("indices").run(it.getString("tableName")) }
            schema.getJSONArray("setupQueries").let { q -> (0 until q.length()).forEach { db.execSQL(q.getString(it)) } }
            Category.STARTER.take(12).forEach { db.execSQL("INSERT INTO category (builtInKey, name, colour) VALUES (?, '', 'other')", arrayOf(it)) }
            db.fill()
            db.version = 14
        }
    }

    @Test fun `version 14 comes through whole, and a category you made isn't made twice`() = runBlocking {
        old("upgrade.db") {
            execSQL("INSERT INTO category (id, builtInKey, name, colour) VALUES (50, NULL, ' Gym ', 'other'), (51, NULL, 'বাসা ভাড়া', 'other')")
            execSQL("INSERT INTO account (id, kind, senderId, name, numberTail, subId, currency, isOwn, noSalaryQuestion) VALUES (1, 'cash', '', '', '', '', 'BDT', 1, 0)")
            execSQL("INSERT INTO entry (id, accountId, direction, type, amountMinor, currency, occurredAt, countAs, categoryId, source, name, categoryOneOff, note, photoFile, isSalary, amountCheck, noRepaymentQuestion) VALUES (9, 1, 'out', 'cash_spend', 64000, 'BDT', 1000, 'spent', 50, 'hand', '', 0, '', '', 0, '', 0)")
            execSQL("INSERT INTO daily_cost (id, name, amountMinor, currency, categoryId, weekdays, asks, startsOn) VALUES (3, 'Office', 15000, 'BDT', 3, 'SUNDAY', 0, '2026-12-20')")
            execSQL("INSERT INTO daily_cost_day (costId, day, entryId) VALUES (3, '2026-12-20', 9)")
        }
        val db = AppDb.open(RuntimeEnvironment.getApplication(), "upgrade.db")
        val e = db.dao().entryLines().first().single()
        assertEquals(listOf<Any?>(9L, 640_00L, 50L, EntryKind.CASH_SPEND, false), listOf(e.id, e.amountMinor, e.categoryId, e.type, e.fromSaved))
        val cost = db.daily().first().costs.single()
        assertEquals(listOf("Office", 150_00L, listOf(listOf(9L)), 1), listOf(cost.name, cost.amount.minor, cost.answered.values.toList(), cost.each.size))
        val keys = db.dao().categories().first().mapNotNull { it.builtInKey }
        assertEquals("all but gym and rent", Category.STARTER - setOf("sports", "rent"), keys)
        assertTrue(db.dao().categories().first().any { it.id == 50L && it.name == " Gym " })
        db.close()
    }
}
