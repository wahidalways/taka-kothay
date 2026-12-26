package io.github.wahidalways.takakothay.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.lakh
import kotlinx.coroutines.delay

// The first Home shows what's what (design/mockups/tutorial-home-note, owner 26 Dec): light falls on the real thing, one after
// the other, and a few words beside it.

/** What the light falls on, in this order. One that isn't on the page, or is below its edge with big letters, is left out. */
enum class Spot { LEFT, SPENT, AFFORD, ADD, DOT }

/** The app keeps it, so it goes on when you turn the phone or come back past the lock. */
class Tour {
    var on by mutableStateOf(false)
        private set
    var step by mutableIntStateOf(0)

    /** Where each is, in the window. */
    val at = mutableStateMapOf<Spot, Rect>()

    fun start() { at.clear(); step = 0; on = true }
    fun end() { on = false }
}

/** This is [spot]. It says where it is only while the tour is on. */
internal fun Modifier.spot(tour: Tour, spot: Spot): Modifier = if (!tour.on) this else onGloballyPositioned { tour.at[spot] = it.boundsInWindow() }

/** Over the whole app, but not a window of its own: the PIN has to stand over it. [reads] is whether SMS are read, as then only cash is yours to write. */
@Composable
internal fun TourOver(tour: Tour, reads: Boolean, onEnd: () -> Unit) {
    // Home has to be there first, and still
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(400); ready = true }
    var corner by remember { mutableStateOf(Offset.Zero) }
    val end by rememberUpdatedState(onEnd)
    BackHandler { end() }
    val spots = if (ready) Spot.entries.filter { tour.at[it]?.isEmpty == false } else emptyList()
    LaunchedEffect(ready) { if (ready && spots.isEmpty()) end() }
    val step = tour.step.coerceIn(0, spots.lastIndex.coerceAtLeast(0))
    val next by rememberUpdatedState { if (step >= spots.lastIndex) end() else tour.step = step + 1 }
    val spot = spots.getOrNull(step)
    val target = spot?.let { with(LocalDensity.current) { tour.at.getValue(it).translate(-corner).let { r -> if (it == Spot.LEFT || it == Spot.SPENT) r.copy(left = r.left + 4.dp.toPx(), right = r.right - 4.dp.toPx()) else r.inflate(4.dp.toPx()) } } }
    // Nothing under it can be tapped, not even before the light is on
    Box(Modifier.fillMaxSize().onGloballyPositioned { corner = it.positionInWindow() }.pointerInput(Unit) { detectTapGestures { at -> if (target?.contains(at) == true) next() } }) {
        if (spot == null || target == null) return@Box
        val lit by animateRectAsState(target, tween(260))
        val dark = Color.Black.copy(alpha = 0.66f)
        Spacer(Modifier.matchParentSize().drawBehind {
            val hole = RoundRect(lit, CornerRadius(14.dp.toPx()))
            drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addRoundRect(hole) }, dark)
            drawPath(Path().apply { addRoundRect(hole) }, Band.coin, style = Stroke(2.dp.toPx()))
        })
        Bubble(target) {
            val (title, small) = when (spot) {
                Spot.LEFT -> R.string.tour_left to R.string.tour_left_small
                Spot.SPENT -> R.string.tour_spent to R.string.tour_spent_small
                Spot.AFFORD -> R.string.tour_afford to R.string.tour_afford_small
                Spot.ADD -> if (reads) R.string.tour_cash to R.string.tour_cash_small else R.string.tour_add to R.string.tour_add_small
                Spot.DOT -> R.string.tour_dot to if (reads) R.string.tour_dot_small else R.string.tour_dot_plain
            }
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(stringResource(title), fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium)
                Text(stringResource(small), Modifier.padding(top = 2.dp), colours.ink2)
            }
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                val where = stringResource(R.string.look_count, (step + 1L).lakh(lang), spots.size.toLong().lakh(lang))
                Row(Modifier.weight(1f).semantics { contentDescription = where }, Arrangement.spacedBy(6.dp)) {
                    spots.indices.forEach { Spacer(Modifier.size(if (it == step) 20.dp else 7.dp, 7.dp).background(if (it == step) Band.coin else colours.rule2, CircleShape)) }
                }
                if (step < spots.lastIndex) QuietButton(stringResource(R.string.skip)) { end() }
                MainButton(stringResource(if (step < spots.lastIndex) R.string.next else R.string.tour_end)) { next() }
            }
        }
    }
}

/** The words beside what's lit at [by], under it or over it, wherever there's more room, and pointing at its middle. */
@Composable
private fun Bubble(by: Rect, content: @Composable () -> Unit) {
    var room by remember { mutableStateOf(0 to 0) }
    Box(Modifier.fillMaxSize().layout { m, c ->
        room = c.maxWidth to c.maxHeight
        m.measure(c).let { p -> layout(p.width, p.height) { p.place(0, 0) } }
    }) {
        val (wide, high) = room
        if (wide == 0) return@Box
        val density = LocalDensity.current
        val edge = with(density) { 20.dp.roundToPx() }
        val width = minOf(wide - 2 * edge, with(density) { 420.dp.roundToPx() })
        val x = (by.center.x.toInt() - width / 2).coerceIn(edge, maxOf(edge, wide - edge - width))
        val over = by.center.y > high / 2
        val end = with(density) { (x + width - by.center.x).coerceIn(28.dp.toPx(), width - 28.dp.toPx()).toDp() }
        val shape = remember(end, over) { Pointed(end, over) }
        Column(
            Modifier.layout { m, _ ->
                val p = m.measure(Constraints(minWidth = width, maxWidth = width, maxHeight = high))
                val gap = 8.dp.roundToPx()
                val y = if (over) by.top.toInt() - gap - p.height else by.bottom.toInt() + gap
                layout(wide, high) { p.place(x, y.coerceIn(0, maxOf(0, high - p.height))) }
            }.shadow(12.dp, shape).background(colours.top, shape).padding(start = 18.dp, end = 14.dp, top = if (over) 14.dp else 24.dp, bottom = if (over) 20.dp else 10.dp),
        ) { content() }
    }
}
