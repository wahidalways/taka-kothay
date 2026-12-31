package io.github.wahidalways.takakothay.sync

import android.content.Context
import io.github.wahidalways.takakothay.AppContainer
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.toAsciiDigits
import io.github.wahidalways.takakothay.data.Accent
import io.github.wahidalways.takakothay.data.Cell
import io.github.wahidalways.takakothay.data.EntryDetail
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.Sheet
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.ui.EntriesData
import io.github.wahidalways.takakothay.ui.EntryTexts
import io.github.wahidalways.takakothay.ui.Shown
import io.github.wahidalways.takakothay.ui.day
import io.github.wahidalways.takakothay.ui.of
import io.github.wahidalways.takakothay.ui.toCore
import io.github.wahidalways.takakothay.ui.totals
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import org.json.JSONObject

/** One Excel file, as you chose it (R49): [month], or [from] and [to], or everything. [salary] and [balances] are left out when true, the rest goes along when true. */
data class ExcelChoice(
    val month: YearMonth? = null, val from: LocalDate? = null, val to: LocalDate? = null,
    val salary: Boolean, val balances: Boolean,
    val sms: Boolean = false, val numbers: Boolean = false, val trxIds: Boolean = false,
) : Serializable

fun excelName(choice: ExcelChoice, today: LocalDate): String =
    "TakaKothay-" + (choice.month?.toString() ?: choice.from?.let { "$it-to-${choice.to ?: today}" } ?: "all-$today") + ".xlsx"

/** [words] is a context in the app's language. */
suspend fun AppContainer.workbook(choice: ExcelChoice, words: Context, today: LocalDate): List<Sheet> =
    entriesNow().workbook(choice, db.dao().entryDetails(), senders, words, shown.first().away, today)

/**
 * The file's sheets. An entry's, a month's and an account's amounts come from the records, where all hiding is done, so
 * none is worked out twice. [away] is every account you hide: it has no balance here, and nothing says why (R75).
 */
fun EntriesData.workbook(choice: ExcelChoice, details: List<EntryDetail>, senders: Map<String, Sender>, words: Context, away: Set<Long>, today: LocalDate): List<Sheet> =
    Workbook(this, choice, details, senders, words, away, today).sheets()

private class Workbook(
    private val data: EntriesData, private val choice: ExcelChoice, details: List<EntryDetail>, senders: Map<String, Sender>,
    private val words: Context, away: Set<Long>, private val today: LocalDate,
) {
    private val lang = if (words.resources.configuration.locales[0].language == "bn") Lang.BN else Lang.EN
    private val months = data.months
    private val texts = EntryTexts(words.resources, lang, data.accounts, senders, data.categories, months.way, away, data.own)
    private val left = setOfNotNull(Secret.SALARY.takeIf { choice.salary }, Secret.BALANCE.takeIf { choice.balances })
    private val records = data.records(details, senders, words, Shown(left, left, away), Accent.GREEN, today).groupBy({ it.kind }) { it.id to JSONObject(it.json) }
    private val from = choice.month?.let(months::start) ?: choice.from
    private val to = if (choice.month != null) months.end(choice.month) else choice.to
    private val lines = data.lines.filter { e -> e.hiddenAt == null && (from == null || e.day >= from) && (to == null || e.day <= to) }.sortedWith(compareBy({ it.occurredAt }, { it.id }))

    /** The [odd] ones aren't a single word, so they're looked for one by one. */
    private val trxIds = details.mapNotNull { it.trxId?.takeIf(String::isNotBlank) }.toSet()
    private val odd = trxIds.filterNot(WORD::matches)
    private val tails = data.accounts.map { it.numberTail }.filter { it.length > 2 }.distinct().map { Regex("(?<!\\p{Nd})(?<!\\p{Nd}[.,])$it(?!\\p{Nd})(?![.,]\\p{Nd})") }
    /** "Demo Bank ••1234" by what it's called without its number: a bank's second account is "Demo Bank 2". */
    private val untailed = data.accounts.filter { it.numberTail.isNotEmpty() }.groupBy { it.senderId }.values.flatMap { of ->
        of.sortedBy { it.id }.mapIndexed { i, a -> "${texts.sender(a.senderId)} ${texts.tail(a.numberTail)}" to texts.sender(a.senderId) + if (i == 0) "" else " ${count(i + 1)}" }
    }
    private val phones = mutableMapOf<String, String>()

    fun sheets(): List<Sheet> = listOf(entries(), months(), categories(), loans(), bills(), accounts()).filter { it.rows.size > 1 }.let { listOf(readMe()) + it }

    private fun count(n: Int) = n.toLong().lakh(lang)
    private fun one(kind: String) = records.getValue(kind).single().second
    private fun JSONObject.amount(key: String) = optString(key).toLongOrNull()?.let(Cell::Amount)
    private fun JSONObject.names(key: String) = getJSONArray(key).objects().associate { it.getLong("id") to it.getString("name") }
    private fun text(text: String?) = text?.takeIf { it.isNotEmpty() }?.let { Cell.Text(masked(it)) }

    /** The app's own words for a sheet: its name, and then its headings. */
    private fun sheet(words: Int, extra: List<Int> = emptyList(), rows: List<List<Cell?>>): Sheet {
        val own = this.words.resources.getStringArray(words).toList()
        return Sheet(own.first(), listOf((own.drop(1) + extra.map(this.words::getString)).map(Cell::Text)) + rows)
    }

    private fun entries(): Sheet {
        val by = records["entry"].orEmpty().toMap()
        val names = one("names")
        val (categories, accounts, events) = Triple(names.names("categories"), names.names("accounts"), names.names("events"))
        return sheet(
            R.array.xl_entries, listOfNotNull(R.string.xl_trx_id.takeIf { choice.trxIds }, R.string.xl_sms.takeIf { choice.sms }),
            lines.map { e ->
                val r = by.getValue("${e.id}")
                val amount = r.amount("amount")?.let { Cell.Amount(kotlin.math.abs(it.minor)) }
                val sides = r.optJSONArray("sides")?.objects().orEmpty()
                fun said(key: String, between: String) = text(sides.map { it.optString(key) }.filter { it.isNotEmpty() }.joinToString(between))
                listOf(
                    Cell.Day(e.day), Cell.Time(Instant.ofEpochMilli(e.occurredAt).dhakaTime().let { LocalTime.of(it.hour, it.minute) }), Cell.Text("${months.of(e)}"),
                    text(r.getString("title")), text(r.getString("small")), text(if (e.waits) words.getString(R.string.xl_not_sorted) else texts.answer(e)),
                    text(categories[r.optLong("category")] ?: e.categoryId?.let(texts::category)), text(accounts[r.getLong("account")]),
                    amount.takeIf { r.getString("way") == "in" }, amount.takeIf { r.getString("way") == "out" }, r.amount("fee"), Cell.Text(r.getString("currency")),
                    text(e.eventIds.sorted().mapNotNull(events::get).joinToString(", ")), text(r.optString("note")),
                ) + listOfNotNull(if (choice.trxIds) listOf(said("trxId", ", ")) else null, if (choice.sms) listOf(said("sms", "\n\n")) else null).flatten()
            },
        )
    }

    /** Whole months only: a part of one would look like a small month. The open one is whole up to today. */
    private fun months() = sheet(R.array.xl_months, rows = records["month"].orEmpty().mapNotNull { (month, r) ->
        val start = LocalDate.parse(r.getString("from"))
        val end = r.optString("to").ifEmpty { null }?.let(LocalDate::parse) ?: today
        if (from != null && start < from || to != null && minOf(end, today) > to) return@mapNotNull null
        val report = r.optJSONObject("report") ?: JSONObject()
        listOf(
            Cell.Text(month), Cell.Day(start), r.optString("to").ifEmpty { null }?.let { Cell.Day(end) }, r.amount("spent"),
            report.amount("income"), report.amount("saved"), report.amount("sent"), report.amount("left"), Cell.Count(r.getLong("count")),
        )
    })

    /** What you spent isn't hidden by any switch, so it's added up here for the days picked. */
    private fun categories(): Sheet {
        val totals = lines.filter { it.currency == Money.BDT }.totals(data.categories.toCore())
        val by = totals.byCategory.map { (id, sum) -> (id?.let(texts::category) ?: words.getString(R.string.xl_no_category)) to sum.minor } + (words.getString(R.string.cash_not_itemised) to totals.notItemised.minor)
        return sheet(R.array.xl_categories, rows = by.filter { it.second != 0L }.sortedByDescending { it.second }.map { (name, minor) -> listOf(text(name), Cell.Amount(minor)) })
    }

    private fun loans() = sheet(R.array.xl_loans, rows = data.debts.filter { it.moves.isNotEmpty() }.map { d ->
        val side = when (d.side) { LoanSide.LENT -> R.string.you_lent; LoanSide.BORROWED -> R.string.you_borrowed; LoanSide.HELD -> R.string.others_money }
        listOf(text(d.who ?: words.getString(R.string.no_name)), Cell.Text(words.getString(side)), Cell.Amount(d.given), Cell.Amount(d.back), Cell.Amount(d.money.minor), Cell.Day(d.moves.first().day))
    })

    private fun bills() = sheet(R.array.xl_bills, rows = data.bills.map { b ->
        listOf(text(b.name), Cell.Amount(b.amount.minor), if (b.isAbout) Cell.Text(words.getString(R.string.xl_yes)) else null, Cell.Count(b.everyMonths.toLong()), Cell.Day(b.firstDue))
    })

    /** Every account with an entry, and its balance if that may be told. */
    private fun accounts(): Sheet {
        val money = one("now").optJSONObject("money") ?: JSONObject()
        val held = money.optJSONArray("accounts")?.objects().orEmpty().associateBy { it.getLong("id") }
        val cash = data.accounts.filter { it.kind == "cash" }.map { it.id }.toSet()
        val names = held.mapValues { it.value.getString("name") } + one("names").names("accounts")
        val rows = names.toSortedMap().map { (id, name) ->
            listOf(text(name), if (id in cash) money.amount("cash") else held[id]?.amount("balance"), held[id]?.optLong("at")?.takeIf { it > 0 }?.let { Cell.Day(Instant.ofEpochMilli(it).dhakaDate()) })
        }
        val saved = money.amount("saved")?.let { listOf(Cell.Text(words.getString(R.string.cat_saved)), it, null) }
        return sheet(R.array.xl_accounts, rows = rows + listOfNotNull(saved))
    }

    private fun readMe(): Sheet {
        // A file is read later too, so its days always have their year
        val later = LocalDate.MIN
        val days = choice.month?.let { texts.cycle(it, months, later) } ?: from?.let { words.getString(R.string.date_range, texts.day(it, later), texts.day(to ?: today, later)) } ?: words.getString(R.string.xl_everything)
        val out = listOfNotNull(
            R.string.xl_out_salary.takeIf { choice.salary }, R.string.xl_out_balances.takeIf { choice.balances }, R.string.xl_out_sms.takeIf { !choice.sms },
            R.string.xl_out_numbers.takeIf { !choice.numbers }, R.string.xl_out_trx.takeIf { !choice.trxIds },
        ).joinToString(", ", transform = words::getString)
        val all = words.resources.getStringArray(R.array.xl_read_me)
        val said = listOf(all[1], words.getString(R.string.xl_days, days, texts.day(today, later))) + all.slice(2..2) +
            listOfNotNull(out.ifEmpty { null }?.let { words.getString(R.string.xl_left_out, it) }) + all.drop(3)
        return Sheet(all[0], said.map { listOf(it.ifEmpty { null }?.let(Cell::Text)) }, plain = true)
    }

    /** [text] without what you left out. A phone number has the same name all through the file, so what went to one person can still be added up. */
    private fun masked(text: String): String {
        var t = text
        if (!choice.trxIds) {
            odd.forEach { t = t.replace(it, DOTS) }
            t = t.replace(WORD) { if (it.value in trxIds) DOTS else it.value }.replace(TRX) { it.groupValues[1] + DOTS }
        }
        if (!choice.numbers) {
            untailed.forEach { (name, without) -> t = t.replace(name, without) }
            t = t.replace(PHONE) { m -> phones.getOrPut(m.value.filter(Char::isDigit).toAsciiDigits().takeLast(11)) { words.getString(R.string.xl_number, count(phones.size + 1)) } }
            t = t.replace(TAIL, "").replace(CARD, DOTS).replace(STARRED, DOTS).replace(ACCOUNT) { it.groupValues[1] + DOTS }.replace(LONG, DOTS)
            tails.forEach { t = t.replace(it, DOTS) }
        }
        return t
    }

    private companion object {
        const val DOTS = "••••"
        val WORD = Regex("""\w+""")
        /** An ID in an SMS that no rule read. */
        val TRX = Regex("""(?i)(\b(?:trx|txn|transaction|ref(?:erence)?)\.?\s?(?:id|no)?[\s.:#-]{0,5})(?=\w{0,30}\p{Nd})\w{5,40}""")
        val PHONE = Regex("""(?<!\p{Nd})(?:\+?(?:88|৮৮)[\s-]?)?[0০][\s-]?[1১](?:[\s-]?\p{Nd}){9}(?!\p{Nd})""")
        /** An account's ending in its name here. */
        val TAIL = Regex(""" ••\p{Nd}{1,20}""")
        val CARD = Regex("""\p{Nd}{4}(?:[ -]\p{Nd}{4}){2,4}""")
        val STARRED = Regex("""(?<=[*xX•]{2})\p{Nd}{2,40}""")
        val ACCOUNT = Regex("""(?i)(\b(?:A/?C|acc(?:ount)?|card)\b[\s.:#*xX•-]{0,20}(?:(?:no|number|ending|with|in)\b[\s.:#*xX•-]{0,20}){0,3})\p{Nd}{3,40}(?![.,]\p{Nd})""")
        val LONG = Regex("""\p{Nd}{8,}""")
    }
}
