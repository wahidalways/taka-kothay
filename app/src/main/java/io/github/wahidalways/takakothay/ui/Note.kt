package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.lakh
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.sin

// The fine lines of a banknote, drawn by the app (design/mockups/home-note-colours, owner 25 Dec). Our own
// pattern: a real note is never copied. All of it is only drawn, so TalkBack skips it.

/** Home's green top, with waves behind it and the small print under it. [above] is how much of the same waves the bar over it shows, in pixels. */
@Composable
internal fun NoteTop(above: Int, onHold: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val hold by rememberUpdatedState(onHold)
    val buzz = LocalHapticFeedback.current
    // The strip is thin, so the empty green just over it counts too. What's tapped there keeps its own taps
    val held = if (onHold == null) Modifier else Modifier.pointerInput(Unit) {
        detectTapGestures(onLongPress = { at -> if (at.y > size.height - 48.dp.toPx()) { buzz.performHapticFeedback(HapticFeedbackType.LongPress); hold?.invoke() } })
    }
    Column(Modifier.fillMaxWidth().background(Band.back).waves(above).then(held)) {
        content()
        SmallPrint()
    }
}

/** A page under Home with a note's top: its bar stays, and [top] and [content] scroll. [after] ends the bar. */
@Composable
internal fun NotePage(title: String, @DrawableRes icon: Int?, nav: Nav, after: @Composable () -> Unit, top: @Composable ColumnScope.() -> Unit, tab: Boolean = false, list: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) = Column(Modifier.fillMaxSize().background(colours.nav)) {
    var bar by remember { mutableIntStateOf(0) }
    NoteBar(title, icon, nav, tab, { bar = it }, after)
    val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(Modifier.weight(1f), list, PaddingValues(bottom = foot + 24.dp)) {
        item("top") { NoteTop(bar) { top() } }
        content()
    }
}

/** The bar of a page with a note's top, which stays while the page scrolls. [onHigh] says how high it is, for the waves under it. */
@Composable
internal fun NoteBar(title: String, @DrawableRes icon: Int?, nav: Nav, tab: Boolean, onHigh: (Int) -> Unit, after: @Composable () -> Unit) =
    // A tab's first page has nowhere to go back to
    NoteBar(title, icon, nav.back.takeIf { !tab }, onHigh, after)

/** [NoteBar] for a page that isn't in the frame, or can't be left. */
@Composable
internal fun NoteBar(title: String, @DrawableRes icon: Int?, onBack: (() -> Unit)?, onHigh: (Int) -> Unit = {}, after: @Composable () -> Unit = {}) =
    NoteRow(onHigh) {
        if (onBack == null) Spacer(Modifier.size(12.dp)) else IconButton(onBack) { Glyph(R.drawable.ic_back, stringResource(R.string.back), Modifier.size(24.dp), Band.ink) }
        if (icon != null) Glyph(icon, null, Modifier.padding(end = 8.dp).size(22.dp), Band.ink)
        Text(title, Modifier.weight(1f).semantics { heading() }, Band.ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
        after()
    }

/** That bar's own green, for one with something else in it. */
@Composable
internal fun NoteRow(onHigh: (Int) -> Unit, start: Dp = 12.dp, content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().onSizeChanged { onHigh(it.height) }.background(Band.back).waves().belowCamera().heightIn(min = 56.dp).padding(start = start, end = 12.dp), verticalAlignment = Alignment.CenterVertically, content = content)

/** The month a tab's first page shows, as its title, and the way to another. [under] stands below it. */
@Composable
internal fun MonthTitle(text: String, under: (@Composable () -> Unit)? = null, onTap: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = stringResource(R.string.cycles), role = Role.Button, onClick = onTap).heightIn(min = 48.dp).padding(horizontal = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            // Tight, so with two lines the bar stays as high as with one
            Text(text, color = Band.ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, style = if (under == null) LocalTextStyle.current else LocalTextStyle.current.copy(lineHeightStyle = Tight))
            Glyph(R.drawable.ic_down, null, Modifier.size(16.dp), Band.ink2)
        }
        under?.invoke()
    }
}

/** A word to tap on the green. */
@Composable
internal fun NoteLink(text: String, @DrawableRes after: Int? = null, under: Boolean = false, onClick: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    Text(text, color = Band.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, style = LocalTextStyle.current.copy(textDecoration = if (under) TextDecoration.Underline else null))
    if (after != null) Glyph(after, null, Modifier.size(16.dp), Band.ink)
}

/** The figure on every tab but Home, whose own is the big one: here the list under it matters more (owner, 25 Dec). */
internal val SmallFigure = 36.sp

/** What each day of a month took, [minor] a day from the [start]: a bar a day, and [today] by name. The entries under it say the same, so TalkBack skips it. With [quiet] only today is bright, and [high] is how high the biggest is. With [name] every day has its own under it. On a page's own colour [ink] draws it, and the [marked] days are in [mark]. */
@Composable
internal fun DayBars(minor: List<Long>, start: LocalDate, today: LocalDate?, quiet: Boolean = false, high: Dp = 52.dp, ink: Color = Band.ink, dim: Color = Band.ink2, marked: Set<Int> = emptySet(), mark: Color = ink, name: ((LocalDate) -> String)? = null) {
    val measure = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium
    val now = stringResource(R.string.today)
    val lang = lang
    val at = today?.let { ChronoUnit.DAYS.between(start, it).toInt() }
    val tall = with(LocalDensity.current) { style.lineHeight.toDp() }
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).height(high + 6.dp + tall).clearAndSetSemantics {}) {
        val step = size.width / minor.size
        val foot = high.toPx()
        val most = minor.max().coerceAtLeast(1)
        minor.forEachIndexed { i, m ->
            val up = if (m > 0) (foot * m / most).coerceAtLeast(3.dp.toPx()) else 2.dp.toPx()
            drawRect((if (i in marked) mark else ink).copy(alpha = if (m > 0) (if (quiet && i != at) 0.6f else 1f) else if (at == null || i <= at) 0.45f else 0.2f), Offset(i * step + step * 0.12f, foot - up), Size(step * 0.76f, up))
        }
        // Today first, and then each day that still has room for its name
        val taken = mutableListOf<ClosedFloatingPointRange<Float>>()
        val tens = minor.indices.filter { start.plusDays(it.toLong()).dayOfMonth in listOf(10, 20) }
        (listOfNotNull(at) + 0 + minor.lastIndex + if (name == null) tens else minor.indices.toList()).filter { it in minor.indices }.distinct().forEach { i ->
            val text = measure.measure(if (i == at) now else if (name != null) name(start.plusDays(i.toLong())) else start.plusDays(i.toLong()).dayOfMonth.toLong().lakh(lang), style.copy(fontWeight = if (i == at) FontWeight.Medium else null))
            val x = ((i + 0.5f) * step - text.size.width / 2).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
            val apart = if (name == null) 8.dp.toPx() else 1.dp.toPx()
            val room = x - apart..x + text.size.width + apart
            if (taken.any { it.start < room.endInclusive && room.start < it.endInclusive }) return@forEach
            taken += room
            drawText(text, if (i == at) ink else dim, Offset(x, foot + 6.dp.toPx()))
        }
    }
}

/** Quiet waves over all of a surface. [above] continues them from the one over it. */
internal fun Modifier.waves(above: Int = 0): Modifier = clipToBounds().drawWithCache {
    val path = wavePath(size, above)
    onDrawBehind { drawWaves(path) }
}

internal fun DrawScope.drawWaves(path: Path) = drawPath(path, Band.ink.copy(alpha = 0.07f), style = Stroke(0.7.dp.toPx()))

internal fun Density.wavePath(size: Size, above: Int = 0): Path {
    val dp = 1.dp.toPx()
    val path = Path()
    val step = 11 * dp
    for (i in (above / step).toInt() - 2..((above + size.height) / step).toInt() + 2) {
        var x = 0f
        while (x <= size.width + 4 * dp) {
            val y = i * step - above + dp * (9 * sin(x / dp / 38 + i * 0.42f) + 5 * sin(x / dp / 17 - i * 0.3f))
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += 4 * dp
        }
    }
    return path
}

/** The woven band: the bright part is the [used] share, [more] in amber what something would add, and [today] marks how much of the month is gone, or what else the [name] says. The words around it say it too. */
@Composable
internal fun WovenBand(used: Float, today: Float?, colour: Color, modifier: Modifier = Modifier, more: Float = 0f, name: String = stringResource(R.string.today)) = Column(modifier.fillMaxWidth().clearAndSetSemantics {}) {
    if (today != null) {
        val label = @Composable { m: Modifier -> Text(name, m, Band.ink, maxLines = 1, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium) }
        // Late in the month there's no room after the mark
        if (today > 0.8f) Box(Modifier.fillMaxWidth(today), Alignment.CenterEnd) { label(Modifier.padding(end = 8.dp)) }
        else Row { Spacer(Modifier.fillMaxWidth(today)); label(Modifier.padding(start = 8.dp)) }
    }
    Spacer(Modifier.padding(top = if (today == null) 0.dp else 4.dp).fillMaxWidth().height(16.dp).drawWithCache {
        val weave = weavePath(size)
        onDrawBehind { drawWeave(weave, used, colour, more, today) }
    })
}

internal fun Density.weavePath(size: Size): Path {
    val dp = 1.dp.toPx()
    val weave = Path()
    for (k in 0 until 6) {
        var x = 0f
        while (x <= size.width) {
            val y = size.height / 2 + 6 * dp * sin(x / dp / 8 + k * PI.toFloat() / 3)
            if (x == 0f) weave.moveTo(x, y) else weave.lineTo(x, y)
            x += 2 * dp
        }
    }
    return weave
}

/** [WovenBand]'s threads. The [mark] for [today] goes [up] over them. */
internal fun DrawScope.drawWeave(weave: Path, used: Float, colour: Color, more: Float, today: Float?, mark: Color = Band.ink, up: Dp = 20.dp) {
    val dp = 1.dp.toPx()
    val end = size.width * used.coerceIn(0f, 1f)
    val then = size.width * (used + more).coerceIn(0f, 1f)
    drawPath(weave, Band.ink.copy(alpha = 0.34f), style = Stroke(0.7f * dp))
    clipRect(right = end) { drawPath(weave, colour, style = Stroke(1.5f * dp)) }
    if (then > end) {
        clipRect(left = end, right = then) { drawPath(weave, Band.short, style = Stroke(1.7f * dp)) }
        (then - dp).let { drawLine(Band.short, Offset(it, 0f), Offset(it, size.height), 2 * dp) }
    }
    if (end > 0) drawLine(colour, Offset(end.coerceAtLeast(dp), 0f), Offset(end.coerceAtLeast(dp), size.height), 2 * dp)
    if (today != null) (size.width * today).coerceIn(dp, size.width - dp).let { drawLine(mark, Offset(it, -up.toPx()), Offset(it, size.height + 3 * dp), 2 * dp) }
}

/** Fine slanted lines, as on an engraved plate. */
internal fun Modifier.engraved(line: Color = Color.White.copy(alpha = 0.27f)): Modifier = clipToBounds().drawBehind {
    val step = 5.dp.toPx()
    val lean = size.height * 0.47f
    var x = -lean
    while (x < size.width) {
        drawLine(line, Offset(x, size.height), Offset(x + lean, 0f), 1.dp.toPx())
        x += step
    }
}

/**
 * A note's microprint: the app's own name over and over in one tiny line, as a real note has its bank's (owner, 25 Dec:
 * sharp, but never big). Whole names only, spaced to end at both edges, and the waves stop short of it. In dp, so large
 * text leaves it tiny.
 */
@Composable
internal fun SmallPrint() {
    val measurer = rememberTextMeasurer()
    val style = with(LocalDensity.current) { smallPrint() }
    val name = stringResource(R.string.name_bangla)
    val back = Band.back
    Spacer(Modifier.fillMaxWidth().height(10.dp).drawWithCache {
        val text = measurer.measure(name, style, softWrap = false)
        onDrawBehind { drawPrint(text, back) }
    }.clearAndSetSemantics {})
}

internal fun Density.smallPrint(): TextStyle = Type.bodySmall.copy(fontSize = 5.dp.toSp(), lineHeight = TextUnit.Unspecified, fontWeight = FontWeight.Medium, color = Band.ink.copy(alpha = 0.85f))

/** The strip of [SmallPrint], over [back]. */
internal fun DrawScope.drawPrint(text: TextLayoutResult, back: Color) {
    drawRect(back)
    val across = (size.width / (text.size.width + 3.dp.toPx())).toInt().coerceAtLeast(1)
    val each = size.width / across
    repeat(across) {
        drawText(text, topLeft = Offset(each * it + (each - text.size.width) / 2, (size.height - text.size.height) / 2))
        if (it > 0) drawCircle(Band.ink.copy(alpha = 0.85f), 0.5.dp.toPx(), Offset(each * it, size.height / 2))
    }
}
