package io.github.wahidalways.takakothay.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.Totals
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dues
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.HomeFirst
import io.github.wahidalways.takakothay.data.HomeLook
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.setSalaries
import io.github.wahidalways.takakothay.data.tag
import io.github.wahidalways.takakothay.sms.Sender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// Home (design/mockups/home-b-instrument: track) and a category's page (06-home-more: cycles, category). The
// month's answer on top is in Payday.kt. Pace and the changes from last cycle come later.

/** A category in one cycle, "2026-12" (R19). An empty [category] is what isn't tagged yet. */
@Serializable
data class CategoryPlace(val category: Long?, val month: String) : NavKey

/** [asking] shows the first-time card until [onAsked]. */
@Composable
fun HomeScreen(
    data: EntriesData, asking: Boolean, look: HomeLook, onFirst: (HomeFirst) -> Unit, onHinted: () -> Unit, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav,
    banner: (@Composable () -> Unit)?, onPlan: (MonthPlan) -> Unit, onHide: (Boolean) -> Unit, onAsked: () -> Unit,
) = Column(Modifier.fillMaxSize()) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val months = data.months
    val now = months.of(today)
    // Empty is the open cycle, whichever that is by the time you come back
    var past by rememberSaveable { mutableStateOf<YearMonth?>(null) }
    val month = past ?: now
    var cycles by rememberSaveable { mutableStateOf(false) }
    var tagging by rememberSaveable { mutableStateOf<String?>(null) }
    val lines = remember(data, month) { data.lines.filter { it.hiddenAt == null && months.of(it) == month } }
    // By its day, so a salary that counts for next month is still the latest today
    val latest = remember(data, month) { data.lines.filter { it.hiddenAt == null && months.of(it.day) == month }.take(3) }
    val totals = remember(lines, data.categories) { lines.totals(month, months, data.categories.toCore()) }
    val salary = remember(data, today) { data.lines.likelySalary(data.accounts, today) }
    // Only this month can still last or not; with nothing earned and no limit the band keeps what you spent
    val answer = remember(data, today, past) { if (past == null) data.monthAnswer(today) else null }
    val money = remember(data, today) { data.monthMoney(now, today) }
    val spentToday = remember(data, today) { data.lines.filter { it.day == today }.totals(now, months, data.categories.toCore()).spent }
    var planning by rememberSaveable { mutableStateOf(false) }
    var how by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }
    var affording by rememberSaveable { mutableStateOf(false) }
    val secrets = LocalSecrets.current
    val salaryHidden = Secret.SALARY in secrets
    val tells = money.tellsIncome(data.plan)
    // What's left would tell a hidden salary, so what you spent stands there instead (R42)
    val band = answer.takeUnless { salaryHidden && tells }
    // A past month is only ever what you spent
    val first = if (past == null) homeFirst(look.first, canLast = band != null) else HomeFirst.SPENT
    var picking by rememberSaveable { mutableStateOf(false) }
    var hint by rememberSaveable { mutableStateOf(!look.hinted) }
    LaunchedEffect(Unit) { if (hint) onHinted() }
    val pick = { hint = false; picking = true }
    // Both answer to amounts you try, so with your salary hidden they'd let anyone guess it
    val planGuard = guard(Secret.SALARY)
    val affordGuard = guard(if (tells) Secret.SALARY else Secret.ALL)
    val plan = { planGuard { planning = true } }
    val everything = Secret.ALL in secrets
    val late = remember(data, today) { data.bills.dues(today.minusDays(1)) }
    val daily = remember(data) { data.daily.waiting(LocalDateTime.now(DHAKA)) }
    val likely = remember(data, today) { data.likelyBills(today).firstOrNull() }
    val biggest = remember(data.lines) { data.lines.biggest() }
    // Another cycle starts at the top
    val list = key(month.toString()) { rememberLazyListState() }
    val figureAt = with(LocalDensity.current) { 88.dp.roundToPx() }
    val scrolled by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > figureAt } }

    // The cycle and the gear stay; the figure joins them once its big one has scrolled away
    Row(Modifier.fillMaxWidth().background(Band.back).statusBarsPadding().heightIn(min = 56.dp).padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = stringResource(R.string.cycles), role = Role.Button) { cycles = true }.heightIn(min = 48.dp).padding(horizontal = 8.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
        ) {
            Text(texts.cycle(month, months, today), color = Band.ink, style = MaterialTheme.typography.labelLarge)
            Glyph(R.drawable.ic_down, null, Modifier.size(18.dp), Band.ink2)
        }
        Box(Modifier.weight(1f).padding(horizontal = 8.dp), Alignment.CenterEnd) {
            // Large text leaves no room beside the cycle (Q8)
            if (LocalDensity.current.fontScale <= 1.4f) this@Column.AnimatedVisibility(scrolled, enter = fadeIn(), exit = fadeOut()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (first != HomeFirst.TOTAL) MoneyText(if (first == HomeFirst.LEFT && band != null) band.free else totals.spent, Modifier.alignByBaseline(), color = Band.ink, style = Reading.copy(fontSize = 24.sp, lineHeight = 28.sp))
                }
            }
        }
        Eye(everything, R.string.hide_all_money, R.string.show_all_money, Band.ink2, nav, onHide)
        SettingsButton(nav, Band.ink2)
    }

    Box(Modifier.weight(1f)) {
        val open = past == null
        // What only you can answer, the most useful first and one at a time
        val asks = if (!open) emptyList() else buildList<Pair<String, @Composable () -> Unit>> {
            // The rest are on Plan
            late.take(2).forEach { add("bill ${it.bill.id} ${it.on}" to { LateBill(it, data, texts, db, nav) }) }
            daily.take(2).forEach { (c, day) -> add("daily ${c.id} $day" to { AskDaily(c, day, today, db, nav) }) }
            if (salary.isNotEmpty()) add("salary" to { IsSalary(salary, texts, onNo = { scope.launch { db.dao().noSalaryQuestion(salary.first().accountId) } }) {
                scope.launch { db.setSalaries(salary.map { it.id }.toSet()) }
                nav.open(SettingsPlace(SettingsPage.MONTH))
            } })
            // It's off what's left until you say, so sorting it can give some back
            if (money.sent > 0) add("sent" to { Ask(stringResource(R.string.sent_ask, Money(money.sent).text(lang)), stringResource(R.string.sent_ask_body)) {
                TonalButton(stringResource(R.string.sort_them)) { nav.entries(EntriesView(filter = Filter(When.MONTH, waiting = Direction.OUT, month = now))) }
            } })
            if (data.look > 0) add("look" to { NeedsLook(data.look, onlySms = data.look == data.unread.size) { nav.entries(EntriesView(looking = true)) } })
            if (likely != null && salary.isEmpty() && data.plan != null) add("likely" to { MaybeBill(likely, db, nav) })
            if (data.plan == null && salary.isEmpty() && (look.first == null || look.first == HomeFirst.LEFT)) add("plan" to { Ask(stringResource(if (salaryHidden) R.string.limit_ask else R.string.plan_ask), stringResource(if (salaryHidden) R.string.limit_ask_body else R.string.plan_ask_body)) { TonalButton(stringResource(R.string.plan_month), onClick = plan) } })
            if (asking && biggest.any { it.newest != null }) add("tag" to {
                TagBiggest(biggest, onAsked) { r ->
                    val e = r.newest ?: return@TagBiggest
                    // Money sent to a number can be your own or for family, which the entry's page asks (flow E1)
                    if (e.type == EntryKind.SEND_MONEY || e.type == EntryKind.TRANSFER) nav.open(EntryPlace(e.id)) else tagging = r.key
                }
            })
        }
        val cards = buildList<Pair<String, @Composable () -> Unit>> {
            if (banner != null) add("sms" to banner)
            if (asks.isNotEmpty()) add("asks" to {
                Column(Modifier.clip(RoundedCornerShape(16.dp)), Arrangement.spacedBy(4.dp)) {
                    GroupCard(padding = PaddingValues(start = 16.dp, end = 4.dp)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.when_free), Modifier.weight(1f).semantics { heading() }, colours.ink3, style = MaterialTheme.typography.labelMedium)
                            if (asks.size > 1) QuietButton(if (more) stringResource(R.string.show_less) else stringResource(R.string.more, (asks.size - 1).toLong().lakh(lang))) { more = !more }
                        }
                    }
                    asks.take(if (more) asks.size else 1).forEach { (id, ask) -> key(id) { ask() } }
                }
            })
            if (lines.isEmpty()) add("none" to {
                Panel {
                    Text(stringResource(R.string.no_entries), style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(R.string.none_body), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
                }
            })
            add("more" to {
                Column(Modifier.clip(RoundedCornerShape(16.dp)), Arrangement.spacedBy(4.dp)) {
                    if (answer != null && answer.days > 0) HomeRow(R.drawable.ic_calc, R.string.afford) { affordGuard { affording = true } }
                    if (open && first != HomeFirst.TOTAL) HomeRow(R.drawable.ic_wallet, R.string.my_money) { nav.open(MoneyPlace) }
                    if (lines.isNotEmpty()) HomeRow(R.drawable.ic_chart, R.string.where_went) { nav.open(WentPlace(month.toString())) }
                }
            })
            if (latest.isNotEmpty()) add("latest" to {
                Column {
                    SectionHead(stringResource(R.string.latest)) {
                        LinkText(stringResource(R.string.all_entries)) { nav.entries(EntriesView(filter = if (open) Filter() else Filter(When.MONTH, month = month))) }
                    }
                    latest.forEachIndexed { i, e -> CardRow(i == 0, i == latest.lastIndex) { EntryRow(e, texts, today = today) { nav.open(EntryPlace(e.id)) } } }
                }
            })
        }
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 88.dp)) { // the last row clears + Cash
            item("band") {
                if (first == HomeFirst.TOTAL) TotalBand(data, hint, pick) { nav.open(MoneyPlace) }
                else if (first == HomeFirst.LEFT && band != null) PaydayBand(band, data.plan, spentToday, hint, pick) { how = true }
                else Spent(totals, if (open) today else null, months.start(month), months.end(month), emptyList(), band = true, title = if (open) ({ BandTitle(R.string.spent_so_far, hint, pick) }) else null) {}
            }
            itemsIndexed(cards, key = { _, card -> card.first }) { i, (_, card) ->
                // The first card stands in front of the band's end
                Box((if (i == 0) Modifier.drawBehind { drawRect(Band.back, size = Size(size.width, 28.dp.toPx())) } else Modifier).padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) { card() }
            }
        }
        PlusCash(data, senders, db, scope, nav)
    }

    if (how && band != null) HowSheet(band, money, data.plan, today, nav, now, plan, if (data.bills.isEmpty()) ({ nav.open(BillFormPlace()) }) else null) { how = false }
    if (picking) FirstSheet(first, band != null, secrets.hide(Secret.BALANCE) || LocalUnwarned.current, { picking = false }) { onFirst(it); if (it == HomeFirst.LEFT && band == null) plan() }
    if (planning) PlanSheet(data.plan, money.income, { planning = false }, onPlan)
    // You've proved it's you, so its answer shows
    if (affording && answer != null) CompositionLocalProvider(LocalSecrets provides secrets - Secret.ALL) { AffordSheet(answer) { affording = false } }
    if (cycles) CyclesSheet(data, month, texts, today, onClose = { cycles = false }) { past = it.takeIf { m -> m != now } }
    tagging?.let { key ->
        CategorySheet(data, texts, db, null, onClose = { tagging = null }) { category ->
            tagging = null
            scope.launch { db.dao().receiverId(key)?.let { db.tag(it, category, alsoEarlier = true) } }
        }
    }
}

/** A sum the band names under its two, with its list. */
private class Apart(val money: Money, val filter: Filter, val secret: Secret? = null, val text: @Composable (String) -> String)

/** What the cycle spent and what came in, then [apart], each sum that's in neither, with its list. [today] is empty for a past cycle, and [end] until the next payday comes. It's the [band] itself, or a card under the month's answer. */
@Composable
private fun Spent(totals: Totals, today: LocalDate?, start: LocalDate, end: LocalDate?, apart: List<Apart>, band: Boolean, title: (@Composable () -> Unit)? = null, onOpen: (Filter) -> Unit) = Column(
    if (band) Modifier.fillMaxWidth().background(Band.back).padding(start = 28.dp, end = 28.dp, top = 4.dp, bottom = if (apart.isNotEmpty()) 12.dp else 24.dp)
    else Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colours.card).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (apart.isNotEmpty()) 4.dp else 16.dp),
) {
    val (ink, ink2) = if (band) Band.ink to Band.ink2 else colours.ink to colours.ink2
    if (title != null) title() else Text(stringResource(if (today == null) R.string.spent else R.string.spent_so_far), color = ink2, style = MaterialTheme.typography.bodyMedium)
    MoneyFigure(totals.spent, Modifier.padding(top = 4.dp), colour = ink, unit = ink2, size = if (band) 64.sp else 40.sp, exact = false)
    FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) {
        if (Secret.SALARY !in LocalSecrets.current) VeilText(null, Modifier.padding(end = 16.dp), ink, MaterialTheme.typography.bodyMedium) { stringResource(R.string.came_in_sum, it.of(totals.inflow.text(lang))) }
        if (today != null) Text(
            (ChronoUnit.DAYS.between(start, today) + 1).lakh(lang).let { day -> if (end == null) stringResource(R.string.day_n, day) else stringResource(R.string.day_of, day, (ChronoUnit.DAYS.between(start, end) + 1).lakh(lang)) }, color = ink2, style = MaterialTheme.typography.bodyMedium,
        )
    }
    apart.forEach { a -> Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { onOpen(a.filter) }.heightIn(min = 48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        VeilText(a.secret, Modifier.weight(1f, fill = false), ink2, MaterialTheme.typography.bodyMedium) { a.text(it.of(a.money.text(lang))) }
        Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), ink2)
    } }
}

/** `.look` (R9, R25, R60, flow F1). Late bills have cards of their own. */
@Composable
private fun NeedsLook(n: Int, onlySms: Boolean, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colours.card).clickable(role = Role.Button, onClick = onTap).heightIn(min = 52.dp).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Glyph(R.drawable.ic_message, null, Modifier.size(20.dp))
    Text(pluralStringResource(if (onlySms) R.plurals.sms_look else R.plurals.things_look, n, n.toLong().lakh(lang)), Modifier.weight(1f))
    Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
}

/** "Is this your salary?" (R26, flow C1), once: Yes leads to how you count a month, No isn't asked again for that account. */
@Composable
private fun IsSalary(on: List<EntryLine>, texts: EntryTexts, onNo: () -> Unit, onYes: () -> Unit) = Panel {
    Text(stringResource(R.string.salary_ask), Modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    VeilText(Secret.SALARY, Modifier.padding(top = 4.dp), colours.ink2, MaterialTheme.typography.bodyMedium) { salaryLines(on, texts, it) }
    FlowRow(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) {
        TonalButton(stringResource(R.string.yes), onClick = onYes)
        SecondButton(stringResource(R.string.no), onClick = onNo)
    }
}

/** The first-time card (flow A1 step 10): a few tags make the chart useful straight away. It goes once all are tagged, or with its X. */
@Composable
private fun TagBiggest(biggest: List<ToTag>, onClose: () -> Unit, onTag: (ToTag) -> Unit) = Panel(padding = PaddingValues(bottom = 8.dp)) {
    Row(Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp)) {
        Column(Modifier.weight(1f).padding(top = 10.dp)) {
            Text(pluralStringResource(R.plurals.tag_biggest, biggest.size, biggest.size.toLong().lakh(lang)), Modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.tag_biggest_body), Modifier.padding(top = 2.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
            val done = biggest.count { it.newest == null }
            if (done > 0) Text(stringResource(R.string.tag_done, done.toLong().lakh(lang), biggest.size.toLong().lakh(lang)), Modifier.padding(top = 4.dp), colours.accText, style = MaterialTheme.typography.labelMedium)
        }
        IconButton(onClose) { Glyph(R.drawable.ic_close, stringResource(R.string.close_it), Modifier.size(20.dp)) }
    }
    biggest.filter { it.newest != null }.forEach { r ->
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.tag), role = Role.Button) { onTag(r) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(r.name)
                Text(entries(r.count) + ", " + r.money.text(lang), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
            }
            TagMark()
        }
    }
}

// ---------- Where it went ----------

/** One month's "Where it went", from its row on Home. */
@Serializable
data class WentPlace(val month: String) : NavKey

/** What a month spent and what's in neither sum, then by category and by who got it (R18). */
@Composable
fun WentScreen(data: EntriesData, place: WentPlace, senders: Map<String, Sender>, nav: Nav) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val months = data.months
    val month = YearMonth.parse(place.month)
    val now = months.of(today)
    val open = month == now
    val secrets = LocalSecrets.current
    val lines = remember(data, month) { data.lines.filter { it.hiddenAt == null && months.of(it) == month } }
    val totals = remember(lines, data.categories) { lines.totals(month, months, data.categories.toCore()) }
    val own = lines.counted(month, months).filter { it.countAs == CountAs.TRANSFER }.sumOf { it.amountMinor }
    // Already here, but next month's
    val ahead = if (open) data.lines.filter { it.hiddenAt == null && it.currency == Money.BDT && months.of(it) > now } else emptyList()
    Page(stringResource(R.string.where_went), nav) {
        item("spent") {
            Column(Modifier.padding(top = 4.dp, bottom = 12.dp)) {
            Spent(
                totals, if (open) today else null, months.start(month), months.end(month),
                listOfNotNull(
                    ahead.firstOrNull()?.let { months.of(it) }?.let { m -> Apart(Money(ahead.filter { months.of(it) == m }.sumOf { it.amountMinor }), Filter(When.MONTH, month = m), Secret.SALARY) { stringResource(R.string.salary_for_sum, texts.month(m, today), it) } },
                    totals.saved.takeIf { it.minor > 0 }?.let { Apart(it, Filter(categories = setOf(data.categories.first { c -> c.builtInKey == "saved" }.id))) { sum -> stringResource(R.string.saved_sum, sum) } },
                    totals.sentWaiting.takeIf { it.minor > 0 }?.let { Apart(it, Filter(waiting = Direction.OUT)) { sum -> stringResource(R.string.sent_waiting_sum, sum) } },
                    totals.gotWaiting.takeIf { it.minor > 0 }?.let { Apart(it, Filter(waiting = Direction.IN), Secret.SALARY) { sum -> stringResource(R.string.got_waiting_sum, sum) } },
                    if (own > 0) Apart(Money(own), Filter(kinds = setOf(CountAs.TRANSFER))) { stringResource(R.string.own_sum, it) } else null,
                ).filter { it.secret == null || it.secret !in secrets },
                band = false,
            ) { f -> nav.entries(EntriesView(filter = if (open) f else f.copy(time = When.MONTH, month = month))) }
            }
        }
        if (totals.spent.minor > 0) item("went") {
            Column(Modifier.clip(RoundedCornerShape(16.dp)), Arrangement.spacedBy(4.dp)) {
                WhereItWent(totals, texts, onCount = { nav.open(EntryPlace(lines.first { it.type == EntryKind.CASH_NOT_ITEMISED }.id)) }) { nav.open(CategoryPlace(it, place.month)) }
                val ranks = remember(lines) { lines.counted(month, months).receivers().take(5) }
                if (ranks.isNotEmpty()) WhoGotTheMost(ranks, totals.spent, texts, nav)
            }
        }
    }
}

/** One arc of the donut, and its row under it. */
private class Slice(val name: String, val money: Money, val colour: Color, val small: String = "", val onTap: () -> Unit)

/** The donut and its ledger (R18). Cash, not itemised has no category (R22), so it opens the count that found it. */
@Composable
private fun WhereItWent(totals: Totals, texts: EntryTexts, onCount: () -> Unit, onCategory: (Long?) -> Unit) = GroupCard {
    var all by rememberSaveable { mutableStateOf(false) }
    val parts = totals.byCategory.entries.filter { it.value.minor > 0 }.sortedByDescending { it.value.minor }
    val tagged = parts.filter { it.key != null }
    // One left over would take as much room as the line for it. What isn't tagged yet always shows
    val rest = if (all || tagged.size <= 7) emptyList() else tagged.drop(6)
    val slices = buildList {
        (parts - rest.toSet()).forEach { (id, money) -> add(Slice(id?.let(texts::category) ?: stringResource(R.string.not_tagged_yet), money, sliceColour(id, texts)) { onCategory(id) }) }
        if (rest.isNotEmpty()) add(
            Slice(stringResource(R.string.more, rest.size.toLong().lakh(lang)), Money(rest.sumOf { it.value.minor }), colours.category("other"), rest.joinToString(", ") { texts.category(it.key ?: 0) }) { all = true },
        )
        if (totals.notItemised.minor > 0) add(Slice(stringResource(R.string.cash_not_itemised), totals.notItemised, colours.ink3, stringResource(R.string.from_count)) { onCount() })
    }
    CardLabel(R.string.where_went)
    val top = parts.firstOrNull()
    val what = if (top == null) stringResource(R.string.cash_not_itemised) else top.key?.let { stringResource(R.string.on_category, texts.category(it)) } ?: stringResource(R.string.not_tagged)
    Donut(slices, top?.value ?: totals.notItemised, totals.spent, what)
    slices.forEachIndexed { i, s ->
        if (i > 0) HorizontalDivider(color = colours.rule)
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = s.onTap).heightIn(min = 48.dp).padding(vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Swatch(s.colour)
            Column(Modifier.weight(1f)) {
                Text(s.name, style = MaterialTheme.typography.bodyMedium)
                if (s.small.isNotEmpty()) Text(s.small, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
            }
            MoneyText(s.money, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
        }
    }
}

/** Untagged money is the ring's empty part, waiting for its colour. */
@Composable
private fun sliceColour(category: Long?, texts: EntryTexts): Color = if (category == null) colours.rule2 else colours.category(texts.colour(category))

/** `.donut`, with [most] of [all] in the middle. The rows under it say the rest. */
@Composable
private fun Donut(slices: List<Slice>, most: Money, all: Money, what: String) = Box(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp), Alignment.Center) {
    Canvas(Modifier.size(152.dp)) {
        val line = 20.dp.toPx()
        val ring = Size(size.width - line, size.height - line)
        val gap = if (slices.size == 1) 0f else Math.toDegrees(2.dp.toPx() / (ring.width / 2.0)).toFloat()
        var from = -90f
        slices.forEach {
            val sweep = 360f * it.money.minor / all.minor
            drawArc(it.colour, from, (sweep - gap).coerceAtLeast(0.5f), false, Offset(line / 2, line / 2), ring, style = Stroke(line))
            from += sweep
        }
    }
    Column(Modifier.widthIn(max = 100.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.percent, most.percentOf(all).lakh(lang)), style = Reading.copy(fontSize = 26.sp, lineHeight = 28.sp))
        Text(what, color = colours.ink3, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, maxLines = 2, style = MaterialTheme.typography.bodySmall)
    }
}

/** The top 5 receivers (R18). A tap finds all of theirs, as See all does on an entry's page. */
@Composable
private fun WhoGotTheMost(ranks: List<Rank>, spent: Money, texts: EntryTexts, nav: Nav) = GroupCard {
    CardLabel(R.string.who_most)
    Text(
        pluralStringResource(R.plurals.got_share, ranks.size, ranks.size.toLong().lakh(lang), Money(ranks.sumOf { it.money.minor }).percentOf(spent).lakh(lang)),
        Modifier.padding(top = 4.dp, bottom = 4.dp), style = MaterialTheme.typography.bodyMedium,
    )
    ranks.forEach { r ->
        val category = r.categoryId?.let(texts::category) ?: stringResource(R.string.not_tagged)
        RankRow(r, category + ", " + entries(r.count), ranks.first().money, sliceColour(r.categoryId, texts)) { nav.open(SearchPlace(r.name, System.nanoTime())) }
    }
}

/** `.rk-r`: a name, what it got, and that as a bar against the [most]. */
@Composable
private fun RankRow(r: Rank, small: String, most: Money, colour: Color, onTap: () -> Unit) = Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp).padding(vertical = 8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(Modifier.weight(1f), Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text(r.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
        }
        MoneyText(r.money, style = MaterialTheme.typography.bodyMedium)
    }
    Spacer(Modifier.padding(top = 6.dp).fillMaxWidth((r.money.minor.toFloat() / most.minor).coerceIn(0.01f, 1f)).height(6.dp).background(colour, RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)))
}

// ---------- Small parts ----------

/** `.lbl` */
@Composable
private fun CardLabel(@StringRes text: Int) = Text(stringResource(text), Modifier.semantics { heading() }, colours.ink3, style = MaterialTheme.typography.labelMedium)

/** `.sw` */
@Composable
private fun Swatch(colour: Color) = Spacer(Modifier.size(12.dp).background(colour, RoundedCornerShape(3.dp)))

/** `.sech`: a part of the page, with a link after it. */
@Composable
private fun SectionHead(text: String, link: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    link()
}

/** `.link` */
@Composable
private fun LinkText(text: String, onTap: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp).padding(start = 12.dp, end = 8.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
) {
    Text(text, color = colours.ink2, style = MaterialTheme.typography.labelMedium)
    Glyph(R.drawable.ic_right, null, Modifier.size(16.dp))
}

// ---------- The cycle switcher ----------

/** `.sheet.cys` (R18): every cycle with entries, newest first, and this one. How each one lasted comes with M2's balances, the year in M4. */
@Composable
private fun CyclesSheet(data: EntriesData, chosen: YearMonth, texts: EntryTexts, today: LocalDate, onClose: () -> Unit, onPick: (YearMonth) -> Unit) = Sheet(onClose) { answer ->
    val cycles = remember(data, today) {
        val by = data.lines.filter { it.hiddenAt == null }.groupBy { data.months.of(it) }
        (by.keys + data.months.of(today)).sortedDescending().map { it to by[it].orEmpty().sums() }
    }
    Text(stringResource(R.string.cycles), Modifier.padding(bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    Column(Modifier.selectableGroup()) {
        cycles.forEach { (month, sums) ->
            val on = month == chosen
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) colours.raised else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { answer { onPick(month); onClose() } }.heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Text(texts.cycle(month, data.months, today), fontWeight = if (on) FontWeight.Medium else null)
                VeilText(Secret.SALARY, color = colours.ink3, style = MaterialTheme.typography.bodySmall) { stringResource(R.string.cycle_sums, sums.out.text(lang), it.of(sums.inflow.text(lang))) }
            }
        }
    }
}

// ---------- A category's page ----------

/** What a category spent in one cycle, who got it, and its entries (R19). */
@Composable
fun CategoryScreen(data: EntriesData, place: CategoryPlace, senders: Map<String, Sender>, nav: Nav) = Column(Modifier.fillMaxSize()) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val month = YearMonth.parse(place.month)
    val categories = remember(data.categories) { data.categories.toCore() }
    val lines = remember(data, place, categories) { data.lines.counted(month, data.months).filter { it.addsTo(place.category, categories) > 0 } }
    val ranks = remember(lines, texts) { lines.ranked(texts::title) { it.addsTo(place.category, categories) } }
    var all by rememberSaveable { mutableStateOf(false) }
    TopBar(place.category?.let(texts::category) ?: stringResource(R.string.not_tagged_yet), nav.back)
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
        item("sums") {
            Column(Modifier.clip(RoundedCornerShape(16.dp)), Arrangement.spacedBy(4.dp)) {
                val colour = sliceColour(place.category, texts)
                GroupCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Swatch(colour)
                        Text(texts.cycle(month, data.months, today), color = colours.ink3, style = MaterialTheme.typography.labelMedium)
                    }
                    MoneyFigure(Money(ranks.sumOf { it.money.minor }), Modifier.padding(top = 8.dp), size = 32.sp, exact = false)
                }
                if (ranks.isNotEmpty()) GroupCard {
                    CardLabel(R.string.who_where)
                    val shown = if (all || ranks.size <= 6) ranks else ranks.take(5)
                    shown.forEach { r -> RankRow(r, entries(r.count), ranks.first().money, colour) { nav.open(SearchPlace(r.name, System.nanoTime())) } }
                    if (shown.size < ranks.size) MoreRow(stringResource(R.string.more, (ranks.size - shown.size).toLong().lakh(lang)), 0.dp) { all = true }
                }
            }
        }
        item("head") { SectionHead(entries(lines.size)) }
        itemsIndexed(lines, key = { _, e -> e.id }) { i, e -> CardRow(i == 0, i == lines.lastIndex) { EntryRow(e, texts, today = today) { nav.open(EntryPlace(e.id)) } } }
    }
}
