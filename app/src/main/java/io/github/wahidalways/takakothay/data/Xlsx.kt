package io.github.wahidalways.takakothay.data

import java.io.OutputStream
import java.io.Writer
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// An Excel file (R49): a zip of small XML files, so no library is needed (07 section 7).

sealed interface Cell {
    /** Always text: one that begins with "=" is no formula. */
    data class Text(val text: String) : Cell
    /** [minor] is poisha; the cell has 12345.67. */
    data class Amount(val minor: Long) : Cell
    data class Count(val n: Long) : Cell
    data class Day(val day: LocalDate) : Cell
    data class Time(val time: LocalTime) : Cell
}

/** The first of [rows] is the heading, unless it's [plain]: then it's text to read, one wide column. A null cell is empty. */
data class Sheet(val name: String, val rows: List<List<Cell?>>, val plain: Boolean = false)

/** Writes the whole file, and leaves [to] open. */
fun writeXlsx(sheets: List<Sheet>, to: OutputStream) {
    val zip = ZipOutputStream(to)
    val out = zip.writer()
    fun part(name: String, write: Writer.() -> Unit) {
        zip.putNextEntry(ZipEntry(name))
        out.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        out.write()
        out.flush()
        zip.closeEntry()
    }
    val all = sheets.indices.map { it + 1 }
    part("[Content_Types].xml") {
        write("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        write("""<Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="$TYPE.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="$TYPE.styles+xml"/>""")
        all.forEach { write("""<Override PartName="/xl/worksheets/sheet$it.xml" ContentType="$TYPE.worksheet+xml"/>""") }
        write("</Types>")
    }
    part("_rels/.rels") { write("""<Relationships xmlns="$PACKAGE"><Relationship Id="rId1" Type="$OFFICE/officeDocument" Target="xl/workbook.xml"/></Relationships>""") }
    part("xl/workbook.xml") {
        write("""<workbook xmlns="$MAIN" xmlns:r="$OFFICE"><sheets>""")
        names(sheets.map { it.name }).forEachIndexed { i, name -> write("""<sheet name="${xml(name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""") }
        write("</sheets></workbook>")
    }
    part("xl/_rels/workbook.xml.rels") {
        write("""<Relationships xmlns="$PACKAGE">""")
        all.forEach { write("""<Relationship Id="rId$it" Type="$OFFICE/worksheet" Target="worksheets/sheet$it.xml"/>""") }
        write("""<Relationship Id="rId${sheets.size + 1}" Type="$OFFICE/styles" Target="styles.xml"/></Relationships>""")
    }
    part("xl/styles.xml") { write(STYLES) }
    sheets.forEachIndexed { i, sheet -> part("xl/worksheets/sheet${i + 1}.xml") { sheet(sheet) } }
    zip.finish()
    zip.flush()
}

private fun Writer.sheet(sheet: Sheet) {
    write("""<worksheet xmlns="$MAIN">""")
    if (!sheet.plain) write("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
    val columns = sheet.rows.maxOfOrNull { it.size } ?: 0
    if (columns > 0) write("""<cols><col min="1" max="$columns" width="${if (sheet.plain) 100 else 16}" customWidth="1"/></cols>""")
    write("<sheetData>")
    sheet.rows.forEachIndexed { r, row ->
        write("""<row r="${r + 1}">""")
        row.forEachIndexed { c, cell -> if (cell != null) cell(cell, column(c) + (r + 1), text = if (sheet.plain) WRAP else if (r == 0) BOLD else PLAIN) }
        write("</row>")
    }
    write("</sheetData></worksheet>")
}

/** [text] is how a text looks here. */
private fun Writer.cell(cell: Cell, at: String, text: Int) {
    fun number(style: Int, value: String) = write("""<c r="$at" s="$style"><v>$value</v></c>""")
    when (cell) {
        is Cell.Text -> write("""<c r="$at" s="$text" t="inlineStr"><is><t xml:space="preserve">${xml(cell.text.fit())}</t></is></c>""")
        // Never through a floating number, which loses poisha
        is Cell.Amount -> number(AMOUNT, cell.minor.toBigDecimal().movePointLeft(2).toPlainString())
        is Cell.Count -> number(PLAIN, "${cell.n}")
        is Cell.Day -> number(DAY, "${ChronoUnit.DAYS.between(DAY_0, cell.day)}")
        is Cell.Time -> number(TIME, "${cell.time.toSecondOfDay() / 86_400.0}")
    }
}

/** 0 is A, 26 is AA. */
private fun column(i: Int): String = (if (i >= 26) column(i / 26 - 1) else "") + ('A' + i % 26)

private val BAD_NAME = Regex("""[\[\]:*?/\\]""")

/** What Excel takes for a name: up to 31 letters, none of its own signs, and no two alike. */
private fun names(wanted: List<String>): List<String> {
    val taken = mutableSetOf<String>()
    return wanted.mapIndexed { i, name ->
        val base = name.replace(BAD_NAME, " ").trim(' ', '\'').ifEmpty { "Sheet ${i + 1}" }
        generateSequence(1) { it + 1 }.map { n -> if (n == 1) base.take(31).trim(' ', '\'') else base.take(27).trim(' ', '\'') + " $n" }.first { taken.add(it.lowercase()) }
    }
}

/** Without what XML can't hold, and cut at Excel's limit, or it calls the file damaged. A line's end is the same whatever wrote it. */
private fun String.fit(): String {
    val from = replace("\r\n", "\n").replace('\r', '\n')
    val fit = buildString {
        from.forEachIndexed { i, c ->
            val whole = if (c.isHighSurrogate()) from.getOrNull(i + 1)?.isLowSurrogate() == true else if (c.isLowSurrogate()) from.getOrNull(i - 1)?.isHighSurrogate() == true else c == '\n' || c == '\t' || c in ' '..'\uFFFD'
            if (whole) append(c)
        }
    }.take(LONGEST)
    // Excel reads _x0041_ as "A"
    return (if (fit.lastOrNull()?.isHighSurrogate() == true) fit.dropLast(1) else fit).replace(CODE, "_x005F_")
}

private fun xml(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private val CODE = Regex("_(?=x[0-9A-Fa-f]{4}_)")
private const val LONGEST = 32_767

/** Excel's day 0, as it goes from 1900-03-01 on: before that it's a day out, having a 29 Feb 1900. */
private val DAY_0 = LocalDate.of(1899, 12, 30)

private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val OFFICE = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val PACKAGE = "http://schemas.openxmlformats.org/package/2006/relationships"
private const val TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml"

// The places of cellXfs below
private const val PLAIN = 0
private const val BOLD = 1
private const val AMOUNT = 2
private const val DAY = 3
private const val TIME = 4
private const val WRAP = 5
private const val STYLES = """<styleSheet xmlns="$MAIN"><numFmts count="2"><numFmt numFmtId="164" formatCode="yyyy\-mm\-dd"/><numFmt numFmtId="165" formatCode="hh:mm"/></numFmts>""" +
    """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
    """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders>""" +
    """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="6">""" +
    """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
    """<xf numFmtId="4" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
    """<xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
