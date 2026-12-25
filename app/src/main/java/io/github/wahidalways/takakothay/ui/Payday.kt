package io.github.wahidalways.takakothay.ui

import androidx.annotation.PluralsRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthMoney
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.Part
import io.github.wahidalways.takakothay.core.PaydayAnswer
import io.github.wahidalways.takakothay.core.about
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.Secret
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

// The payday answer (R29, R30, R50, R51): Home's figure (design/mockups/home-note-colours) and what it
// opens, and "Can I afford it?" (design/mockups/afford-note).

/** Your pocket money still left, in one figure, what that is a day, and how much of the [pocket] is used (R29, owner 25 Dec). [spent] is what of it you spent, and [gone] how much of the month is behind you. A tap shows how it came to that. When the month looks tight, a line says so. */
@Composable
fun PocketLeft(a: PaydayAnswer, pocket: Long, spent: Long, gone: Float?, onHow: () -> Unit) = Column(Modifier.clickable(onClickLabel = stringResource(R.string.how_see), role = Role.Button, onClick = onHow).padding(horizontal = 24.dp)) {
    val body = MaterialTheme.typography.bodyLarge
    val over = a.free.minor < 0
    // Beside the figure while there's room (Q8)
    val beside = a.days > 0 && !over && !largeText
    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Text(stringResource(if (over) R.string.over_by else R.string.pocket_left), Modifier.weight(1f, fill = false), Band.ink2, style = body)
        Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), Band.ink2)
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        MoneyFigure(Money(abs(a.free.minor)), Modifier.weight(1f), colour = if (over) Band.short else Band.ink, unit = Band.ink2, size = 68.sp, exact = false)
        if (beside) Column(horizontalAlignment = Alignment.End) {
            VeilText(null, color = Band.ink, style = MaterialTheme.typography.titleLarge) { it.of(a.perDay.text(lang)) }
            Text(days(R.plurals.a_day_more, a.days), color = Band.ink2, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (a.days == 0L) Text(stringResource(if (a.late) R.string.salary_late else R.string.payday_today, a.until.shortText(lang)), Modifier.padding(top = 4.dp), Band.ink2, style = body)
    else if (!beside) VeilText(null, Modifier.padding(top = 4.dp), Band.ink2, body) { if (over) days(R.plurals.days_to_end, a.days, "") else days(R.plurals.a_day_for, a.days, it.of(a.perDay.text(lang))) }
    tight(a)?.let { Text(it, Modifier.padding(top = 8.dp), Band.short, style = body) }
    if (pocket <= 0) return@Column
    PocketBand(a, pocket, spent, gone)
}

/** How much of the [pocket] is used, as a band and in words, with [more] on top of it. */
@Composable
private fun PocketBand(a: PaydayAnswer, pocket: Long, spent: Long, gone: Float?, more: Long = 0) {
    // Bills still due and money not sorted are off what's left too
    val used = pocket - a.free.minor
    WovenBand(used.toFloat() / pocket, gone, if (a.free.minor < 0) Band.short else Band.ink, Modifier.padding(top = if (gone == null) 4.dp else 8.dp, bottom = 6.dp), more.toFloat() / pocket)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        VeilText(null, Modifier.padding(end = 12.dp), Band.ink, MaterialTheme.typography.bodyMedium) { stringResource(if (used == spent) R.string.spent_this else R.string.gone_this, it.of(Money(used).text(lang))) }
        VeilText(null, color = Band.ink2, style = MaterialTheme.typography.bodyMedium) { stringResource(R.string.out_of, it.of(Money(pocket).text(lang))) }
    }
}

/** "At your pace, about Tk 800 short by the end of the month", or nothing while the money lasts. */
@Composable
private fun tight(a: PaydayAnswer): String? {
    val left = a.left.about().text(lang)
    val short = a.shortOn
    return if (a.days == 0L) null else if (a.free.minor < 0) stringResource(R.string.over_end, left) else short?.let { stringResource(R.string.short_by, left, it.shortText(lang)) }
}

/** "8 days left this month", or with the [other] thing it names. */
@Composable
internal fun days(@PluralsRes text: Int, n: Long, other: String = ""): String = pluralStringResource(text, n.toInt(), n.lakh(lang), other)

/** `.run`: the money from today to the month's end at your pace, a tick a day and a step down where a bill is due. Where it runs out the line turns amber. The words above say it, so TalkBack skips this. */
@Composable
private fun MoneyLine(a: PaydayAnswer) {
    val acc = Band.acc
    Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(88.dp)) {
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
            drawLine(if (ends) acc else Band.ink2.copy(alpha = 0.6f), Offset(x(d.toFloat()), foot), Offset(x(d.toFloat()), foot + (if (ends) 8.dp else 4.dp).toPx()), (if (ends) 2.dp else 1.dp).toPx())
        }
        var at = Offset(x(0f), y(start))
        fun to(day: Float, minor: Long) = Offset(x(day), y(minor)).also { drawLine(acc, at, it, 2.dp.toPx()); at = it }
        drawCircle(acc, dot, at)
        if (start > 0) for (d in 0 until a.days) {
            val now = a.left(d, d)
            to(d.toFloat(), now)
            val next = a.left(d + 1, d)
            if (now < 0) break
            if (next < 0) { to(d + now.toFloat() / (now - next), 0); break }
            to(d + 1f, next)
        }
        if (a.left.minor < 0) drawLine(Band.short, at, Offset(x(a.days.toFloat()), foot), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
        drawCircle(if (a.left.minor < 0) Band.short else acc, dot, at)
    }
}

/**
 * Type a price and see the month as if you'd paid it (R51, design/mockups/afford-note). [pocket] and [spent] are Home's own.
 * [kept] names what's set aside already. [aside] is what you planned to save, and [spare] how much of it a price could
 * still take: nothing while your salary is hidden, or trying amounts would tell it (R42).
 */
@Composable
fun AffordSheet(a: PaydayAnswer, pocket: Long, spent: Long, kept: List<String>, aside: Long, spare: Long, onClose: () -> Unit) {
    var minor by rememberSaveable { mutableStateOf(0L) }
    val after = a.after(Money(minor))
    val gone = (-after.free.minor).coerceAtLeast(0)
    val saving = minor > 0 && gone in 1..spare
    Sheet(onClose, foot = { NumberPad({ minor = typeOn(minor, it) }, { minor = typeOn(minor, null) }, bare = true) }, head = { answer ->
        NoteTop(0) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.afford), Modifier.weight(1f).semantics { heading() }, Band.ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                IconButton({ answer(onClose) }) { Glyph(R.drawable.ic_close, stringResource(R.string.close_it), Modifier.size(22.dp), Band.ink) }
            }
            Row(Modifier.padding(horizontal = 24.dp).heightIn(min = 80.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) { TypedOnNote(minor) }
            Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 10.dp)) {
                if (pocket > 0) {
                    val used = ((pocket - a.free.minor).toFloat() / pocket).coerceIn(0f, 1f)
                    val more = (minor.toFloat() / pocket).coerceAtMost(1f - used)
                    // Its room is kept, so the band doesn't jump at the first digit
                    Text(
                        stringResource(R.string.afford_this), Modifier.alpha(if (more > 0) 1f else 0f).clearAndSetSemantics {}.layout { text, room ->
                            val p = text.measure(room.copy(minWidth = 0))
                            layout(room.maxWidth, p.height) { p.place((room.maxWidth * (used + more / 2) - p.width / 2).toInt().coerceIn(0, (room.maxWidth - p.width).coerceAtLeast(0)), 0) }
                        }, Band.short, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                    )
                    PocketBand(a, pocket, spent, null, minor)
                }
            }
        }
    }) {
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 14.dp)) {
            val left = after.left.about().text(lang)
            val short = after.shortOn
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    stringResource(if (minor == 0L) R.string.afford_price else if (gone > 0) R.string.afford_no else if (short != null) R.string.afford_tight else R.string.afford_yes),
                    color = if (minor == 0L) colours.ink else if (short == null) colours.accText else colours.short, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium,
                )
                Text(
                    when {
                        minor == 0L -> stringResource(R.string.afford_type)
                        // Only its own share: what you were over by before isn't this price's doing
                        gone > 0 -> stringResource(if (saving) R.string.afford_no_saved else R.string.afford_no_short, Money(minOf(gone, minor)).text(lang))
                        short != null -> stringResource(R.string.afford_short, left, short.shortText(lang))
                        else -> stringResource(R.string.afford_yes_end, left)
                    }, Modifier.padding(top = 2.dp, bottom = 8.dp),
                )
            }
            fun Money.orNone() = Money(this.minor.coerceAtLeast(0))
            Change(stringResource(R.string.pocket_left), a.free.orNone(), after.free.orNone().takeIf { minor > 0 })
            if (saving) (aside - (-a.free.minor).coerceAtLeast(0)).let { Change(stringResource(R.string.afford_saving), Money(it), Money(aside - gone)) }
            else Change(days(R.plurals.a_day_more, a.days).replaceFirstChar(Char::uppercase), a.perDay, after.perDay.takeIf { minor > 0 })
            HorizontalDivider(color = colours.rule)
            val set = if (gone > 0) kept - stringResource(R.string.savings) else kept
            Text(
                if (minor == 0L || set.isEmpty()) stringResource(R.string.afford_note) else stringResource(R.string.afford_kept, set.joinToString(", ")),
                Modifier.padding(vertical = 8.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** One figure [now], and what it would be [then]. */
@Composable
private fun Change(name: String, now: Money, then: Money?) {
    HorizontalDivider(color = colours.rule)
    val figures = @Composable {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (then != null) {
                Text(now.text(lang), color = colours.ink2)
                Glyph(R.drawable.ic_then, stringResource(R.string.afford_this), Modifier.size(18.dp), colours.ink2)
            }
            // As wide as most, so the arrows stand in one line
            Text((then ?: now).text(lang), Modifier.widthIn(min = 64.dp), fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End)
        }
    }
    val row = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.heightIn(min = 42.dp).padding(vertical = 6.dp)
    // Under its name in large text (Q8)
    if (largeText) Column(row) { Text(name); figures() }
    else Row(row, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Text(name, Modifier.weight(1f)); figures() }
}

/** "How it's worked out" (R29): what you earned, each thing that comes off it, and where it's heading. [onBills] while you have no bills yet. */
@Composable
fun HowSheet(a: PaydayAnswer, m: MonthMoney, plan: MonthPlan?, parts: List<Pair<String, Part>>, today: LocalDate, nav: Nav, month: YearMonth, onPlan: () -> Unit, onBills: (() -> Unit)?, onClose: () -> Unit) = Sheet(onClose) { answer ->
    SheetTitle(stringResource(R.string.how_worked), Modifier.padding(bottom = 8.dp))
    // Each opens what adds up to it, in this month alone
    fun list(filter: Filter) = { answer { onClose(); nav.entries(EntriesView(filter = filter.copy(time = When.MONTH, month = month))) } }
    val toPlan = { answer { onClose(); onPlan() } }
    val byIncome = m.income > 0 && Secret.SALARY !in LocalSecrets.current
    val aside = m.aside(plan)
    if (byIncome) {
        if (m.earned > 0 || m.expected == 0L) Sum(stringResource(R.string.earned), Money(m.earned), stringResource(R.string.earned_detail), onTap = list(Filter(kinds = setOf(CountAs.IN))))
        if (m.expected > 0) Sum(stringResource(R.string.salary_expected), Money(m.expected), stringResource(R.string.salary_expected_detail))
        if (aside > 0) Sum(stringResource(R.string.to_save), Money(-aside), if (m.saved > 0) stringResource(R.string.saved_of_it, Money(m.saved).text(lang)) else null, onTap = toPlan)
    } else Sum(stringResource(R.string.month_limit), Money(plan?.minor ?: 0), onTap = toPlan)
    a.dues.forEach { due -> Sum(due.bill.name, Money(-due.bill.amount.minor), dueText(due, today)) { answer { onClose(); nav.open(BillPlace(due.bill.id)) } } }
    if (a.daily.isNotEmpty()) Sum(stringResource(R.string.daily_left), Money(-a.daily.values.sum()), days(R.plurals.daily_days, a.daily.size.toLong(), ""))
    // Its fees too, which no list of what you spent has
    Sum(stringResource(R.string.spent_so_far), Money(-m.spent)) { answer { onClose(); nav.open(WentPlace(month.toString())) } }
    if (m.sent > 0) Sum(stringResource(R.string.sent_not_sorted), Money(-m.sent), stringResource(R.string.sent_not_sorted_detail), onTap = list(Filter(waiting = Direction.OUT)))
    parts.forEach { (name, part) -> if (part.kept > 0) Sum(name, Money(-part.kept), stringResource(R.string.kept_for)) }
    HorizontalDivider(color = colours.rule)
    Sum(stringResource(R.string.pocket_left), a.free, strong = true)
    if (a.days > 0) {
        Sum(days(R.plurals.over_days, a.days), a.perDay)
        Sum(stringResource(R.string.your_pace), a.pace, stringResource(R.string.pace_detail))
        val left = a.left.about().text(lang)
        val tight = tight(a)
        // On the band's own colours, which the line is drawn in
        Column(Modifier.fillMaxWidth().padding(top = 8.dp).background(Band.back, RoundedCornerShape(16.dp)).padding(16.dp)) {
            Text(
                tight ?: if (byIncome && aside > 0) stringResource(R.string.left_end_saved, left, Money(aside).text(lang)) else stringResource(R.string.left_end, left),
                color = if (tight == null) Band.ink else Band.short, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            )
            // Nothing left to draw once it's over
            if (a.free.minor >= 0) {
                MoneyLine(a)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.today), color = Band.ink2, style = MaterialTheme.typography.bodySmall)
                    Text(a.until.minusDays(1).shortText(lang), color = Band.ink2, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    if (onBills != null) QuietButton(stringResource(R.string.no_bills_yet), Modifier.padding(top = 4.dp)) { answer { onClose(); onBills() } }
    Text(stringResource(R.string.how_note), Modifier.padding(top = 12.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun Sum(name: String, money: Money?, small: String? = null, strong: Boolean = false, onTap: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().then(if (onTap == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onTap)).heightIn(min = 48.dp).padding(vertical = 6.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    val weight = if (strong) FontWeight.Medium else null
    Column(Modifier.weight(1f)) {
        Text(name, fontWeight = weight)
        if (small != null) Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
    }
    if (money != null) MoneyText(money, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = weight))
    // The room stays, so the amounts line up
    if (onTap != null) Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3) else Spacer(Modifier.size(16.dp))
}
