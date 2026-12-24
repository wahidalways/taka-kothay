package io.github.wahidalways.takakothay.ui

import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.CashHeld
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.EntryRow
import io.github.wahidalways.takakothay.data.MadeEntry
import io.github.wahidalways.takakothay.data.ToCount
import io.github.wahidalways.takakothay.data.addCash
import io.github.wahidalways.takakothay.data.cashHeld
import io.github.wahidalways.takakothay.data.countCash
import io.github.wahidalways.takakothay.data.edit
import io.github.wahidalways.takakothay.data.toCount
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Adding cash and counting it (design/mockups/05-add-cash: spent, got, over, count, cat). Another currency joins in
// M3.5 and Event tag in M3.7.

/** Count your cash (R22). */
@Serializable
data object CountPlace : NavKey

/** + Cash over a page, with the sheet it opens. */
@Composable
fun BoxScope.PlusCash(data: EntriesData, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) {
    var adding by rememberSaveable { mutableStateOf(false) }
    CashButton(nav, Modifier.align(Alignment.BottomEnd)) { adding = true }
    // Still open while you count, so it's there on the way back. Once this page is: a window opening halfway a back swipe ends the swipe
    if (adding && LocalNavAnimatedContentScope.current.transition.currentState == EnterExitState.Visible) CashSheet(data, rememberTexts(data, senders), db, scope, onCount = { nav.open(CountPlace) }) { adding = false }
}

/** `.sheet.add` (R23): cash you spent or got, or with [old] one you added before. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CashSheet(data: EntriesData, texts: EntryTexts, db: AppDb, scope: CoroutineScope, old: EntryRow? = null, onCount: (() -> Unit)? = null, onClose: () -> Unit) {
    val today = Instant.now().dhakaDate()
    val tiles = remember(data.categories) { data.byUse() }
    // Kept out here: a sheet is a window of its own, which forgets when Count your cash opens over this page
    var got by rememberSaveable { mutableStateOf(old?.type == EntryKind.CASH_GOT) }
    var minor by rememberSaveable { mutableStateOf(old?.amountMinor ?: 0L) }
    var first by rememberSaveable { mutableStateOf(true) }
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(old?.categoryId) }
    // Empty is the moment of Save, so a count made from here comes before it
    var day by rememberSaveable { mutableStateOf<LocalDate?>(old?.let { Instant.ofEpochMilli(it.occurredAt).dhakaDate() }) }
    var dates by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var over by rememberSaveable { mutableStateOf(false) }
    var missing by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }
    // Not once it's saved: the figures would change under the sheet as it slides away
    val cash = produceState<CashHeld?>(null, data) { if (!saved) value = db.cashHeld() }.value

    fun at(now: Instant): Long {
        val from = old?.let { Instant.ofEpochMilli(it.occurredAt) } ?: now
        return (day?.let { from.on(it) } ?: from).toEpochMilli()
    }
    fun save(onYou: Long? = null) {
        if (saved) return
        saved = true
        val now = Instant.now()
        val made = MadeEntry(if (got) CountAs.IN else CountAs.SPENT, minor, name, category, null, at(now))
        scope.launch { if (old == null) db.addCash(made, now.toEpochMilli(), onYou) else db.edit(old.id, made) }
    }

    Sheet(onClose, held = minor != (old?.amountMinor ?: 0L) || name != old?.name.orEmpty(), leave = saved, window = dates, foot = {
        if (missing) Missing()
        MainButton(
            if (minor == 0L) stringResource(R.string.save) else stringResource(R.string.save_amount, Money(minor).exact(lang)),
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            missing = minor == 0L
            // Not for a day before the last count, which doesn't move the wallet, nor each time once it's below zero
            val short = old == null && !got && cash != null && cash.minor >= 0 && minor > cash.minor && at(Instant.now()) > cash.countedAt
            if (short) over = true else if (!missing) save()
        }
        // The keyboard and the pad take turns
        if (!WindowInsets.isImeVisible) NumberPad({ minor = typeOn(minor, it, first); first = false; missing = false }, { minor = typeOn(minor, null); first = false })
    }) { answer ->
        val typing = WindowInsets.isImeVisible
        // One cursor at a time: the amount has it while the pad is up. Android 8 gives a new sheet's to the text by itself
        val amount = remember { FocusRequester() }
        LaunchedEffect(typing) { if (!typing) amount.requestFocus() }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Segments(listOf(false to stringResource(R.string.spent), true to stringResource(R.string.got)), got) { got = it }
            IconButton({ answer(onClose) }) { Glyph(R.drawable.ic_close, stringResource(R.string.close_it), Modifier.size(20.dp)) }
        }
        // While you type what it was for, a tap here brings the pad back
        Row(
            Modifier.fillMaxWidth().then(if (typing) Modifier.clickable { amount.requestFocus() } else Modifier).focusRequester(amount).focusable().heightIn(min = 64.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            Arrangement.Center, Alignment.CenterVertically,
        ) {
            MoneyFigure(Money(minor), typed = true, modifier = Modifier.weight(1f, fill = false), colour = if (minor == 0L) colours.ink3 else if (got) colours.accText else colours.ink)
            if (!typing) Box(Modifier.padding(start = 4.dp).size(2.dp, 44.dp).background(colours.accText))
        }
        FlowRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
            if (cash != null) {
                VeilText(Secret.BALANCE, color = colours.ink3, style = MaterialTheme.typography.labelMedium.copy(textAlign = TextAlign.Center)) { stringResource(if (got) R.string.into_wallet else R.string.from_wallet, it.of(Money(cash.minor).exact(lang))) }
                if (!got && onCount != null) QuietButton(stringResource(R.string.count_it)) { answer(onCount) }
            }
        }
        Well(Modifier.padding(top = 4.dp)) { Typing(name, stringResource(if (got) R.string.name_in else R.string.cash_what), { name = it }) }
        if (got) Text(stringResource(R.string.got_help), Modifier.padding(top = 12.dp), colours.ink3, style = MaterialTheme.typography.labelMedium, lineHeight = 20.sp)
        FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
            if (!got) {
                // One picked under More joins them, so what's chosen always shows
                (tiles.take(6) + tiles.filter { it.id == category }).distinct().forEach { c ->
                    val on = c.id == category
                    Chip(texts.category(c), on, dot = if (on) null else colours.category(c.colour), ticks = true) { category = if (on) null else c.id }
                }
                Chip(stringResource(R.string.more_kinds), false, R.drawable.ic_down) { choosing = true }
            }
            Chip(day?.shortText(lang) ?: stringResource(R.string.just_now), false, before = R.drawable.ic_plan, beforeLabel = stringResource(R.string.date)) { dates = true }
        }
    }
    if (choosing) CategorySheet(data, texts, db, category, onClose = { choosing = false }) { choosing = false; category = it }
    if (dates) DayDialog(day ?: today, today, { dates = false }) { day = it.takeIf { d -> old != null || d != today } }
    if (over && cash != null) OverSheet(cash.minor, minor, leave = saved, onClose = { over = false }, onSave = ::save)
}

/** "More than your cash" (flow B3). A sheet where a dialog is drawn: the pad must be on it, as one under a dialog takes no taps. */
@Composable
private fun OverSheet(has: Long, minor: Long, leave: Boolean, onClose: () -> Unit, onSave: (onYou: Long?) -> Unit) {
    var onYou by rememberSaveable { mutableStateOf<Long?>(null) }
    var missing by rememberSaveable { mutableStateOf(false) }
    Sheet(onClose, held = onYou != null, leave = leave, foot = {
        if (missing) Missing()
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp, Alignment.End)) {
            QuietButton(stringResource(R.string.save_anyway)) { onSave(null) }
            TonalButton(stringResource(R.string.update_and_save)) { if (onYou == null) missing = true else onSave(onYou) }
        }
        NumberPad({ onYou = typeOn(onYou ?: 0L, it); missing = false }, { onYou = typeOn(onYou ?: 0L, null).takeIf { it > 0 } })
    }) {
        Text(stringResource(R.string.over_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        VeilText(Secret.BALANCE, Modifier.padding(top = 4.dp), colours.ink2, MaterialTheme.typography.bodyMedium) { stringResource(R.string.over_body, it.of(Money(has).exact(lang)), Money(minor).exact(lang)) }
        Field(R.string.over_now) {
            AmountWell(onYou, Modifier.border(2.dp, colours.accText, RoundedCornerShape(12.dp)).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite })
        }
        onYou?.let { now ->
            VeilText(Secret.BALANCE, Modifier.padding(top = 12.dp), colours.ink2, MaterialTheme.typography.bodyMedium) {
                stringResource(R.string.over_effect, it.of(Money(now).exact(lang)), it.of(Money(now - (has - minor)).exact(lang)))
            }
        }
    }
}

@Composable
private fun Missing() =
    Text(stringResource(R.string.amount_missing), Modifier.padding(horizontal = 24.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)

/** What came and went since the last count, what should be on you, and what is (R22). */
@Composable
fun CountScreen(data: EntriesData, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav) = Column(Modifier.fillMaxSize()) {
    TopBar(stringResource(R.string.count_title), nav.back)
    var saved by remember { mutableStateOf(false) }
    // Read together, so the lines always add up; not once it's saved, while the page fades
    val (to, lines) = produceState<Pair<ToCount, List<EntryLine>>?>(null, data) { if (!saved) value = db.toCount(System.currentTimeMillis()) to data.lines }.value ?: return@Column
    val texts = rememberTexts(data, senders)
    var counted by rememberSaveable { mutableStateOf<Long?>(null) }
    var pad by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var missing by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    // What saving does with the difference is seen before it's saved, however long the page
    LaunchedEffect(counted, scroll.maxValue) { if (counted != null) scroll.animateScrollTo(scroll.maxValue) }

    Column(Modifier.weight(1f).verticalScroll(scroll).padding(start = 12.dp, end = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        VeilText(Secret.BALANCE.takeIf { to.corrects != null }, Modifier.padding(horizontal = 8.dp), colours.ink2, LocalTextStyle.current.copy(lineHeight = 24.sp)) { veil ->
            // Or what should be on you wouldn't be what the add sheet just said
            to.corrects?.let { stringResource(R.string.count_again, veil.of(Money(it.countedMinor).exact(lang))) } ?: stringResource(R.string.count_intro)
        }
        Panel { Ledger(to, lines, data.accounts.firstOrNull { it.kind == "cash" }?.id ?: -1, texts) }
        Column(Modifier.clip(RoundedCornerShape(16.dp)), Arrangement.spacedBy(4.dp)) {
            GroupCard(padding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                Field(R.string.count_now) { AmountWell(counted, Modifier.clickable(role = Role.Button) { pad = true }) }
            }
            counted?.let { GroupCard(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) { Gap(to.expectedMinor - it) } }
        }
    }
    Column(Modifier.navigationBarsPadding().padding(12.dp), Arrangement.spacedBy(8.dp)) {
        if (missing) Missing()
        MainButton(stringResource(R.string.save_count), Modifier.fillMaxWidth()) {
            val now = counted
            // Never by itself: an untouched 0 would make the whole wallet spending
            if (now == null) { missing = true; pad = true } else if (!saved) {
                saved = true
                scope.launch { db.countCash(now, System.currentTimeMillis(), to.corrects?.id) }
                nav.gone(CountPlace)
            }
        }
        QuietButton(stringResource(R.string.add_remembered), Modifier.fillMaxWidth()) { adding = true }
    }
    if (pad) PadSheet(counted, { counted = it; missing = false }) { pad = false }
    if (adding) CashSheet(data, texts, db, scope) { adding = false }
}

/** What saving the count does with the difference: [minor] went missing, or below 0 is more than there should be. */
@Composable
private fun Gap(minor: Long) {
    if (minor == 0L) return Text(stringResource(R.string.count_same), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
    MoneyText(Money(abs(minor)), exact = minor % 100 != 0L, style = Reading.copy(fontSize = 32.sp, lineHeight = 36.sp, lineHeightStyle = Tight))
    val name = stringResource(if (minor > 0) R.string.cash_not_itemised else R.string.cash_elsewhere)
    val text = stringResource(if (minor > 0) R.string.count_less else R.string.count_more, name)
    val ink = colours.ink
    androidx.compose.material3.Text(
        buildAnnotatedString {
            append(text)
            text.indexOf(name).let { addStyle(SpanStyle(ink, fontWeight = FontWeight.Medium), it, it + name.length) }
        },
        Modifier.padding(top = 2.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium.copy(lineHeightStyle = Tight),
    )
}

/** `.sum`: what moved cash since the last count, and what should be on you under it. */
@Composable
private fun Ledger(to: ToCount, lines: List<EntryLine>, wallet: Long, texts: EntryTexts) {
    val since = lines.filter { it.hiddenAt == null && !it.type.fromCount && it.occurredAt > (to.before?.countedAt ?: 0) }
    val moved = since.filter { it.otherAccountId == wallet }.sortedBy { it.occurredAt }
    val (spent, got) = since.filter { it.accountId == wallet }.partition { it.direction == Direction.OUT }
    fun into(e: EntryLine) = if (e.direction == Direction.OUT) e.amountMinor else -e.amountMinor
    @Composable
    fun names(of: List<EntryLine>): String {
        val n = of.size.toLong().lakh(lang)
        val who = of.mapNotNull { it.who }.distinct().take(3)
        return if (who.isEmpty()) pluralStringResource(R.plurals.entries, of.size, n) else stringResource(R.string.n_names, n, who.joinToString(", "))
    }
    // Nobody counted at the wallet's start, its 0 and 0 row
    to.before?.takeIf { it.countedMinor != 0L || it.expectedMinor != 0L }?.let {
        LedgerRow(stringResource(R.string.last_count), Instant.ofEpochMilli(it.countedAt).dhakaDate().shortText(lang), it.countedMinor, secret = Secret.BALANCE)
    }
    moved.forEach { LedgerRow("${texts.title(it)}, ${texts.accountShort(it.accountId)}", it.day.shortText(lang), into(it), signed = true) }
    if (got.isNotEmpty()) LedgerRow(stringResource(R.string.kind_cash_got), names(got), got.sumOf { it.amountMinor }, signed = true, secret = Secret.SALARY.takeIf { got.any { it.maybeSalary } })
    if (spent.isNotEmpty()) LedgerRow(stringResource(R.string.cash_spends), names(spent), -spent.sumOf { it.amountMinor }, signed = true)
    LedgerRow(stringResource(R.string.should_be), null, to.expectedMinor, total = true, secret = Secret.BALANCE)
}

/** A long label pushes its amount to the next line at large text. The [total] stands under a line, on two. */
@Composable
private fun LedgerRow(label: String, small: String?, minor: Long, signed: Boolean = false, total: Boolean = false, secret: Secret? = null) = FlowRow(
    Modifier.fillMaxWidth().padding(vertical = 3.dp).semantics(mergeDescendants = true) {}, Arrangement.SpaceBetween, itemVerticalAlignment = if (total) Alignment.CenterVertically else Alignment.Top,
) {
    val style = MaterialTheme.typography.bodyMedium.copy(lineHeightStyle = Tight)
    Column(Modifier.padding(end = 8.dp)) {
        Text(label, color = if (total) colours.ink else colours.ink2, style = style, fontWeight = if (total) FontWeight.Medium else null)
        if (small != null) Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall.copy(lineHeightStyle = Tight))
    }
    val line = colours.ink3
    MoneyText(
        Money(minor),
        if (!total) Modifier else Modifier.drawBehind {
            val w = 1.dp.toPx()
            for (y in listOf(w / 2, size.height - 2.5f * w, size.height - w / 2)) drawLine(line, Offset(0f, y), Offset(size.width, y), w)
        }.padding(vertical = 7.dp),
        exact = minor % 100 != 0L, plus = signed && minor > 0, style = style.copy(fontWeight = FontWeight.Medium), color = colours.ink, secret = secret,
    )
}
