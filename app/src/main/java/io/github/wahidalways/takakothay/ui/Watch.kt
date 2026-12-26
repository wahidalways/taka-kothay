package io.github.wahidalways.takakothay.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Gap
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.GoalPutRow
import io.github.wahidalways.takakothay.data.GoalRow
import io.github.wahidalways.takakothay.data.Secret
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

/** A new goal, or with [id] a change to one. */
@Serializable
data class GoalFormPlace(val id: Long? = null) : NavKey

/** The Plan's limits, a bar each. */
@Composable
internal fun LimitsPart(data: EntriesData, texts: EntryTexts, db: AppDb, today: LocalDate, line: Boolean, nav: Nav, onLimit: SaveLimit) = Column {
    val month = data.months.of(today)
    val limits = remember(data, today) { data.limits(month) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var setting by rememberSaveable { mutableStateOf<Long?>(null) }
    val form = guard(Secret.ALL)
    if (line) Gap()
    PartHead(stringResource(R.string.limits))
    if (limits.isEmpty()) Text(stringResource(R.string.limits_none), Modifier.padding(horizontal = 24.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    limits.forEachIndexed { i, l ->
        PlanRow(texts.category(l.category), l.used, l.used.toFloat() / l.minor, i == 0, over = l.over, small = {
            if (l.over) stringResource(R.string.part_over, it.of(Money(l.minor).text(lang)), it.of(Money(l.used - l.minor).text(lang)))
            else stringResource(R.string.limit_left, it.of(Money(l.minor).text(lang)), it.of(Money(l.minor - l.used).text(lang)))
        }) { nav.open(CategoryPlace(l.category, month.toString(), limited = true)) }
    }
    AddRow(R.string.limit_add) { picking = true }
    val instead = stringResource(R.string.limit_saving)
    if (picking) CategorySheet(data, texts, db, null, onClose = { picking = false }, title = stringResource(R.string.limit_add)) { id ->
        picking = false
        // Savings aren't spending: more of them is better
        if (id in data.categories.toCore().savings) nav.undoable(instead, {}, null) else form { setting = id }
    }
    setting?.let { id -> LimitSheet(data, id, texts, today, nav, onLimit) { setting = null } }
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
internal fun GoalsPart(data: EntriesData, texts: EntryTexts, today: LocalDate, nav: Nav) = Column {
    val form = guard(Secret.ALL)
    Gap()
    val veil = veil(Secret.BALANCE)
    PartHead(stringResource(R.string.goals), data.saved?.takeIf { data.goals.isNotEmpty() }?.let { stringResource(R.string.goals_from, veil.of(Money(it).text(lang))) })
    if (data.goals.isEmpty()) Text(stringResource(R.string.goals_none), Modifier.padding(horizontal = 24.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    data.goals.forEachIndexed { i, g ->
        val pace = g.pace(today)
        val by = texts.month(g.by, today)
        PlanRow(g.row.name, g.has, g.has.toFloat() / g.row.targetMinor.coerceAtLeast(1), i == 0, small = {
            val whole = it.of(Money(g.row.targetMinor).text(lang))
            if (g.left == 0L) stringResource(R.string.goal_there, whole) else if (pace == null) stringResource(R.string.goal_late, whole, by) else stringResource(R.string.goal_pace, whole, by, it.of(Money(pace.each).text(lang)))
        }) { nav.open(GoalPlace(g.row.id)) }
    }
    // Your savings paid for something since: the goals can't all have what they say
    val free = data.freeSavings
    if (free != null && free < 0) VeilText(Secret.BALANCE, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), colours.short, MaterialTheme.typography.bodyMedium) { stringResource(R.string.goals_over, it.of(Money(-free).text(lang))) }
    AddRow(R.string.goal_add) { form { nav.open(GoalFormPlace()) } }
}

/** One goal: what's in it, what it takes to be in time, and each time you put something in or took it out. */
@Composable
fun GoalScreen(data: EntriesData, place: GoalPlace, db: AppDb, nav: Nav) {
    val g = data.goals.firstOrNull { it.row.id == place.id }
    LaunchedEffect(g == null) { if (g == null) nav.gone(place) }
    if (g == null) return
    val texts = rememberTexts(data, emptyMap())
    val today = Instant.now().dhakaDate()
    val pace = g.pace(today)
    var putting by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var removing by rememberSaveable { mutableStateOf<Long?>(null) }
    val deleted = stringResource(R.string.goal_deleted)
    val (put, took, dropped) = Triple(stringResource(R.string.goal_put_done), stringResource(R.string.goal_took_done), stringResource(R.string.goal_put_deleted))
    val form = guard(Secret.ALL)
    val free = data.freeSavings
    NotePage(g.row.name, null, nav, {
        More(listOf(
            Triple(R.drawable.ic_edit, R.string.goal_change) { form { nav.open(GoalFormPlace(g.row.id)) } },
            Triple(R.drawable.ic_trash, R.string.delete) {
                var puts = emptyList<GoalPutRow>()
                nav.undoable(deleted, { puts = db.dao().removeGoal(g.row.id) }) { db.dao().saveGoal(g.row); db.dao().insertPuts(puts) }
            },
        ))
    }, top = {
        FigureTop(stringResource(R.string.goal_has), g.has, stringResource(R.string.left_more, Money(g.left).text(lang)).takeIf { g.left > 0 }, if (g.left > 0) stringResource(R.string.goal_by, texts.month(g.by, today)) else stringResource(R.string.goal_full))
        ShareBar(g.has.toFloat() / g.row.targetMinor.coerceAtLeast(1))
        val buttons = @Composable { each: Modifier ->
            OnNote(R.string.goal_put, true, each) { putting = true }
            if (g.has > 0) OnNote(R.string.goal_take, false, each) { putting = false }
        }
        val room = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
        if (largeText) Column(room, Arrangement.spacedBy(8.dp)) { buttons(Modifier.fillMaxWidth()) } else Row(room, Arrangement.spacedBy(10.dp)) { buttons(Modifier.weight(1f)) }
    }) {
        if (g.left > 0) item("pace") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Glyph(R.drawable.ic_plan, null, Modifier.size(22.dp), colours.accText)
                Text(if (pace == null) stringResource(R.string.goal_time_over, texts.month(g.by, today)) else stringResource(R.string.goal_in_time, Money(pace.each).text(lang)))
            }
        }
        if (g.puts.isNotEmpty()) item("puts") {
            Column {
                if (g.left > 0) Gap()
                PartHead(stringResource(R.string.goal_puts))
                g.puts.forEachIndexed { i, p ->
                    val out = p.amountMinor < 0
                    val e = p.entryId
                    PlainRow(texts.day(Instant.ofEpochMilli(p.at).dhakaDate(), today), stringResource(if (out) R.string.goal_took else if (e == null) R.string.goal_from_saved else R.string.goal_with_entry), p.amountMinor, i == 0, lead = {
                        Glyph(if (out) R.drawable.ic_out else R.drawable.ic_in, null, Modifier.padding(end = 14.dp).size(22.dp), colours.accText)
                    }) { if (e == null) removing = p.id else nav.open(EntryPlace(e)) }
                }
            }
        }
    }
    putting?.let { into ->
        AmountSheet(g.row.name, if (into) R.string.goal_put else R.string.goal_take, if (into) minOf(pace?.each ?: 0, (free ?: Long.MAX_VALUE).coerceAtLeast(0)) else 0, { putting = null }, { minor ->
            if (into && free != null && minor > free) stringResource(R.string.goal_too_much) else if (!into && minor > g.has) stringResource(R.string.goal_not_there) else null
        }, { minor ->
            var id = 0L
            nav.undoable(if (into) put else took, { id = db.dao().insertPut(GoalPutRow(goalId = g.row.id, amountMinor = if (into) minor else -minor, at = System.currentTimeMillis())) }) { db.dao().removePut(id) }
        }) {
            if (into) FreeLine(free) else Text(stringResource(R.string.goal_take_note), Modifier.padding(horizontal = 4.dp, vertical = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        }
    }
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

/** What for, how much and by when; and for a new one, what of your savings goes in at once. */
@Composable
fun GoalForm(data: EntriesData, place: GoalFormPlace, db: AppDb, scope: CoroutineScope, nav: Nav) = Column(Modifier.fillMaxSize()) {
    val texts = rememberTexts(data, emptyMap())
    val was = remember { data.goals.firstOrNull { it.row.id == place.id } }
    val today = Instant.now().dhakaDate()
    val now = YearMonth.from(today)
    TopBar(stringResource(if (was == null) R.string.goal_new else R.string.goal_change), nav.back)
    var name by rememberSaveable { mutableStateOf(was?.row?.name.orEmpty()) }
    var target by rememberSaveable { mutableStateOf(was?.row?.targetMinor ?: 0L) }
    var by by rememberSaveable { mutableStateOf(was?.row?.byMonth ?: now.plusMonths(6).toString()) }
    var begin by rememberSaveable { mutableStateOf(0L) }
    // Which amount the pad is for: true is the goal's
    var pad by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var missing by rememberSaveable { mutableStateOf<Int?>(null) }
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(name, target, begin) { missing = null }
    val free = data.freeSavings
    val until = YearMonth.parse(by)
    val left = target - if (was == null) begin else was.has
    val pace = if (was == null) pace(left, until, today, begin > 0) else Goal(was.row.copy(targetMinor = target, byMonth = by), was.puts).pace(today)

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        Panel {
            Field(R.string.goal_what) { Well { Typing(name, stringResource(R.string.goal_what_hint), { name = it.take(60) }) } }
            Field(R.string.goal_much) { AmountWell(target.takeIf { it > 0 }, Modifier.clickable(role = Role.Button) { pad = true }) }
            Field(R.string.goal_when) { Choice(texts.month(until, today), R.string.goal_when, ((0L..24).map(now::plusMonths) + until).distinct().sorted().map { it.toString() to texts.month(it, today) }) { by = it } }
            if (was == null) Field(R.string.goal_now) {
                AmountWell(begin.takeIf { it > 0 }, Modifier.clickable(role = Role.Button) { pad = false })
                FreeLine(free)
            }
        }
        if (target > 0 && pace != null) Column(Modifier.padding(horizontal = 16.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.goal_enough, Money(pace.each).text(lang)), color = colours.accText, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            Text(if (pace.months == 1) texts.month(pace.from, today) else pluralStringResource(R.plurals.goal_months, pace.months, pace.months.toLong().lakh(lang), pace.from.month.text(lang, long = true), until.month.text(lang, long = true)), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
        }
    }
    Column(Modifier.navigationBarsPadding().imePadding().padding(12.dp), Arrangement.spacedBy(8.dp)) {
        missing?.let { Text(stringResource(it), Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium) }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth()) {
            missing = when {
                name.isBlank() -> R.string.goal_no_name
                target == 0L -> R.string.amount_missing
                begin > target -> R.string.goal_begin_big
                free != null && begin > free.coerceAtLeast(0) -> R.string.goal_too_much
                else -> null
            }
            if (missing == null && !saved) {
                saved = true
                val at = System.currentTimeMillis()
                scope.launch { db.dao().addGoal((was?.row ?: GoalRow(name = "", targetMinor = 0, byMonth = "", createdAt = at)).copy(name = name.trim(), targetMinor = target, byMonth = by), begin, at) }
                nav.gone(place)
            }
        }
    }
    pad?.let { whole -> PadSheet(if (whole) target else begin, { if (whole) target = it ?: 0 else begin = it ?: 0 }) { pad = null } }
}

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
