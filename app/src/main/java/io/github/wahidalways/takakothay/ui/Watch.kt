package io.github.wahidalways.takakothay.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Gap
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.GoalGone
import io.github.wahidalways.takakothay.data.GoalMonthRow
import io.github.wahidalways.takakothay.data.GoalPutRow
import io.github.wahidalways.takakothay.data.GoalRow
import io.github.wahidalways.takakothay.data.GoalsKept
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.buyGoal
import io.github.wahidalways.takakothay.data.keepGoals
import io.github.wahidalways.takakothay.data.unbuyGoal
import io.github.wahidalways.takakothay.data.unkeepGoals
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Limits and savings goals on the Plan (R35, R36; design/mockups/before-release-note, owner 26 Dec). Both only watch: no
// taka is taken off anything for them. What they add up to is in WatchFigures.kt.

/** Sets a category's limit, or takes it away with no amount. */
typealias SaveLimit = suspend (category: Long, minor: Long?, tells: Boolean) -> Unit

/** One goal. */
@Serializable
data class GoalPlace(val id: Long) : NavKey

/** A new goal, or with [id] a change to one. "When can I buy it?" knows the [target], the month [by] and whether it begins [next] month, and then the month's plan opens with it before it's saved. */
@Serializable
data class GoalFormPlace(val id: Long? = null, val target: Long = 0, val by: String? = null, val next: Boolean? = null, val own: Long = 0) : NavKey

/** The Plan's limits, a bar each. */
@Composable
internal fun LimitsPart(data: EntriesData, texts: EntryTexts, db: AppDb, today: LocalDate, nav: Nav, onLimit: SaveLimit) = Column {
    val month = data.months.of(today)
    val limits = remember(data, today) { data.limits(month) }
    val add = newLimit(data, texts, db, today, nav, onLimit)
    Gap()
    PartHead(stringResource(R.string.limits))
    if (limits.isEmpty()) Text(stringResource(R.string.limits_none), Modifier.padding(horizontal = 24.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    limits.forEachIndexed { i, l ->
        PlanRow(texts.category(l.category), l.used, l.used.toFloat() / l.minor, i == 0, over = l.over, small = {
            if (l.over) stringResource(R.string.part_over, it.of(Money(l.minor).text(lang)), it.of(Money(l.used - l.minor).text(lang)))
            else stringResource(R.string.limit_left, it.of(Money(l.minor).text(lang)), it.of(Money(l.minor - l.used).text(lang)))
        }) { nav.open(CategoryPlace(l.category, month.toString(), limited = true)) }
    }
    AddRow(R.string.limit_add, add)
}

/** Asks what a new limit is for, and then how much. What it gives back starts that. */
@Composable
internal fun newLimit(data: EntriesData, texts: EntryTexts, db: AppDb, today: LocalDate, nav: Nav, onLimit: SaveLimit): () -> Unit {
    var picking by rememberSaveable { mutableStateOf(false) }
    var setting by rememberSaveable { mutableStateOf<Long?>(null) }
    val form = guard(Secret.ALL)
    val instead = stringResource(R.string.limit_saving)
    if (picking) CategorySheet(data, texts, db, null, onClose = { picking = false }, title = stringResource(R.string.limit_add)) { id ->
        picking = false
        // Savings aren't spending: more of them is better
        if (id in data.categories.toCore().savings) nav.undoable(instead, {}, null) else form { setting = id }
    }
    setting?.let { id -> LimitSheet(data, id, texts, today, nav, onLimit) { setting = null } }
    return { picking = true }
}

/** The most for a category in a month: what it took last month is there to go by. */
@Composable
internal fun LimitSheet(data: EntriesData, category: Long, texts: EntryTexts, today: LocalDate, nav: Nav, onLimit: SaveLimit, onClose: () -> Unit) {
    val row = data.categories.firstOrNull { it.id == category } ?: return
    var tells by rememberSaveable { mutableStateOf(row.limitMinor == null || row.limitTells) }
    val month = data.months.of(today)
    val last = remember(data) { data.used(category, data.months.before(month)) }
    val (set, gone) = stringResource(R.string.limit_set) to stringResource(R.string.limit_off)
    val name = texts.category(category)
    AmountSheet(stringResource(R.string.limit_of, name), R.string.limit_most, row.limitMinor ?: 0, onClose, { null }, { minor ->
        nav.undoable(set, { onLimit(category, minor, tells) }) { onLimit(category, row.limitMinor, row.limitTells) }
    }) { answer ->
        if (last > 0) PlainLine(iconOf(row.builtInKey), stringResource(R.string.limit_last), Money(last).text(lang))
        SwitchRow(stringResource(R.string.limit_tells), stringResource(R.string.limit_tells_small), tells, side = 4.dp, icon = R.drawable.ic_bell) { tells = it }
        if (row.limitMinor != null) QuietButton(stringResource(R.string.limit_remove), Modifier.fillMaxWidth()) {
            answer { onClose(); nav.undoable(gone, { onLimit(category, null, true) }) { onLimit(category, row.limitMinor, row.limitTells) } }
        }
    }
}

/** A fact on a sheet, with its figure. */
@Composable
private fun PlainLine(icon: Int, text: String, end: String) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Glyph(icon, null, Modifier.size(22.dp), colours.accText)
    Text(text, Modifier.weight(1f))
    Text(end, style = MaterialTheme.typography.labelLarge)
}

/** One amount typed on the note's green, with the pad's own Save. [wrong] says why it can't be, and nothing is saved then. */
@Composable
internal fun AmountSheet(title: String, @StringRes label: Int, start: Long, onClose: () -> Unit, wrong: @Composable (Long) -> String?, onSave: (Long) -> Unit, content: @Composable ColumnScope.(answer: (() -> Unit) -> Unit) -> Unit) {
    var minor by rememberSaveable { mutableStateOf(start) }
    var first by rememberSaveable { mutableStateOf(true) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val no = wrong(minor)
    Sheet(onClose, held = minor != start, leave = saved, foot = {
        if (no != null) Text(no, Modifier.padding(horizontal = 24.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, colours.short, style = MaterialTheme.typography.bodyMedium)
        NumberPad({ minor = typeOn(minor, it, first); first = false }, { minor = typeOn(minor, null); first = false }, ready = minor > 0 && no == null) {
            if (minor > 0 && no == null && !saved) { saved = true; onSave(minor) }
        }
    }, head = { answer ->
        NoteTop(0) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, Band.ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                IconButton({ answer(onClose) }) { Glyph(R.drawable.ic_close, stringResource(R.string.close_it), Modifier.size(22.dp), Band.ink) }
            }
            Text(stringResource(label), Modifier.padding(horizontal = 24.dp), Band.ink2)
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 8.dp).heightIn(min = 88.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) { TypedOnNote(minor) }
        }
    }) { answer -> Column(Modifier.padding(top = 8.dp)) { content(answer) } }
}

/** A page's figure on the green, and beside it two short lines, which large text puts under it (Q8). */
@Composable
internal fun FigureTop(label: String, minor: Long, one: String?, two: String?, size: TextUnit = 60.sp) = Column(Modifier.padding(horizontal = 24.dp)) {
    val words = @Composable { modifier: Modifier, side: Alignment.Horizontal ->
        Column(modifier, horizontalAlignment = side) {
            val align = if (side == Alignment.End) TextAlign.End else TextAlign.Start
            if (one != null) Text(one, color = Band.ink, style = MaterialTheme.typography.labelLarge, textAlign = align)
            if (two != null) Text(two, color = Band.ink2, style = MaterialTheme.typography.bodyMedium, textAlign = align)
        }
    }
    Text(label, Modifier.padding(top = 4.dp), Band.ink2)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        MoneyFigure(Money(minor), Modifier.weight(1f), colour = Band.ink, unit = Band.ink2, size = size, exact = false)
        if ((one ?: two) != null && !largeText) words(Modifier.widthIn(max = 160.dp), Alignment.End)
    }
    if ((one ?: two) != null && largeText) words(Modifier.padding(top = 4.dp), Alignment.Start)
}

/** How much of it is there, on the green. The words beside it say it too. */
@Composable
private fun ShareBar(share: Float) = Box(Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 16.dp).fillMaxWidth().height(8.dp).background(Band.ink.copy(alpha = 0.25f)).clearAndSetSemantics {}) {
    Spacer(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().background(Band.short).engraved())
}

/** What a category with a limit took this month, and what's left of it. */
@Composable
internal fun LimitTop(l: Limit) {
    val left = Money(abs(l.minor - l.used)).text(lang)
    FigureTop(stringResource(R.string.spent_this_month), l.used, if (l.over) stringResource(R.string.by_more, left) else stringResource(R.string.left_more, left), stringResource(if (l.over) R.string.than_limit else R.string.of_limit, Money(l.minor).text(lang)))
    ShareBar(l.used.toFloat() / l.minor)
}

// ---------- Goals ----------

/** The Plan's goals, a bar each, and what they're a part of. */
@Composable
internal fun GoalsPart(data: EntriesData, texts: EntryTexts, db: AppDb, today: LocalDate, line: Boolean, nav: Nav) = Column {
    var changing by rememberSaveable { mutableStateOf<Long?>(null) }
    val saved = stringResource(R.string.goal_put_done)
    val form = guard(Secret.ALL)
    val month = data.months.of(today)
    if (line) Gap()
    val veil = veil(Secret.BALANCE)
    PartHead(stringResource(R.string.goals), data.saved?.takeIf { data.goals.isNotEmpty() && !veil.gone }?.let { stringResource(R.string.goals_from, veil.of(Money(it).text(lang))) })
    if (data.goals.isEmpty()) Text(stringResource(R.string.goals_none), Modifier.padding(horizontal = 24.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    data.goals.forEachIndexed { i, g ->
        val pace = data.pace(g, month)
        val by = texts.month(g.by, today)
        val put = data.put(g, month)
        val left = data.skipped(g, month)
        PlanRow(g.row.name, g.has, g.has.toFloat() / g.row.targetMinor.coerceAtLeast(1), i == 0, change = if (left == null) null else ({ form { changing = g.row.id } }), small = {
            val whole = it.of(Money(g.row.targetMinor).text(lang))
            if (g.left == 0L) stringResource(R.string.goal_there, whole) else if (left != null) stringResource(R.string.goal_skipped)
            else if (put > 0 && pace?.still == 0L) stringResource(R.string.goal_month_kept, it.of(Money(put).text(lang))) else if (pace == null) stringResource(R.string.goal_late, whole, by) else {
                val each = it.of(Money(pace.each).text(lang))
                if (g.from != null && g.from > month) stringResource(R.string.goal_starts, texts.month(g.from, today), each)
                else stringResource(R.string.goal_pace, whole, by, each)
            }
        }) { nav.open(GoalPlace(g.row.id)) }
    }
    // Your savings paid for something since: the goals can't all have what they say
    val free = data.freeSavings
    if (free != null && free < 0) VeilText(Secret.BALANCE, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), colours.short, MaterialTheme.typography.bodyMedium) { stringResource(R.string.goals_over, it.of(Money(-free).text(lang))) }
    AddRow(R.string.goal_add) { form { nav.open(GoalFormPlace()) } }
    // "Not this month" by mistake, or it was kept after all
    data.goals.firstOrNull { it.row.id == changing }?.let { g ->
        AmountSheet(g.row.name, R.string.goal_put, data.skipped(g, month) ?: 0, { changing = null }, { null }, { typed ->
            val minor = minOf(typed, g.left)
            val said = listOf(GoalMonthRow(g.row.id, month.toString(), GoalMonthRow.DONE, g.said[month]?.amountMinor))
            var did: GoalsKept? = null
            if (minor > 0) nav.undoable(saved, { did = db.keepGoals(mapOf(g.row.id to minor), said, month.toString(), data.looseSavings(month), data.saved != null, System.currentTimeMillis()) }) { did?.let { db.unkeepGoals(it, System.currentTimeMillis()) } }
        }) {}
    }
}

/** One goal: what's in it, what it takes to be in time, and each time you put something in or took it out. */
@Composable
fun GoalScreen(data: EntriesData, place: GoalPlace, db: AppDb, nav: Nav) {
    val g = data.goals.firstOrNull { it.row.id == place.id }
    LaunchedEffect(g == null) { if (g == null) nav.gone(place) }
    if (g == null) return
    val texts = rememberTexts(data, emptyMap())
    val today = Instant.now().dhakaDate()
    val month = data.months.of(today)
    val pace = data.pace(g, month)
    var buying by rememberSaveable { mutableStateOf(false) }
    var putting by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var removing by rememberSaveable { mutableStateOf<Long?>(null) }
    val deleted = stringResource(R.string.goal_deleted)
    val (put, took, dropped) = Triple(stringResource(R.string.goal_put_done), stringResource(R.string.goal_took_done), stringResource(R.string.goal_put_deleted))
    val form = guard(Secret.ALL)
    val free = data.freeSavings
    NotePage(g.row.name, null, nav, {
        More(listOfNotNull(
            Triple(R.drawable.ic_bag, R.string.goal_bought) { form { buying = true } }.takeIf { g.has > 0 },
            Triple(R.drawable.ic_edit, R.string.goal_change) { form { nav.open(GoalFormPlace(g.row.id)) } },
            Triple(R.drawable.ic_trash, R.string.delete) {
                var gone: GoalGone? = null
                nav.undoable(deleted, { gone = db.dao().removeGoal(g.row) }) { gone?.let { db.dao().bringBack(it) } }
            },
        ))
    }, top = {
        FigureTop(stringResource(R.string.goal_has), g.has, stringResource(R.string.left_more, Money(g.left).text(lang)).takeIf { g.left > 0 }, if (g.left > 0) stringResource(R.string.goal_by, texts.month(g.by, today)) else stringResource(R.string.goal_full))
        ShareBar(g.has.toFloat() / g.row.targetMinor.coerceAtLeast(1))
        val buttons = @Composable { each: Modifier ->
            if (g.left == 0L) OnNote(R.string.goal_bought, true, each) { form { buying = true } } else OnNote(R.string.goal_put, true, each) { putting = true }
            if (g.has > 0) OnNote(R.string.goal_take, false, each) { putting = false }
        }
        val room = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
        if (largeText) Column(room, Arrangement.spacedBy(8.dp)) { buttons(Modifier.fillMaxWidth()) } else Row(room, Arrangement.spacedBy(10.dp)) { buttons(Modifier.weight(1f)) }
    }) {
        val more = pace != null && g.row.eachMinor in 1..<pace.each
        if (more && pace != null) item("more") { TakesMore(g, pace, texts, today, db, nav) }
        else if (g.left > 0) item("pace") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Glyph(R.drawable.ic_plan, null, Modifier.size(22.dp), colours.accText)
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (pace == null) stringResource(R.string.goal_time_over, texts.month(g.by, today)) else if (g.from != null && g.from > month) stringResource(R.string.goal_starts, texts.month(g.from, today), Money(pace.each).text(lang))
                        else stringResource(R.string.goal_in_time, Money(pace.each).text(lang)),
                    )
                    if (pace != null && pace.still in 1..<pace.want) Text(stringResource(R.string.goal_still, Money(pace.still).text(lang)), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        // The months it was for with nothing in them, beside the ones with
        val missed = g.said.filterValues { it.way == GoalMonthRow.SKIP }.keys.filter { data.put(g, it) == 0L }.sortedDescending()
        if (g.puts.isNotEmpty() || missed.isNotEmpty()) item("puts") {
            Column {
                if (g.left > 0) Gap()
                PartHead(stringResource(R.string.goal_puts))
                missed.forEachIndexed { i, m -> PlainRow(texts.month(m, today), stringResource(R.string.goal_missed), null, i == 0, lead = { Glyph(R.drawable.ic_plan, null, Modifier.padding(end = 14.dp).size(22.dp), colours.ink3) }, onTap = null) }
                g.puts.forEachIndexed { i, p ->
                    val out = p.amountMinor < 0
                    val e = p.entryId
                    PlainRow(texts.day(Instant.ofEpochMilli(p.at).dhakaDate(), today), stringResource(if (out) R.string.goal_took else if (e == null && p.month != null) R.string.goal_marked else if (e == null) R.string.goal_from_saved else R.string.goal_with_entry), p.amountMinor, i == 0 && missed.isEmpty(), lead = {
                        Glyph(if (out) R.drawable.ic_out else R.drawable.ic_in, null, Modifier.padding(end = 14.dp).size(22.dp), colours.accText)
                    }) { if (e == null) removing = p.id else nav.open(EntryPlace(e)) }
                }
            }
        }
    }
    putting?.let { into ->
        AmountSheet(g.row.name, if (into) R.string.goal_put else R.string.goal_take, if (into) minOf(pace?.let { it.still.takeIf { s -> s > 0 } ?: it.each } ?: 0, (free ?: Long.MAX_VALUE).coerceAtLeast(0)) else 0, { putting = null }, { minor ->
            if (into && free != null && minor > free) stringResource(R.string.goal_too_much) else if (!into && minor > g.has) stringResource(R.string.goal_not_there) else null
        }, { minor ->
            var id = 0L
            nav.undoable(if (into) put else took, { id = db.dao().insertPut(GoalPutRow(goalId = g.row.id, amountMinor = if (into) minor else -minor, at = System.currentTimeMillis(), month = month.toString())) }) { db.dao().removePut(id) }
        }) {
            if (into) FreeLine(free) else Text(stringResource(R.string.goal_take_note), Modifier.padding(horizontal = 4.dp, vertical = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (buying) Bought(g, data, texts, today, db, nav) { buying = false }
    g.puts.firstOrNull { it.id == removing }?.let { p ->
        Question(stringResource(R.string.goal_put_delete), { removing = null }, stringResource(R.string.goal_put_delete_body), R.string.delete, R.string.cancel) {
            removing = null
            nav.undoable(dropped, { db.dao().removePut(p.id) }) { db.dao().insertPuts(listOf(p)) }
        }
    }
}

/** What of your savings is in no goal yet, or that they aren't counted twice when the app can't know. */
@Composable
private fun FreeLine(free: Long?) = VeilText(Secret.BALANCE, Modifier.padding(horizontal = 4.dp, vertical = 12.dp), colours.ink2, MaterialTheme.typography.bodyMedium) {
    if (free == null) stringResource(R.string.goal_only_parts) else stringResource(R.string.goal_free, it.of(Money(free.coerceAtLeast(0)).text(lang)))
}

/** A button on the green: the first one filled. */
@Composable
private fun OnNote(@StringRes text: Int, filled: Boolean, modifier: Modifier, onTap: () -> Unit) = Box(
    modifier.clip(RoundedCornerShape(10.dp)).background(if (filled) Band.ink else Band.ink.copy(alpha = 0.2f)).clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), Alignment.Center,
) { Text(stringResource(text), color = if (filled) Band.back else Band.ink, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium) }

/** Months left out made it dearer: agree to that, or take longer at what it was. */
@Composable
private fun TakesMore(g: Goal, pace: Pace, texts: EntryTexts, today: LocalDate, db: AppDb, nav: Nav) = Column(Modifier.background(colours.page).padding(12.dp)) {
    val was = g.row.eachMinor
    val later = pace.from.plusMonths((g.left + was - 1) / was - 1)
    val (kept, moved) = stringResource(R.string.saved_done) to stringResource(R.string.goal_moved)
    fun set(row: GoalRow, done: String) = nav.undoable(done, { db.dao().saveGoal(row) }) { db.dao().saveGoal(g.row) }
    val sum = Money(pace.each).text(lang)
    Ask(stringResource(R.string.goal_more_now, sum), stringResource(R.string.goal_more_was, Money(was).text(lang), texts.month(g.by, today)) + "\n" + stringResource(R.string.goal_later_small, Money(was).text(lang), texts.month(later, today))) {
        TonalButton(stringResource(R.string.goal_more_ok, sum)) { set(g.row.copy(eachMinor = pace.each), kept) }
        SecondButton(stringResource(R.string.goal_later)) { set(g.row.copy(byMonth = later.toString()), moved) }
    }
}

/** Its price, or the entry an SMS already wrote for it: twice would be wrong. */
@Composable
private fun Bought(g: Goal, data: EntriesData, texts: EntryTexts, today: LocalDate, db: AppDb, nav: Nav, onClose: () -> Unit) {
    val near = remember(data, today) {
        data.lines.filter { it.hiddenAt == null && it.countAs == CountAs.SPENT && it.direction == Direction.OUT && it.currency == Money.BDT && !it.fromSaved && !it.saved && it.day >= today.minusDays(30) && it.amountMinor * 2 >= g.row.targetMinor && it.amountMinor <= g.row.targetMinor * 2 }.take(3)
    }
    var writing by rememberSaveable { mutableStateOf(near.isEmpty()) }
    val done = stringResource(R.string.goal_bought_done)
    fun buy(minor: Long, entry: Long?) {
        var was: Pair<GoalGone, Long>? = null
        nav.undoable(done, { was = db.buyGoal(g.row, minor, entry, System.currentTimeMillis()) }) { was?.let { db.unbuyGoal(it.first, it.second, entry == null, System.currentTimeMillis()) } }
    }
    if (writing) AmountSheet(g.row.name, R.string.goal_bought_how, g.row.targetMinor, onClose, { null }, { buy(it, null) }) {
        Text(stringResource(R.string.goal_bought_small), Modifier.padding(horizontal = 4.dp, vertical = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    } else Sheet(onClose) { answer ->
        SheetTitle(stringResource(R.string.goal_bought_which))
        Text(stringResource(R.string.goal_bought_small), Modifier.padding(top = 4.dp, bottom = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        near.forEach { e ->
            Row(Modifier.fillMaxWidth().rowTap(Modifier.clickable(role = Role.Button) { answer { onClose(); buy(e.amountMinor, e.id) } }).heightIn(min = 56.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(texts.title(e))
                    Text(texts.day(e.day, today), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
                }
                Text(Money(e.amountMinor).text(lang), style = MaterialTheme.typography.labelLarge)
            }
            HorizontalDivider(color = colours.rule)
        }
        QuietButton(stringResource(R.string.goal_bought_none), Modifier.fillMaxWidth()) { writing = true }
    }
}

/** The month's question about your goals (owner, 26 Dec): one card however many they are, each with its own tick and amount. */
@Composable
internal fun AskGoals(ask: GoalAsk, data: EntriesData, today: LocalDate, db: AppDb, nav: Nav) {
    val month = data.months.of(today)
    val key = month.toString()
    val ids = ask.goals.map { it.first.row.id }
    var off by rememberSaveable(key, ids.toString()) { mutableStateOf(ArrayList<Long>()) }
    var own by rememberSaveable(key, ids.toString()) { mutableStateOf(HashMap<Long, Long>()) }
    var typing by rememberSaveable { mutableStateOf<Long?>(null) }
    // What isn't kept, while it's being asked where that goes
    var leaving by rememberSaveable { mutableStateOf(false) }
    val sum = { g: Goal, still: Long -> own[g.row.id] ?: still }
    val loose = data.looseSavings(month)
    val (saved, skipped, later) = Triple(stringResource(R.string.goal_put_done), stringResource(R.string.goal_left_out), stringResource(R.string.goal_ask_later))

    fun answer(kept: Map<Long, Long>, way: String, toSpend: Boolean = false) {
        val said = ask.goals.map { (g, still) ->
            val on = g.row.id in kept
            val before = g.said[month]
            GoalMonthRow(g.row.id, key, if (on) GoalMonthRow.DONE else way, before?.amountMinor, if (!on && toSpend) still else 0)
        }
        var did: GoalsKept? = null
        nav.undoable(if (kept.isNotEmpty()) saved else if (way == GoalMonthRow.UNSURE) later else skipped, { did = db.keepGoals(kept, said, key, loose, data.saved != null, System.currentTimeMillis()) }) { did?.let { db.unkeepGoals(it, System.currentTimeMillis()) } }
    }
    val keeps = { ask.goals.filter { it.first.row.id !in off }.associate { (g, still) -> g.row.id to sum(g, still) }.filterValues { it > 0 } }
    // Held until now, so it goes somewhere: only with a plan is there a somewhere
    val asksWhere = ask.end && data.plan != null && data.monthMoney(month, today).income > 0
    val leave = { kept: Map<Long, Long> -> if (asksWhere && kept.size < ask.goals.size) leaving = true else answer(kept, GoalMonthRow.SKIP) }
    val total = ask.goals.sumOf { it.second }
    val small = if (ask.end) stringResource(R.string.goal_ask_held) else if (loose >= total) stringResource(R.string.goal_ask_from, Money(loose).text(lang)) else stringResource(R.string.goal_ask_small)

    val one = ask.goals.singleOrNull()
    if (one != null) Ask(stringResource(if (ask.end) R.string.goal_ask_end else R.string.goal_ask, one.first.row.name, Money(one.second).text(lang)), small) {
        TonalButton(stringResource(R.string.goal_kept)) { answer(mapOf(one.first.row.id to one.second), GoalMonthRow.SKIP) }
        SecondButton(stringResource(R.string.goal_not_now)) { off = ArrayList(ids); leave(emptyMap()) }
        SecondButton(stringResource(R.string.goal_other)) { typing = one.first.row.id }
        if (!ask.end) SecondButton(stringResource(R.string.goal_decide)) { answer(emptyMap(), GoalMonthRow.UNSURE) }
    } else Panel {
        Text(stringResource(if (ask.end) R.string.goal_ask_many_end else R.string.goal_ask_many), Modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
        Text(small, Modifier.padding(top = 2.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
        ask.goals.forEachIndexed { i, (g, still) ->
            val on = g.row.id !in off
            if (i > 0) HorizontalDivider(color = colours.rule)
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).rowTap(Modifier.toggleable(on, role = Role.Checkbox) { off = ArrayList(if (it) off - g.row.id else off + g.row.id) }).heightIn(min = 56.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Tick(on)
                    Column {
                        Text(g.row.name, color = if (on) colours.ink else colours.ink3)
                        Text(if (on) stringResource(R.string.goal_then, Money(g.has + sum(g, still)).text(lang)) else stringResource(R.string.goal_not_now), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (on) Typable(sum(g, still)) { typing = g.row.id }
            }
        }
        FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) {
            val kept = keeps()
            if (kept.isNotEmpty()) TonalButton(stringResource(R.string.goal_kept_sum, Money(kept.values.sum()).text(lang))) { leave(kept) }
            SecondButton(stringResource(R.string.goal_none_now)) { off = ArrayList(ids); leave(emptyMap()) }
            if (!ask.end) SecondButton(stringResource(R.string.goal_decide)) { answer(emptyMap(), GoalMonthRow.UNSURE) }
        }
    }
    ask.goals.firstOrNull { it.first.row.id == typing }?.let { (g, still) ->
        var typed by rememberSaveable(typing) { mutableStateOf<Long?>(sum(g, still)) }
        // Only Done takes it: closing the pad leaves the question as it was
        PadSheet(typed, { typed = it }, onDone = {
            val minor = minOf(it, g.left)
            if (minor > 0) { if (one != null) answer(mapOf(g.row.id to minor), GoalMonthRow.SKIP) else own = HashMap(own + (g.row.id to minor)) }
        }) { typing = null }
    }
    if (leaving) {
        val kept = keeps()
        val gone = ask.goals.filter { it.first.row.id !in kept }.sumOf { it.second }
        var spend by rememberSaveable { mutableStateOf(true) }
        Sheet({ leaving = false }) { close ->
            SheetTitle(stringResource(R.string.goal_where, Money(gone).text(lang)))
            Column(Modifier.selectableGroup()) {
                Answer(stringResource(R.string.goal_to_spend), stringResource(R.string.goal_to_spend_small), spend) { spend = true }
                HorizontalDivider(color = colours.rule)
                Answer(stringResource(R.string.goal_stay), stringResource(R.string.goal_stay_small), !spend) { spend = false }
            }
            MainButton(stringResource(R.string.ok), Modifier.fillMaxWidth().padding(top = 12.dp)) { close { leaving = false; answer(kept, GoalMonthRow.SKIP, spend) } }
        }
    }
}

/** A tick that its row turns on and off. Null is a dash: held, and not decided. */
@Composable
internal fun Tick(on: Boolean?) = TriStateCheckbox(
    if (on == null) ToggleableState.Indeterminate else ToggleableState(on), null,
    colors = CheckboxDefaults.colors(checkedColor = colours.acc, uncheckedColor = colours.ink3, checkmarkColor = colours.onAcc),
)

/** An amount you can type over, underlined as one. */
@Composable
internal fun Typable(minor: Long, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.labelLarge, onTap: () -> Unit) = Text(
    Money(minor).text(lang), modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = stringResource(R.string.part_type), role = Role.Button, onClick = onTap).heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 6.dp),
    textAlign = TextAlign.Center, style = style.copy(textDecoration = TextDecoration.Underline),
)

/** What for, how much, by when and from when. Someone saving for it already says how much there is, not each month of it. */
@Composable
fun GoalForm(data: EntriesData, place: GoalFormPlace, db: AppDb, scope: CoroutineScope, nav: Nav) = Column(Modifier.fillMaxSize()) {
    val texts = rememberTexts(data, emptyMap())
    val was = remember { data.goals.firstOrNull { it.row.id == place.id } }
    val today = Instant.now().dhakaDate()
    val now = data.months.of(today)
    TopBar(stringResource(if (was == null) R.string.goal_new else R.string.goal_change), nav.back)
    var name by rememberSaveable { mutableStateOf(was?.row?.name.orEmpty()) }
    var target by rememberSaveable { mutableStateOf(was?.row?.targetMinor ?: place.target) }
    var by by rememberSaveable { mutableStateOf(was?.row?.byMonth ?: place.by ?: now.plusMonths(6).toString()) }
    var next by rememberSaveable { mutableStateOf(if (was == null) place.next ?: data.lateIn(today) else was.from != null && was.from > now) }
    var already by rememberSaveable { mutableStateOf(false) }
    var begin by rememberSaveable { mutableStateOf(0L) }
    var thisIn by rememberSaveable { mutableStateOf(true) }
    var inPlan by rememberSaveable { mutableStateOf(was?.row?.inPlan ?: true) }
    // Its next page is the plan, so it's in there
    val toPlan = place.by != null
    // It would tell a hidden salary
    val salary = LocalSecrets.current.hide(Secret.SALARY)
    val room = remember(data, today, salary) { if (toPlan && !salary) data.goalRoom(today) else null }
    // What you'd rather keep a month, and then the month comes from it. 0 is the other way round
    var own by rememberSaveable { mutableStateOf(was?.row?.ownMinor ?: place.own) }
    // Which amount the pad is for
    var pad by rememberSaveable { mutableStateOf<GoalPad?>(null) }
    var missing by rememberSaveable { mutableStateOf<Int?>(null) }
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(name, target, begin, already) { missing = null }
    val free = data.freeSavings
    val has = if (already) begin else 0
    // Begun already, its first month stays
    val begun = was != null && (was.from == null || was.from <= now)
    val from = if (begun) was?.from else if (if (already) thisIn else next) now.plusMonths(1) else now
    // The first month still to keep for, and what's left from there
    val far = (from ?: now).plusMonths(36)
    val open = was?.copy(row = was.row.copy(targetMinor = target, fromMonth = from?.toString(), byMonth = far.toString(), ownMinor = 0))
    val begins = open?.let { data.pace(it, now)?.from } ?: from ?: now
    val rest = if (open == null) target - has else open.left + if (begins == now) data.put(open, now) else 0
    val slow = own > 0 && rest > 0 && doneBy(rest, own, begins) == null
    val until = maxOf(if (own > 0 && rest > 0) doneBy(rest, own, begins) ?: begins.plusMonths(35) else YearMonth.parse(by), from ?: now)
    fun row(at: Long) = (was?.row ?: GoalRow(name = "", targetMinor = 0, byMonth = "", createdAt = at)).copy(name = name.trim(), targetMinor = target, byMonth = until.toString(), fromMonth = from?.toString(), inPlan = inPlan, ownMinor = own)
    val pace = if (was == null) pace(target - has, until, from ?: now, own) else data.pace(was.copy(row = row(0)), now)

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        Panel {
            Field(R.string.goal_what) { Well { Typing(name, stringResource(R.string.goal_what_hint), { name = it.take(60) }) } }
            Field(R.string.goal_much) { AmountWell(target.takeIf { it > 0 }) { pad = GoalPad.ALL } }
            Field(R.string.goal_when) { Choice(texts.month(until, today), R.string.goal_when, ((0L..24).map((from ?: now)::plusMonths) + until).filter { it >= (from ?: now) }.distinct().sorted().map { it.toString() to texts.month(it, today) }) { by = it; own = 0 } }
            if (pace != null || target == 0L) Field(R.string.goal_each) { AmountWell(pace?.each ?: own.takeIf { it > 0 }) { pad = GoalPad.EACH } }
            if (!begun) Field(R.string.goal_since) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(stringResource(R.string.goal_this), !already && !next) { already = false; next = false }
                    Chip(stringResource(R.string.goal_next), !already && next) { already = false; next = true }
                    if (was == null) Chip(stringResource(R.string.goal_already), already) { already = true }
                }
            }
            if (already) {
                Field(R.string.goal_so_far) {
                    AmountWell(begin.takeIf { it > 0 }) { pad = GoalPad.SO_FAR }
                    if (free != null) FreeLine(free)
                }
                SwitchRow(stringResource(R.string.goal_this_in), null, thisIn, side = 0.dp) { thisIn = it }
            }
            if (!toPlan) SwitchRow(stringResource(R.string.goal_in_plan), stringResource(R.string.goal_in_plan_small), inPlan, side = 0.dp) { inPlan = it }
        }
        if (target > 0 && pace != null) Column(Modifier.padding(horizontal = 16.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.goal_enough, Money(pace.each).text(lang)), color = colours.accText, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            Text(if (pace.months == 1) texts.month(pace.from, today) else pluralStringResource(R.plurals.goal_months, pace.months, pace.months.toLong().lakh(lang), pace.from.month.text(lang, long = true), until.month.text(lang, long = true)), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
            if (slow) Text(stringResource(R.string.goal_own_slow, Money(own).text(lang)), color = colours.short, style = MaterialTheme.typography.bodyMedium)
            if (room != null && pace.each > room) Text(stringResource(R.string.afford_over_room, Money(pace.each - room).text(lang)), color = colours.short, style = MaterialTheme.typography.bodyMedium)
        }
        // The month that takes nothing from anywhere else, one tap away
        if (room != null && pace != null && pace.each > room) doneBy(rest, room / 100_00 * 100_00, begins)?.let { easy -> LinkText(stringResource(R.string.goal_easy, texts.month(easy, today)), colours.accText) { by = easy.toString(); own = 0 } }
    }
    Column(Modifier.navigationBarsPadding().imePadding().padding(12.dp), Arrangement.spacedBy(8.dp)) {
        missing?.let { Text(stringResource(it), Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium) }
        MainButton(stringResource(if (toPlan) R.string.afford_in_plan else R.string.save), Modifier.fillMaxWidth()) {
            missing = when {
                name.isBlank() -> R.string.goal_no_name
                target == 0L -> R.string.amount_missing
                has > target -> R.string.goal_begin_big
                free != null && has > free.coerceAtLeast(0) -> R.string.goal_too_much
                else -> null
            }
            if (missing == null && toPlan) nav.open(SplitPlace(PlanIdea(name = name.trim(), target = target, by = until.toString(), from = (from ?: now).toString(), has = has, each = pace?.each ?: 0, own = own)))
            else if (missing == null && !saved) {
                saved = true
                val at = System.currentTimeMillis()
                scope.launch { db.dao().addGoal(row(at).copy(eachMinor = pace?.each ?: 0), has, at) }
                nav.gone(place)
            }
        }
    }
    pad?.let { on ->
        // What you typed, even nothing: with none, the month's own sum would come back while you're still deleting
        var each by rememberSaveable { mutableStateOf<Long?>(null) }
        val minor = when (on) { GoalPad.ALL -> target; GoalPad.SO_FAR -> begin; GoalPad.EACH -> each ?: if (own > 0) own else pace?.each ?: 0 }
        PadSheet(minor, { val to = it ?: 0; when (on) { GoalPad.ALL -> target = to; GoalPad.SO_FAR -> begin = to; GoalPad.EACH -> { each = to; own = to } } }) { pad = null }
    }
}

/** What the goal form's pad types: all it takes, what there is so far, or what you keep a month. */
private enum class GoalPad { ALL, SO_FAR, EACH }

/** "Which goal is it for?", once you saved something: asked before it's written, so one Undo takes both back. 0 is none. */
@Composable
internal fun GoalSheet(goals: List<Goal>, minor: Long, onClose: () -> Unit, onSave: (Long) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(goals.firstOrNull()?.row?.id ?: 0) }
    Sheet(onClose) { answer ->
        SheetTitle(stringResource(R.string.goal_which))
        Column(Modifier.selectableGroup()) {
            goals.forEach { g ->
                Answer(g.row.name, stringResource(R.string.goal_then, Money(g.has + minor).text(lang)), chosen == g.row.id) { chosen = g.row.id }
                HorizontalDivider(color = colours.rule)
            }
            Answer(stringResource(R.string.goal_none), stringResource(R.string.goal_none_small), chosen == 0L) { chosen = 0 }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(top = 12.dp)) { answer { onSave(chosen) } }
    }
}
