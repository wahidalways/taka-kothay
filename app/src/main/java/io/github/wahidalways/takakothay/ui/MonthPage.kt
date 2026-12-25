package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.Secret

// How you count a month (R28) and which money is your salary (R26): a step of setup, and a page in Settings.

internal fun MonthWay.title() = when (this) { MonthWay.SALARY_NEXT -> R.string.way_next; MonthWay.PAYDAY -> R.string.way_payday; MonthWay.CALENDAR -> R.string.way_calendar }

private fun MonthWay.small() = when (this) { MonthWay.SALARY_NEXT -> R.string.way_next_small; MonthWay.PAYDAY -> R.string.way_payday_small; MonthWay.CALENDAR -> R.string.way_calendar_small }

@Composable
private fun Ways(chosen: MonthWay, onPick: (MonthWay) -> Unit) = Panel(Modifier.selectableGroup(), PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
    MonthWay.entries.forEachIndexed { i, way ->
        if (i > 0) HorizontalDivider(color = colours.rule)
        Answer(stringResource(way.title()), stringResource(way.small()), way == chosen) { onPick(way) }
    }
}

/** "Tk 45,000 on Wed 25 Nov", the newest 3. */
@Composable
internal fun salaryLines(on: List<EntryLine>, texts: EntryTexts, veil: Veil): String =
    on.take(3).map { stringResource(R.string.salary_line, veil.of(Money(it.amountMinor, it.currency).text(lang)), texts.day(it.day)) }.joinToString("\n")

@Composable
internal fun MonthPage(data: EntriesData, texts: EntryTexts, nav: Nav, onPick: (MonthWay) -> Unit) = Page(stringResource(R.string.your_month), nav) {
    // The chosen one says how it counts
    card("ways", R.string.way_head, rows = MonthWay.entries.map { way ->
        { Choice(stringResource(way.title()), if (way == data.way) stringResource(way.small()) else null, way == data.way, side = 16.dp) { onPick(way) } }
    })
    val salaries = data.lines.filter { it.isSalary && it.hiddenAt == null }
    card("salaries", R.string.your_salaries, R.string.salary_note, rows = salaries.take(12).map { e ->
        {
            val day = e.day.dayMonth(lang)
            Line(e.salaryMonth?.takeIf { data.way != MonthWay.CALENDAR }?.let { stringResource(R.string.salary_day_for, day, texts.month(it, e.day)) } ?: day, onTap = { nav.open(EntryPlace(e.id)) }, icon = R.drawable.ic_plan) {
                MoneyText(Money(e.amountMinor, e.currency), secret = Secret.ACCOUNT.takeIf { texts.away(e) } ?: Secret.SALARY)
            }
        }
    })
    if (salaries.isEmpty()) part("none") { Head(stringResource(R.string.your_salaries)); PageNote(R.string.salary_none) }
}

/** Setup's month step: [salary] is what looks like yours, taken as it is unless you switch it off. */
@Composable
fun MonthStep(salary: List<EntryLine>, texts: EntryTexts, onBack: () -> Unit, onNext: (MonthWay, isSalary: Boolean, hide: Boolean) -> Unit) {
    var way by rememberSaveable { mutableStateOf(MonthWay.SALARY_NEXT) }
    var mine by rememberSaveable { mutableStateOf(true) }
    var hide by rememberSaveable { mutableStateOf(false) }
    SetupPage(
        4, stringResource(R.string.month_title), stringResource(R.string.month_body), onBack,
        foot = { MainButton(stringResource(R.string.next), Modifier.fillMaxWidth()) { onNext(way, mine, hide) } },
    ) {
        Ways(way) { way = it }
        Panel(padding = PaddingValues(vertical = 4.dp)) {
            if (salary.isNotEmpty()) {
                SwitchRow(stringResource(R.string.is_salary), null, mine) { mine = it }
                // Dots whatever you choose below, as someone may be watching. A tap shows it at once: the PIN comes later in setup
                val reveal = LocalReveal.current.takeIf { LocalHasPin.current } ?: { it() }
                CompositionLocalProvider(LocalSecrets provides LocalSecrets.current + Secret.SALARY, LocalReveal provides reveal) {
                    VeilText(Secret.SALARY, Modifier.padding(horizontal = 16.dp).heightIn(min = 48.dp), colours.ink3, MaterialTheme.typography.bodySmall) { salaryLines(salary, texts, it) + if (it.on) "\n" + stringResource(R.string.salary_tap) else "" }
                }
            }
            SwitchRow(stringResource(R.string.hide_salary_setup), stringResource(R.string.hide_salary_small), hide) { hide = it }
        }
    }
}
