package io.github.wahidalways.takakothay.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.PluralsRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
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
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthMoney
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.PaidFrom
import io.github.wahidalways.takakothay.core.Part
import io.github.wahidalways.takakothay.core.PaydayAnswer
import io.github.wahidalways.takakothay.core.SaveUp
import io.github.wahidalways.takakothay.core.Source
import io.github.wahidalways.takakothay.core.about
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.paces
import io.github.wahidalways.takakothay.core.priceGoal
import io.github.wahidalways.takakothay.core.roundUp
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.sources
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.Secret
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

// The payday answer (R29, R30, R50, R51): Home's figure (design/mockups/home-note-colours) and what it
// opens, and "Can I afford it?" (design/mockups/afford-simple-note).

/** Your own spending still left, in one figure, what that is a day, and how much of the [pocket] is used (R29, owner 25 Dec). [spent] is what of it you spent, and [gone] how much of the month is behind you. A tap shows how it came to that. When the month looks tight, a line says so. */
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

/** How much of the [pocket] is used, as a band and in words. */
@Composable
private fun PocketBand(a: PaydayAnswer, pocket: Long, spent: Long, gone: Float?) {
    // Bills still due and money not sorted are off what's left too
    val used = pocket - a.free.minor
    WovenBand(used.toFloat() / pocket, gone, if (a.free.minor < 0) Band.short else Band.ink, Modifier.padding(top = if (gone == null) 4.dp else 8.dp, bottom = 6.dp))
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
 * Type a price and get one answer (R51, design/mockups/afford-simple-note). [pocket] is Home's own. [spare] is how much of
 * what you planned to save a price could still take: nothing while your salary is hidden, or trying amounts would tell it (R42).
 * When it isn't an easy yes, a second page says when it would be, from [month] on, with [usual] what a month leaves you (owner, 25 Dec). What you put by, [saved], pays when the
 * month can't and it covers the whole price, so the month stays as it was; [hides] keeps its figure away (owner, 26 Dec).
 * [goals] is that some of your savings is for them, which is in no figure here (R36). When there's more than one way to pay,
 * a page of its own has them all, and [onPlan] opens the month's plan with what it would change (design/mockups/afford-plan-note):
 * [keeps] is what this month saves by it, and [room] what every month does for no goal.
 */
@Composable
fun AffordSheet(a: PaydayAnswer, pocket: Long, spare: Long, month: YearMonth, usual: Long, notHere: Boolean, saved: Long?, hides: Boolean, goals: Boolean, keeps: Long, room: Long?, onPlan: (PlanIdea) -> Unit, onClose: () -> Unit) {
    var minor by rememberSaveable { mutableStateOf(0L) }
    // What you have for it already, and what you typed to put by a month
    var had by rememberSaveable { mutableStateOf(0L) }
    var own by rememberSaveable { mutableStateOf(0L) }
    // The way you picked, by its place in the list
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    // What the pad types. Null is a page under it: which money pays, or when
    var typing by rememberSaveable { mutableStateOf<Typing?>(Typing.PRICE) }
    var which by rememberSaveable { mutableStateOf(false) }
    var from by rememberSaveable { mutableStateOf<PaidFrom?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var nameless by rememberSaveable { mutableStateOf(false) }
    var fresh by rememberSaveable { mutableStateOf(false) }
    val price = (minor - had).coerceAtLeast(0)
    val after = a.after(Money(price))
    val gone = (-after.free.minor).coerceAtLeast(0)
    val yes = gone == 0L && after.shortOn == null
    val sources = a.sources(price, spare, saved).let { all ->
        // Your accounts don't have this month's money yet, and what you put by is there
        if (notHere) all.sortedByDescending { it.fits && it.from == PaidFrom.SAVED } else all
    }
    val best = sources.first().takeIf { price > 0 && it.fits }
    val choice = best != null && sources.size > 1
    val fromSaved = best?.from == PaidFrom.SAVED
    // Without touching them when they'd do already
    val more = if (saved == null || hides || fromSaved) 0 else saved
    // At your pace, and never less than nothing
    val start = (a.left.about().minor * (if (a.left.minor < 0) -1 else 1) + spare).coerceAtLeast(0) + more
    val ways = paces(price, start, usual)
    val up = SaveUp(price, start, if (typing == Typing.EACH) own else picked ?: ways.firstOrNull() ?: 0)
    fun type(key: String?) {
        when (typing) {
            Typing.HAD -> had = typeOn(had, key, fresh)
            Typing.EACH -> own = typeOn(own, key, fresh)
            else -> { minor = typeOn(minor, key, fresh); picked = null; from = null }
        }
        fresh = false
    }
    fun open(what: Typing) { typing = what; fresh = true }
    val back = { if (typing == Typing.EACH) picked = own.takeIf { it > 0 }; if (typing == null && !which && choice) which = true else if (typing == null) open(Typing.PRICE) else typing = null }
    Sheet(onClose, foot = if (typing == null) null else ({
        val asks = typing == Typing.PRICE && (!yes || choice)
        NumberPad(::type, { type(null) }, ready = typing != Typing.PRICE || minor > 0, save = stringResource(if (asks) (if (choice) R.string.afford_which_short else R.string.afford_when) else R.string.done), saveIcon = if (asks) R.drawable.ic_plan else R.drawable.ic_check) {
            if (typing == Typing.PRICE) which = choice
            if (typing != Typing.PRICE || minor > 0 && asks) back() else if (minor > 0) onClose()
        }
    }), head = { answer ->
        val first = typing == Typing.PRICE
        BackHandler(!first) { back() }
        NoteTop(0) {
            Row(Modifier.fillMaxWidth().padding(start = if (first) 24.dp else 12.dp, end = 12.dp, top = 6.dp, bottom = if (typing == null) 6.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!first) IconButton({ back() }) { Glyph(R.drawable.ic_back, stringResource(R.string.back), Modifier.size(24.dp), Band.ink) }
                Text(
                    stringResource(when (typing) { Typing.PRICE -> R.string.afford; Typing.HAD -> R.string.afford_had_ask; Typing.EACH -> R.string.afford_each_first; null -> if (which) R.string.afford_which else R.string.afford_when_title }),
                    Modifier.weight(1f).semantics { heading() }, Band.ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium,
                )
                if (typing == null) Text(
                    Money(minor).text(lang), Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = stringResource(R.string.afford_change), role = Role.Button) { open(Typing.PRICE) }.heightIn(min = 48.dp).padding(horizontal = 12.dp).wrapContentHeight(),
                    Band.ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium,
                )
                if (first) IconButton({ answer(onClose) }) { Glyph(R.drawable.ic_close, stringResource(R.string.close_it), Modifier.size(22.dp), Band.ink) }
            }
            if (typing != null) Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).heightIn(min = 80.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically,
            ) { TypedOnNote(when (typing) { Typing.HAD -> had; Typing.EACH -> own; else -> minor }, cursor = true) }
            if (first && pocket > 0) Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 10.dp)) {
                val used = ((pocket - a.free.minor).toFloat() / pocket).coerceIn(0f, 1f)
                val more = (price.toFloat() / pocket).coerceAtMost(1f - used)
                // Its room is kept, so the band doesn't jump at the first digit
                Text(
                    stringResource(R.string.afford_this), Modifier.alpha(if (more > 0) 1f else 0f).clearAndSetSemantics {}.layout { text, room ->
                        val p = text.measure(room.copy(minWidth = 0))
                        layout(room.maxWidth, p.height) { p.place((room.maxWidth * (used + more / 2) - p.width / 2).toInt().coerceIn(0, (room.maxWidth - p.width).coerceAtLeast(0)), 0) }
                    }, Band.short, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                )
                WovenBand(used, null, if (a.free.minor < 0) Band.short else Band.ink, Modifier.padding(top = 4.dp, bottom = 6.dp), more)
            }
        }
    }) { answer ->
        Column(Modifier.padding(horizontal = 4.dp)) {
            val ready = up.ready
            val aDay = after.perDay.text(lang)
            Column(Modifier.heightIn(min = if (typing == null) 0.dp else 120.dp).padding(top = 14.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                val good = colours.accText
                val first = typing == Typing.PRICE || which
                val (title, small, colour) = when {
                    minor == 0L -> Triple(stringResource(R.string.afford_price), stringResource(R.string.afford_type), colours.ink)
                    price == 0L -> Triple(stringResource(R.string.afford_yes), stringResource(R.string.afford_have), good)
                    fromSaved && first -> Triple(stringResource(R.string.afford_saved), if (hides) stringResource(R.string.afford_saved_plan) else stringResource(R.string.afford_saved_left, Money(saved!! - price).text(lang)), colours.short)
                    // The plan has room, and your accounts don't have the money yet
                    yes && notHere -> Triple(stringResource(R.string.afford_not_here), stringResource(R.string.afford_not_here_small), colours.short)
                    yes -> Triple(stringResource(R.string.afford_yes), if (a.days > 0) stringResource(R.string.afford_yes_day, aDay) else stringResource(R.string.afford_yes_end, after.left.about().text(lang)), good)
                    first && best != null && best.take > 0 -> Triple(stringResource(if (best.from == PaidFrom.BOTH) R.string.afford_both else R.string.afford_from_month), sourceSmall(best, a, price, saved, hides, goals, keeps).first, good)
                    typing != Typing.PRICE && best == null -> Triple(
                        if (ready == null) stringResource(R.string.afford_far) else stringResource(R.string.afford_not_now, monthEnd(month, ready)),
                        stringResource(R.string.afford_all_short, Money((price - a.free.minor.coerceAtLeast(0) - (spare + minOf(a.free.minor, 0)).coerceAtLeast(0)).coerceAtLeast(0)).text(lang)), colours.short,
                    )
                    typing != Typing.PRICE && !which -> if (ready == null) Triple(stringResource(if (up.each == 0L) R.string.afford_each_first else R.string.afford_far), stringResource(R.string.afford_year, Money(roundUp(price - start, 12)).text(lang)), colours.ink)
                    else Triple(stringResource(R.string.afford_buy, monthEnd(month, ready)), (up.at(ready) - price).let { if (it == 0L) stringResource(R.string.afford_exact) else stringResource(R.string.afford_after, Money(it).text(lang)) }, good)
                    gone == 0L -> Triple(stringResource(R.string.afford_tight), listOfNotNull(stringResource(R.string.afford_tight_day, aDay), if (ready != null && ready > 0) stringResource(R.string.afford_easier, monthEnd(month, ready)) else null).joinToString(" "), colours.short)
                    saved != null && !hides -> Triple(stringResource(R.string.afford_not_yet), stringResource(R.string.afford_saved_short, Money(price - saved).text(lang)), colours.short)
                    // Only its own share: what you were over by before isn't this price's doing
                    ready == null -> Triple(stringResource(R.string.afford_no), stringResource(R.string.afford_no_short, Money(minOf(gone, price)).text(lang)), colours.short)
                    else -> Triple(stringResource(R.string.afford_not_now, monthEnd(month, ready)), stringResource(R.string.afford_not_now_each, Money(up.each).text(lang)), colours.short)
                }
                Text(title, color = colour, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium)
                Text(if (typing == null && which) stringResource(R.string.afford_pick) else small, Modifier.padding(top = 2.dp, bottom = 8.dp))
                if (goals && saved != null && minor > 0 && (fromSaved || !yes)) Text(stringResource(R.string.afford_goals), Modifier.padding(bottom = 8.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
            }
            if (typing != null) return@Column
            if (which && best != null) {
                val chosen = sources.firstOrNull { it.from == from && it.fits } ?: best
                Sources(sources, chosen, { from = it }) { sourceSmall(it, a, price, saved, hides, goals, keeps).let { (text, warn) -> if (notHere && it.fits && it.from != PaidFrom.SAVED) stringResource(R.string.afford_not_here_small) to true else text to warn } }
                Text(if (chosen.take > 0) stringResource(R.string.afford_moves, Money(chosen.take).text(lang)) else stringResource(R.string.afford_same_plan), Modifier.padding(top = 12.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
                MainButton(stringResource(if (chosen.take > 0) R.string.afford_in_plan else R.string.ok), Modifier.fillMaxWidth().padding(top = 12.dp)) { answer { if (chosen.take > 0) onPlan(PlanIdea(take = chosen.take)) else onClose() } }
                if (!yes) Opens(stringResource(R.string.afford_when_title), null, R.drawable.ic_right) { which = false }
                return@Column
            }
            if (!yes) {
                Paces(up, ways, usual, room, pocket, month, { picked = it }) { own = picked?.takeIf { it !in ways } ?: 0; open(Typing.EACH) }
                if (ready != null && ready > 0) {
                    Field(R.string.goal_what) { Well { Typing(name, stringResource(R.string.goal_what_hint), { name = it.take(60); nameless = false }) } }
                    if (nameless) Text(stringResource(R.string.goal_no_name), Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, colours.short, style = MaterialTheme.typography.bodyMedium)
                    MainButton(stringResource(R.string.afford_in_plan), Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        nameless = name.isBlank()
                        if (!nameless) answer {
                            val g = priceGoal(up, had, (spare + minOf(a.free.minor, 0)).coerceAtLeast(0), more)
                            onPlan(PlanIdea(name = name.trim(), target = minor, by = month.plusMonths(ready.toLong()).toString(), has = g.has, old = g.has - had, first = g.first, each = g.each))
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(top = 12.dp), color = colours.rule)
            Opens(stringResource(R.string.afford_had_ask), if (had > 0) Money(had).text(lang) else null, R.drawable.ic_right) { open(Typing.HAD) }
            if (yes || ready == null) return@Column
            var sum by rememberSaveable { mutableStateOf(false) }
            HorizontalDivider(color = colours.rule)
            Opens(stringResource(R.string.afford_sum), null, R.drawable.ic_down, sum) { sum = !sum }
            if (!sum) return@Column
            if (ready > 0) MonthEnds(up, had, month)
            if (had > 0) Sum(stringResource(R.string.afford_had), Money(had))
            if (more > 0) Sum(stringResource(R.string.now_saved), Money(more))
            Sum(stringResource(R.string.afford_over), Money(up.start - more), stringResource(if (spare > 0) R.string.afford_over_saved else R.string.afford_over_small))
            if (ready > 0) Sum(days(R.plurals.afford_months, ready.toLong(), Money(up.each).text(lang)), Money(up.each * ready))
            Sum(stringResource(R.string.afford_the_price), Money(-up.price - had))
            HorizontalDivider(color = colours.ink)
            Sum(stringResource(R.string.afford_stays), Money(up.at(ready) - up.price), strong = true)
        }
    }
}

/** What the pad types: the price, what you have for it already, or what you'd put by a month. */
private enum class Typing { PRICE, HAD, EACH }

/** "January", so many [months] after [from], with its year once that isn't clear. */
@Composable
internal fun monthEnd(from: YearMonth, months: Int): String = from.plusMonths(months.toLong()).let { m ->
    m.month.text(lang, long = true).let { if (months < 12) it else stringResource(R.string.month_of_year, it, m.year.toLong().let { y -> if (lang == Lang.BN) "$y".toBanglaDigits() else "$y" }) }
}

/** What paying from [on] does, and whether it's a warning. */
@Composable
private fun sourceSmall(on: Source, a: PaydayAnswer, price: Long, saved: Long?, hides: Boolean, goals: Boolean, keeps: Long): Pair<String, Boolean> {
    // Balances are dots elsewhere, so what's missing from one would tell it
    if (!on.fits) return (if (on.from == PaidFrom.SAVED && hides) stringResource(R.string.afford_saved_few) else stringResource(R.string.afford_no_short, Money(on.short).text(lang))) to false
    val day = a.after(Money(price - on.take)).let { it.perDay.text(lang) to (it.shortOn != null) }
    return when (on.from) {
        PaidFrom.OWN -> (if (day.second) stringResource(R.string.afford_tight_day, day.first) else stringResource(R.string.afford_day_from, a.perDay.text(lang), day.first)) to day.second
        PaidFrom.MONTH -> stringResource(if (goals) R.string.afford_month_goals else R.string.afford_month_left, Money((keeps - price).coerceAtLeast(0)).text(lang)) to false
        PaidFrom.BOTH -> stringResource(R.string.afford_both_day, Money(on.take).text(lang), Money(price - on.take).text(lang), day.first) to false
        PaidFrom.SAVED -> (if (hides || saved == null) stringResource(R.string.afford_saved_plan) else stringResource(R.string.afford_saved_then, Money(saved - price).text(lang))) to false
    }
}

/** Every way to pay, the best first. One that can't stays, to say how much is missing. */
@Composable
private fun Sources(all: List<Source>, chosen: Source, onPick: (PaidFrom) -> Unit, small: @Composable (Source) -> Pair<String, Boolean>) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, colours.rule2, shape).selectableGroup()) {
        all.forEachIndexed { i, on ->
            if (i > 0) HorizontalDivider(color = colours.rule)
            Row(
                Modifier.fillMaxWidth().background(if (on == chosen) colours.acc.copy(alpha = 0.11f) else Color.Transparent).selectable(on == chosen, on.fits, Role.RadioButton) { onPick(on.from) }.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                RadioButton(on == chosen, null, enabled = on.fits, colors = RadioButtonDefaults.colors(selectedColor = colours.accText, unselectedColor = colours.ink3))
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Text(
                            stringResource(when (on.from) { PaidFrom.OWN -> R.string.pocket; PaidFrom.MONTH -> R.string.afford_by_month; PaidFrom.BOTH -> R.string.afford_by_both; PaidFrom.SAVED -> R.string.afford_by_saved }),
                            Modifier.weight(1f), if (on.fits) colours.ink else colours.ink3, fontWeight = FontWeight.Medium,
                        )
                        if (i == 0 && all.count { it.fits } > 1) Text(stringResource(R.string.afford_best), Modifier.border(1.dp, colours.accText, RoundedCornerShape(9.dp)).padding(horizontal = 8.dp, vertical = 1.dp), colours.accText, style = MaterialTheme.typography.bodySmall)
                    }
                    val (text, warn) = small(on)
                    Text(text, color = if (warn) colours.short else colours.ink3, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/**
 * What to put by a month, each with the month it gets you there: the slowest first, then your own. With [room], what the
 * plan saves for nothing else, each says whether it's enough or what of your own spending it takes, up to [pocket].
 */
@Composable
private fun Paces(up: SaveUp, ways: List<Long>, usual: Long, room: Long?, pocket: Long, month: YearMonth, onPick: (Long) -> Unit, onOwn: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Text(stringResource(R.string.afford_each_first), Modifier.padding(top = 6.dp, bottom = 8.dp).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, colours.rule2, shape)) {
        Column(Modifier.selectableGroup()) {
            (if (up.each == 0L) ways else (ways + up.each).distinct()).sorted().forEachIndexed { i, each ->
                val on = each == up.each
                val ready = up.copy(each = each).ready
                if (i > 0) HorizontalDivider(color = colours.rule)
                Row(
                    Modifier.fillMaxWidth().background(if (on) colours.acc.copy(alpha = 0.11f) else Color.Transparent).selectable(on, role = Role.RadioButton) { onPick(each) }.heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                ) {
                    RadioButton(on, null, colors = RadioButtonDefaults.colors(selectedColor = colours.accText, unselectedColor = colours.ink3))
                    val by = if (ready == null) stringResource(R.string.afford_over_years) else monthEnd(month, ready)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.afford_a_month, Money(each).text(lang)))
                        // Under it in large text (Q8)
                        if (largeText) Text(by, fontWeight = FontWeight.Medium)
                        val small = when {
                            room == null -> if (each == ways.firstOrNull() && each <= usual) stringResource(R.string.afford_usual) else null
                            each <= room -> stringResource(R.string.afford_room)
                            each - room <= pocket -> stringResource(R.string.afford_from_own, Money(each - room).text(lang))
                            else -> null
                        }
                        if (small != null) Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                    }
                    if (!largeText) Text(by, Modifier.weight(0.8f), fontWeight = FontWeight.Medium, textAlign = TextAlign.End)
                }
            }
        }
        HorizontalDivider(color = colours.rule)
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOwn).heightIn(min = 56.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Glyph(R.drawable.ic_plus, null, Modifier.size(20.dp), colours.accText)
            Text(stringResource(R.string.afford_own), color = colours.accText)
        }
    }
}

/** A row that opens something, or with [open] folds it out under itself. */
@Composable
private fun Opens(name: String, value: String?, icon: Int, open: Boolean = false, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = 54.dp).padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Text(name, Modifier.weight(1f))
    if (value != null) Text(value, fontWeight = FontWeight.Medium)
    Glyph(icon, null, Modifier.size(18.dp).rotate(if (open) 180f else 0f), colours.ink3)
}

/** A bar a month's end up to the one that reaches the price, which is the dashed line. The words say it, so TalkBack skips this. */
@Composable
private fun MonthEnds(up: SaveUp, had: Long, month: YearMonth) = Column(Modifier.fillMaxWidth().padding(top = 14.dp).clearAndSetSemantics {}) {
    // In large text only the months that say most
    val ends = up.shown.filter { it <= (up.ready ?: 0) }.let { all -> if (largeText) listOf(all.first(), all.last()) else all }
    val price = up.price + had
    val each = 88.dp / maxOf(price, had + up.at(ends.last())).coerceAtLeast(1).toFloat()
    val word = with(LocalDensity.current) { 22.sp.toDp() }
    val line = colours.ink3
    Box(Modifier.fillMaxWidth().height(88.dp + word).drawBehind {
        val y = size.height - (each * price.toFloat()).toPx()
        drawLine(line, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
        drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
    }) {
        Text(stringResource(R.string.afford_price_line, Money(price).text(lang)), Modifier.align(Alignment.BottomStart).padding(bottom = each * price.toFloat() + 1.dp), colours.ink3, fontSize = 13.sp, lineHeight = 20.sp, maxLines = 1)
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
            ends.forEach { k -> Box(Modifier.weight(1f), Alignment.Center) { (had + up.at(k)).let { Bar(each * it.toFloat(), colours.first, open = it < price) } } }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        ends.forEach { k ->
            val on = k == ends.last()
            Text(month.plusMonths(k.toLong()).month.text(lang), Modifier.weight(1f), if (on) colours.ink else colours.ink3, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = if (on) FontWeight.Medium else null, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

/** "How it's worked out" (R29): what you earned, each thing that comes off it, and where it's heading. [onBills] while you have no bills yet. */
@Composable
fun HowSheet(a: PaydayAnswer, m: MonthMoney, plan: MonthPlan?, parts: List<Pair<String, Part>>, today: LocalDate, nav: Nav, month: YearMonth, onPlan: () -> Unit, onBills: (() -> Unit)?, onClose: () -> Unit) = Sheet(onClose) { answer ->
    SheetTitle(stringResource(R.string.how_worked), Modifier.padding(bottom = 8.dp))
    // Each opens what adds up to it, in this month alone
    fun list(filter: Filter) = { answer { onClose(); nav.entries(EntriesView(filter = filter.copy(time = When.MONTH, month = month))) } }
    val toPlan = { answer { onClose(); onPlan() } }
    val byIncome = m.income > 0 && !m.limitOnly(plan) && Secret.SALARY !in LocalSecrets.current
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
