package io.github.wahidalways.takakothay.ui

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.PaydayAnswer
import io.github.wahidalways.takakothay.core.about
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.Secret
import java.time.LocalDate

// The payday answer (R29, R30, R50, R51): Home's top half (design/mockups/home-b-instrument: track, short) and what it
// opens. "Can I afford it?" is a sheet with the pad, where the mockup redraws the band under it (my call).

/** "Safe to spend today", how long the money lasts, and what the figures leave out. [onBills] while you have no bills yet. */
@Composable
fun PaydayBand(a: PaydayAnswer, held: List<Held>, texts: EntryTexts, onBills: (() -> Unit)?, onHow: () -> Unit) = Column(Modifier.fillMaxWidth().background(Band.back).padding(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 16.dp)) {
    val body = MaterialTheme.typography.bodyMedium
    Text(stringResource(if (a.days > 0) R.string.safe_today else R.string.free_to_spend), color = Band.ink2, style = body)
    FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.Bottom) {
        MoneyFigure(if (a.days > 0) a.perDay else a.free, colour = Band.ink, unit = Band.ink2, size = 64.sp, exact = false)
        if (a.days > 0) Text(stringResource(R.string.a_day), Modifier.padding(bottom = 4.dp), Band.ink2)
    }
    val short = a.shortOn
    val until = a.until.shortText(lang)
    if (a.days == 0L) Text(stringResource(if (a.late) R.string.salary_late else R.string.payday_today, until), Modifier.padding(top = 12.dp), Band.ink, style = body)
    else {
        FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Row(Modifier.background(Band.ink.copy(alpha = 0.08f), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                if (short == null) Glyph(R.drawable.ic_check, null, Modifier.size(16.dp), Band.ink)
                Text(stringResource(if (short == null) R.string.on_track else R.string.running_short), color = if (short == null) Band.ink else Band.short, fontWeight = FontWeight.Medium, style = body)
            }
            Text(days(if (a.salary) R.plurals.days_to_payday else R.plurals.days_to_end, a.days, until), color = Band.ink2, style = body)
        }
        Text(
            if (short == null) stringResource(if (a.salary) R.string.left_payday else R.string.left_end, a.left.about().text(lang)) else stringResource(R.string.short_by, a.left.about().text(lang), short.shortText(lang)),
            Modifier.fillMaxWidth().padding(top = 16.dp), if (short == null) Band.ink else Band.short, textAlign = TextAlign.End, fontWeight = FontWeight.Medium, style = body,
        )
        MoneyLine(a)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
            Text(stringResource(R.string.today), color = Band.ink2, style = MaterialTheme.typography.bodySmall)
            Text(if (a.salary) stringResource(R.string.payday) else until, color = Band.ink2, style = MaterialTheme.typography.bodySmall)
        }
    }
    val today = a.today
    val old = held.filter { it.account.forSpending && it.stale(today) != null }
    val note = when (old.size) {
        0 -> null
        1 -> days(R.plurals.old_balance, old[0].stale(today) ?: 0, texts.accountShort(old[0].account.id), nameFirst = true)
        else -> stringResource(R.string.old_balances, old.size.toLong().lakh(lang))
    }
    if (note != null) Text(note, Modifier.padding(top = 12.dp), Band.ink2, style = body)
    if (a.dues.isNotEmpty()) Text(
        pluralStringResource(R.plurals.kept_for_bills, a.dues.size, Money(a.dues.sumOf { it.bill.amount.minor }).text(lang), a.dues.size.toLong().lakh(lang)), Modifier.padding(top = if (note == null) 12.dp else 2.dp), Band.ink2, style = body,
    )
    BandLink(R.string.how_worked, onHow)
    if (onBills != null) BandLink(R.string.no_bills_yet, onBills)
}

@Composable
private fun BandLink(@StringRes text: Int, onTap: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    Text(stringResource(text), Modifier.weight(1f, fill = false), Band.ink, style = MaterialTheme.typography.bodyMedium)
    Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), Band.ink2)
}

/** "4 days to payday, Thu 24 Dec", or with [nameFirst] a name before the number. */
@Composable
private fun days(@PluralsRes text: Int, n: Long, other: String, nameFirst: Boolean = false): String =
    n.lakh(lang).let { if (nameFirst) pluralStringResource(text, n.toInt(), other, it) else pluralStringResource(text, n.toInt(), it, other) }

/** `.run`: the money from today to payday at your pace, a tick a day and a step down where a bill is due. Where it runs out the line turns red. The words above say it, so TalkBack skips this. */
@Composable
private fun MoneyLine(a: PaydayAnswer) = Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(88.dp)) {
    val dot = 4.dp.toPx()
    val foot = size.height - 8.dp.toPx()
    val top = dot
    fun x(day: Float) = dot + (size.width - 2 * dot) * day / a.days
    // What's late is as good as gone
    val start = a.left(0, -1).coerceAtLeast(0)
    fun y(minor: Long) = if (start == 0L) foot else foot - (foot - top) * minor.coerceAtLeast(0) / start
    drawLine(Band.ink2.copy(alpha = 0.6f), Offset(x(0f), foot), Offset(x(a.days.toFloat()), foot), 1.dp.toPx())
    for (d in 0..a.days) {
        val ends = d == 0L || d == a.days
        drawLine(if (ends) Band.acc else Band.ink2.copy(alpha = 0.6f), Offset(x(d.toFloat()), foot), Offset(x(d.toFloat()), foot + (if (ends) 8.dp else 4.dp).toPx()), (if (ends) 2.dp else 1.dp).toPx())
    }
    var at = Offset(x(0f), y(start))
    fun to(day: Float, minor: Long) = Offset(x(day), y(minor)).also { drawLine(Band.acc, at, it, 2.dp.toPx()); at = it }
    drawCircle(Band.acc, dot, at)
    if (start > 0) for (d in 0 until a.days) {
        val now = a.left(d, d)
        to(d.toFloat(), now)
        val next = a.left(d + 1, d)
        if (now < 0) break
        if (next < 0) { to(d + now.toFloat() / (now - next), 0); break }
        to(d + 1f, next)
    }
    if (a.left.minor < 0) drawLine(Band.short, at, Offset(x(a.days.toFloat()), foot), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
    drawCircle(if (a.left.minor < 0) Band.short else Band.acc, dot, at)
}

/** `.afford` (R51) */
@Composable
fun CanIAfford(onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colours.card).clickable(role = Role.Button, onClick = onTap).heightIn(min = 52.dp).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Glyph(R.drawable.ic_calc, null, Modifier.size(20.dp))
    Text(stringResource(R.string.afford), Modifier.weight(1f))
    Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
}

/** Type an amount and see the answer as if you'd spent it (R51). Nothing is saved. */
@Composable
fun AffordSheet(a: PaydayAnswer, onClose: () -> Unit) {
    var minor by rememberSaveable { mutableStateOf(0L) }
    Sheet(onClose, foot = { NumberPad({ minor = typeOn(minor, it) }, { minor = typeOn(minor, null) }) }) {
        SheetTitle(stringResource(R.string.afford))
        MoneyFigure(Money(minor), Modifier.padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, colour = if (minor == 0L) colours.ink3 else colours.ink)
        val after = a.after(Money(minor))
        val short = after.shortOn
        val left = after.left.about().text(lang)
        Text(
            when {
                minor == 0L -> stringResource(R.string.afford_type)
                short != null -> stringResource(R.string.afford_short, left, short.shortText(lang))
                else -> stringResource(if (a.salary) R.string.afford_yes else R.string.afford_yes_end, left)
            },
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, if (minor > 0 && short != null) colours.ink else colours.ink2, fontWeight = FontWeight.Medium.takeIf { minor > 0 },
        )
        Text(stringResource(R.string.afford_note), Modifier.padding(top = 4.dp, bottom = 8.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
    }
}

/** "How it's worked out" (R29): each account it counts, the bills it keeps money for, then what's done with the sum. A tap on an account opens its page, which has the switch. */
@Composable
fun HowSheet(a: PaydayAnswer, data: EntriesData, texts: EntryTexts, today: LocalDate, nav: Nav, onClose: () -> Unit) = Sheet(onClose) { answer ->
    val (counted, out) = data.held().partition { it.account.forSpending }
    fun open(h: Held) = answer { onClose(); nav.open(SettingsPlace(SettingsPage.ACCOUNT, h.account.id.toString())) }
    SheetTitle(stringResource(R.string.how_worked), Modifier.padding(bottom = 8.dp))
    counted.forEach { h ->
        val old = h.stale(today)
        Sum(texts.account(h.account.id), h.balance?.now, if (h.balance == null) stringResource(R.string.no_balance_yet) else old?.let { days(R.plurals.days_old, it, "") }, Secret.BALANCE) { open(h) }
    }
    if (data.accounts.any { it.kind == "cash" }) Sum(stringResource(R.string.cash_wallet), Money(data.checks.cashMinor.coerceAtLeast(0)), secret = Secret.BALANCE)
    a.dues.forEach { due -> Sum(due.bill.name, Money(-due.bill.amount.minor), dueText(due, today)) { answer { onClose(); nav.open(BillPlace(due.bill.id)) } } }
    HorizontalDivider(color = colours.rule)
    Sum(stringResource(R.string.free_to_spend), a.free, strong = true)
    if (a.days > 0) {
        Sum(days(R.plurals.over_days, a.days, ""), a.perDay, stringResource(R.string.safe_today))
        Sum(stringResource(R.string.your_pace), a.pace, stringResource(R.string.pace_detail))
    }
    if (out.isNotEmpty()) {
        Text(stringResource(R.string.left_out), Modifier.padding(top = 16.dp).semantics { heading() }, colours.ink3, style = MaterialTheme.typography.labelMedium)
        out.forEach { h -> Sum(texts.account(h.account.id), h.balance?.now, secret = Secret.BALANCE) { open(h) } }
    }
    Text(stringResource(R.string.how_note), Modifier.padding(top = 12.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Sum(name: String, money: Money?, small: String? = null, secret: Secret? = null, strong: Boolean = false, onTap: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().then(if (onTap == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onTap)).heightIn(min = 48.dp).padding(vertical = 6.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    val weight = if (strong) FontWeight.Medium else null
    Column(Modifier.weight(1f)) {
        Text(name, fontWeight = weight)
        if (small != null) Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
    }
    if (money != null) MoneyText(money, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = weight), secret = secret)
}
