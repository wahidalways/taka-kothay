package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthMoney
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.PaydayAnswer
import io.github.wahidalways.takakothay.core.about
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.HomeFirst
import io.github.wahidalways.takakothay.data.Secret
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

// The payday answer (R29, R30, R50, R51): Home's top half (design/mockups/home-b-instrument: track, short) and what it
// opens. "Can I afford it?" is a sheet with the pad, where the mockup redraws the band under it (my call).

/** What's left to spend this month, in one figure, what that is a day, and what [today] took. A tap anywhere shows how it came to that. When the month looks tight, a second line says so; the rest is in [HowSheet]. With your salary hidden it's only here when it goes by your own limit (R42). */
@Composable
fun PaydayBand(a: PaydayAnswer, plan: MonthPlan?, today: Money, hint: Boolean, onPick: () -> Unit, onHow: () -> Unit) = Column(Modifier.fillMaxWidth().background(Band.back).clickable(onClickLabel = stringResource(R.string.how_see), onClick = onHow).padding(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 24.dp)) {
    val body = MaterialTheme.typography.bodyMedium
    val over = a.free.minor < 0
    BandTitle(if (!over) R.string.left_to_spend else if (plan != null) R.string.over_by else R.string.over_income, hint, onPick)
    MoneyFigure(Money(abs(a.free.minor)), Modifier.padding(top = 4.dp), colour = if (over) Band.short else Band.ink, unit = Band.ink2, size = 64.sp, exact = false)
    if (a.days == 0L) Text(stringResource(if (a.late) R.string.salary_late else R.string.payday_today, a.until.shortText(lang)), Modifier.padding(top = 4.dp), Band.ink, style = body)
    else VeilText(null, Modifier.padding(top = 4.dp), Band.ink2, body) { if (over) days(R.plurals.days_to_end, a.days, "") else days(R.plurals.a_day_for, a.days, it.of(a.perDay.text(lang))) }
    if (a.days > 0) Text(if (today.minor > 0) stringResource(R.string.today_spent, today.text(lang)) else stringResource(R.string.today_none), Modifier.padding(top = 2.dp), Band.ink2, style = body)
    tight(a)?.let { Text(it, Modifier.padding(top = 12.dp), Band.short, style = body.copy(fontWeight = FontWeight.Medium)) }
    BandLink(R.string.how_see, onHow)
}

/** "At your pace, about Tk 800 short by the end of the month", or nothing while the money lasts. */
@Composable
private fun tight(a: PaydayAnswer): String? {
    val left = a.left.about().text(lang)
    val short = a.shortOn
    return if (a.days == 0L) null else if (a.free.minor < 0) stringResource(R.string.over_end, left) else short?.let { stringResource(R.string.short_by, left, it.shortText(lang)) }
}

/** What the band's figure is, and the tap that shows another first (R71). The [hint] says so, the first time. */
@Composable
internal fun BandTitle(@StringRes text: Int, hint: Boolean, onPick: () -> Unit) = Column(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = stringResource(R.string.home_first), role = Role.Button, onClick = onPick).heightIn(min = 48.dp), Arrangement.Center,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(text), Modifier.weight(1f, fill = false), Band.ink2, style = MaterialTheme.typography.bodyMedium)
        Glyph(R.drawable.ic_down, null, Modifier.size(18.dp), Band.ink2)
    }
    if (hint) Text(stringResource(R.string.home_hint), color = Band.acc, style = MaterialTheme.typography.bodySmall)
}

/** All you have, as My money counts it, with how old its oldest balance is (R71). It hides by the same rules. */
@Composable
internal fun TotalBand(data: EntriesData, hint: Boolean, onPick: () -> Unit, onOpen: () -> Unit) = Column(Modifier.fillMaxWidth().background(Band.back).padding(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 24.dp)) {
    BandTitle(R.string.first_total, hint, onPick)
    val total = data.total()
    val secrets = LocalSecrets.current
    if (total == null) Text(stringResource(R.string.no_total), Modifier.padding(vertical = 4.dp), Band.ink, style = MaterialTheme.typography.bodyMedium)
    else CompositionLocalProvider(LocalSecrets provides if (LocalUnwarned.current) secrets + Secret.BALANCE else secrets) {
        MoneyFigure(total, Modifier.padding(top = 4.dp), colour = Band.ink, unit = Band.ink2, size = 64.sp, exact = false, secret = Secret.BALANCE)
        data.held().mapNotNull { it.balance?.at }.minOrNull()?.let {
            Text(stringResource(R.string.oldest_balance, shortDay(it.toEpochMilli())), Modifier.padding(top = 4.dp), Band.ink2, style = MaterialTheme.typography.bodyMedium)
        }
    }
    BandLink(R.string.my_money, onOpen)
}

/** "What should Home show first?" (R71). Without [canLast], what's left needs a limit from you first. */
@Composable
internal fun FirstSheet(now: HomeFirst, canLast: Boolean, hidden: Boolean, onClose: () -> Unit, onPick: (HomeFirst) -> Unit) = Sheet(onClose) { answer ->
    SheetTitle(stringResource(R.string.home_first), Modifier.padding(bottom = 8.dp))
    Column(Modifier.selectableGroup()) {
        HomeFirst.entries.forEachIndexed { i, first ->
            if (i > 0) HorizontalDivider(color = colours.rule)
            val (text, small) = when (first) {
                HomeFirst.LEFT -> R.string.first_left to if (canLast) R.string.first_left_small else R.string.first_left_limit
                HomeFirst.SPENT -> R.string.spent_so_far to R.string.first_spent_small
                HomeFirst.TOTAL -> R.string.first_total to if (hidden) R.string.first_total_hidden else R.string.in_all
            }
            Answer(stringResource(text), stringResource(small), first == now) { answer { onClose(); onPick(first) } }
        }
    }
}

@Composable
private fun BandLink(@StringRes text: Int, onTap: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    Text(stringResource(text), Modifier.weight(1f, fill = false), Band.ink, style = MaterialTheme.typography.bodyMedium)
    Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), Band.ink2)
}

/** "8 days left this month", or with the [other] thing it names. */
@Composable
internal fun days(@PluralsRes text: Int, n: Long, other: String = ""): String = pluralStringResource(text, n.toInt(), n.lakh(lang), other)

/** `.run`: the money from today to the month's end at your pace, a tick a day and a step down where a bill is due. Where it runs out the line turns amber. The words above say it, so TalkBack skips this. */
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

/** `.afford`: "Can I afford it?" (R51), "My money" and "Where it went", in one card. */
@Composable
fun HomeRow(@DrawableRes icon: Int, @StringRes text: Int, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(colours.card).clickable(role = Role.Button, onClick = onTap).heightIn(min = 52.dp).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Glyph(icon, null, Modifier.size(20.dp))
    Text(stringResource(text), Modifier.weight(1f))
    Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
}

/** Type an amount and see the answer as if you'd spent it (R51). Nothing is saved. */
@Composable
fun AffordSheet(a: PaydayAnswer, onClose: () -> Unit) {
    var minor by rememberSaveable { mutableStateOf(0L) }
    Sheet(onClose, foot = { NumberPad({ minor = typeOn(minor, it) }, { minor = typeOn(minor, null) }) }) {
        SheetTitle(stringResource(R.string.afford))
        MoneyFigure(Money(minor), typed = true, modifier = Modifier.padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, colour = if (minor == 0L) colours.ink3 else colours.ink)
        val after = a.after(Money(minor))
        val short = after.shortOn
        val left = after.left.about().text(lang)
        Text(
            when {
                minor == 0L -> stringResource(R.string.afford_type)
                short != null -> stringResource(R.string.afford_short, left, short.shortText(lang))
                else -> stringResource(R.string.afford_yes_end, left)
            },
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, if (minor > 0 && short != null) colours.ink else colours.ink2, fontWeight = FontWeight.Medium.takeIf { minor > 0 },
        )
        Text(stringResource(R.string.afford_note), Modifier.padding(top = 4.dp, bottom = 8.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
    }
}

/** "How it's worked out" (R29): what you earned, each thing that comes off it, and where it's heading. [onBills] while you have no bills yet. */
@Composable
fun HowSheet(a: PaydayAnswer, m: MonthMoney, plan: MonthPlan?, today: LocalDate, nav: Nav, month: YearMonth, onPlan: () -> Unit, onBills: (() -> Unit)?, onClose: () -> Unit) = Sheet(onClose) { answer ->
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
    if (m.lent != 0L) Sum(stringResource(if (m.lent > 0) R.string.lent_out else R.string.lent_back), Money(-m.lent), onTap = list(Filter(kinds = setOf(CountAs.LOAN))))
    HorizontalDivider(color = colours.rule)
    Sum(stringResource(R.string.left_to_spend), a.free, strong = true)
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

/** What to save or spend each month (owner, 23 Dec). [income] is this month's, to show what the amount leaves. */
@Composable
fun PlanSheet(was: MonthPlan?, income: Long, onClose: () -> Unit, onSave: (MonthPlan) -> Unit) {
    // With your salary hidden, only a limit puts what's left on Home
    val secrets = LocalSecrets.current
    var save by rememberSaveable { mutableStateOf(was?.save ?: (Secret.SALARY !in secrets)) }
    var minor by rememberSaveable { mutableStateOf(was?.minor ?: 0L) }
    var first by rememberSaveable { mutableStateOf(true) }
    Sheet(onClose, foot = { NumberPad({ minor = typeOn(minor, it, first); first = false }, { minor = typeOn(minor, null); first = false }) }) { answer ->
        SheetTitle(stringResource(R.string.plan_month))
        Column(Modifier.selectableGroup()) {
            Answer(stringResource(R.string.plan_save), stringResource(R.string.plan_save_small), save) { save = true }
            Answer(stringResource(R.string.plan_spend), stringResource(R.string.plan_spend_small), !save) { save = false }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            MoneyFigure(Money(minor), typed = true, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, colour = if (minor == 0L) colours.ink3 else colours.ink, size = 40.sp)
            // A limit of 0 is no limit
            MainButton(stringResource(R.string.save)) { answer { onSave(MonthPlan(save || minor == 0L, minor)); onClose() } }
        }
        val rest = income - minor
        VeilText(Secret.SALARY, Modifier.padding(top = 4.dp, bottom = 8.dp), colours.ink3, MaterialTheme.typography.bodyMedium) { veil -> when {
            income == 0L || minor == 0L -> stringResource(R.string.plan_note)
            rest < 0 -> stringResource(R.string.plan_too_much, veil.of(Money(income).text(lang)))
            else -> stringResource(if (save) R.string.plan_leaves_spend else R.string.plan_leaves_save, veil.of(Money(rest).text(lang)))
        } }
    }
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
