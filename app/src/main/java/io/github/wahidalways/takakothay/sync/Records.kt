package io.github.wahidalways.takakothay.sync

import android.content.Context
import android.content.res.Resources
import io.github.wahidalways.takakothay.AppContainer
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.data.Accent
import io.github.wahidalways.takakothay.data.EntryDetail
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.sms.cutAmount
import io.github.wahidalways.takakothay.sms.withoutAmount
import io.github.wahidalways.takakothay.ui.EntriesData
import io.github.wahidalways.takakothay.ui.EntryTexts
import io.github.wahidalways.takakothay.ui.See
import io.github.wahidalways.takakothay.ui.Shown
import io.github.wahidalways.takakothay.ui.counted
import io.github.wahidalways.takakothay.ui.looks
import io.github.wahidalways.takakothay.ui.monthMoney
import io.github.wahidalways.takakothay.ui.moneyNow
import io.github.wahidalways.takakothay.ui.of
import io.github.wahidalways.takakothay.ui.perDay
import io.github.wahidalways.takakothay.ui.pocket
import io.github.wahidalways.takakothay.ui.shownMinor
import io.github.wahidalways.takakothay.ui.smsShown
import io.github.wahidalways.takakothay.ui.toCore
import io.github.wahidalways.takakothay.ui.topPlaces
import io.github.wahidalways.takakothay.ui.totals
import io.github.wahidalways.takakothay.ui.withoutMoney
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/** One thing the browser shows, as JSON (13 section 5). An amount is whole poisha as text. The same data always gives the same text, so it holds no time of its making. */
data class Record(val kind: String, val id: String, val json: String)

/** Every record, from what the app has now. [words] is a context in the app's language. */
suspend fun AppContainer.records(words: Context, today: LocalDate): List<Record> =
    entriesNow().records(db.dao().entryDetails(), senders, words, shown.first(), settings.accent.first(), today)

fun EntriesData.records(details: List<EntryDetail>, senders: Map<String, Sender>, words: Context, shown: Shown, accent: Accent, today: LocalDate): List<Record> =
    Builder(this, details.groupBy { it.shownId }, senders, words.resources, shown, accent, today).build()

private class Builder(
    private val data: EntriesData, private val details: Map<Long, List<EntryDetail>>, senders: Map<String, Sender>, res: Resources,
    private val shown: Shown, private val accent: Accent, private val today: LocalDate,
) {
    private val lang = if (res.configuration.locales[0].language == "bn") Lang.BN else Lang.EN
    private val texts = EntryTexts(res, lang, data.accounts, senders, data.categories, data.months.way, shown.away, data.own)
    private val lines = data.lines.filter { it.hiddenAt == null }
    private val months = data.months
    private val core = data.categories.toCore()

    fun build(): List<Record> = lines.map(::entry) + lines.map { months.of(it) }.distinct().sorted().map(::month) + now() + names() + look()

    private val all = shown.of(null) == See.DOTS
    private val gone = shown.gone.intersect(shown.hides)

    /** The only way an amount gets into a record: the number, a mark where the phone has dots, or no key at all. [secret] is what hides it. */
    private fun money(minor: Long, secret: Secret? = null): String? = when (shown.of(secret)) {
        See.SHOW -> "$minor"
        See.DOTS -> "dots"
        See.GONE -> null
    }

    /** Everything in words but an SMS goes through here: with the eye shut, an amount typed in a name is hidden as on the phone (R70). */
    private fun said(text: String) = if (all) text.withoutMoney() else text

    /** Keys stay in this order, and one with null isn't there. */
    private fun json(vararg keys: Pair<String, Any?>) = JSONObject().apply { keys.forEach { (key, value) -> put(key, value) } }

    private fun entry(e: EntryLine) = Record("entry", "${e.id}", json(
        "at" to e.occurredAt,
        "day" to "${e.day}",
        "title" to said(texts.title(e)),
        "small" to said(texts.brief(e, fee = false)),
        "amount" to money(e.shownMinor, texts.secret(e)),
        "currency" to e.currency,
        "fee" to if (e.feeMinor > 0) money(e.feeMinor, texts.secret(e)) else null,
        "type" to e.type.word,
        "way" to e.direction.name.lowercase(),
        "counts" to e.countAs.name.lowercase(),
        "category" to e.categoryId,
        "account" to e.accountId,
        "note" to said(e.note).ifEmpty { null },
        "events" to e.eventIds.sorted().ifEmpty { null }?.let(::JSONArray),
        "asks" to true.takeIf { e.waits || hasCategory(e.countAs, e.type) && e.categoryId == null },
        // One you typed has none
        "sides" to details[e.id].orEmpty().map { side(it, e.amountMinor.takeIf { texts.secret(e) == Secret.SALARY }) }.filter { it.length() > 0 }.ifEmpty { null }?.let(::JSONArray),
    ).toString())

    /** One side of an entry. [salary] is its amount when that's one. */
    private fun side(d: EntryDetail, salary: Long?) = json(
        "trxId" to d.trxId,
        "balance" to d.balanceAfterMinor?.takeIf { d.accountId !in shown.away }?.let { money(it, Secret.BALANCE) },
        "from" to d.senderId?.let(texts::sender),
        "sentAt" to d.sentAt,
        "sms" to d.body?.let { sms(it, d, salary) },
    )

    /** As the phone shows it. The balance is known here, so it goes too when the SMS words it in a way that the cutting doesn't know. */
    private fun sms(body: String, d: EntryDetail, salary: Long?): String {
        val away = d.senderId != null && texts.awaySender(d.senderId)
        val text = smsShown(body, salary, shown.hides, if (away) gone + Secret.BALANCE else gone)
        val balance = d.balanceAfterMinor ?: return text
        return if (away || Secret.BALANCE in gone) text.cutAmount(balance) else if (shown.of(Secret.BALANCE) == See.DOTS) text.withoutAmount(balance) else text
    }

    private fun month(month: YearMonth): Record {
        val on = data.lines.counted(month, months)
        val totals = on.totals(core)
        val start = months.start(month)
        val m = data.monthMoney(month, today)
        return Record("month", "$month", json(
            "from" to "$start",
            "to" to months.end(month)?.toString(),
            "spent" to money(totals.spent.minor),
            "count" to on.size,
            "categories" to JSONArray(totals.byCategory.entries.filter { it.value.minor > 0 }.sortedWith(compareBy({ -it.value.minor }, { it.key ?: 0 })).map { (id, sum) -> json("id" to id, "spent" to money(sum.minor)) }),
            "notItemised" to totals.notItemised.minor.takeIf { it > 0 }?.let { money(it) },
            "days" to if (all) null else JSONArray(on.perDay(start, months.end(month) ?: maxOf(start, today)).map { money(it) }),
            "report" to if (!shown.reports || shown.of(Secret.SALARY) == See.GONE) null else json(
                "income" to money(m.earned, Secret.SALARY),
                "expected" to money(m.expected, Secret.SALARY),
                "sent" to money(m.sent),
                "saved" to money(m.saved),
                // A salary still expected isn't left over yet
                "left" to money(m.left - m.expected, Secret.SALARY),
                "top" to JSONArray(data.topPlaces(month, texts::title).map { json("name" to said(it.name), "spent" to money(it.money.minor), "count" to it.count) }),
            ),
        ).toString())
    }

    private fun now(): Record {
        val month = months.of(today)
        return Record("now", "now", json(
            "day" to "$today",
            "spent" to money(data.monthMoney(month, today).spent),
            "spentToday" to money(lines.filter { it.day == today }.totals(month, months, core).spent.minor),
            "looks" to data.looks(today).size,
            "pocket" to data.pocket(today, shown.hides)?.let { (a, has, spent) ->
                json(
                    "left" to money(a.free.minor), "aDay" to money(a.aDay.minor), "days" to a.days, "has" to money(has), "spent" to money(spent),
                    "over" to true.takeIf { !all && a.free.minor < 0 }, "shortOn" to a.shortOn?.takeIf { !all && a.days > 0 }?.toString(),
                )
            },
            "money" to held(),
        ).toString())
    }

    private fun held(): JSONObject? {
        if (shown.of(Secret.BALANCE) != See.SHOW) return money(0, Secret.BALANCE)?.let { json("total" to it) }
        val m = data.moneyNow(shown.away, today)
        return json(
            "total" to money(m.total),
            "lasts" to m.lasts,
            "cash" to if (data.checks.countedAt > 0) money(m.cash) else null,
            "saved" to (data.saved ?: data.savedCash)?.let { money(it) },
            "accounts" to JSONArray(m.held.sortedWith(compareBy({ -(it.balance?.now?.minor ?: -1) }, { it.account.id })).map {
                json("id" to it.account.id, "name" to said(texts.account(it.account.id)), "balance" to it.balance?.now?.minor?.let { b -> money(b) }, "at" to it.balance?.at?.toEpochMilli())
            }),
        )
    }

    /** Only accounts with an entry that's here, by the name it has there: nothing then tells of one you hide (R75). */
    private fun names(): Record {
        val used = lines.map { it.accountId }.toSet()
        return Record("names", "names", json(
            "categories" to JSONArray(data.categories.filter { it.deletedAt == null }.map { json("id" to it.id, "name" to said(texts.category(it)), "key" to it.builtInKey, "colour" to it.colour) }),
            "accounts" to JSONArray(data.accounts.filter { it.id in used }.map { json("id" to it.id, "name" to said(texts.accountShort(it.id))) }),
            "events" to JSONArray(data.events.sortedBy { it.id }.map { json("id" to it.id, "name" to said(it.name)) }),
        ).toString())
    }

    /** What's on dots. It doesn't tell of what isn't there at all, nor of an account you hide: the phone doesn't either. */
    private fun look() = Record("look", "look", json(
        "lang" to lang.name.lowercase(), "accent" to accent.name.lowercase(),
        "salary" to true.takeIf { shown.of(Secret.SALARY) == See.DOTS }, "balance" to true.takeIf { shown.of(Secret.BALANCE) == See.DOTS }, "all" to true.takeIf { all },
    ).toString())
}

/** An array of objects as a list. */
internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).map(::getJSONObject)
