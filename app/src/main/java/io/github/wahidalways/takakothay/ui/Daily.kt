package io.github.wahidalways.takakothay.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.DailyCost
import io.github.wahidalways.takakothay.core.DailyPart
import io.github.wahidalways.takakothay.core.DaysOff
import io.github.wahidalways.takakothay.core.EVENINGS
import io.github.wahidalways.takakothay.core.HOLIDAYS
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dailyDay
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.holidaysMissing
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.DailyCostRow
import io.github.wahidalways.takakothay.data.DailyPartRow
import io.github.wahidalways.takakothay.data.DayOffRow
import io.github.wahidalways.takakothay.data.HolidayChoiceRow
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.answerDaily
import io.github.wahidalways.takakothay.data.unanswerDaily
import io.github.wahidalways.takakothay.data.unpaid
import io.github.wahidalways.takakothay.sms.Sender
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Daily costs (R64; design/mockups/daily-parts-note, owner 26 Dec): one amount, or a day in parts that add up to it.

/** A new daily cost, or with [id] a change to one. */
@Serializable
data class DailyPlace(val id: Long? = null) : NavKey

@Serializable
data object DaysOffPlace : NavKey

@Serializable
data object AskPlace : NavKey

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

/** The questions a notification brought you to, until each is answered (owner, 28 Dec). [onSeen] takes their notices away. */
@Composable
fun AskPage(data: EntriesData, senders: Map<String, Sender>, db: AppDb, nav: Nav, onSeen: (DailyCost) -> Unit) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val asked = remember(data) { data.daily.waiting(LocalDateTime.now(DHAKA)) }
    LaunchedEffect(Unit) { asked.forEach { onSeen(it.first) } }
    LaunchedEffect(asked.isEmpty()) { if (asked.isEmpty()) nav.gone(AskPlace) }
    Page(stringResource(R.string.daily_costs), nav) {
        asked.forEach { (cost, day) -> item("${cost.id} $day") { Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)) { AskDaily(cost, day, today, data, texts, db, nav) } } }
    }
}

/** The day's question on Home, the Plan and its own page, until it's answered. A day in parts has a tick for each, and what an SMS told already starts without its own. What went another way that day is changed for that day only. */
@Composable
internal fun AskDaily(cost: DailyCost, day: LocalDate, today: LocalDate, data: EntriesData, texts: EntryTexts, db: AppDb, nav: Nav) {
    val added = stringResource(R.string.daily_added, cost.name)
    val skipped = stringResource(R.string.daily_skipped)
    fun say(did: List<DailyPart>) = nav.undoable(if (did.isEmpty()) skipped else added, { db.answerDaily(cost, day, did) }) { db.unanswerDaily(cost, day) }
    val title = if (day == today) stringResource(R.string.daily_ask, cost.name) else stringResource(R.string.daily_home, cost.name, day.shortText(lang))
    val unpaid = remember(data, cost, day) { cost.unpaid(day, data.lines, data.categories, data.daily.added + data.billed) }
    // Which one is being changed, a new one past the last. Null is none
    var change by rememberSaveable(cost.id, day.toString()) { mutableStateOf<Int?>(null) }
    if (cost.parts.isEmpty()) {
        var other by remember { mutableStateOf<DailyPart?>(null) }
        Ask(title, if (unpaid.isEmpty()) stringResource(R.string.daily_told) else stringResource(R.string.daily_home_body, cost.amount.exact(lang))) {
            TonalButton(stringResource(R.string.daily_yes)) { say(cost.each) }
            SecondButton(stringResource(R.string.daily_no)) { say(emptyList()) }
            SecondButton(stringResource(R.string.daily_change)) { change = 0 }
        }
        // Only its button saves: closing the sheet leaves the question
        if (change != null) PartSheet(data, texts, db, cost.each.single(), { change = null; other?.let { say(listOf(it)) } }, null) { other = it }
        return
    }
    val told = cost.parts.indices.filter { i -> unpaid.none { it === cost.parts[i] } }
    val was = cost.parts.toString()
    var parts by rememberSaveable(cost.id, day.toString(), was, stateSaver = PartsSaver) { mutableStateOf(cost.parts) }
    var off by rememberSaveable(cost.id, day.toString(), was, told.toString()) { mutableStateOf(ArrayList(told)) }
    val did = parts.filterIndexed { i, _ -> i !in off }
    Panel {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).semantics { heading() }, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            MoneyText(Money(did.sumOf { it.amount.minor }), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.labelLarge)
        }
        Text(stringResource(R.string.daily_untick), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
        parts.forEachIndexed { i, p ->
            val on = i !in off
            if (i > 0) HorizontalDivider(color = colours.rule)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val ink = if (on) colours.ink else colours.ink3
                Row(Modifier.weight(1f).rowTap(Modifier.toggleable(on, role = Role.Checkbox) { off = ArrayList(if (it) off - i else off + i) }).heightIn(min = 48.dp).padding(vertical = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = colours.acc, uncheckedColor = colours.ink3, checkmarkColor = colours.onAcc))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = ink, style = LocalTextStyle.current.copy(textDecoration = if (on) null else TextDecoration.LineThrough))
                        if (i in told && p == cost.parts[i]) Text(stringResource(R.string.daily_told), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = stringResource(R.string.daily_change), role = Role.Button) { change = i }.heightIn(min = 48.dp).padding(start = 12.dp), Alignment.CenterEnd) {
                    MoneyText(p.amount, color = ink, style = LocalTextStyle.current.copy(textDecoration = TextDecoration.Underline))
                }
            }
        }
        HorizontalDivider(color = colours.rule)
        Row(Modifier.fillMaxWidth().rowTap(Modifier.clickable(role = Role.Button) { change = parts.size }).heightIn(min = 48.dp).padding(horizontal = 2.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Glyph(R.drawable.ic_plus, null, Modifier.size(20.dp), colours.accText)
            Text(stringResource(R.string.daily_part_add), color = colours.accText, fontWeight = FontWeight.Medium)
        }
        FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) {
            TonalButton(stringResource(R.string.daily_add_these)) { say(did) }
            SecondButton(stringResource(R.string.daily_no)) { say(emptyList()) }
        }
    }
    change?.let { i ->
        PartSheet(data, texts, db, parts.getOrNull(i), { change = null }, null) { done ->
            parts = if (i < parts.size) parts.mapIndexed { at, p -> if (at == i) done else p } else parts + done
            // Changed, so it happened
            off = ArrayList(off - i)
        }
    }
}

/** What time in the evening the costs come or ask: one for all of them, as one question asks them all. */
@Composable
internal fun TimeSheet(was: LocalTime, onClose: () -> Unit, onPick: (LocalTime) -> Unit) = Sheet(onClose) { answer ->
    var at by rememberSaveable { mutableStateOf(was) }
    SheetTitle(stringResource(R.string.ask_at))
    Text(at.text(lang), Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, colours.accText, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium)
    Field(R.string.ask_hour) { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { EVENINGS.forEach { h -> Chip(((h + 11) % 12 + 1L).lakh(lang), at.hour == h) { at = at.withHour(h) } } } }
    Field(R.string.ask_minute) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0, 15, 30, 45).forEach { m -> Chip("$m".padStart(2, '0').let { if (lang == Lang.BN) it.toBanglaDigits() else it }, at.minute == m) { at = at.withMinute(m) } } }
    }
    Text(stringResource(R.string.ask_at_note), Modifier.padding(top = 12.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
    MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(top = 20.dp)) { answer { onPick(at) } }
}

/** What a day is often made of, each with where it goes. */
private val PARTS = listOf(
    R.string.part_rickshaw to "transport", R.string.part_bus to "transport", R.string.part_metro to "transport", R.string.part_cng to "transport", R.string.part_auto to "transport", R.string.part_ride to "transport",
    R.string.part_breakfast to "breakfast", R.string.part_lunch to "lunch", R.string.part_dinner to "dinner", R.string.part_tea to "snacks",
)

/** What people have on set days, each with where it goes. */
private val COSTS = listOf(R.string.daily_office to "transport", R.string.daily_uni to "transport", R.string.part_lunch to "lunch", R.string.daily_tiffin to "snacks", R.string.daily_coaching to "education")

/** The category you use for [key], or the one it's a closer look at: without Lunch it's Food. */
private fun EntriesData.idOf(key: String): Long? = listOfNotNull(key, Category.WITHIN[key]).firstNotNullOfOrNull { k -> offered.firstOrNull { it.builtInKey == k } }?.id

private val PartsSaver = listSaver<List<DailyPart>, Any>({ all -> all.flatMap { listOf(it.name, it.amount.minor, it.categoryId ?: -1L, it.sometimes) } }) { all -> all.chunked(4) { (name, minor, id, some) -> DailyPart(name as String, Money(minor as Long), (id as Long).takeIf { it >= 0 }, some as Boolean) } }

/** "Su", or র: the days beside each other on one line. */
@Composable
private fun DayOfWeek.letters(): String = if (lang == Lang.BN) listOf("সো", "ম", "বু", "বৃ", "শু", "শ", "র")[ordinal] else text(lang).take(2)

/** A row of the form: its picture, name and small line, and [end]. */
@Composable
private fun FormRow(icon: Int, name: String, small: String?, colour: Color = colours.ink, onTap: () -> Unit, end: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = 60.dp).padding(horizontal = 24.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Glyph(icon, null, Modifier.size(22.dp), colours.accText)
    Column(Modifier.weight(1f)) {
        Text(name, color = colour, fontWeight = if (colour == colours.ink) null else FontWeight.Medium)
        if (small != null) Text(small, color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
    }
    end()
}

@Composable
fun DailyForm(data: EntriesData, place: DailyPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav, onTime: (LocalTime) -> Unit) = Column(Modifier.fillMaxSize().background(colours.nav)) {
    // As it was when the form opened
    val was = remember { data.daily.costs.firstOrNull { it.id == place.id } }
    if (place.id != null && was == null) return@Column
    val texts = rememberTexts(data, senders)

    var name by rememberSaveable { mutableStateOf(was?.name.orEmpty()) }
    var minor by rememberSaveable { mutableStateOf(was?.amount?.minor ?: 0L) }
    var category by rememberSaveable { mutableStateOf(if (was == null) data.offered.firstOrNull { it.builtInKey == "transport" }?.id else was.categoryId) }
    var parts by rememberSaveable(stateSaver = PartsSaver) { mutableStateOf(was?.parts.orEmpty()) }
    var days by rememberSaveable { mutableStateOf(was?.days?.map { it.name } ?: WEEK.take(5).map { it.name }) }
    var asks by rememberSaveable { mutableStateOf(was?.asks ?: false) }
    var time by rememberSaveable { mutableStateOf(data.daily.at) }
    var timing by rememberSaveable { mutableStateOf(false) }
    // A new one's name is a tap, or typed
    val names = COSTS.map { (name, key) -> stringResource(name) to key }
    var own by rememberSaveable { mutableStateOf(was != null) }
    var pad by rememberSaveable { mutableStateOf(false) }
    var kinds by rememberSaveable { mutableStateOf(false) }
    // The part being typed, a new one past the last. Null is none
    var part by rememberSaveable { mutableStateOf<Int?>(null) }
    var missing by rememberSaveable { mutableStateOf<Int?>(null) }
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(name, minor, days, parts) { missing = null }
    val stopped = stringResource(R.string.daily_stopped, was?.name.orEmpty())
    val total = if (parts.isEmpty()) minor else parts.sumOf { it.amount.minor }
    fun icon(id: Long?) = iconOf(data.categories.firstOrNull { it.id == id }?.builtInKey)

    var bar by remember { mutableIntStateOf(0) }
    NoteBar(name.ifBlank { stringResource(R.string.daily_costs) }, null, nav, false, { bar = it }) {}
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        NoteTop(bar) {
            Column(Modifier.fillMaxWidth().then(if (parts.isEmpty()) Modifier.clickable(onClickLabel = stringResource(R.string.daily_type), role = Role.Button) { pad = true } else Modifier).padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
                Text(stringResource(R.string.daily_amount), color = Band.ink2)
                MoneyFigure(Money(total), Modifier.padding(vertical = 4.dp), typed = true, colour = if (total == 0L) Band.ink.copy(alpha = 0.45f) else Band.ink, unit = Band.ink2, size = 52.sp)
                // The next whole month, so its days are all still to come
                val next = YearMonth.from(Instant.now().dhakaDate()).plusMonths(1)
                val on = DailyCost(0, "", Money(total), null, days.map(DayOfWeek::valueOf).toSet(), false, next.atDay(1)).open(next.atDay(1), next.atEndOfMonth(), data.daily.off).size
                if (total == 0L && parts.isEmpty()) Text(stringResource(R.string.daily_type), color = Band.bright, fontWeight = FontWeight.Medium)
                else Text(pluralStringResource(R.plurals.daily_month, on, on.toLong().lakh(lang), next.month.text(lang, long = true), Money(total * on).text(lang)), color = Band.ink)
            }
        }
        val line = colours.ink3.copy(alpha = 0.45f)
        Text(stringResource(R.string.daily_what), Modifier.padding(start = 24.dp, top = 16.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
        if (was == null) FlowRow(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            names.forEach { (n, key) -> Chip(n, !own && n == name, solid = true) { own = false; name = n; category = data.idOf(key) } }
            Chip(stringResource(R.string.part_other), own, solid = true) { if (!own) { own = true; name = "" } }
        }
        if (own) Row(Modifier.padding(horizontal = 24.dp).fillMaxWidth().heightIn(min = 48.dp).drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }, verticalAlignment = Alignment.CenterVertically) {
            Typing(name, stringResource(R.string.daily_name_hint), { name = it })
        }
        if (parts.isEmpty()) {
            FormRow(icon(category), category?.let(texts::category) ?: stringResource(R.string.pick_category), stringResource(R.string.category), onTap = { kinds = true }) { Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3) }
            HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
            FormRow(R.drawable.ic_plus, stringResource(R.string.daily_split), stringResource(R.string.daily_split_small), colours.accText, { part = 0 }) {}
        } else {
            val rickshaw = stringResource(R.string.part_rickshaw)
            parts.forEachIndexed { i, p ->
                FormRow(if (p.name == rickshaw) R.drawable.ic_rickshaw else icon(p.categoryId), p.name, listOfNotNull(p.categoryId?.let(texts::category), stringResource(R.string.daily_sometimes_short).takeIf { p.sometimes }).inOneLine().ifEmpty { null }, onTap = { part = i }) {
                    MoneyText(p.amount, style = MaterialTheme.typography.labelLarge.copy(textDecoration = TextDecoration.Underline))
                }
                HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
            }
            AddRow(R.string.daily_part_add) { part = parts.size }
        }
        Text(stringResource(R.string.daily_days_label), Modifier.padding(start = 24.dp, top = 12.dp, bottom = 6.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
        FlowRow(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(6.dp), maxItemsInEachRow = 7) {
            WEEK.forEach { d ->
                val on = d.name in days
                val shape = RoundedCornerShape(8.dp)
                val full = d.text(lang, long = true)
                Box(
                    Modifier.weight(1f).clip(shape).then(if (on) Modifier.background(colours.accCtr) else Modifier.border(1.dp, colours.rule2, shape)).toggleable(on, role = Role.Checkbox) { days = if (on) days - d.name else days + d.name }
                        .heightIn(min = 48.dp).semantics { contentDescription = full }, Alignment.Center,
                ) { Text(d.letters(), color = if (on) colours.onAccCtr else colours.ink, fontWeight = if (on) FontWeight.Medium else null, maxLines = 1) }
            }
        }
        SwitchRow(stringResource(R.string.daily_ask_switch), stringResource(R.string.daily_ask_small), asks || parts.any { it.sometimes }, side = 24.dp) { asks = it || parts.any { p -> p.sometimes } }
        if (asks || parts.any { it.sometimes }) FormRow(R.drawable.ic_bell, stringResource(R.string.ask_at), stringResource(R.string.ask_at_small), onTap = { timing = true }) { Text(time.text(lang), style = MaterialTheme.typography.labelLarge.copy(textDecoration = TextDecoration.Underline)) }
        HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
        PlainRow(stringResource(R.string.days_off), stringResource(R.string.days_off_small), null, true) { nav.open(DaysOffPlace) }
        if (was != null) {
            QuietButton(stringResource(R.string.daily_stop), Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                nav.gone(place)
                nav.undoable(stopped, { db.dao().stopDailyCost(was.id, System.currentTimeMillis()) }) { db.dao().stopDailyCost(was.id, null) }
            }
            Note(R.string.daily_stop_note, Modifier.padding(horizontal = 24.dp))
        }
    }
    Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 24.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
        missing?.let { Text(stringResource(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium) }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth()) {
            missing = when {
                name.isBlank() -> R.string.daily_name_missing
                total == 0L -> R.string.amount_missing
                days.isEmpty() -> R.string.daily_days_missing
                else -> null
            }
            if (missing == null && !saved) {
                saved = true
                // What's only there sometimes can't come by itself
                val asks = asks || parts.any { it.sometimes }
                // From the next evening on, so a change adds nothing for the days before it
                val moved = was == null || days.toSet() != was.days.map { it.name }.toSet() || asks != was.asks
                val starts = if (moved) dailyDay(LocalDateTime.now(DHAKA)).plusDays(1) else was.startsOn
                val row = DailyCostRow(was?.id ?: 0, name.trim(), total, Money.BDT, if (parts.isEmpty()) category else parts.first().categoryId, WEEK.map { it.name }.filter { it in days }.joinToString(","), asks, starts.toString())
                scope.launch { db.dao().saveDailyCost(row, parts.map { DailyPartRow(costId = 0, name = it.name, amountMinor = it.amount.minor, categoryId = it.categoryId, sometimes = it.sometimes) }) }
                if (time != data.daily.at) onTime(time)
                nav.gone(place)
            }
        }
    }
    if (timing) TimeSheet(time, { timing = false }) { timing = false; time = it }
    if (pad) PadSheet(minor.takeIf { it > 0 }, { minor = it ?: 0L }) { pad = false }
    if (kinds) CategorySheet(data, texts, db, category, onClose = { kinds = false }) { kinds = false; category = it }
    part?.let { i -> PartSheet(data, texts, db, parts.getOrNull(i), { part = null }, { parts = parts.filterIndexed { at, _ -> at != i } }) { parts = if (i < parts.size) parts.mapIndexed { at, p -> if (at == i) it else p } else parts + it } }
}

/** One thing of the day: a tap says what it is and where it goes, and the pad how much. Without [onRemove] it's for one day only. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartSheet(data: EntriesData, texts: EntryTexts, db: AppDb, was: DailyPart?, onClose: () -> Unit, onRemove: (() -> Unit)?, onDone: (DailyPart) -> Unit) {
    val names = PARTS.map { (name, key) -> stringResource(name) to key }
    var name by rememberSaveable { mutableStateOf(was?.name ?: names.first().first) }
    var other by rememberSaveable { mutableStateOf(was != null && names.none { it.first == was.name }) }
    var id by rememberSaveable { mutableStateOf(if (was != null) was.categoryId else data.idOf("transport")) }
    var minor by rememberSaveable { mutableStateOf(was?.amount?.minor ?: 0L) }
    var some by rememberSaveable { mutableStateOf(was?.sometimes ?: false) }
    var first by rememberSaveable { mutableStateOf(true) }
    var kinds by rememberSaveable { mutableStateOf(false) }
    var missing by rememberSaveable { mutableStateOf<Int?>(null) }
    var done by rememberSaveable { mutableStateOf(false) }
    fun save() {
        missing = if (name.isBlank()) R.string.daily_name_missing else if (minor == 0L) R.string.amount_missing else null
        if (missing == null && !done) { done = true; onDone(DailyPart(name.trim(), Money(minor), id, some)) }
    }
    val add = stringResource(if (was == null) R.string.add_it else R.string.save_short)
    Sheet(onClose, held = minor != (was?.amount?.minor ?: 0L), leave = done, window = kinds, foot = {
        missing?.let { Text(stringResource(it), Modifier.padding(horizontal = 24.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium) }
        // The keyboard and the pad take turns
        if (WindowInsets.isImeVisible) MainButton(add, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) { save() }
        else NumberPad({ minor = typeOn(minor, it, first); first = false; missing = null }, { minor = typeOn(minor, null); first = false }, ready = minor > 0, save = add) { save() }
    }) { answer ->
        SheetTitle(stringResource(if (onRemove == null) R.string.daily_that_day else if (was == null) R.string.daily_part_add else R.string.daily_part))
        FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
            names.forEach { (n, key) -> Chip(n, !other && n == name) { other = false; name = n; id = data.idOf(key); missing = null } }
            Chip(stringResource(R.string.part_other), other) { if (!other) { other = true; name = "" } }
        }
        if (other) Well(Modifier.padding(top = 4.dp)) { Typing(name, stringResource(R.string.daily_what), { name = it; missing = null }) }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 60.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = stringResource(R.string.pick_category), role = Role.Button) { kinds = true }.heightIn(min = 48.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Glyph(iconOf(data.categories.firstOrNull { it.id == id }?.builtInKey), null, Modifier.size(20.dp), colours.accText)
                Text(id?.let(texts::category) ?: stringResource(R.string.pick_category), color = colours.ink2)
                Glyph(R.drawable.ic_down, null, Modifier.size(16.dp), colours.ink3)
            }
            MoneyFigure(Money(minor), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, typed = true, colour = if (minor == 0L) colours.ink3 else colours.ink, size = 36.sp)
        }
        if (onRemove != null) SwitchRow(stringResource(R.string.daily_sometimes), stringResource(R.string.daily_sometimes_small), some, side = 4.dp) { some = it }
        if (was != null && onRemove != null) QuietButton(stringResource(R.string.daily_part_remove)) { answer { onClose(); onRemove() } }
    }
    if (kinds) CategorySheet(data, texts, db, id, onClose = { kinds = false }) { kinds = false; id = it }
}

/** The costs on the Plan (design/mockups/next-all-note). Arranging, each has a handle to drag and a bin. */
@Composable
internal fun RegularCosts(data: EntriesData, texts: EntryTexts, db: AppDb, today: LocalDate, scope: CoroutineScope, nav: Nav) = Column {
    val costs = data.daily.costs
    val form = guard(Secret.ALL)
    var sorting by rememberSaveable { mutableStateOf(false) }
    if (costs.isEmpty()) sorting = false
    Gap()
    if (costs.isEmpty()) {
        PartHead(stringResource(R.string.daily_costs))
        Text(stringResource(R.string.daily_note), Modifier.padding(horizontal = 24.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    } else LinkHead(stringResource(R.string.daily_costs), stringResource(if (sorting) R.string.daily_sorted else R.string.daily_sort)) { sorting = !sorting }
    if (sorting) {
        Arrange(costs, data, db, scope, nav)
        Text(stringResource(R.string.daily_sort_note), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
    } else costs.forEachIndexed { i, c ->
        val veil = veil()
        val ahead = remember(data, today) { data.dailyLeft(today, data.daily.copy(costs = listOf(c))) }
        val sums = c.each.groupBy { it.categoryId }.takeIf { it.size > 1 }?.map { (id, on) -> (id?.let(texts::category) ?: stringResource(R.string.not_tagged_yet)) + " " + veil.of(Money(on.sumOf { it.amount.minor }).text(lang)) }?.joinToString(", ")
        val asked = costs.any { it.asks && it.days.any(c.days::contains) }
        val small = listOfNotNull(
            listOf(daysText(c.days), stringResource(if (asked) R.string.daily_asks else R.string.daily_auto)).inOneLine(), sums,
            if (ahead.isEmpty()) null else days(R.plurals.daily_ahead, ahead.size.toLong(), veil.of(Money(ahead.values.sum()).text(lang))),
        ).joinToString("\n")
        PlainRow(c.name, small, c.amount.minor, i == 0, lead = { Glyph(data.iconOf(c), null, Modifier.padding(end = 14.dp).size(22.dp), colours.accText) }) { form { nav.open(DailyPlace(c.id)) } }
    }
    if (!sorting) AddRow(R.string.daily_add) { nav.open(DailyPlace()) }
}

private fun EntriesData.iconOf(c: DailyCost): Int = iconOf(categories.firstOrNull { it.id == c.each.first().categoryId }?.builtInKey)

@Composable
private fun Arrange(costs: List<DailyCost>, data: EntriesData, db: AppDb, scope: CoroutineScope, nav: Nav) {
    // As your finger has them, until what's saved comes back the same
    var order by remember(costs.map { it.id }) { mutableStateOf(costs.map { it.id }) }
    var held by remember { mutableStateOf<Long?>(null) }
    var by by remember { mutableStateOf(0f) }
    val high = with(LocalDensity.current) { ROW.toPx() }
    fun save() { val ids = order; scope.launch { db.dao().orderDailyCosts(ids) } }
    fun step(id: Long, down: Boolean): Boolean {
        val at = order.indexOf(id)
        val to = if (down) at + 1 else at - 1
        if (to !in order.indices) return false
        order = order.toMutableList().apply { add(to, removeAt(at)) }
        return true
    }
    order.mapNotNull { id -> costs.firstOrNull { it.id == id } }.forEachIndexed { i, c ->
        key(c.id) {
            val stopped = stringResource(R.string.daily_stopped, c.name)
            val (move, bin) = stringResource(R.string.daily_move, c.name) to stringResource(R.string.daily_remove, c.name)
            val (up, down) = stringResource(R.string.move_up) to stringResource(R.string.move_down)
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
            Row(
                Modifier.zIndex(if (held == c.id) 1f else 0f).graphicsLayer { translationY = if (held == c.id) by else 0f }.fillMaxWidth().background(if (held == c.id) colours.raised else colours.nav).height(ROW).padding(start = 12.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(48.dp).semantics {
                        contentDescription = move
                        customActions = listOf(CustomAccessibilityAction(up) { step(c.id, false).also { save() } }, CustomAccessibilityAction(down) { step(c.id, true).also { save() } })
                    }.pointerInput(c.id) {
                        detectVerticalDragGestures({ held = c.id; by = 0f }, { held = null; by = 0f; save() }, { held = null; by = 0f; save() }) { change, d ->
                            change.consume()
                            by += d
                            // Past half of the next row it takes its place
                            while (by > high / 2 && step(c.id, true)) by -= high
                            while (by < -high / 2 && step(c.id, false)) by += high
                        }
                    }, Alignment.Center,
                ) { Handle() }
                Glyph(data.iconOf(c), null, Modifier.padding(end = 14.dp).size(22.dp), colours.accText)
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(daysText(c.days), color = colours.ink3, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                MoneyText(c.amount, style = MaterialTheme.typography.labelLarge)
                IconButton({ nav.undoable(stopped, { db.dao().stopDailyCost(c.id, System.currentTimeMillis()) }) { db.dao().stopDailyCost(c.id, null) } }) { Glyph(R.drawable.ic_trash, bin, Modifier.size(20.dp), colours.short) }
            }
        }
    }
}

private val ROW = 64.dp

/** Two lines to hold. */
@Composable
private fun Handle() = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { repeat(2) { Box(Modifier.size(18.dp, 2.dp).background(colours.ink3, CircleShape)) } }

/** The days nothing is added: yours, and the government's (flow B6). */
@Composable
fun DaysOffPage(data: EntriesData, db: AppDb, scope: CoroutineScope, nav: Nav) {
    val today = Instant.now().dhakaDate()
    val off = data.daily.off
    val removed = stringResource(R.string.day_off_removed)
    var adding by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(R.string.days_off), nav) {
        item("hint") { PageNote(R.string.days_off_hint) }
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
            item("missing") { Text(stringResource(R.string.holidays_missing, year.toString().let { if (lang == Lang.BN) it.toBanglaDigits() else it }), Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium) }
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
                Well(onTap = { picking = first }) {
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
