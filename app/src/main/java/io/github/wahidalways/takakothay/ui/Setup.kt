package io.github.wahidalways.takakothay.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.AccountLine
import io.github.wahidalways.takakothay.reading.SmsSync
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.YearMonth

// First open, flow A1 steps 1 to 6 (design/mockups/02-first-open.html). Payday, lock and backup join in M1.14 to M2.7.

/** Your SMS, Reading and what it found, Your accounts, Cash on you. */
private const val STEPS = 4L

fun Sender.name(lang: Lang) = if (lang == Lang.BN) nameBn else name

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)

/** On a phone held sideways or at a large font, the pad would push the amount off the screen, so it scrolls along. */
@Composable
private fun tightForPad(): Boolean {
    val density = LocalDensity.current
    return with(density) { LocalWindowInfo.current.containerSize.height.toDp() } < 500.dp * density.fontScale
}

/** One setup step: its count, what it asks, and its one filled button at the foot. */
@Composable
private fun SetupPage(
    step: Long?, title: String, text: String?, onBack: (() -> Unit)?,
    foot: @Composable ColumnScope.() -> Unit = {}, onSkip: (() -> Unit)? = null, pad: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit = {},
) = Column(Modifier.fillMaxSize()) {
    val tight = pad != null && tightForPad()
    val bottom = @Composable {
        Column(Modifier.padding(12.dp).then(if (pad == null) Modifier.navigationBarsPadding() else Modifier), Arrangement.spacedBy(8.dp), content = foot)
        pad?.invoke()
    }
    BackHandler(onBack != null) { onBack?.invoke() }
    Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onBack) { Glyph(R.drawable.ic_back, stringResource(R.string.back), Modifier.size(20.dp)) }
        Spacer(Modifier.weight(1f))
        if (onSkip != null) QuietButton(stringResource(R.string.skip), onClick = onSkip)
        if (step != null) {
            Text(stringResource(R.string.setup_step, step.lakh(lang), STEPS.lakh(lang)), Modifier.padding(start = 4.dp, end = 16.dp), colours.ink3, style = MaterialTheme.typography.labelMedium)
        }
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
                Heading(title)
                if (text != null) Text(text, color = colours.ink2, lineHeight = 22.sp)
            }
            content()
        }
        if (tight) bottom()
    }
    if (!tight) bottom()
}

// ---------- 1 Welcome ----------

/** Home's band before there are any numbers: one cycle drawn payday to today to payday, with the two questions on it. */
@Composable
fun Welcome(onLanguage: (String) -> Unit) = Column(Modifier.fillMaxSize()) {
    BoxWithConstraints(Modifier.weight(1f).background(Band.back).statusBarsPadding()) {
        val width = min(maxWidth, 480.dp)
        // Flatter on a short screen, so both facts under it still show
        val height = (maxHeight - 304.dp).coerceIn(width * 0.7f, max(width * 0.7f, width * 336 / 360))
        Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight), Arrangement.SpaceBetween) {
            Column(Modifier.padding(top = 36.dp, bottom = 12.dp)) {
                Column(Modifier.padding(horizontal = 28.dp).semantics { heading() }) {
                    Text(stringResource(R.string.name_bangla), color = Band.ink, style = MaterialTheme.typography.displaySmall)
                    Text(stringResource(R.string.name_english), color = Band.ink2, fontSize = 17.sp, lineHeight = 24.sp)
                }
                // At a large font the questions wouldn't fit on the drawing, so they go above it (Q8)
                val roomy = LocalDensity.current.fontScale > 1.3f
                if (roomy) Column(Modifier.padding(start = 28.dp, end = 28.dp, top = 24.dp), Arrangement.spacedBy(16.dp)) {
                    Question(R.string.ask_went, R.string.ask_went_other)
                    Question(R.string.ask_last, R.string.ask_last_other)
                }
                Box(Modifier.padding(top = 16.dp).width(width).align(Alignment.CenterHorizontally)) {
                    CycleDrawing(width, height)
                    if (!roomy) {
                        Question(R.string.ask_went, R.string.ask_went_other, Modifier.align(Alignment.BottomStart).padding(start = 28.dp, bottom = 52.dp))
                        Question(R.string.ask_last, R.string.ask_last_other, Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 28.dp), TextAlign.End)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().background(colours.page).padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 4.dp), Arrangement.spacedBy(12.dp)) {
                listOf(R.drawable.ic_message to R.string.welcome_reads, R.drawable.ic_phone to R.string.welcome_stays).forEach { (icon, text) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Glyph(icon, null, Modifier.size(20.dp), colours.ink3)
                        Text(stringResource(text), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
    // The language in use comes first, filled
    val languages = listOf("en" to R.string.go_on_english, "bn" to R.string.go_on_bangla).let { if (lang == Lang.BN) it.reversed() else it }
    Column(Modifier.padding(12.dp).navigationBarsPadding(), Arrangement.spacedBy(8.dp)) {
        MainButton(stringResource(languages[0].second), Modifier.fillMaxWidth()) { onLanguage(languages[0].first) }
        SecondButton(stringResource(languages[1].second), Modifier.fillMaxWidth()) { onLanguage(languages[1].first) }
    }
}

@Composable
private fun Question(text: Int, other: Int, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) =
    Column(modifier, horizontalAlignment = if (align == TextAlign.End) Alignment.End else Alignment.Start) {
        Text(stringResource(text), color = Band.ink, textAlign = align, style = MaterialTheme.typography.labelLarge)
        Text(stringResource(other), color = Band.ink2, textAlign = align, style = MaterialTheme.typography.bodyMedium)
    }

/** The payday line without amounts, since they'd be made up. It draws once; Android's "remove animations" skips that. */
@Composable
private fun CycleDrawing(width: Dp, height: Dp) {
    val payday = stringResource(R.string.payday)
    val today = stringResource(R.string.today)
    val bangla = lang == Lang.BN
    val measure = rememberTextMeasurer()
    val label = MaterialTheme.typography.bodySmall
    var drawn by rememberSaveable { mutableStateOf(false) }
    val line = remember { Animatable(if (drawn) 1f else 0f) }
    val late = remember { Animatable(if (drawn) 1f else 0f) }
    LaunchedEffect(Unit) {
        line.animateTo(1f, tween(1000, 150, CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
        late.animateTo(1f, tween(350))
        drawn = true
    }
    Canvas(Modifier.size(width, height)) {
        // The mockup's own units: 360 wide, 10 a day, 30 days, today on day 22. Its heights are stretched to fit
        val k = size.width / 360
        fun x(day: Int) = 30.5f + day * 10
        val end = measure.measure(payday, label)
        val now = measure.measure(today, label)
        val base = size.height / k - maxOf(37.5f, 20 + end.size.height / k)
        fun y(at: Float) = at * base / 298.5f
        val past = listOf(0 to y(44f), 7 to y(84f), 7 to y(126f), 15 to y(162f), 15 to y(198f), 22 to y(222f))
        val path = Path().apply { past.forEachIndexed { i, (d, y) -> if (i == 0) moveTo(x(d), y) else lineTo(x(d), y) } }
        val dash = PathEffect.dashPathEffect(floatArrayOf(4f, 3f))
        scale(k, k, Offset.Zero) {
            val under = Path().apply { addPath(path); lineTo(x(22), base); lineTo(x(0), base); close() }
            drawPath(under, Band.ink, 0.045f * late.value)
            drawLine(Band.ink2, Offset(x(30), maxOf(y(60f), 56f)), Offset(x(30), base), 1f, alpha = 0.5f)
            drawLine(Band.ink2, Offset(x(0) - 1, base), Offset(x(30) + 1, base), 1f, alpha = 0.6f)
            for (d in 0..30) {
                val long = d == 0 || d == 22 || d == 30
                drawLine(
                    if (long && d > 0) Band.acc else Band.ink2, Offset(x(d), base), Offset(x(d), base + if (long) 14 else 7),
                    if (long) 2f else 1f, alpha = if (long || d < 22) 1f else 0.45f,
                )
            }
            val soFar = Path().also { part -> PathMeasure().apply { setPath(path, false) }.let { it.getSegment(0f, it.length * line.value, part) } }
            drawPath(soFar, Band.acc, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // A path, because Android 8 draws a dashed line solid
            val ahead = Path().apply { moveTo(x(22), y(222f)); lineTo(x(30), y(262f)) }
            drawPath(ahead, Band.acc, late.value, Stroke(2f, pathEffect = dash))
            fun ring(day: Int, y: Float, r: Float, alpha: Float) {
                drawCircle(Band.back, r, Offset(x(day), y), alpha)
                drawCircle(Band.acc, r, Offset(x(day), y), alpha, Stroke(2f))
            }
            ring(7, y(84f), 4f, late.value)
            ring(15, y(162f), 4f, late.value)
            drawCircle(Band.acc, 4f, Offset(x(0), y(44f)))
            drawCircle(Band.acc, 5f, Offset(x(22), y(222f)), late.value)
            ring(30, y(262f), 5f, late.value)
        }
        val row = (base + 18) * k
        drawText(end, Band.ink2, Offset((x(0) - 1.5f) * k, row))
        drawText(end, Band.ink, Offset((x(30) + 0.5f) * k - end.size.width, row))
        // In Bangla আজ next to বেতনের দিন reads "today is payday", so it sits above its dot. So does any font too wide for the row
        val above = bangla || x(22) * k + now.size.width / 2 > (x(30) * k - end.size.width - 4)
        drawText(now, Band.ink, Offset(x(22) * k - now.size.width / 2, if (above) (y(222f) - 8) * k - now.size.height else row))
    }
}

// ---------- 2 and 3 Your SMS ----------

/** Why SMS access is needed and that nothing leaves the phone (R1). [step] is empty when it's opened from Home's banner. */
@Composable
fun Ask(first: Boolean, onBack: () -> Unit, onAllow: () -> Unit) = SetupPage(
    if (first) 1 else null, stringResource(R.string.sms_title), stringResource(R.string.sms_intro), onBack,
    foot = { MainButton(stringResource(R.string.sms_allow), Modifier.fillMaxWidth(), onAllow) },
) {
    Panel(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        listOf(
            R.string.sms_reads to R.string.sms_reads_detail, R.string.sms_never_sends to R.string.sms_never_sends_detail, R.string.sms_online to R.string.sms_online_detail,
        ).forEachIndexed { i, (title, detail) ->
            if (i > 0) HorizontalDivider(color = colours.rule)
            Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 10.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.labelLarge)
                Text(stringResource(detail), color = colours.ink3, style = MaterialTheme.typography.labelMedium, lineHeight = 18.sp)
            }
        }
    }
    Text(
        stringResource(R.string.sms_popup_note), Modifier.fillMaxWidth().border(1.dp, colours.rule2, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        colours.ink2, style = MaterialTheme.typography.bodyMedium,
    )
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

// ---------- 4 Reading, then what it found ----------

@Composable
fun Reading(state: SmsSync.Import, onRetry: () -> Unit) {
    if (state.failed) {
        SetupPage(2, stringResource(R.string.failed_title), stringResource(R.string.failed_body), null, foot = { MainButton(stringResource(R.string.try_again), Modifier.fillMaxWidth(), onRetry) })
        return
    }
    SetupPage(2, stringResource(R.string.reading_title), stringResource(R.string.reading_body), null) {
        Panel {
            MonthBars(state.found?.byMonth ?: (6L downTo 0L).map { YearMonth.now(DHAKA).minusMonths(it) to 0 }, reading = true)
            LinearProgressIndicator(
                { if (state.total == 0) 0f else state.done.toFloat() / state.total }, Modifier.fillMaxWidth().padding(top = 20.dp), colours.accText, colours.raised,
            )
            Text(stringResource(R.string.reading_count, (state.found?.money ?: 0).toLong().lakh(lang)), Modifier.padding(top = 8.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun FoundSms(found: SmsSync.Found, onNext: () -> Unit) {
    val none = found.money == 0
    SetupPage(
        2,
        if (none) stringResource(R.string.none_title) else stringResource(R.string.found_title, found.money.toLong().lakh(lang)),
        if (none) stringResource(R.string.none_body) else stringResource(R.string.found_from, found.from.dayMonth(lang)),
        null, foot = { MainButton(stringResource(R.string.next), Modifier.fillMaxWidth(), onNext) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Panel { MonthBars(found.byMonth, reading = false) }
            if (!none) Panel {
                found.bySender.forEachIndexed { i, (sender, n) ->
                    Column(Modifier.padding(bottom = if (i == found.bySender.lastIndex) 0.dp else 16.dp).semantics(mergeDescendants = true) {}) {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                            Text(sender.name(lang), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = MaterialTheme.typography.labelLarge.fontWeight)
                            Text(n.toLong().lakh(lang), style = MaterialTheme.typography.bodyMedium)
                        }
                        val share = n.toFloat() / found.bySender.first().second
                        Box(
                            Modifier.padding(top = 6.dp).fillMaxWidth(share).height(6.dp)
                                .background(colours.accounts[i.coerceAtMost(colours.accounts.lastIndex)], RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)),
                        )
                    }
                }
            }
        }
        if (found.unread > 0) {
            Text(stringResource(R.string.found_unread, found.unread.toLong().lakh(lang)), Modifier.padding(horizontal = 16.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** One thin bar a month. While [reading], the months still to come are dashed; with nothing found, each shows its 0. */
@Composable
private fun MonthBars(months: List<Pair<YearMonth, Int>>, reading: Boolean) {
    val most = months.maxOf { it.second }
    val newest = if (reading) months.indexOfLast { it.second > 0 } else months.lastIndex
    val spoken = stringResource(R.string.month_bars, months.filterIndexed { i, _ -> i <= newest }.map { (m, n) -> m.month.text(lang, long = true) + " " + n.toLong().lakh(lang) }.joinToString(", "))
    val (bar, wait) = colours.barHi to colours.ink3
    Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            months.forEachIndexed { i, (_, n) ->
                Column(Modifier.weight(1f).heightIn(min = if (most == 0 && !reading) 0.dp else 148.dp), Arrangement.Bottom, Alignment.CenterHorizontally) {
                    if (most == 0 && !reading || reading && i == newest) {
                        Text(n.toLong().lakh(lang), Modifier.padding(bottom = 4.dp), colours.ink, style = MaterialTheme.typography.bodySmall)
                    }
                    val height = if (i > newest) 77.dp else if (most == 0) 0.dp else 128.dp * n / most
                    Box(Modifier.size(16.dp, height).drawBehind {
                        val r = CornerRadius(4.dp.toPx())
                        // Drawn a little past the axis and cut there, so only the top is round
                        val tall = Size(size.width, size.height + r.y)
                        drawContext.canvas.save()
                        drawContext.canvas.clipRect(-1f, -1f, size.width + 1, size.height)
                        if (i > newest) drawRoundRect(wait, size = tall, cornerRadius = r, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
                        else drawRoundRect(bar, size = tall, cornerRadius = r)
                        drawContext.canvas.restore()
                    })
                }
            }
        }
        HorizontalDivider(color = colours.axis)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            months.forEach { (m, _) -> Text(m.month.text(lang), Modifier.weight(1f), colours.ink3, textAlign = TextAlign.Center, maxLines = 1, style = MaterialTheme.typography.bodySmall, fontSize = 11.sp) }
        }
    }
}

// ---------- 5 Your accounts ----------

/** bKash, bKash (2) for a second SIM, or Dutch-Bangla Bank ••3752. */
@Composable
private fun AccountLine.title(all: List<AccountLine>, senders: Map<String, Sender>): String {
    val name = account.name.ifEmpty { senders[account.senderId]?.name(lang) ?: account.senderId }
    val sims = all.filter { it.account.senderId == account.senderId && it.account.subId.isNotEmpty() }.sortedBy { it.account.id }
    return when {
        account.numberTail.isNotEmpty() -> name + " ••" + account.numberTail.let { if (lang == Lang.BN) it.toBanglaDigits() else it }
        sims.size > 1 && this in sims -> stringResource(R.string.account_sim, name, (sims.indexOf(this) + 1L).lakh(lang))
        else -> name
    }
}

@Composable
fun Accounts(lines: List<AccountLine>, senders: Map<String, Sender>, onBack: () -> Unit, onNext: (Set<Long>) -> Unit) {
    var others by rememberSaveable { mutableStateOf(ArrayList(lines.filterNot { it.account.isOwn }.map { it.account.id })) }
    val own = lines.filter { it.account.id !in others }
    SetupPage(
        3, stringResource(R.string.accounts_title), stringResource(R.string.accounts_body), onBack,
        foot = { MainButton(stringResource(R.string.next), Modifier.fillMaxWidth()) { onNext(own.map { it.account.id }.toSet()) } },
    ) {
        Panel(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
            lines.forEachIndexed { i, line ->
                if (i > 0) HorizontalDivider(color = colours.rule)
                val on = line.account.id !in others
                Row(
                    Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { others = ArrayList(if (it) others - line.account.id else others + line.account.id) }
                        .heightIn(min = 56.dp).padding(vertical = 8.dp),
                    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                ) {
                    Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = colours.acc, uncheckedColor = colours.ink3, checkmarkColor = colours.onAcc))
                    Column(Modifier.weight(1f)) {
                        Text(line.title(lines, senders))
                        Text(stringResource(R.string.account_sms, line.sms.toLong().lakh(lang)), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                    }
                    if (line.balanceMinor != null && line.balanceAt != null) Column(horizontalAlignment = Alignment.End) {
                        MoneyText(Money(line.balanceMinor, line.account.currency), style = MaterialTheme.typography.labelLarge)
                        val day = Instant.ofEpochMilli(line.balanceAt).dhakaDate()
                        val shown = if (day == Instant.now().dhakaDate()) stringResource(R.string.today_small) else day.dayMonth(lang)
                        Text(shown, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            // `.sum`, closed with a rule the khata way
            if (own.any { it.balanceMinor != null }) {
                val rule = colours.ink3
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(stringResource(R.string.accounts_sum), Modifier.weight(1f).padding(start = 40.dp), style = MaterialTheme.typography.labelLarge)
                    MoneyText(
                        Money(own.sumOf { it.balanceMinor ?: 0 }),
                        Modifier.drawBehind {
                            val px = 1.dp.toPx()
                            listOf(0f, size.height - 3 * px, size.height - px).forEach { y -> drawLine(rule, Offset(0f, y), Offset(size.width, y), px) }
                        }.padding(top = 7.dp, bottom = 7.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

// ---------- 6 Cash on you ----------

/** The Cash wallet's starting amount in whole taka (R22), typed on the app's own pad. Empty is the same as Skip. */
@Composable
fun CashNow(onBack: () -> Unit, onDone: (Long?) -> Unit) {
    var taka by rememberSaveable { mutableStateOf("") }
    SetupPage(
        4, stringResource(R.string.cash_title), stringResource(R.string.cash_body), onBack,
        foot = { MainButton(stringResource(R.string.next), Modifier.fillMaxWidth()) { onDone(taka.toLongOrNull()) } },
        onSkip = { onDone(null) },
        pad = { NumberPad({ if (taka.length + it.length <= 8) taka = (taka + it).trimStart('0').ifEmpty { "0" } }, { taka = taka.dropLast(1) }) },
    ) {
        val tight = tightForPad()
        val help = @Composable { Text(stringResource(R.string.cash_help), if (tight) Modifier.padding(bottom = 8.dp) else Modifier.padding(top = 8.dp), colours.ink3, style = MaterialTheme.typography.labelMedium, lineHeight = 18.sp) }
        Panel {
            if (tight) help() // the amount stays next to the pad
            Row(
                Modifier.fillMaxWidth().heightIn(min = 72.dp).background(colours.raised, RoundedCornerShape(12.dp)).border(2.dp, colours.accText, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp)
                    .semantics(mergeDescendants = true) {},
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.cash_unit), color = colours.ink3, fontSize = 20.sp, lineHeight = 24.sp)
                Text((taka.toLongOrNull() ?: 0).lakh(lang), color = if (taka.isEmpty()) colours.ink3 else colours.ink, style = Reading, maxLines = 1)
            }
            if (!tight) help()
        }
    }
}
