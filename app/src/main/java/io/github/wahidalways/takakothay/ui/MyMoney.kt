package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** What you have, which Home leaves out: that's not what a month can spend (owner, 23 Dec). */
@Serializable
data object MoneyPlace : NavKey

/** One place your money is: [at] is when its figure is from. */
private class Kept(val name: String, val minor: Long?, val small: String?, val old: Boolean, val open: () -> Unit)

/** How much you have, where it is, and who owes whom (R69, design/mockups/money-note). [onReports] opens what each month left, unless they're out of sight (R72). When you type everything it's what you said you have, and [onHave] or [onSaved] says it. */
@Composable
fun MyMoneyScreen(data: EntriesData, senders: Map<String, Sender>, nav: Nav, onReports: (() -> Unit)?, onHave: (spend: Long, saved: Long) -> Unit, onSaved: (Long) -> Unit, onHide: (Boolean) -> Unit) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    // One you hide leaves no trace here, not even in the total: only Settings has it (R75)
    val away = LocalAway.current.ids
    val (hidden, held) = (if (data.own) emptyList() else data.held()).partition { it.account.id in away }
    val cash = data.checks.cashMinor.coerceAtLeast(0)
    val total = held.sumOf { it.balance?.now?.minor ?: 0 } + cash + (data.saved ?: data.savedCash ?: 0)
    val owed = data.owed
    // Some of it others gave you to send on (R77)
    val theirs = data.theirs
    val theirsMinor = theirs.sumOf { it.money.minor }
    val lasts = remember(data, today) { data.lasts(total - theirsMinor, today) }
    val secrets = LocalSecrets.current
    val dots = Secret.BALANCE in secrets || LocalUnwarned.current
    val spend = data.checks.countedAt > 0
    val empty = data.own && !spend && data.saved == null
    var typing by rememberSaveable { mutableStateOf(false) }
    // Null is not open, and then it's what's typed
    var pad by rememberSaveable { mutableStateOf<Long?>(null) }
    val padGuard = guard(Secret.BALANCE)
    if (typing) NowSheet({ typing = false }, onHave)
    pad?.let { PadSheet(it.takeIf { m -> m > 0 }, { m -> pad = m ?: 0 }, onSaved) { pad = null } }
    if (empty) return NotePage(stringResource(R.string.my_money), null, nav, {}, top = {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.now_title), Modifier.semantics { heading() }, Band.ink, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium)
            Way(R.drawable.ic_edit, R.string.now_type, Modifier.fillMaxWidth()) { typing = true }
        }
    }) {
        item("why") { Text(stringResource(R.string.now_why), Modifier.padding(24.dp), colours.ink2) }
        if (onReports != null) item("reports") { ReportsRow(onReports) }
    }
    val gone = gone(Secret.BALANCE)
    AccountsAway { show ->
        val places = if (data.own) listOf(
            Kept(stringResource(R.string.now_spend), cash.takeIf { spend }, stringResource(if (spend) R.string.now_spend_goes else R.string.now_none), false) { nav.open(CountPlace) },
            Kept(stringResource(R.string.now_saved), data.saved, stringResource(if (data.saved != null) R.string.now_saved_goes else R.string.now_none), false) { padGuard { pad = data.saved ?: 0 } },
        ) else if (show != null) emptyList() else held.sortedByDescending { it.balance?.now?.minor ?: -1 }.map { h ->
            val stale = h.stale(today)
            Kept(
                texts.account(h.account.id), h.balance?.now?.minor,
                if (h.balance == null) stringResource(R.string.no_balance_yet) else if (stale != null) days(R.plurals.days_old, stale) else stringResource(R.string.as_of, on(h.balance.at, today, texts, time = true)),
                stale != null,
            ) { nav.open(SettingsPlace(SettingsPage.ACCOUNT, h.account.id.toString())) }
        } + listOfNotNull(if (data.accounts.any { it.kind == "cash" }) {
            val at = data.checks.countedAt.takeIf { it > 0 }
            Kept(stringResource(R.string.cash_wallet), cash.takeIf { at != null }, if (at == null) stringResource(R.string.cash_uncounted) else if (data.checks.cashMinor < 0) stringResource(R.string.cash_count_now) else at.let { stringResource(R.string.counted_on, on(Instant.ofEpochMilli(it), today, texts, time = false)) }, false) { nav.open(CountPlace) }
        } else null, data.savedCash?.takeIf { show == null }?.let { at -> Kept(stringResource(R.string.cash_saved), at, stringResource(R.string.cash_saved_small), false) { padGuard { pad = at } } })
        // The switch in Settings (R65). With everything hidden, Home's eye is the one that shows it
        NotePage(stringResource(R.string.my_money), null, nav, { if (Secret.ALL !in secrets && !gone) Eye(dots, R.string.hide_balances, R.string.show_balances, Band.ink, nav, onHide) }, top = {
            if (gone) Spacer(Modifier.height(4.dp))
            else Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
                Text(stringResource(R.string.in_all), Modifier.padding(top = 4.dp), Band.ink2)
                // Showing the accounts doesn't show the total: only its own tap or the eye does (owner, 27 Dec)
                CompositionLocalProvider(LocalSecrets provides if (dots) secrets + Secret.BALANCE else secrets) {
                    MoneyFigure(Money(total), Modifier.padding(top = 8.dp), colour = Band.ink, unit = Band.ink2, size = 68.sp, exact = false, secret = Secret.BALANCE)
                }
                if (theirs.isNotEmpty() && !dots) Text(stringResource(R.string.among_theirs, Money(theirsMinor).text(lang), whose(theirs)), Modifier.padding(top = 4.dp), Band.ink)
                // It would tell the total, so it's away with it
                if (!dots && Secret.ALL !in secrets && hidden.isEmpty() && lasts != null) Text(lastsText(lasts), Modifier.padding(top = 4.dp), Band.ink)
            }
        }) {
            if (gone) item("gone") { Text(stringResource(R.string.gone_said), Modifier.padding(24.dp), colours.ink2) }
            else item("where") {
                Column {
                    PartHead(stringResource(R.string.where_it_is))
                    if (show != null) PlainRow(stringResource(R.string.accounts_away), stringResource(R.string.hidden_tap), null, true, onTap = show)
                    else Places(places)
                }
            }
            // Out of what's left to spend, so it has to be seen here (R38)
            if (owed.isNotEmpty()) item("owed") {
                Column {
                    Gap()
                    // What you hold for someone is in the total, and only a loan isn't
                    PartHead(stringResource(if (theirs.isEmpty()) R.string.loans else R.string.give_take), if (theirs.isEmpty() && !gone) stringResource(R.string.not_in_all) else null)
                    owed.forEachIndexed { i, o ->
                        val lent = o.side == LoanSide.LENT
                        PlainRow(o.who ?: stringResource(R.string.no_name), stringResource(if (lent) R.string.owed_to_you else if (o.side == LoanSide.HELD) R.string.held_you else R.string.you_owe), o.money.minor, i == 0, lead = {
                            Glyph(if (lent) R.drawable.ic_in else R.drawable.ic_out, null, Modifier.padding(end = 4.dp).size(18.dp), colours.accText)
                        }) { nav.open(LoanPlace(o.id)) }
                    }
                }
            }
            if (onReports != null) item("reports") {
                Column {
                    Gap()
                    ReportsRow(onReports)
                }
            }
        }
    }
}

@Composable
private fun ReportsRow(onTap: () -> Unit) = PlainRow(stringResource(R.string.reports), stringResource(R.string.reports_yours).takeIf { LocalHasPin.current }, null, true, lead = { Glyph(R.drawable.ic_lock, null, Modifier.padding(end = 10.dp).size(22.dp), colours.accText) }, onTap = onTap)

/** "About 2 months at what you spend", or in days when it's less than one. */
@Composable
private fun lastsText(days: Long): String = if (days < 30) pluralStringResource(R.plurals.lasts_days, days.toInt(), days.lakh(lang))
else ((days + 15) / 30).let { pluralStringResource(R.plurals.lasts_months, it.toInt(), it.lakh(lang)) }

/** "today, 9:10 am", "yesterday" or "Tue 22 Dec". */
@Composable
private fun on(at: Instant, today: LocalDate, texts: EntryTexts, time: Boolean): String = when (val day = at.dhakaDate()) {
    today -> if (time) stringResource(R.string.on_today_at, at.dhakaTime().text(lang)) else stringResource(R.string.on_today)
    today.minusDays(1) -> stringResource(R.string.on_yesterday)
    else -> texts.day(day, today)
}

/** One bar of where it all is, and each place under it by the same colour. */
@Composable
private fun Places(places: List<Kept>) {
    val shades = listOf(colours.first, colours.second, colours.third)
    // The rows say it, so TalkBack skips this. One place alone needs no bar
    if (places.count { (it.minor ?: 0) > 0 } > 1) Row(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp).fillMaxWidth().height(16.dp), Arrangement.spacedBy(2.dp)) {
        places.forEachIndexed { i, p -> if ((p.minor ?: 0) > 0) Box(Modifier.weight(p.minor!!.toFloat()).widthIn(min = 4.dp).fillMaxHeight().background(shades.getOrElse(i) { colours.rest }).engraved()) }
    }
    places.forEachIndexed { i, p ->
        PlainRow(p.name, p.small, p.minor, i == 0, Secret.BALANCE, if (p.old) colours.short else colours.ink3, lead = {
            Box(Modifier.align(Alignment.Top).padding(top = 6.dp, end = 12.dp).size(10.dp).background(shades.getOrElse(i) { colours.rest }))
        }) { p.open() }
    }
}

/** One month's bar, only hatched while the month is [open]. */
@Composable
internal fun Bar(high: Dp, colour: Color, open: Boolean) = Spacer(
    Modifier.size(26.dp, high.coerceAtLeast(2.dp)).then(if (open) Modifier.engraved(colour).border(1.5.dp, colour) else Modifier.background(colour).engraved()),
)

/** "14.3" for Tk 14,300. */
@Composable
internal fun thousands(minor: Long): String {
    val tenths = (minor / 10_000.0).roundToInt()
    val text = if (abs(tenths) >= 1000 || tenths % 10 == 0) "${tenths / 10}" else String.format(Locale.ROOT, "%.1f", tenths / 10.0)
    return text.replace('-', '−').let { if (lang == Lang.BN) it.toBanglaDigits() else it }
}

/** In place of every account while they're hidden: no bank, number or amount. */
@Composable
internal fun AllAccounts(onShow: () -> Unit) = Line(stringResource(R.string.all_accounts), stringResource(if (gone(Secret.BALANCE)) R.string.hidden else R.string.hidden_tap), onTap = onShow)
