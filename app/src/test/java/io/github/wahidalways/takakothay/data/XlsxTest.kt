package io.github.wahidalways.takakothay.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element

/** The Excel file (R49) as a spreadsheet reads it: every part is parsed, so a broken one fails each test. */
class XlsxTest {
    private fun parts(vararg sheets: Sheet): Map<String, Document> {
        val bytes = ByteArrayOutputStream().also { writeXlsx(sheets.toList(), it) }.toByteArray()
        return ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            generateSequence { z.nextEntry }.associate { e -> e.name to DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(z.readBytes())) }
        }
    }

    private fun Document.all(tag: String) = getElementsByTagName(tag).let { n -> (0 until n.length).map { n.item(it) as Element } }
    private fun one(cell: Cell): Element = parts(Sheet("s", listOf(listOf(cell)), plain = true)).getValue("xl/worksheets/sheet1.xml").all("c").single()
    private fun number(cell: Cell) = one(cell).also { assertEquals("", it.getAttribute("t")) }.getElementsByTagName("v").item(0).textContent
    private fun text(text: String) = one(Cell.Text(text)).also { assertEquals("inlineStr", it.getAttribute("t")); assertEquals(0, it.getElementsByTagName("f").length) }.textContent
    private fun names(vararg names: String) = parts(*names.map { Sheet(it, emptyList()) }.toTypedArray()).getValue("xl/workbook.xml").all("sheet").map { it.getAttribute("name") }

    @Test fun `it has the parts a spreadsheet needs, and each is sound XML`() {
        val parts = parts(Sheet("Read me", listOf(listOf(Cell.Text("Hello"))), plain = true), Sheet("Entries", listOf(listOf(Cell.Text("A"), Cell.Text("B")), listOf(null, Cell.Count(3)))))
        assertEquals(
            setOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml"),
            parts.keys,
        )
        // Every sheet is named, related to its file, and told of
        val ids = parts.getValue("xl/workbook.xml").all("sheet").map { it.getAttribute("r:id") }
        val files = parts.getValue("xl/_rels/workbook.xml.rels").all("Relationship").associate { it.getAttribute("Id") to it.getAttribute("Target") }
        assertEquals(listOf("worksheets/sheet1.xml", "worksheets/sheet2.xml"), ids.map(files::get))
        assertTrue(parts.getValue("[Content_Types].xml").all("Override").map { it.getAttribute("PartName") }.containsAll(listOf("/xl/workbook.xml", "/xl/styles.xml", "/xl/worksheets/sheet1.xml", "/xl/worksheets/sheet2.xml")))
        val entries = parts.getValue("xl/worksheets/sheet2.xml")
        assertEquals("the empty cell is skipped, not moved", listOf("A1", "B1", "B2"), entries.all("c").map { it.getAttribute("r") })
        assertEquals("the heading stays in view", "frozen", entries.all("pane").single().getAttribute("state"))
        assertEquals(0, parts.getValue("xl/worksheets/sheet1.xml").all("pane").size)
        val styles = parts.getValue("xl/styles.xml").all("cellXfs").single().getElementsByTagName("xf").length
        assertTrue(entries.all("c").all { it.getAttribute("s").ifEmpty { "0" }.toInt() < styles })
    }

    @Test fun `a column past Z has its own name`() {
        val row = List(28) { Cell.Count(it.toLong()) }
        assertEquals(listOf("Z1", "AA1", "AB1"), parts(Sheet("s", listOf(row))).getValue("xl/worksheets/sheet1.xml").all("c").takeLast(3).map { it.getAttribute("r") })
    }

    @Test fun `an amount is a number to the last poisha`() {
        assertEquals("12345.67", number(Cell.Amount(12_345_67)))
        assertEquals("-0.05", number(Cell.Amount(-5)))
        assertEquals("more than a floating number holds", "90071992547409.93", number(Cell.Amount(9_007_199_254_740_993)))
    }

    @Test fun `a day and a time are numbers with a style`() {
        assertEquals("46387", number(Cell.Day(LocalDate.of(2026, 12, 31))))
        assertEquals("0.5625", number(Cell.Time(LocalTime.of(13, 30))))
        assertEquals("0", number(Cell.Time(LocalTime.MIDNIGHT)).toBigDecimal().stripTrailingZeros().toPlainString())
        val looks = listOf(Cell.Day(LocalDate.MIN.withYear(2026)), Cell.Time(LocalTime.NOON), Cell.Amount(1), Cell.Count(1)).map { one(it).getAttribute("s") }
        assertEquals("each looks its own way", 4, looks.toSet().size)
    }

    @Test fun `text stays text`() {
        for (t in listOf("=1+1", "+880", "-5", "@SUM(A1)", "<b>&\"'", "]]>", "কোথায়", "  two spaces ", "two\nlines", "a\ttab", "", "\uD83D\uDE00")) assertEquals(t, text(t))
        // Excel reads _x0041_ as "A", so its first line is written as a code itself
        assertEquals("_x005F_x0041_ and _x5", text("_x0041_ and _x5"))
    }

    @Test fun `what XML can't hold is taken out`() {
        assertEquals("abcd", text("a\u0000b\u0008c\uD83Dd\uFFFE"))
        assertEquals("ab", text("a\uDE00b"))
        assertEquals("one line's end, whatever wrote it", "a\nb\nc", text("a\r\nb\rc"))
    }

    @Test fun `a text past Excel's limit is cut`() {
        assertEquals(32_767, text("x".repeat(40_000)).length)
        assertEquals("x".repeat(32_766), text("x".repeat(32_766) + "\uD83D\uDE00"))
    }

    @Test fun `a sheet's name fits`() {
        val all = names("a/b:c*[d]?\\", "x".repeat(40), "x".repeat(41), "Months", "months", "''", "মাস")
        assertTrue("$all", all.all { it.length in 1..31 && it.none { c -> c in "[]:*?/\\" } && !it.startsWith("'") && !it.endsWith("'") })
        assertEquals("no two alike, small letters or big", all.size, all.map(String::lowercase).toSet().size)
        assertEquals("মাস", all.last())
    }

    @Test fun `it leaves the stream open`() {
        var closed = false
        writeXlsx(listOf(Sheet("s", emptyList())), object : ByteArrayOutputStream() { override fun close() { closed = true } })
        assertEquals(false, closed)
    }
}
