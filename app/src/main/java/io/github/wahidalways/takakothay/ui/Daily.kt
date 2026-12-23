package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.DailyCost
import io.github.wahidalways.takakothay.core.HOLIDAYS
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dailyDay
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.holidaysMissing
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.DailyCostRow
import io.github.wahidalways.takakothay.data.DayOffRow
import io.github.wahidalways.takakothay.data.HolidayChoiceRow
import io.github.wahidalways.takakothay.data.answerDaily
import io.github.wahidalways.takakothay.data.unanswerDaily
import io.github.wahidalways.takakothay.sms.Sender
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Daily costs (R64; design/mockups/07-plan). The mockup's parts that add up to the amount are left out, to keep the form short (my call).

/** A new daily cost, or with [id] a change to one. */
@Serializable
data class DailyPlace(val id: Long? = null) : NavKey

@Serializable
data object DaysOffPlace : NavKey

/** A week as it goes here, from Sunday. */
private val WEEK = listOf(DayOfWeek.SUNDAY) + (DayOfWeek.entries - DayOfWeek.SUNDAY)

/** "Every day", "Sun to Thu", or each by name. */
@Composable
internal fun daysText(days: Set<DayOfWeek>): String {
    val at = WEEK.indices.filter { WEEK[it] in days }
    return when {
        at.size == 7 -> stringResource(R.string.every_day)
        at.size > 2 && at.last() - at.first() == at.size - 1 -> stringResource(R.string.days_to, WEEK[at.first()].text(lang), WEEK[at.last()].text(lang))
        else -> at.map { WEEK[it].text(lang) }.joinToString(", ")
    }
}

@Composable
private fun rangeText(from: LocalDate, to: LocalDate): String = if (from == to) from.shortText(lang) else stringResource(R.string.days_to, from.shortText(lang), to.shortText(lang))

/** The day's question on Home, until it's answered. */
@Composable
internal fun AskDaily(cost: DailyCost, day: LocalDate, today: LocalDate, db: AppDb, nav: Nav) {
    var pad by rememberSaveable(cost.id, day.toString()) { mutableStateOf(false) }
    var other by rememberSaveable(cost.id, day.toString()) { mutableStateOf<Long?>(cost.amount.minor) }
    val added = stringResource(R.string.daily_added, cost.name)
    val skipped = stringResource(R.string.daily_skipped)
    fun say(minor: Long?) = nav.undoable(if (minor == null) skipped else added, { db.answerDaily(cost, day, minor) }) { db.unanswerDaily(cost, day) }
    val title = if (day == today) stringResource(R.string.daily_ask, cost.name) else stringResource(R.string.daily_home, cost.name, day.shortText(lang))
    Ask(title, stringResource(R.string.daily_home_body, cost.amount.exact(lang))) {
        TonalButton(stringResource(R.string.daily_yes)) { say(cost.amount.minor) }
        SecondButton(stringResource(R.string.daily_no)) { say(null) }
        SecondButton(stringResource(R.string.daily_other)) { pad = true }
    }
    // Only Done saves: closing the pad leaves the question
    if (pad) PadSheet(other, { other = it }, onDone = { if (it > 0) say(it) }) { pad = false; other = cost.amount.minor }
}

@Composable
fun DailyForm(data: EntriesData, place: DailyPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) = Column(Modifier.fillMaxSize()) {
    TopBar(stringResource(if (place.id == null) R.string.daily_add else R.string.daily_change), nav.back)
    // As it was when the form opened
    val was = remember { data.daily.costs.firstOrNull { it.id == place.id } }
    if (place.id != null && was == null) return@Column
    val texts = rememberTexts(data, senders)

    var name by rememberSaveable { mutableStateOf(was?.name.orEmpty()) }
    var minor by rememberSaveable { mutableStateOf(was?.amount?.minor ?: 0L) }
    var category by rememberSaveable { mutableStateOf(if (was == null) data.offered.firstOrNull { it.builtInKey == "transport" }?.id else was.categoryId) }
    var days by rememberSaveable { mutableStateOf(was?.days?.map { it.name } ?: WEEK.take(5).map { it.name }) }
    var asks by rememberSaveable { mutableStateOf(was?.asks ?: false) }
    var pad by rememberSaveable { mutableStateOf(false) }
    var missing by rememberSaveable { mutableStateOf<Int?>(null) }
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(name, minor, days) { missing = null }
    val stopped = stringResource(R.string.daily_stopped, was?.name.orEmpty())

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        Panel {
            Field(R.string.bill_name) { Well { Typing(name, stringResource(R.string.daily_name_hint), { name = it }) } }
            Field(R.string.daily_amount) { AmountWell(minor.takeIf { it > 0 }, Modifier.clickable(role = Role.Button) { pad = true }) }
            Field(R.string.category) { Choice(category?.let(texts::category), R.string.pick_category, data.offered.map { it.id to texts.category(it) }) { category = it } }
            Field(R.string.daily_days_label) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WEEK.forEach { d -> Chip(d.text(lang), d.name in days, ticks = true) { days = if (d.name in days) days - d.name else days + d.name } }
                }
            }
        }
        Panel(padding = PaddingValues(vertical = 4.dp)) {
            SwitchRow(stringResource(R.string.daily_ask_switch), stringResource(R.string.daily_ask_small), asks) { asks = it }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colours.rule)
            Line(stringResource(R.string.days_off), stringResource(R.string.days_off_small), onTap = { nav.open(DaysOffPlace) })
        }
        if (was != null) {
            QuietButton(stringResource(R.string.daily_stop), Modifier.fillMaxWidth()) {
                nav.gone(place)
                nav.undoable(stopped, { db.dao().stopDailyCost(was.id, System.currentTimeMillis()) }) { db.dao().stopDailyCost(was.id, null) }
            }
            Note(R.string.daily_stop_note)
        }
    }
    Column(Modifier.navigationBarsPadding().imePadding().padding(12.dp), Arrangement.spacedBy(8.dp)) {
        missing?.let { Text(stringResource(it), Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium) }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth()) {
            missing = when {
                name.isBlank() -> R.string.daily_name_missing
                minor == 0L -> R.string.amount_missing
                days.isEmpty() -> R.string.daily_days_missing
                else -> null
            }
            if (missing == null && !saved) {
                saved = true
                // From the next evening on, so a change adds nothing for the days before it
                val moved = was == null || days.toSet() != was.days.map { it.name }.toSet() || asks != was.asks
                val starts = if (moved) dailyDay(LocalDateTime.now(DHAKA)).plusDays(1) else was.startsOn
                scope.launch {
                    db.dao().saveDailyCost(DailyCostRow(was?.id ?: 0, name.trim(), minor, Money.BDT, category, WEEK.map { it.name }.filter { it in days }.joinToString(","), asks, starts.toString()))
                }
                nav.gone(place)
            }
        }
    }
    if (pad) PadSheet(minor, { minor = it ?: 0L }) { pad = false }
}

/** The days nothing is added: yours, and the government's (flow B6). */
@Composable
fun DaysOffPage(data: EntriesData, db: AppDb, scope: CoroutineScope, nav: Nav) {
    val today = Instant.now().dhakaDate()
    val off = data.daily.off
    val removed = stringResource(R.string.day_off_removed)
    var adding by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(R.string.days_off), nav) {
        item("hint") { Note(R.string.days_off_hint) }
        card("own", R.string.own_days, rows = off.own.filter { it.to >= today }.map<_, @Composable () -> Unit> { d -> {
            Line(rangeText(d.from, d.to)) {
                QuietButton(stringResource(R.string.remove_day_off)) {
                    nav.undoable(removed, { db.dao().removeDayOff(d.id) }) { db.dao().saveDayOff(DayOffRow(d.id, d.from.toString(), d.to.toString())) }
                }
            }
        } } + { Line(stringResource(R.string.add_day_off), onTap = { adding = true }) })
        card("holidays", R.string.holidays, rows = HOLIDAYS.filter { it.to >= today }.map { h -> {
            val on = rangeText(h.from, h.to)
            SwitchRow(h.name(lang), if (h.moves) stringResource(R.string.holiday_moves, on) else if (!h.ticked) stringResource(R.string.holiday_some, on) else on, off.counts(h)) {
                scope.launch { db.dao().saveHolidayChoice(HolidayChoiceRow(h.key, it)) }
            }
        } })
        holidaysMissing(today)?.let { year ->
            item("missing") { Text(stringResource(R.string.holidays_missing, year.toString().let { if (lang == Lang.BN) it.toBanglaDigits() else it }), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium) }
        }
    }
    if (adding) DayOffSheet(today, { adding = false }) { from, to -> adding = false; scope.launch { db.dao().saveDayOff(DayOffRow(fromOn = from.toString(), toOn = to.toString())) } }
}

/** One day, or with a later last day a range. */
@Composable
private fun DayOffSheet(today: LocalDate, onClose: () -> Unit, onSave: (LocalDate, LocalDate) -> Unit) {
    var from by rememberSaveable { mutableStateOf(today) }
    var to by rememberSaveable { mutableStateOf(today) }
    var picking by rememberSaveable { mutableStateOf<Boolean?>(null) }
    Sheet(onClose) { answer ->
        SheetTitle(stringResource(R.string.add_day_off))
        listOf(true to R.string.day_off_from, false to R.string.day_off_to).forEach { (first, label) ->
            Field(label) {
                Well(Modifier.clickable(role = Role.Button) { picking = first }) {
                    Text((if (first) from else to).shortText(lang), Modifier.weight(1f))
                    Glyph(R.drawable.ic_plan, null, Modifier.size(20.dp), colours.ink3)
                }
            }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(top = 20.dp)) { answer { onSave(from, to) } }
    }
    picking?.let { first ->
        DayDialog(if (first) from else to, today.plusYears(2), { picking = null }, from = if (first) today else from) { if (first) { from = it; to = maxOf(to, it) } else to = it }
    }
}
