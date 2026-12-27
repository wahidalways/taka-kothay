package io.github.wahidalways.takakothay.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.about
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AccountLine
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.reading.SmsSync
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

// First open, flow A1 (design/mockups/first-open-note, owner 25 Dec): Welcome, which way, your SMS, Reading, your accounts,
// your salary (MonthPage.kt), your cash and your lock (LockScreen.kt), then Home. Typing it yourself goes from which way
// to your own spending, what you set aside, what you have now (Now.kt) and your lock (own-way-note, owner 26 Dec).

/** Which way, your accounts, your salary, your cash, your lock. Your SMS and Reading are between the first two. */
private const val STEPS = 5
internal const val SALARY_STEP = 3f
internal const val LOCK_STEP = 5f

fun Sender.name(lang: Lang) = if (lang == Lang.BN) nameBn else name

/** How many pages that are green down to the phone's bottom bar are up, so its signs turn white too. */
internal val LocalDeep = staticCompositionLocalOf<MutableIntState> { mutableIntStateOf(0) }

@Composable
internal fun Deep() {
    val deep = LocalDeep.current
    DisposableEffect(Unit) {
        deep.intValue++
        onDispose { deep.intValue-- }
    }
}

/** On a phone held sideways or at a large font, the pad would push the amount off the screen, so it scrolls along. */
@Composable
internal fun tightForPad(): Boolean {
    val density = LocalDensity.current
    return with(density) { LocalWindowInfo.current.containerSize.height.toDp() } < 500.dp * density.fontScale
}

/** Where the coin of that line is. All the pages share it, so it rolls on from one to the next, and back. */
internal val LocalCoin = staticCompositionLocalOf { Animatable(0.5f) }

/** How far you are: the icon's coin rolls along a line. */
@Composable
internal fun CoinLine(step: Float, modifier: Modifier = Modifier) {
    val said = stringResource(R.string.setup_step, step.toLong().lakh(lang), STEPS.toLong().lakh(lang))
    val at = LocalCoin.current
    LaunchedEffect(step) { at.animateTo(step, tween(450)) }
    Canvas(modifier.height(20.dp).clearAndSetSemantics { contentDescription = said }) {
        val x = size.width * (at.value - 0.5f) / STEPS
        val y = size.height / 2
        val gap = 12.dp.toPx()
        val thick = 2.dp.toPx()
        if (x > gap) drawLine(Band.ink, Offset(0f, y), Offset(x - gap, y), thick)
        drawLine(Band.ink.copy(alpha = 0.3f), Offset(x + gap, y), Offset(size.width, y), thick)
        drawCircle(Band.coin, 9.dp.toPx(), Offset(x, y))
    }
}

/** A setup page's green bar. */
@Composable
internal fun SetupBar(step: Float?, onBack: (() -> Unit)?, onHigh: (Int) -> Unit = {}, after: @Composable RowScope.() -> Unit = {}) = NoteRow(onHigh) {
    if (onBack != null) IconButton(onBack) { Glyph(R.drawable.ic_back, stringResource(R.string.back), Modifier.size(24.dp), Band.ink) } else Spacer(Modifier.size(12.dp))
    if (step != null) CoinLine(step, Modifier.weight(1f).padding(start = 4.dp, end = 12.dp)) else Spacer(Modifier.weight(1f))
    after()
}

/**
 * What's under a setup page's bar comes in: up over a page that was all green, else from the side you're going to.
 * The bar itself stays, and nothing is laid out again on the way, so an old phone keeps up.
 */
@Composable
private fun Modifier.arrives(step: Float?): Modifier {
    val coin = LocalCoin.current
    val deep = LocalDeep.current
    val up = remember { deep.intValue > 0 }
    val side = remember { if (step != null && step < coin.value) -48.dp else 48.dp }
    val at = remember { Animatable(0f) }
    LaunchedEffect(Unit) { at.animateTo(1f, tween(300, easing = LinearOutSlowInEasing)) }
    return background(if (up) Band.back else colours.nav).graphicsLayer {
        if (up) translationY = (1 - at.value) * size.height
        else { translationX = (1 - at.value) * side.toPx(); alpha = at.value }
    }.background(colours.nav)
}

/** The next page while what it shows is being read: the same green, so nothing blinks. */
@Composable
internal fun SetupWait() {
    val deep = LocalDeep.current
    val green = remember { deep.intValue > 0 }
    if (green) Deep()
    Column(Modifier.fillMaxSize().background(if (green) Band.back else colours.nav)) { SetupBar(LocalCoin.current.value, null) }
}

/** One setup step: how far you are, what it asks, and its one filled button at the foot. [art] is a picture of it, on the green, or the question itself when there's no [title]. */
@Composable
internal fun SetupPage(
    step: Float?, title: String?, text: String?, onBack: (() -> Unit)?,
    foot: @Composable ColumnScope.() -> Unit = {}, onSkip: (() -> Unit)? = null, pad: (@Composable () -> Unit)? = null, art: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit = {},
) = Column(Modifier.fillMaxSize().background(colours.nav)) {
    val tight = pad != null && tightForPad()
    val bottom = @Composable {
        // The pad keeps clear of the phone's bar by itself, and here the button under it does
        if (pad != null) Box(Modifier.consumeWindowInsets(WindowInsets.navigationBars)) { pad() }
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 16.dp).navigationBarsPadding(), Arrangement.spacedBy(8.dp), content = foot)
    }
    BackHandler(onBack != null) { onBack?.invoke() }
    var bar by remember { mutableIntStateOf(0) }
    SetupBar(step, onBack, { bar = it }) { if (onSkip != null) NoteLink(stringResource(R.string.skip), onClick = onSkip) }
    if (art == null) SmallPrint()
    Column(Modifier.weight(1f).arrives(step)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (art != null) NoteTop(bar) { art() }
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp)) {
                if (title != null) Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                if (text != null) Text(text, Modifier.padding(top = 6.dp), colours.ink2)
                if (title != null) Spacer(Modifier.height(12.dp))
                content()
            }
            if (tight) bottom()
        }
        if (!tight) bottom()
    }
}

// ---------- 1 Welcome ----------

private val stem = PathParser().parsePathString("M59,41C88,41 102,54 102,85V182A47,47 0,1 0,149 135").toPath()

/** The app icon's ৳, curled round a coin that is [down] once it's 1. */
@Composable
internal fun Taka(modifier: Modifier, down: () -> Float = { 1f }) = Canvas(modifier.aspectRatio(200 / 226f).clearAndSetSemantics {}) {
    val k = size.width / 200
    withTransform({ scale(k, k, Offset.Zero); translate(-24f, -22f) }) {
        drawPath(stem, Band.ink, style = Stroke(29f))
        drawLine(Band.ink, Offset(57f, 94f), Offset(207f, 94f), 26f)
        drawCircle(Band.coin, 18.5f, Offset(149f, 182f - (1 - down()) * 170), down().coerceIn(0f, 1f))
    }
}

/** The icon, big, and what the app is for. The coin drops in once; Android's "remove animations" skips that. */
@Composable
fun Welcome(onRestore: () -> Unit, onLanguage: (String) -> Unit, onStart: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().background(Band.back).waves()) {
    Deep()
    var dropped by rememberSaveable { mutableStateOf(false) }
    val coin = remember { Animatable(if (dropped) 1f else 0f) }
    val line = LocalCoin.current
    LaunchedEffect(Unit) {
        line.snapTo(0.5f)
        coin.animateTo(1f, spring(0.55f, Spring.StiffnessLow))
        dropped = true
    }
    val high = maxHeight
    Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = high).belowCamera().navigationBarsPadding().padding(horizontal = 24.dp), Arrangement.SpaceBetween) {
        Row(
            Modifier.align(Alignment.End).padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, Band.ink.copy(alpha = 0.4f), RoundedCornerShape(12.dp)).selectableGroup(),
        ) {
            listOf("en" to R.string.language_english, "bn" to R.string.language_bangla).forEach { (code, name) ->
                val on = (code == "bn") == (lang == Lang.BN)
                Box(
                    Modifier.selectable(on, role = Role.RadioButton) { onLanguage(code) }.background(if (on) colours.bandCtr else Band.back).heightIn(min = 48.dp).padding(horizontal = 16.dp), Alignment.Center,
                ) { Text(stringResource(name), color = if (on) colours.onBandCtr else Band.ink, fontWeight = if (on) FontWeight.Medium else null) }
            }
        }
        // What the words, the buttons and the bars leave (about 490 dp), so Start shows on a short screen too
        Taka(Modifier.align(Alignment.End).padding(vertical = 16.dp).height((high - 490.dp).coerceIn(120.dp, 340.dp))) { coin.value }
        Column {
            Text(stringResource(R.string.name_shown), Modifier.semantics { heading() }, Band.ink, fontSize = 42.sp, lineHeight = 56.sp, fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.motto), Modifier.padding(top = 4.dp), Band.coin, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.welcome_about), Modifier.padding(top = 8.dp, bottom = 24.dp), Band.ink2)
            Button(onStart, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(colours.bandCtr, colours.onBandCtr)) { Text(stringResource(R.string.begin), textAlign = TextAlign.Center) }
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), Alignment.Center) { NoteLink(stringResource(R.string.restore_from_backup), onClick = onRestore) }
        }
    }
}

// ---------- 2 Which way ----------

/** A setup page's question on the green, with [content] under it. */
@Composable
internal fun Asked(@StringRes title: Int, @StringRes small: Int?, content: @Composable ColumnScope.() -> Unit = {}) = Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp)) {
    Text(stringResource(title), Modifier.semantics { heading() }, Band.ink, style = MaterialTheme.typography.headlineLarge)
    if (small != null) Text(stringResource(small), Modifier.padding(top = 4.dp), Band.ink2)
    content()
}

/** From your SMS, which is less work and picked at first, or typed by you. A tap only picks; Next goes on, as on every other page (owner, 26 Dec). [byHand] is what you picked before, on coming back. */
@Composable
fun Start(byHand: Boolean, onBack: () -> Unit, onSms: () -> Unit, onHand: () -> Unit) {
    var hand by rememberSaveable { mutableStateOf(byHand) }
    SetupPage(1f, null, null, onBack, art = { Asked(R.string.start_title, null) }, foot = {
        Text(stringResource(R.string.start_switch), Modifier.fillMaxWidth(), colours.ink3, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        MainButton(stringResource(R.string.next), Modifier.fillMaxWidth(), if (hand) onHand else onSms)
    }) {
        Column(Modifier.selectableGroup(), Arrangement.spacedBy(12.dp)) {
            Way(!hand, { hand = false }) {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.start_best), Modifier.background(colours.accCtr, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 4.dp), colours.onAccCtr,
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                    )
                    Picked(!hand)
                }
                WayHead(R.drawable.ic_message, R.string.start_sms)
                Text(stringResource(R.string.start_sms_body), Modifier.padding(top = 8.dp), colours.ink2)
                // One made-up SMS and what it becomes. The words over it say the same
                Row(Modifier.padding(top = 14.dp).fillMaxWidth().clearAndSetSemantics {}, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text(stringResource(R.string.sample_from), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
                    Glyph(R.drawable.ic_right, null, Modifier.size(14.dp), colours.ink3)
                    Glyph(R.drawable.ic_cat_food, null, Modifier.size(20.dp), colours.accText)
                    Text(stringResource(R.string.sample_food), Modifier.weight(1f))
                    Text("−" + Money(32_000).text(lang), fontWeight = FontWeight.Medium)
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = colours.rule)
                Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Glyph(R.drawable.ic_lock, null, Modifier.size(16.dp), colours.ink3)
                    Text(stringResource(R.string.start_sms_safe), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Way(hand, { hand = true }) {
                WayHead(R.drawable.ic_edit, R.string.start_hand) { Picked(hand) }
                Text(stringResource(R.string.start_hand_body), Modifier.padding(top = 4.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** One way to start, with a green edge once it's [on]. */
@Composable
private fun Way(on: Boolean, onPick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (on) colours.acc.copy(alpha = 0.07f) else Color.Transparent).border(if (on) 2.dp else 1.dp, if (on) colours.accText else colours.rule2, shape)
            .selectable(on, role = Role.RadioButton, onClick = onPick).padding(20.dp),
        content = content,
    )
}

/** The card is what you tap, so its circle takes no room of its own to tap. */
@Composable
private fun Picked(on: Boolean) = RadioButton(on, null, colors = RadioButtonDefaults.colors(selectedColor = colours.accText, unselectedColor = colours.ink3))

@Composable
private fun WayHead(@DrawableRes icon: Int, @StringRes title: Int, end: @Composable () -> Unit = {}) = Row(Modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Glyph(icon, null, Modifier.size(22.dp), colours.accText)
    Text(stringResource(title), Modifier.weight(1f), fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    end()
}

/** The most you want to spend on yourself in a month, typed on the app's own pad. Partway into a month it says what that leaves for its last days. Nothing typed is the same as Skip. */
@Composable
fun Mine(taka: Long, today: LocalDate, pay: Pair<Long, Int>?, onPay: (Long, Int) -> Unit, onType: (Long) -> Unit, onBack: () -> Unit, onSkip: () -> Unit, onNext: () -> Unit) = SetupPage(
    2f, null, null, onBack,
    foot = { MainButton(stringResource(R.string.next), Modifier.fillMaxWidth(), if (taka > 0) onNext else onSkip) }, onSkip = onSkip,
    pad = {
        var now by asTyped(taka)
        fun type(to: Long) { now = to; onType(to) }
        NumberPad({ typed -> "$now$typed".toLongOrNull()?.takeIf { it < 100_000_000 }?.let(::type) }, { type(now / 10) }, bare = true)
    },
    art = {
        Asked(R.string.mine_title, R.string.mine_sub) {
            Row(Modifier.padding(top = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) { TypedOnNote(taka * 100) }
            val month = YearMonth.from(today)
            // Always there, or the page would jump at the first digit
            Text(stringResource(R.string.pocket_a_day, Money(taka * 100 / month.lengthOfMonth()).about().text(lang)), Modifier.padding(top = 4.dp), Band.ink)
            if (today.dayOfMonth > 1) Text(stringResource(R.string.mine_rest, month.month.text(lang, long = true), Money(MonthPlan(false, taka * 100, since = today).on(month).minor).text(lang)), color = Band.short)
        }
    },
) { PayRow(pay, today, onPay) }

/** The salary you get, if you want to say it: what it is, and the day it comes. */
@Composable
internal fun PayRow(pay: Pair<Long, Int>?, today: LocalDate, onPay: (Long, Int) -> Unit) {
    var typing by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().rowTap(Modifier.clickable(role = Role.Button) { typing = true }).heightIn(min = 60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Glyph(R.drawable.ic_bag, null, Modifier.size(22.dp), colours.accText)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.pay_said))
            Text(if (pay == null) stringResource(R.string.pay_said_small) else stringResource(R.string.pay_on, pay.second.toLong().lakh(lang)), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
        }
        if (pay != null) MoneyText(Money(pay.first), style = MaterialTheme.typography.labelLarge, secret = Secret.SALARY)
        Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
    }
    if (!typing) return
    var day by rememberSaveable { mutableStateOf(pay?.second ?: 1) }
    var dates by rememberSaveable { mutableStateOf(false) }
    AmountSheet(stringResource(R.string.pay_said), R.string.pay_each, pay?.first ?: 0, { typing = false }, { null }, { typing = false; onPay(it, day) }) {
        Row(Modifier.fillMaxWidth().rowTap(Modifier.clickable(role = Role.Button) { dates = true }).heightIn(min = 56.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Glyph(R.drawable.ic_plan, null, Modifier.size(22.dp), colours.accText)
            Text(stringResource(R.string.pay_on, day.toLong().lakh(lang)), Modifier.weight(1f))
            Text(stringResource(R.string.change), color = colours.accText, fontWeight = FontWeight.Medium)
        }
    }
    // The newest such day, as only the days up to today can be picked
    if (dates) DayDialog((0L..2L).map { YearMonth.from(today).minusMonths(it) }.filter { it.isValidDay(day) }.map { it.atDay(day) }.first { it <= today }, today, { dates = false }) { day = it.dayOfMonth }
}

/** What you keep aside each month, family first, and the whole plan under it. The parts begin next month when this one is already going. */
@Composable
fun Aside(plan: MonthPlan, data: EntriesData, senders: Map<String, Sender>, db: AppDb, today: LocalDate, onPlan: (MonthPlan) -> Unit, onBack: () -> Unit, onDone: () -> Unit) {
    val texts = rememberTexts(data, senders)
    val family = data.categories.firstOrNull { it.builtInKey == "family" }?.id
    val mine = plan.minor - plan.parts.values.sum()
    val rows = listOfNotNull(family).associateWith { 0L } + plan.parts
    fun set(id: Long, minor: Long) = (plan.parts + (id to minor)).let { onPlan(plan.copy(minor = mine + it.values.sum(), parts = it)) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    SetupPage(
        3f, null, null, onBack, onSkip = { onPlan(plan.copy(minor = mine, parts = emptyMap())); onDone() }, art = { Asked(R.string.aside_title, R.string.aside_sub) },
        foot = {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.SpaceBetween) {
                Text(stringResource(R.string.aside_sum), color = colours.ink2)
                Text(Money(plan.minor).text(lang), fontWeight = FontWeight.Medium)
            }
            MainButton(stringResource(R.string.use_plan), Modifier.fillMaxWidth(), onDone)
        },
    ) {
        val small = if (today.dayOfMonth == 1) stringResource(R.string.aside_month) else stringResource(R.string.aside_from, YearMonth.from(today).plusMonths(1).month.text(lang, long = true))
        rows.forEach { (id, minor) ->
            Row(Modifier.fillMaxWidth().rowTap(Modifier.clickable(role = Role.Button) { editing = id }).heightIn(min = 64.dp).padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Glyph(iconOf(data.categories.firstOrNull { it.id == id }?.builtInKey), null, Modifier.size(22.dp), colours.accText)
                Column(Modifier.weight(1f)) {
                    Text(texts.category(id))
                    Text(small, color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
                }
                // Underlined, as it can be typed
                Text(Money(minor).text(lang), color = if (minor > 0) colours.ink else colours.ink3, fontWeight = FontWeight.Medium, style = LocalTextStyle.current.copy(textDecoration = TextDecoration.Underline))
            }
            HorizontalDivider(color = colours.rule)
        }
        Row(Modifier.fillMaxWidth().rowTap(Modifier.clickable(role = Role.Button) { adding = true }).heightIn(min = 56.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Glyph(R.drawable.ic_plus, null, Modifier.size(22.dp), colours.accText)
            Text(stringResource(R.string.aside_add), color = colours.accText, fontWeight = FontWeight.Medium)
        }
    }
    editing?.let { id -> PadSheet(plan.parts[id]?.takeIf { it > 0 }, { set(id, it ?: 0) }) { editing = null } }
    if (adding) {
        // Savings are what the plan leaves, never a part of it
        val savings = data.categories.toCore().savings
        CategorySheet(remember(data) { data.copy(categories = data.categories.filter { it.id !in savings }) }, texts, db, null, onClose = { adding = false }, title = stringResource(R.string.aside_add)) { id ->
            adding = false
            if (id !in plan.parts) set(id, 0)
            editing = id
        }
    }
}

// ---------- 2 Your SMS ----------

/** Why SMS access is needed and that the SMS stay on the phone (R1). [first] is false when it's opened from Home. */
@Composable
fun Ask(first: Boolean, onBack: () -> Unit, onLater: () -> Unit, onAllow: () -> Unit) = SetupPage(
    if (first) 1.25f else null, stringResource(R.string.start_sms), null, onBack, art = { SmsBecomes() },
    foot = {
        MainButton(stringResource(R.string.sms_allow), Modifier.fillMaxWidth(), onAllow)
        QuietButton(stringResource(R.string.not_now), Modifier.fillMaxWidth(), onLater)
    },
) {
    listOf(R.drawable.ic_message to R.string.sms_reads, R.drawable.ic_no_send to R.string.sms_never_sends, R.drawable.ic_phone to R.string.sms_stay).forEach { (icon, text) ->
        Row(Modifier.heightIn(min = 44.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Glyph(icon, null, Modifier.size(22.dp), colours.accText)
            Text(stringResource(text))
        }
    }
    Text(stringResource(R.string.sms_popup_note), Modifier.padding(top = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
}

/** A made-up SMS turning into an entry. The words under it say the same, so TalkBack skips it. */
@Composable
private fun SmsBecomes() = Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 32.dp).clearAndSetSemantics {}) {
    val day = paletteOf(LocalAccent.current, dark = false)
    Column(Modifier.fillMaxWidth(0.88f).background(Band.ink, RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text("bKash", color = day.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(stringResource(R.string.sample_sms), color = day.ink, fontSize = 15.sp, lineHeight = 20.sp)
    }
    Canvas(Modifier.fillMaxWidth().height(40.dp)) {
        val u = 1.dp.toPx()
        val (from, to) = size.width * 0.2f to size.width * 0.66f
        val foot = size.height - 4 * u
        val way = Path().apply { moveTo(from, 0f); cubicTo(from, 28 * u, to, 6 * u, to, foot) }
        drawPath(way, Band.coin, style = Stroke(2 * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * u, 4 * u))))
        drawPath(Path().apply { moveTo(to - 6 * u, foot - 7 * u); lineTo(to, foot); lineTo(to + 6 * u, foot - 7 * u) }, Band.coin, style = Stroke(2 * u))
    }
    Row(Modifier.align(Alignment.End).fillMaxWidth(0.88f).background(day.card, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Glyph(R.drawable.ic_cat_food, null, Modifier.size(22.dp), day.accText)
        Column(Modifier.weight(1f)) {
            Text("Foodpanda", color = day.ink)
            Text(stringResource(R.string.sample_food), color = day.ink3, style = MaterialTheme.typography.bodyMedium)
        }
        Text(Money(32_000).text(lang), color = day.ink, fontWeight = FontWeight.Medium)
    }
}

/** No popup came (flow A2 step 3): the steps in App info, including Android 15's restricted setting (07 section 9). */
@Composable
fun Blocked(onOpen: () -> Unit, onLater: () -> Unit) = SetupPage(
    null, stringResource(R.string.blocked_title), stringResource(R.string.blocked_steps), onLater,
    foot = {
        MainButton(stringResource(R.string.open_app_info), Modifier.fillMaxWidth(), onOpen)
        QuietButton(stringResource(R.string.not_now), Modifier.fillMaxWidth(), onLater)
    },
)

/** An update couldn't open the database: the app stops here instead of starting empty (08, Q6). */
@Composable
fun Stopped(onRetry: () -> Unit) = SetupPage(
    null, stringResource(R.string.stopped_title), stringResource(R.string.stopped_body), null,
    foot = { MainButton(stringResource(R.string.try_again), Modifier.fillMaxWidth(), onRetry) },
)

// ---------- 3 Reading ----------

/** The money SMS found so far, counted on the green, with a bar for each month. */
@Composable
fun Reading(state: SmsSync.Import, onRetry: () -> Unit) {
    if (state.failed) {
        SetupPage(1.5f, stringResource(R.string.failed_title), stringResource(R.string.failed_body), null, foot = { MainButton(stringResource(R.string.try_again), Modifier.fillMaxWidth(), onRetry) })
        return
    }
    Deep()
    Column(Modifier.fillMaxSize().background(Band.back)) {
        var bar by remember { mutableIntStateOf(0) }
        SetupBar(1.5f, null, { bar = it })
        BoxWithConstraints(Modifier.weight(1f).waves(bar)) {
            val high = maxHeight
            Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = high).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 32.dp), Arrangement.SpaceBetween) {
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Text((state.found?.money ?: 0).toLong().lakh(lang), color = Band.ink, style = Reading, fontSize = 104.sp, lineHeight = 112.sp, maxLines = 1)
                    Text(stringResource(R.string.reading_count), color = Band.ink, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium)
                }
                Column {
                    MonthBars(state.found?.byMonth ?: (6L downTo 0L).map { YearMonth.now(DHAKA).minusMonths(it) to 0 }, (high - 340.dp).coerceIn(80.dp, 230.dp).value)
                    Text(stringResource(R.string.reading_body), Modifier.padding(top = 28.dp), Band.ink2)
                }
            }
        }
    }
}

/** One bar a month, up to [high] dp, with the coin on the newest. The months still to come are dashed. */
@Composable
private fun MonthBars(months: List<Pair<YearMonth, Int>>, high: Float) {
    val most = months.maxOf { it.second }
    val newest = months.indexOfLast { it.second > 0 }
    val spoken = stringResource(R.string.month_bars, months.take(newest + 1).map { (m, n) -> m.month.text(lang, long = true) + " " + n.toLong().lakh(lang) }.joinToString(", "))
    Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
        Row(Modifier.fillMaxWidth().height((high + 36).dp), Arrangement.spacedBy(10.dp), Alignment.Bottom) {
            months.forEachIndexed { i, (_, n) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (i == newest) Box(Modifier.padding(bottom = 8.dp).size(24.dp).background(Band.coin, CircleShape))
                    if (i > newest) Spacer(Modifier.fillMaxWidth().height((high * 0.4f).dp).drawBehind {
                        val u = 1.dp.toPx()
                        drawRoundRect(Band.ink.copy(alpha = 0.4f), cornerRadius = CornerRadius(5 * u), style = Stroke(1.5f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * u, 4 * u))))
                    }) else Spacer(Modifier.fillMaxWidth().height((high * n / most).dp).clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)).background(Band.ink).engraved(Band.back.copy(alpha = 0.35f)))
                }
            }
        }
        HorizontalDivider(color = Band.ink.copy(alpha = 0.5f))
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(10.dp)) {
            months.forEach { (m, _) -> Text(m.month.text(lang), Modifier.weight(1f), Band.ink2, textAlign = TextAlign.Center, maxLines = 1, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

// ---------- 4 Your accounts ----------

/** What it found, and which of it is yours. */
@Composable
fun Accounts(lines: List<AccountLine>, found: SmsSync.Found, senders: Map<String, Sender>, onNext: (Set<Long>) -> Unit) {
    val texts = rememberTexts(lines.map { it.account }, senders)
    var others by rememberSaveable { mutableStateOf(ArrayList(lines.filterNot { it.account.isOwn }.map { it.account.id })) }
    val own = lines.filter { it.account.id !in others }
    if (lines.isEmpty()) return SetupPage(2f, stringResource(R.string.none_title), stringResource(R.string.none_body), null, foot = { MainButton(stringResource(R.string.next), Modifier.fillMaxWidth()) { onNext(emptySet()) } })
    SetupPage(
        2f, stringResource(R.string.accounts_title), stringResource(R.string.accounts_body), null,
        foot = { MainButton(stringResource(R.string.next), Modifier.fillMaxWidth()) { onNext(own.map { it.account.id }.toSet()) } },
    ) {
        lines.forEachIndexed { i, line ->
            if (i > 0) HorizontalDivider(color = colours.rule)
            val on = line.account.id !in others
            Row(
                Modifier.fillMaxWidth().rowTap(Modifier.toggleable(on, role = Role.Checkbox) { others = ArrayList(if (it) others - line.account.id else others + line.account.id) })
                    .heightIn(min = 60.dp).padding(vertical = 8.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Glyph(signOf(line.account.kind), null, Modifier.size(22.dp), colours.accText)
                Column(Modifier.weight(1f)) {
                    Text(texts.account(line.account.id))
                    Text(stringResource(R.string.account_sms, line.sms.toLong().lakh(lang)), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
                }
                Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = colours.acc, uncheckedColor = colours.ink3, checkmarkColor = colours.onAcc))
            }
        }
        if (found.typed > 0) Text(stringResource(R.string.accounts_typed, found.typed.toLong().lakh(lang)), Modifier.padding(top = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        if (found.unread > 0) Text(stringResource(R.string.found_unread, found.unread.toLong().lakh(lang)), Modifier.padding(top = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    }
}

@DrawableRes
private fun signOf(kind: String) = when (kind) { "bank" -> R.drawable.ic_bank; "card" -> R.drawable.ic_card; else -> R.drawable.ic_wallet }

/** "today", or 19 Dec. */
@Composable
internal fun shortDay(at: Long): String = Instant.ofEpochMilli(at).dhakaDate().let { if (it == Instant.now().dhakaDate()) stringResource(R.string.today_small) else it.dayMonth(lang) }

// ---------- 6 Your cash ----------

/** One of the two, shaded while it's the one you type. */
@Composable
private fun CashRow(@DrawableRes icon: Int, @StringRes name: Int, @StringRes small: Int, minor: Long, on: Boolean, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().rowTap(Modifier.background(if (on) colours.accCtr.copy(alpha = 0.5f) else Color.Transparent).selectable(on, role = Role.RadioButton, onClick = onTap)).heightIn(min = 64.dp).padding(vertical = 8.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Glyph(icon, null, Modifier.size(22.dp), colours.accText)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(stringResource(name))
        Text(stringResource(small), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
    }
    Text(Money(minor).text(lang), color = if (minor == 0L) colours.ink3 else colours.ink, fontSize = 20.sp, fontWeight = FontWeight.Medium)
}

/** The Cash wallet's starting amount (R22), and beside it what you keep at home and don't spend (owner, 26 Dec). Nothing typed is the same as Skip. */
@Composable
fun CashNow(onBack: () -> Unit, onDone: (spend: Long, saved: Long) -> Unit) {
    var spend by rememberSaveable { mutableStateOf(0L) }
    var saved by rememberSaveable { mutableStateOf(0L) }
    var second by rememberSaveable { mutableStateOf(false) }
    // The first digit over an amount that's there already starts it afresh
    var first by rememberSaveable(second) { mutableStateOf(true) }
    fun type(key: String?) {
        if (second) saved = typeOn(saved, key, first && key != null) else spend = typeOn(spend, key, first && key != null)
        first = false
    }
    SetupPage(
        4f, null, null, { if (second) second = false else onBack() }, art = { Asked(R.string.cash_title, R.string.now_sub) },
        foot = { MainButton(stringResource(R.string.next), Modifier.fillMaxWidth()) { if (second) onDone(spend, saved) else second = true } },
        onSkip = { onDone(0, 0) },
        pad = { NumberPad(::type, { type(null) }, bare = true) },
    ) {
        Column(Modifier.selectableGroup()) {
            CashRow(R.drawable.ic_cash, R.string.now_spend, R.string.cash_spend_small, spend, !second) { second = false }
            HorizontalDivider(color = colours.rule)
            CashRow(R.drawable.ic_save, R.string.now_saved, R.string.cash_saved_small, saved, second) { second = true }
        }
        Text(stringResource(R.string.cash_saved_note), Modifier.padding(top = 12.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
    }
}
