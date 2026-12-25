package io.github.wahidalways.takakothay.ui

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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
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
// pocket money. Savings is whatever the others leave, so every taka always has a place.

/** Plan my month. Whoever opens it has proved it's them: it shows what came in. */
@Serializable
data object SplitPlace : NavKey

/** What the page has while you change it, and how one amount moves the others. */
data class Split(val income: Long, val pocket: Long, val parts: Map<Long, Long>) {
    /** What the others leave. Below zero, they're more than came in. */
    val savings: Long get() = income - pocket - parts.values.sum()

    /** Saving more leaves less pocket money. The parts stay. */
    fun save(minor: Long) = copy(pocket = (income - parts.values.sum() - minor).coerceAtLeast(0))

    /** A bigger part comes out of your pocket money, and then out of savings. With no income known there's nothing to share out. */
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
    val income = if (money.limitOnly(data.plan)) 0 else money.income
    val start = remember {
        val family = data.categories.firstOrNull { it.builtInKey == "family" && it.deletedAt == null }?.let { c ->
            c.id to listOf(month, month.minusMonths(1)).maxOf { data.lines.totals(it, data.months, data.categories.toCore()).byCategory[c.id]?.minor ?: 0 }
        }
        Split.of(data.plan, income, family)
    }
    // As text, which outlives the phone turning
    var kept by rememberSaveable { mutableStateOf(MonthPlan(false, start.pocket, start.parts).code()) }
    val split = MonthPlan.of(kept)?.let { Split(income, it.minor, it.parts) } ?: start
    val change = { to: Split -> kept = MonthPlan(false, to.pocket, to.parts).code() }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }

    // Savings darkest, then each part, and pocket money lightest
    val shades = split.parts.keys.withIndex().associate { (i, id) -> id to colours.acc.copy(alpha = (0.6f - 0.12f * i).coerceAtLeast(0.3f)) }
    val light = colours.acc.copy(alpha = 0.2f)

    Column(Modifier.fillMaxSize().background(colours.nav)) {
        TopBar(stringResource(R.string.plan_month), nav.back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp)) {
            if (income > 0) {
                Text(stringResource(if (money.earned > 0) R.string.came_month else R.string.salary_expected), color = colours.ink2)
                MoneyFigure(Money(income), Modifier.padding(top = 8.dp), size = 64.sp, exact = false)
                Row(Modifier.padding(top = 16.dp, bottom = 8.dp).fillMaxWidth().height(8.dp), Arrangement.spacedBy(3.dp)) {
                    (listOf(split.savings to colours.acc) + split.parts.map { (id, minor) -> minor to shades.getValue(id) } + (split.pocket to light))
                        .filter { it.first > 0 }.forEach { (minor, colour) -> Box(Modifier.weight(minor.toFloat()).height(8.dp).background(colour, CircleShape)) }
                }
                PartRow(colours.acc, stringResource(R.string.savings), depositNote(data, month, texts) ?: stringResource(R.string.savings_small), split.savings.coerceAtLeast(0)) { editing = SAVINGS }
            } else Text(stringResource(R.string.plan_no_income), Modifier.padding(bottom = 8.dp), colours.ink2)
            split.parts.forEach { (id, minor) ->
                val family = data.categories.any { it.id == id && it.builtInKey == "family" }
                PartRow(shades.getValue(id), texts.category(id), stringResource(if (family) R.string.part_family else R.string.part_small), minor) { editing = "$id" }
            }
            PartRow(light, stringResource(R.string.pocket), stringResource(R.string.pocket_small), split.pocket) { editing = POCKET }
            Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { adding = true }.heightIn(min = 48.dp).padding(end = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Glyph(R.drawable.ic_plus, null, Modifier.size(18.dp), colours.accText)
                Text(stringResource(R.string.add_part), color = colours.accText, fontWeight = FontWeight.Medium)
            }
        }
        Column(Modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            val over = income > 0 && split.savings < 0
            if (income > 0) Text(
                if (over) stringResource(R.string.plan_over, Money(-split.savings).text(lang)) else stringResource(R.string.all_placed, Money(income).text(lang)),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, if (over) colours.short else colours.ink2, textAlign = TextAlign.Center,
            )
            MainButton(stringResource(R.string.use_plan), Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                val plan = split.plan()
                // Nothing said is no plan
                onPlan(plan.takeIf { it.minor > 0 || income > 0 })
                nav.gone(SplitPlace)
            }
            Text(stringResource(if (data.plan == null) R.string.plan_guess else R.string.plan_carries), color = colours.ink2, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
            if (data.plan != null) QuietButton(stringResource(R.string.plan_remove)) { onPlan(null); nav.gone(SplitPlace) }
        }
    }

    editing?.let { what ->
        val id = what.toLongOrNull()
        // From what it was when the pad opened: each digit on its own would push the others about
        val was by rememberSaveable(what) { mutableStateOf(kept) }
        val base = MonthPlan.of(was)?.let { Split(income, it.minor, it.parts) } ?: split
        var typed by rememberSaveable(what) { mutableStateOf(when { what == SAVINGS -> base.savings.coerceAtLeast(0); id != null -> base.parts[id] ?: 0; else -> base.pocket }) }
        PadSheet(typed, { key ->
            typed = key ?: 0
            change(when { what == SAVINGS -> base.save(typed); id != null -> base.part(id, typed); else -> base.copy(pocket = typed) })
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

@Composable
private fun PartRow(colour: Color, name: String, small: String, minor: Long, onTap: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(12.dp)).fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = 64.dp).padding(vertical = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Box(Modifier.size(10.dp).background(colour, CircleShape))
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(name)
        Text(small, color = colours.ink3, style = MaterialTheme.typography.labelMedium)
    }
    Text(
        Money(minor).text(lang), Modifier.background(colours.raised, RoundedCornerShape(12.dp)).widthIn(min = 96.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        textAlign = TextAlign.End, fontWeight = FontWeight.Medium,
    )
}
