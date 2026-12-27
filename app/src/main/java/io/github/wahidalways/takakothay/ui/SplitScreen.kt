package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.OneMonth
import io.github.wahidalways.takakothay.core.about
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.GoalMonthRow
import io.github.wahidalways.takakothay.data.GoalPutRow
import io.github.wahidalways.takakothay.data.GoalRow
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Splitting what came in (design/mockups/salary-plan, owner 25 Dec): savings, a part for family and others you add, and
// your own spending. Savings is whatever the others leave, so every taka always has a place.

/** Plan my month, with [idea] already in it. Whoever opens it has proved it's them: it shows what came in. */
@Serializable
data class SplitPlace(val idea: PlanIdea? = null) : NavKey

/**
 * What "Can I afford it?" would change (design/mockups/afford-plan-note), which nothing is until you keep it: [take] moves
 * from this month's savings to your own spending, or [name] is a new goal of [target] by the month [by], with [has] in it
 * already and [each] a month [from] then on, [own] when you said it yourself (design/mockups/afford-goal-note).
 */
@Serializable
data class PlanIdea(val take: Long = 0, val name: String = "", val target: Long = 0, val by: String = "", val from: String = "", val has: Long = 0, val each: Long = 0, val own: Long = 0)

/** What the page has while you change it, and how one amount moves the others. */
data class Split(val income: Long, val pocket: Long, val parts: Map<Long, Long>) {
    /** What the others leave. Below zero, they're more than came in. */
    val savings: Long get() = income - pocket - parts.values.sum()

    /** Saving more leaves less for yourself. The parts stay. */
    fun save(minor: Long) = copy(pocket = (income - parts.values.sum() - minor).coerceAtLeast(0))

    /** A bigger part comes out of your own spending, and then out of savings. With no income known there's nothing to share out. */
    fun part(id: Long, minor: Long) = copy(parts = parts + (id to minor), pocket = if (income == 0L) pocket else (pocket - minor + (parts[id] ?: 0)).coerceAtLeast(0))

    fun plan(): MonthPlan = parts.filterValues { it > 0 }.let { MonthPlan(save = false, pocket + it.values.sum(), it) }

    companion object {
        /** From the plan you had, or a first guess: a fifth to save, and for [family] what it got lately. */
        fun of(was: MonthPlan?, income: Long, family: Pair<Long, Long>?): Split {
            val parts = was?.parts ?: emptyMap()
            val shown = (family?.let { (id, lately) -> mapOf(id to if (was == null) lately else 0) } ?: emptyMap()) + parts
            val rest = income - shown.values.sum()
            val pocket = when {
                was == null -> rest - income / 5 / 500_00 * 500_00
                was.save -> rest - was.minor
                else -> was.minor - parts.values.sum()
            }
            return Split(income, pocket.coerceAtLeast(0), shown)
        }
    }
}

@Composable
fun SplitScreen(data: EntriesData, place: SplitPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav, onPlan: (MonthPlan?) -> Unit) {
    val has = Secret.SALARY in LocalSecrets.current
    // Until you leave the page (owner, 26 Dec)
    var asked by rememberSaveable { mutableStateOf(guesses(data)) }
    val gone = gone(Secret.SALARY)
    val seen = asked && !gone
    val see = if (gone) guard(Secret.SALARY) else LocalSee.current
    CompositionLocalProvider(LocalSecrets provides if (has && !seen) setOf(Secret.SALARY) else emptySet(), LocalReveal provides { _ -> see { asked = true } }) {
        Sharing(data, place, senders, db, scope, nav, if (has) seen else null, { if (seen) asked = false else see { asked = true } }, onPlan)
    }
}

/** The page itself. [seen] is whether a salary you hide shows, null when you don't, and [onEye] turns that. Hidden, nothing that would tell it is there: not what's saved, and not when a plan is too big. */
@Composable
private fun Sharing(data: EntriesData, place: SplitPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav, seen: Boolean?, onEye: () -> Unit, onPlan: (MonthPlan?) -> Unit) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val month = data.months.of(today)
    val money = remember(data, today) { data.monthMoney(month, today) }
    // Tk 500 a student earned isn't what a limit of Tk 8,000 is shared out of
    val income = if (money.limitOnly(data.said)) 0 else money.income
    val away = seen == false && income > 0
    val start = remember {
        val family = data.categories.firstOrNull { it.builtInKey == "family" && it.deletedAt == null }?.let { c ->
            c.id to listOf(month, month.minusMonths(1)).maxOf { data.lines.totals(it, data.months, data.categories.toCore()).byCategory[c.id]?.minor ?: 0 }
        }
        // A month with a plan of its own shows that one
        Split.of(data.said?.let { p -> p.only?.takeIf { it.month == month }?.let { MonthPlan(false, it.minor, it.parts) } ?: p }, income, family)
    }
    val idea = place.idea
    // Changed for one thing you buy, or for a goal that's done this month, so next month is as it was
    val oneMonth = data.said != null && (idea != null && (idea.take > 0 || idea.by == month.toString()) || data.said.only?.month == month)
    var once by rememberSaveable { mutableStateOf(oneMonth) }
    // As text, which outlives the phone turning
    var kept by rememberSaveable { mutableStateOf(MonthPlan(false, start.pocket + (idea?.take ?: 0), start.parts).code()) }
    val split = MonthPlan.of(kept)?.let { Split(income, it.minor, it.parts) } ?: start
    val change = { to: Split -> kept = MonthPlan(false, to.pocket, to.parts).code() }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }

    val amount = { what: String -> if (what == SAVINGS) split.savings.coerceAtLeast(0) else what.toLongOrNull()?.let { split.parts[it] ?: 0 } ?: split.pocket }
    val set = { from: Split, what: String, minor: Long -> change(what.toLongOrNull()?.let { from.part(it, minor) } ?: if (what == SAVINGS) from.save(minor) else from.copy(pocket = minor)) }
    // What this month has for each goal, kept with the plan (R36). Without a salary there's no savings line to be a part of
    val new = remember {
        idea?.takeIf { it.name.isNotEmpty() }?.let { i ->
            Goal(GoalRow(0, i.name, i.target, i.by, 0, fromMonth = i.from, eachMinor = i.each, ownMinor = i.own), listOf(GoalPutRow(goalId = 0, amountMinor = i.has, at = 0)))
        }
    }
    val goals = remember(data, today) { (data.goals + listOfNotNull(new)).filter { it.row.inPlan && (it.from == null || it.from <= month) }.mapNotNull { g -> data.pace(g, month)?.let { g to it } } }
    var chosen by rememberSaveable { mutableStateOf(goalsCode(goals.associate { (g, _) -> g.row.id to (g.said[month]?.let { it.way to it.amountMinor } ?: (GoalMonthRow.KEEP to null)) })) }
    val picks = goalsOf(chosen)
    val pick = { id: Long, way: String, minor: Long? -> chosen = goalsCode(picks + (id to (way to minor))) }
    fun GoalPart.want(): Long = let { (g, pace) ->
        if (pace.settled(g, month)) data.put(g, month)
        else if (picks[g.row.id]?.first == GoalMonthRow.SKIP) 0
        else minOf(picks[g.row.id]?.second ?: data.usualShare(g, month), g.left + data.put(g, month))
    }
    val forGoals = goals.sumOf { it.want() }
    // What a goal you left out gave your own spending isn't saved, unless you take that back here
    val freed = goals.sumOf { (g, _) -> g.said[month]?.takeIf { picks[g.row.id] == it.way to it.amountMinor }?.freedMinor ?: 0 }
    val saves = (split.savings - freed).coerceAtLeast(0)
    var goalOpen by rememberSaveable { mutableStateOf<Long?>(null) }
    val lately = remember(data, today) { data.savedLately(today) }
    val before = remember(data, month) { data.lines.totals(month.minusMonths(1), data.months, data.categories.toCore()).byCategory }

    Column(Modifier.fillMaxSize().background(colours.nav)) {
        var bar by remember { mutableIntStateOf(0) }
        NoteBar(stringResource(R.string.plan_month), null, nav, false, { bar = it }) {
            if (seen != null && income > 0) IconButton(onEye) { Glyph(if (seen) R.drawable.ic_show else R.drawable.ic_hide, stringResource(if (seen) R.string.salary_hide else R.string.salary_show), Modifier.size(24.dp), Band.ink) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            NoteTop(bar) {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
                    Text(stringResource(if (income == 0L) R.string.plan_each else if (money.earned > 0) R.string.came_month else R.string.salary_expected), Modifier.padding(top = 4.dp), Band.ink2)
                    MoneyFigure(Money(if (income > 0) income else split.plan().minor), Modifier.padding(top = 8.dp), colour = Band.ink, unit = Band.ink2, size = 68.sp, exact = false, secret = Secret.SALARY.takeIf { income > 0 })
                    // Savings white, then each part, and your own spending amber
                    val shares = (listOf(Triple(stringResource(R.string.savings), split.savings, Band.ink)) +
                        split.parts.entries.mapIndexed { i, (id, minor) -> Triple(texts.category(id), minor, Band.ink.copy(alpha = (0.6f - 0.15f * i).coerceAtLeast(0.25f))) } +
                        Triple(stringResource(R.string.pocket), split.pocket, Band.short)).filter { it.second > 0 }
                    if (away) Text(stringResource(R.string.salary_away), Modifier.padding(top = 8.dp), Band.ink2)
                    if (shares.isNotEmpty() && !away) Row(Modifier.padding(top = 12.dp).fillMaxWidth().height(16.dp).clearAndSetSemantics {}, Arrangement.spacedBy(2.dp)) {
                        shares.forEach { (_, minor, colour) -> Box(Modifier.weight(minor.toFloat()).widthIn(min = 4.dp).fillMaxHeight().background(colour).engraved()) }
                    }
                    if (!away) FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics {}, Arrangement.SpaceBetween) {
                        shares.forEach { (name, _, colour) ->
                            Row(Modifier.padding(end = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(colour))
                                Text(name, color = Band.ink2, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    if (income == 0L) Text(stringResource(R.string.plan_no_income), Modifier.padding(top = 4.dp), Band.ink)
                }
            }
            if (idea != null) IdeaNote(idea, month)
            PartHead(stringResource(R.string.plan_share))
            if (away) SavedAway(onEye) else if (income > 0) PartRow(
                stringResource(R.string.savings),
                if (forGoals > 0) (saves - forGoals).let { rest -> stringResource(if (rest < 0) R.string.goal_short else if (rest > 0) R.string.goal_free_rest else R.string.goal_all_theirs, Money(abs(rest)).text(lang)) }
                else lately?.takeIf { it.first >= 100_00 }?.let { (sum, n) -> days(R.plurals.saved_lately, n.toLong(), Money(sum).text(lang)) } ?: depositNote(data, month, texts) ?: stringResource(R.string.savings_small),
                amount(SAVINGS), true, { editing = SAVINGS }, short = forGoals > saves, was = start.savings.takeIf { idea != null },
            ) { set(split, SAVINGS, it) }
            if (income > 0 && (goals.isNotEmpty() || new != null)) {
                val line = colours.axis
                Column(Modifier.padding(start = 28.dp, end = 24.dp, bottom = 8.dp).drawBehind { drawLine(line, Offset(0f, 0f), Offset(0f, size.height), 2.dp.toPx()) }.padding(start = 12.dp)) {
                    goals.forEach { on ->
                        val (g, pace) = on
                        val (way, own) = picks[g.row.id] ?: (GoalMonthRow.KEEP to null)
                        GoalLine(g.row.name, on.want(), way, pace.settled(g, month), g.row.id == 0L, { if (it) pick(g.row.id, GoalMonthRow.KEEP, own) else pick(g.row.id, GoalMonthRow.SKIP, own) }) { goalOpen = g.row.id }
                    }
                    if (new != null && new.from != month) Row(Modifier.fillMaxWidth().background(colours.acc.copy(alpha = 0.11f)).heightIn(min = 48.dp).padding(start = 16.dp, end = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Text(new.row.name, Modifier.weight(1f))
                        Text(stringResource(R.string.plan_from_month, texts.month(month.plusMonths(1), today)), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val more = forGoals - saves
                if (!away && more in 1..split.pocket) Box(Modifier.padding(start = 16.dp, bottom = 4.dp)) { LinkText(stringResource(R.string.goal_from_pocket, Money(more).text(lang)), colours.accText) { set(split, SAVINGS, forGoals + freed) } }
            }
            split.parts.entries.forEachIndexed { i, (id, minor) ->
                val family = data.categories.any { it.id == id && it.builtInKey == "family" }
                val last = before[id]?.minor ?: 0
                PartRow(
                    texts.category(id), if (last > 0) stringResource(R.string.part_before, Money(last).text(lang)) else stringResource(if (family) R.string.part_family else R.string.part_small),
                    minor, income == 0L && i == 0, { editing = "$id" },
                ) { set(split, "$id", it) }
            }
            PartRow(stringResource(R.string.pocket), stringResource(R.string.pocket_a_day, Money(split.pocket / month.lengthOfMonth()).about().text(lang)), split.pocket, income == 0L && split.parts.isEmpty(), { editing = POCKET }, was = start.pocket.takeIf { idea != null }) { set(split, POCKET, it) }
            HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
            AddRow(R.string.add_part) { adding = true }
            if (data.said != null) Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), Alignment.Center) { QuietButton(stringResource(R.string.plan_remove)) { onPlan(null); nav.gone(place) } }
        }
        Column(Modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            val over = income > 0 && split.savings < 0
            if (income > 0 && !away) Text(
                if (over) stringResource(R.string.plan_over, Money(-split.savings).text(lang)) else stringResource(R.string.all_placed, Money(income).text(lang)),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, if (over) colours.short else colours.ink2, textAlign = TextAlign.Center,
            )
            if (oneMonth) SwitchRow(stringResource(R.string.goal_this_month), stringResource(R.string.plan_once_small), once, side = 0.dp) { once = it }
            val (changed, added) = stringResource(R.string.plan_changed) to stringResource(R.string.plan_goal_added, idea?.name.orEmpty())
            MainButton(stringResource(R.string.use_plan), R.drawable.ic_check, Modifier.fillMaxWidth()) {
                val was = data.said
                val plan = split.plan().let { p ->
                    if (oneMonth && once && was != null) was.copy(only = OneMonth(month, p.minor, p.parts).takeIf { was.save || p.minor != was.minor || p.parts != was.parts.filterValues { on -> on > 0 } })
                    else p.copy(since = was?.since)
                }
                // Nothing said is no plan
                val keep = { onPlan(plan.takeIf { it.minor > 0 || income > 0 }) }
                val said = goals.filter { (g, pace) -> g.row.id != 0L && !pace.settled(g, month) }.mapNotNull { (g, _) ->
                    val (way, own) = picks[g.row.id] ?: return@mapNotNull null
                    val was = g.said[month]
                    GoalMonthRow(g.row.id, month.toString(), way, own).takeIf { was == null && (way != GoalMonthRow.KEEP || own != null) || was != null && (was.way != way || was.amountMinor != own) }
                }
                // The goal's form is under it, and it's done too
                if (new != null) nav.top() else nav.gone(place)
                if (idea == null) {
                    keep()
                    if (said.isNotEmpty()) scope.launch { db.dao().saveGoalMonths(said) }
                    return@MainButton
                }
                var made: Long? = null
                nav.undoable(if (new != null) added else changed, {
                    keep()
                    db.dao().saveGoalMonths(said)
                    if (new != null) {
                        val at = System.currentTimeMillis()
                        val id = db.dao().addGoal(new.row.copy(createdAt = at), idea.has, at)
                        made = id
                        picks[0L]?.takeIf { (way, own) -> way != GoalMonthRow.KEEP || own != null }?.let { (way, own) -> db.dao().saveGoalMonths(listOf(GoalMonthRow(id, month.toString(), way, own))) }
                    }
                }) {
                    onPlan(was)
                    made?.let { db.dao().removeGoal(new!!.row.copy(id = it)) }
                    said.forEach { db.dao().removeGoalMonth(it.goalId, it.month) }
                    db.dao().saveGoalMonths(data.goals.mapNotNull { g -> g.said[month]?.takeIf { on -> said.any { it.goalId == on.goalId } } })
                }
                nav.open(PlanPlace)
            }
            if (!oneMonth || !once) Text(stringResource(if (idea != null) R.string.plan_not_yet else if (data.said == null) R.string.plan_guess else R.string.plan_carries), color = colours.ink2, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
        }
    }

    goals.firstOrNull { it.first.row.id == goalOpen }?.let { on ->
        val (g, _) = on
        val (way, own) = picks[g.row.id] ?: (GoalMonthRow.KEEP to null)
        val usual = data.usualShare(g, month)
        // One you left out may give its share to this one
        val other = goals.firstOrNull { (o, p) -> o.row.id != g.row.id && picks[o.row.id]?.first == GoalMonthRow.SKIP && !p.settled(o, month) }?.first
        GoalMonthSheet(g, own ?: usual, way == GoalMonthRow.UNSURE, g.left + data.put(g, month), other?.let { it.row.name to data.usualShare(it, month) }, { goalOpen = null }) { minor, unsure ->
            pick(g.row.id, if (minor == 0L) GoalMonthRow.SKIP else if (unsure) GoalMonthRow.UNSURE else GoalMonthRow.KEEP, minor.takeIf { it > 0 && it != usual })
        }
    }
    editing?.let { what ->
        // From what it was when the pad opened: each digit on its own would push the others about
        val was by rememberSaveable(what) { mutableStateOf(kept) }
        val base = MonthPlan.of(was)?.let { Split(income, it.minor, it.parts) } ?: split
        var typed by rememberSaveable(what) { mutableStateOf(amount(what)) }
        PadSheet(typed, { key ->
            typed = key ?: 0
            set(base, what, typed)
        }) { editing = null }
    }
    if (adding) CategorySheet(data, texts, db, null, onClose = { adding = false }, title = stringResource(R.string.add_part)) { id ->
        adding = false
        // Saved or invested, and your own like DPS, are the savings above
        if (id in data.categories.toCore().savings) { if (away) onEye() else editing = SAVINGS }
        else { if (id !in split.parts) change(split.part(id, 0)); editing = "$id" }
    }
}

private const val SAVINGS = "savings"
private const val POCKET = "pocket"

/** A step of [PartRow]'s − and +. */
private const val STEP = 500_00L

/** The step after [minor], or before it, on whole steps: 1,200 goes to 1,500 or 1,000. */
internal fun stepped(minor: Long, up: Boolean): Long = if (up) (minor / STEP + 1) * STEP else ((minor + STEP - 1) / STEP - 1).coerceAtLeast(0) * STEP

/** What was changed for you, above what it changed. */
@Composable
private fun IdeaNote(idea: PlanIdea, month: YearMonth) = Row(Modifier.fillMaxWidth().background(colours.page).padding(horizontal = 24.dp, vertical = 12.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
    Glyph(R.drawable.ic_plan, null, Modifier.padding(top = 2.dp).size(22.dp), colours.accText)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        val by = if (idea.by.isEmpty()) null else YearMonth.parse(idea.by)
        Text(
            if (by == null) stringResource(R.string.plan_taken, Money(idea.take).text(lang)) else if (by == month) stringResource(R.string.plan_goal_now, idea.name, Money(idea.each).text(lang)) else stringResource(R.string.plan_goal_new, idea.name, Money(idea.each).text(lang)),
            fontWeight = FontWeight.Medium,
        )
        Text(if (by == null) stringResource(R.string.plan_taken_small) else stringResource(R.string.plan_goal_by, monthEnd(month, ChronoUnit.MONTHS.between(month, by).toInt()), Money(idea.target).text(lang)), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
    }
}

/** The savings while your salary is hidden: a − or + here would tell it by what your own spending has left. */
@Composable
private fun SavedAway(onSee: () -> Unit) = PlainRow(stringResource(R.string.savings), stringResource(R.string.savings_rest), 0, true, secret = Secret.SALARY, onTap = onSee)

/** One part with − and +, and its amount between them opens the pad. Above it stands what it [was], once that's something else. */
@Composable
private fun PartRow(name: String, small: String, minor: Long, first: Boolean, onType: () -> Unit, short: Boolean = false, was: Long? = null, onStep: (Long) -> Unit) = Column(Modifier.padding(horizontal = 24.dp)) {
    if (!first) HorizontalDivider(color = colours.rule)
    val words = @Composable { m: Modifier ->
        Column(m, Arrangement.spacedBy(2.dp)) {
            Text(name)
            Text(small, color = if (short) colours.short else colours.ink3, style = MaterialTheme.typography.bodyMedium)
        }
    }
    val steps = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Step(R.drawable.ic_minus, stringResource(R.string.part_less, name), minor > 0) { onStep(stepped(minor, up = false)) }
            // Underlined, as it can be typed too
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (was != null && was != minor) Text(Money(was).text(lang), color = colours.ink3, style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough))
                Text(
                    Money(minor).text(lang), Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = stringResource(R.string.part_type), role = Role.Button, onClick = onType).widthIn(min = 80.dp).heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 6.dp),
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, style = LocalTextStyle.current.copy(textDecoration = TextDecoration.Underline),
                )
            }
            Step(R.drawable.ic_plus, stringResource(R.string.part_more, name), true) { onStep(stepped(minor, up = true)) }
        }
    }
    if (largeText) Column(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(8.dp)) { words(Modifier); steps() }
    else Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { words(Modifier.weight(1f)); steps() }
}

@Composable
private fun Step(@DrawableRes icon: Int, says: String, on: Boolean, onTap: () -> Unit) = Box(
    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = on, role = Role.Button, onClick = onTap).padding(3.dp).border(1.dp, colours.axis, RoundedCornerShape(10.dp)), Alignment.Center,
) { Glyph(icon, says, Modifier.size(20.dp), if (on) colours.accText else colours.axis) }

private typealias GoalPart = Pair<Goal, Pace>

/** Nothing more goes in this month: you said so, or it's all there. */
private fun Pace.settled(g: Goal, month: YearMonth): Boolean = still == 0L && g.said[month]?.way != GoalMonthRow.SKIP

/** "3:skip:, 4:keep:50000", which outlives the phone turning. */
private fun goalsCode(on: Map<Long, Pair<String, Long?>>) = on.entries.joinToString(",") { (id, it) -> "$id:${it.first}:${it.second ?: ""}" }

private fun goalsOf(code: String): Map<Long, Pair<String, Long?>> = code.split(',').filter { it.isNotEmpty() }.associate { on -> on.split(':').let { it[0].toLong() to (it[1] to it[2].toLongOrNull()) } }

/** One goal under the savings it's a part of: its tick is this month, and the rest of it opens [GoalMonthSheet]. */
@Composable
private fun GoalLine(name: String, minor: Long, way: String, done: Boolean, new: Boolean, onTick: (Boolean) -> Unit, onOpen: () -> Unit) = Row(Modifier.fillMaxWidth().then(if (new) Modifier.background(colours.acc.copy(alpha = 0.11f)) else Modifier).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
    val on = if (way == GoalMonthRow.UNSURE) null else way != GoalMonthRow.SKIP
    Box(Modifier.clip(CircleShape).triStateToggleable(if (on == null) ToggleableState.Indeterminate else ToggleableState(on), !done, Role.Checkbox) { onTick(on == false) }.semantics { contentDescription = name }.size(48.dp), Alignment.Center) { Tick(on) }
    Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(enabled = !done, role = Role.Button, onClick = onOpen).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(name, color = if (on == false) colours.ink3 else colours.ink)
            if (new) Text(stringResource(R.string.plan_new), color = colours.accText, style = MaterialTheme.typography.bodySmall)
            if (on == null) Text(stringResource(R.string.goal_undecided), color = colours.short, style = MaterialTheme.typography.bodySmall)
            else if (done) Text(stringResource(R.string.goal_in_already), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
        }
        if (on == false) Text(stringResource(R.string.goal_not_now), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
        else Text(Money(minor).text(lang), style = MaterialTheme.typography.labelLarge)
        if (!done) Glyph(R.drawable.ic_right, null, Modifier.padding(start = 4.dp).size(16.dp), colours.ink3)
    }
}

/** A goal's share of this month only: how much, whether it's sure, and what [other], left out, could give it. */
@Composable
private fun GoalMonthSheet(g: Goal, start: Long, unsureNow: Boolean, most: Long, other: Pair<String, Long>?, onClose: () -> Unit, onSet: (Long, Boolean) -> Unit) {
    var minor by rememberSaveable { mutableStateOf(start) }
    var unsure by rememberSaveable { mutableStateOf(unsureNow) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var given by rememberSaveable { mutableStateOf(false) }
    Sheet(onClose, window = typing) { answer ->
        SheetTitle(g.row.name)
        Text(stringResource(R.string.goal_this_month), Modifier.padding(top = 2.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Step(R.drawable.ic_minus, stringResource(R.string.part_less, g.row.name), minor > 0) { minor = stepped(minor, up = false) }
            Typable(minor, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.typography.headlineMedium) { typing = true }
            Step(R.drawable.ic_plus, stringResource(R.string.part_more, g.row.name), minor < most) { minor = minOf(stepped(minor, up = true), most) }
        }
        if (other != null && !given && minor < most) QuietButton(stringResource(R.string.goal_give_too, other.first, Money(other.second).text(lang)), Modifier.fillMaxWidth()) { given = true; minor = minOf(minor + other.second, most) }
        SwitchRow(stringResource(R.string.goal_not_sure), stringResource(R.string.goal_not_sure_small), unsure, side = 0.dp) { unsure = it }
        MainButton(stringResource(R.string.ok), Modifier.fillMaxWidth().padding(top = 8.dp)) { answer { onSet(minor, unsure); onClose() } }
    }
    if (typing) PadSheet(minor, { minor = minOf(it ?: 0, most) }) { typing = false }
}
