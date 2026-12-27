package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.Secret
import java.time.Instant

// How you count a month (R28) and which money is your salary (R26): a step of setup, and a page in Settings.

internal fun MonthWay.title() = when (this) { MonthWay.SALARY_NEXT -> R.string.way_next; MonthWay.PAYDAY -> R.string.way_payday; MonthWay.CALENDAR -> R.string.way_calendar }

private fun MonthWay.small() = when (this) { MonthWay.SALARY_NEXT -> R.string.way_next_small; MonthWay.PAYDAY -> R.string.way_payday_small; MonthWay.CALENDAR -> R.string.way_calendar_small }

@Composable
private fun Ways(chosen: MonthWay, onPick: (MonthWay) -> Unit) = Column(Modifier.selectableGroup()) {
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
internal fun MonthPage(data: EntriesData, texts: EntryTexts, nav: Nav, onPay: (Long, Int) -> Unit, onPick: (MonthWay) -> Unit) {
    val hidden = LocalSecrets.current.hide(Secret.SALARY)
    Page(stringResource(R.string.your_month), nav) {
        // The chosen one says how it counts
        card("ways", R.string.way_head, rows = MonthWay.entries.map { way ->
            { Choice(stringResource(way.title()), if (way == data.way) stringResource(way.small()) else null, way == data.way, side = 16.dp) { onPick(way) } }
        })
        // Their days alone would tell when you're paid (R42)
        if (hidden) return@Page
        val salaries = data.lines.filter { it.isSalary && it.hiddenAt == null }
        card("salaries", R.string.your_salaries, R.string.salary_note, rows = salaries.take(12).map { e ->
            {
                val day = e.day.dayMonth(lang)
                Line(e.salaryMonth?.takeIf { data.way != MonthWay.CALENDAR }?.let { stringResource(R.string.salary_day_for, day, texts.month(it, e.day)) } ?: day, onTap = { nav.open(EntryPlace(e.id)) }, icon = R.drawable.ic_plan) {
                    MoneyText(Money(e.amountMinor, e.currency), secret = Secret.ACCOUNT.takeIf { texts.away(e) } ?: Secret.SALARY)
                }
            }
        })
        if (salaries.isEmpty() && data.own) part("said") {
            Head(stringResource(R.string.your_salaries))
            Column(Modifier.padding(horizontal = 24.dp)) { PayRow(data.saidPay, Instant.now().dhakaDate(), onPay) }
        }
        else if (salaries.isEmpty()) part("none") { Head(stringResource(R.string.your_salaries)); PageNote(R.string.salary_none) }
    }
}

/** Setup's salary step: [salary] is what looks like yours, and one tap says whether it is. With none found it asks how you count a month, which is otherwise behind Change. */
@Composable
fun MonthStep(salary: List<EntryLine>, texts: EntryTexts, onBack: () -> Unit, onNext: (MonthWay, isSalary: Boolean, hide: Boolean) -> Unit) {
    var way by rememberSaveable { mutableStateOf(MonthWay.SALARY_NEXT) }
    var hide by rememberSaveable { mutableStateOf(false) }
    var changing by rememberSaveable { mutableStateOf(false) }
    val hiding = @Composable { SwitchRow(stringResource(R.string.hide_salary_setup), null, hide, side = 0.dp) { hide = it } }
    if (salary.isEmpty()) return SetupPage(
        SALARY_STEP, stringResource(R.string.month_title), stringResource(R.string.month_body), onBack,
        foot = { MainButton(stringResource(R.string.next), Modifier.fillMaxWidth()) { onNext(way, false, hide) } },
    ) {
        Ways(way) { way = it }
        HorizontalDivider(color = colours.rule)
        hiding()
    }
    SetupPage(
        SALARY_STEP, stringResource(R.string.salary_ask), null, onBack,
        foot = {
            MainButton(stringResource(R.string.salary_yes), Modifier.fillMaxWidth()) { onNext(way, true, hide) }
            SecondButton(stringResource(R.string.no), Modifier.fillMaxWidth()) { onNext(way, false, hide) }
        },
    ) {
        // Dots whatever you choose below, as someone may be watching. A tap shows one at once: the PIN comes later in setup
        val reveal = LocalReveal.current.takeIf { LocalHasPin.current } ?: { it() }
        CompositionLocalProvider(LocalSecrets provides LocalSecrets.current + Secret.SALARY, LocalReveal provides reveal) {
            Column(Modifier.fillMaxWidth().background(colours.paper, RoundedCornerShape(6.dp)).border(1.dp, colours.rule2, RoundedCornerShape(6.dp)).padding(horizontal = 16.dp, vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Text(texts.account(salary.first().accountId), Modifier.weight(1f), fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.salary_peek), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
                }
                salary.take(3).forEach { e ->
                    HorizontalDivider(color = colours.rule2)
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Text(texts.day(e.day), Modifier.weight(1f))
                        VeilText(Secret.SALARY, Modifier.heightIn(min = 48.dp).wrapContentHeight(), style = LocalTextStyle.current.copy(fontWeight = FontWeight.Medium)) { it.of(Money(e.amountMinor, e.currency).text(lang)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        hiding()
        HorizontalDivider(color = colours.rule)
        Row(Modifier.fillMaxWidth().rowTap(Modifier.clickable(role = Role.Button) { changing = true }).heightIn(min = 60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.your_month))
                Text(stringResource(way.title()), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
            }
            Text(stringResource(R.string.change), color = colours.accText, fontWeight = FontWeight.Medium)
        }
    }
    if (changing) Sheet({ changing = false }) { answer ->
        SheetTitle(stringResource(R.string.your_month), Modifier.padding(bottom = 8.dp))
        Ways(way) { way = it }
        MainButton(stringResource(R.string.done), Modifier.fillMaxWidth().padding(top = 16.dp)) { answer { changing = false } }
    }
}
