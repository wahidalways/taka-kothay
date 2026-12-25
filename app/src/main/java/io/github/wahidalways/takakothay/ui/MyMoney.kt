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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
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
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** What you have, which Home leaves out: that's not what a month can spend (owner, 23 Dec). */
@Serializable
data object MoneyPlace : NavKey

/** One place your money is: [at] is when its figure is from. */
private class Kept(val name: String, val minor: Long?, val small: String?, val old: Boolean, val open: NavKey)

/** How much you have, where it is, who owes whom, and what each month left (R69, design/mockups/money-note). */
@Composable
fun MyMoneyScreen(data: EntriesData, senders: Map<String, Sender>, nav: Nav, onHide: (Boolean) -> Unit) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val held = data.held()
    val cash = data.checks.cashMinor.coerceAtLeast(0)
    val total = held.sumOf { it.balance?.now?.minor ?: 0 } + cash
    val owed = remember(data.lines) { data.lines.owed() }
    val lasts = remember(data, today) { data.lasts(total, today) }
    val secrets = LocalSecrets.current
    val away = Secret.BALANCE in secrets || LocalUnwarned.current
    AccountsAway { show ->
        val places = if (show != null) emptyList() else held.sortedByDescending { it.balance?.now?.minor ?: -1 }.map { h ->
            val stale = h.stale(today)
            Kept(
                texts.account(h.account.id), h.balance?.now?.minor,
                if (h.balance == null) stringResource(R.string.no_balance_yet) else if (stale != null) days(R.plurals.days_old, stale) else stringResource(R.string.as_of, on(h.balance.at, today, texts, time = true)),
                stale != null, SettingsPlace(SettingsPage.ACCOUNT, h.account.id.toString()),
            )
        } + listOfNotNull(if (data.accounts.any { it.kind == "cash" }) {
            Kept(stringResource(R.string.cash_wallet), cash, data.checks.countedAt.takeIf { it > 0 }?.let { stringResource(R.string.counted_on, on(Instant.ofEpochMilli(it), today, texts, time = false)) }, false, CountPlace)
        } else null)
        // The switch in Settings (R65). With everything hidden, Home's eye is the one that shows it
        NotePage(stringResource(R.string.my_money), null, nav, { if (Secret.ALL !in secrets) Eye(away, R.string.hide_balances, R.string.show_balances, Band.ink, nav, onHide) }, top = {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
                Text(stringResource(R.string.in_all), Modifier.padding(top = 4.dp), Band.ink2)
                MoneyFigure(Money(total), Modifier.padding(top = 8.dp), colour = Band.ink, unit = Band.ink2, size = 68.sp, exact = false, secret = Secret.BALANCE)
                // It would tell the total, so it's away with it
                if (show == null && lasts != null) Text(lastsText(lasts), Modifier.padding(top = 4.dp), Band.ink)
            }
        }) {
            item("where") {
                Column {
                    PartHead(stringResource(R.string.where_it_is))
                    if (show != null) PlainRow(stringResource(R.string.accounts_away), stringResource(R.string.hidden_tap), null, true, onTap = show)
                    else Places(places, nav)
                }
            }
            // Out of what's left to spend, so it has to be seen here (R38)
            if (owed.isNotEmpty()) item("owed") {
                Column {
                    Gap()
                    PartHead(stringResource(R.string.loans), stringResource(R.string.not_in_all))
                    owed.forEachIndexed { i, o ->
                        val lent = o.side == LoanSide.LENT
                        PlainRow(o.who, stringResource(if (lent) R.string.owed_to_you else R.string.you_owe), o.money.minor, i == 0, lead = {
                            Glyph(if (lent) R.drawable.ic_in else R.drawable.ic_out, null, Modifier.padding(end = 4.dp).size(18.dp), colours.accText)
                        }) { nav.open(SearchPlace(o.who, System.nanoTime())) }
                    }
                }
            }
            if (show == null) item("months") {
                Column {
                    Gap()
                    Months(data, texts, today, shown = away)
                }
            }
        }
    }
}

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
private fun Places(places: List<Kept>, nav: Nav) {
    val shades = listOf(colours.first, colours.second, colours.third)
    // The rows say it, so TalkBack skips this. One place alone needs no bar
    if (places.count { (it.minor ?: 0) > 0 } > 1) Row(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp).fillMaxWidth().height(16.dp), Arrangement.spacedBy(2.dp)) {
        places.forEachIndexed { i, p -> if ((p.minor ?: 0) > 0) Box(Modifier.weight(p.minor!!.toFloat()).widthIn(min = 4.dp).fillMaxHeight().background(shades.getOrElse(i) { colours.axis }).engraved()) }
    }
    places.forEachIndexed { i, p ->
        PlainRow(p.name, p.small, p.minor, i == 0, Secret.BALANCE, if (p.old) colours.short else colours.ink3, lead = {
            Box(Modifier.align(Alignment.Top).padding(top = 6.dp, end = 12.dp).size(10.dp).background(shades.getOrElse(i) { colours.axis }))
        }) { nav.open(p.open) }
    }
}

/** What each of the last months left, a bar a month, and the chosen one in figures. All of it would tell a hidden salary, so it's away with that (R42), unless it was just [shown] with the accounts. */
@Composable
private fun Months(data: EntriesData, texts: EntryTexts, today: LocalDate, shown: Boolean) {
    val now = data.months.of(today)
    val most = if (largeText) 3 else 6
    val months = remember(data, today, most) { data.lines.filter { it.hiddenAt == null }.map { data.months.of(it) }.filter { it <= now }.distinct().sortedDescending().take(most).reversed() }
    if (months.isEmpty()) return
    val reveal = LocalReveal.current
    var seen by remember { mutableStateOf(false) }
    if (LocalSecrets.current.hide(Secret.SALARY) && !shown && !seen) {
        PartHead(stringResource(R.string.left_each_month))
        PlainRow(stringResource(R.string.each_month), stringResource(R.string.hidden_tap), null, true) { reveal { seen = true } }
        return
    }
    val left = remember(data, months) { months.map { data.leftIn(it, today) } }
    // This month isn't over, so the last full one is the first to look at
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val at = months.indexOfFirst { it.toString() == chosen }.takeIf { it >= 0 } ?: months.indexOfLast { it < now }.coerceAtLeast(0)

    PartHead(stringResource(R.string.left_each_month), stringResource(R.string.in_thousands))
    val up = left.max().coerceAtLeast(0)
    val down = (-left.min()).coerceAtLeast(0)
    val each = 98.dp / (up + down).coerceAtLeast(1).toFloat()
    val word = with(LocalDensity.current) { 24.sp.toDp() }
    Row(Modifier.padding(horizontal = 24.dp).fillMaxWidth().selectableGroup()) {
        months.forEachIndexed { i, m ->
            val name = texts.month(m, today)
            val money = Money(left[i]).text(lang)
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (i == at) colours.acc.copy(alpha = 0.11f) else Color.Transparent)
                    .selectable(i == at, role = Role.Tab) { chosen = m.toString() }.padding(vertical = 6.dp).clearAndSetSemantics { contentDescription = "$name, $money" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val ink = if (i == at) colours.ink else colours.ink3
                val weight = if (i == at) FontWeight.Medium else null
                Column(Modifier.height(each * up.toFloat() + word), Arrangement.Bottom, Alignment.CenterHorizontally) {
                    Text(thousands(left[i]), color = ink, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = weight, maxLines = 1)
                    if (left[i] > 0) Bar(each * left[i].toFloat(), colours.first, open = m == now)
                }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(colours.ink3))
                Column(Modifier.height(each * down.toFloat())) { if (left[i] < 0) Bar(each * abs(left[i]).toFloat(), colours.second, open = m == now) }
                Text(m.month.text(lang), Modifier.padding(top = 4.dp), ink, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = weight, maxLines = 1)
            }
        }
    }
    val m = months[at]
    val money = remember(data, m) { data.monthMoney(m, today) }
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        val name = if (data.way == MonthWay.PAYDAY) texts.cycle(m, data.months, today) else texts.month(m, today)
        Text(if (m == now) stringResource(R.string.so_far, name) else name, fontWeight = FontWeight.Medium)
        Sum(stringResource(R.string.earned), Money(money.earned))
        Sum(stringResource(R.string.spent_and_sent), Money(-money.spent - money.sent))
        HorizontalDivider(color = colours.ink)
        Sum(stringResource(R.string.left_with_saved), Money(left[at]), strong = true)
    }
}

/** One month's bar, only hatched while the month is [open]. */
@Composable
private fun Bar(high: Dp, colour: Color, open: Boolean) = Spacer(
    Modifier.size(26.dp, high.coerceAtLeast(2.dp)).then(if (open) Modifier.engraved(colour).border(1.5.dp, colour) else Modifier.background(colour).engraved()),
)

/** "14.3" for Tk 14,300. */
@Composable
private fun thousands(minor: Long): String {
    val tenths = (minor / 10_000.0).roundToInt()
    val text = if (abs(tenths) >= 1000 || tenths % 10 == 0) "${tenths / 10}" else String.format(Locale.ROOT, "%.1f", tenths / 10.0)
    return text.replace('-', '−').let { if (lang == Lang.BN) it.toBanglaDigits() else it }
}

/** In place of every account while they're hidden: no bank, number or amount. */
@Composable
internal fun AllAccounts(onShow: () -> Unit) = Line(stringResource(R.string.all_accounts), stringResource(R.string.hidden_tap), onTap = onShow)
