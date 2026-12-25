package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextDecoration
import io.github.wahidalways.takakothay.core.about
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import kotlinx.serialization.Serializable

// Splitting what came in (design/mockups/salary-plan, owner 25 Dec): savings, a part for family and others you add, and
// your own spending. Savings is whatever the others leave, so every taka always has a place.

/** Plan my month. Whoever opens it has proved it's them: it shows what came in. */
@Serializable
data object SplitPlace : NavKey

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
fun SplitScreen(data: EntriesData, senders: Map<String, Sender>, db: AppDb, nav: Nav, onPlan: (MonthPlan?) -> Unit) = CompositionLocalProvider(LocalSecrets provides emptySet()) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val month = data.months.of(today)
    val money = remember(data, today) { data.monthMoney(month, today) }
    // Tk 500 a student earned isn't what a limit of Tk 8,000 is shared out of
    val income = if (money.limitOnly(data.said)) 0 else money.income
    val start = remember {
        val family = data.categories.firstOrNull { it.builtInKey == "family" && it.deletedAt == null }?.let { c ->
            c.id to listOf(month, month.minusMonths(1)).maxOf { data.lines.totals(it, data.months, data.categories.toCore()).byCategory[c.id]?.minor ?: 0 }
        }
        Split.of(data.said, income, family)
    }
    // As text, which outlives the phone turning
    var kept by rememberSaveable { mutableStateOf(MonthPlan(false, start.pocket, start.parts).code()) }
    val split = MonthPlan.of(kept)?.let { Split(income, it.minor, it.parts) } ?: start
    val change = { to: Split -> kept = MonthPlan(false, to.pocket, to.parts).code() }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }

    val amount = { what: String -> if (what == SAVINGS) split.savings.coerceAtLeast(0) else what.toLongOrNull()?.let { split.parts[it] ?: 0 } ?: split.pocket }
    val set = { from: Split, what: String, minor: Long -> change(what.toLongOrNull()?.let { from.part(it, minor) } ?: if (what == SAVINGS) from.save(minor) else from.copy(pocket = minor)) }
    val lately = remember(data, today) { data.savedLately(today) }
    val before = remember(data, month) { data.lines.totals(month.minusMonths(1), data.months, data.categories.toCore()).byCategory }

    Column(Modifier.fillMaxSize().background(colours.nav)) {
        var bar by remember { mutableIntStateOf(0) }
        NoteBar(stringResource(R.string.plan_month), null, nav, false, { bar = it }) {}
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            NoteTop(bar) {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
                    Text(stringResource(if (income == 0L) R.string.plan_each else if (money.earned > 0) R.string.came_month else R.string.salary_expected), Modifier.padding(top = 4.dp), Band.ink2)
                    MoneyFigure(Money(if (income > 0) income else split.plan().minor), Modifier.padding(top = 8.dp), colour = Band.ink, unit = Band.ink2, size = 68.sp, exact = false)
                    // Savings white, then each part, and your own spending amber
                    val shares = (listOf(Triple(stringResource(R.string.savings), split.savings, Band.ink)) +
                        split.parts.entries.mapIndexed { i, (id, minor) -> Triple(texts.category(id), minor, Band.ink.copy(alpha = (0.6f - 0.15f * i).coerceAtLeast(0.25f))) } +
                        Triple(stringResource(R.string.pocket), split.pocket, Band.short)).filter { it.second > 0 }
                    if (shares.isNotEmpty()) Row(Modifier.padding(top = 12.dp).fillMaxWidth().height(16.dp).clearAndSetSemantics {}, Arrangement.spacedBy(2.dp)) {
                        shares.forEach { (_, minor, colour) -> Box(Modifier.weight(minor.toFloat()).widthIn(min = 4.dp).fillMaxHeight().background(colour).engraved()) }
                    }
                    FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics {}, Arrangement.SpaceBetween) {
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
            PartHead(stringResource(R.string.plan_share))
            if (income > 0) PartRow(
                stringResource(R.string.savings),
                lately?.takeIf { it.first >= 100_00 }?.let { (sum, n) -> days(R.plurals.saved_lately, n.toLong(), Money(sum).text(lang)) } ?: depositNote(data, month, texts) ?: stringResource(R.string.savings_small),
                amount(SAVINGS), true, { editing = SAVINGS },
            ) { set(split, SAVINGS, it) }
            split.parts.entries.forEachIndexed { i, (id, minor) ->
                val family = data.categories.any { it.id == id && it.builtInKey == "family" }
                val last = before[id]?.minor ?: 0
                PartRow(
                    texts.category(id), if (last > 0) stringResource(R.string.part_before, Money(last).text(lang)) else stringResource(if (family) R.string.part_family else R.string.part_small),
                    minor, income == 0L && i == 0, { editing = "$id" },
                ) { set(split, "$id", it) }
            }
            PartRow(stringResource(R.string.pocket), stringResource(R.string.pocket_a_day, Money(split.pocket / month.lengthOfMonth()).about().text(lang)), split.pocket, income == 0L && split.parts.isEmpty(), { editing = POCKET }) { set(split, POCKET, it) }
            HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
            AddRow(R.string.add_part) { adding = true }
            if (data.said != null) Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), Alignment.Center) { QuietButton(stringResource(R.string.plan_remove)) { onPlan(null); nav.gone(SplitPlace) } }
        }
        Column(Modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            val over = income > 0 && split.savings < 0
            if (income > 0) Text(
                if (over) stringResource(R.string.plan_over, Money(-split.savings).text(lang)) else stringResource(R.string.all_placed, Money(income).text(lang)),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, if (over) colours.short else colours.ink2, textAlign = TextAlign.Center,
            )
            MainButton(stringResource(R.string.use_plan), R.drawable.ic_check, Modifier.fillMaxWidth()) {
                val plan = split.plan()
                // Nothing said is no plan
                onPlan(plan.copy(since = data.said?.since).takeIf { it.minor > 0 || income > 0 })
                nav.gone(SplitPlace)
            }
            Text(stringResource(if (data.said == null) R.string.plan_guess else R.string.plan_carries), color = colours.ink2, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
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
        if (id in data.categories.toCore().savings) editing = SAVINGS
        else { if (id !in split.parts) change(split.part(id, 0)); editing = "$id" }
    }
}

private const val SAVINGS = "savings"
private const val POCKET = "pocket"

/** A step of [PartRow]'s − and +. */
private const val STEP = 500_00L

/** The step after [minor], or before it, on whole steps: 1,200 goes to 1,500 or 1,000. */
internal fun stepped(minor: Long, up: Boolean): Long = if (up) (minor / STEP + 1) * STEP else ((minor + STEP - 1) / STEP - 1).coerceAtLeast(0) * STEP

/** One part with − and +, and its amount between them opens the pad. */
@Composable
private fun PartRow(name: String, small: String, minor: Long, first: Boolean, onType: () -> Unit, onStep: (Long) -> Unit) = Column(Modifier.padding(horizontal = 24.dp)) {
    if (!first) HorizontalDivider(color = colours.rule)
    val words = @Composable { m: Modifier ->
        Column(m, Arrangement.spacedBy(2.dp)) {
            Text(name)
            Text(small, color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
        }
    }
    val steps = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Step(R.drawable.ic_minus, stringResource(R.string.part_less, name), minor > 0) { onStep(stepped(minor, up = false)) }
            // Underlined, as it can be typed too
            Text(
                Money(minor).text(lang), Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = stringResource(R.string.part_type), role = Role.Button, onClick = onType).widthIn(min = 80.dp).heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 6.dp),
                fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, style = LocalTextStyle.current.copy(textDecoration = TextDecoration.Underline),
            )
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
