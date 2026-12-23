package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.data.Secret
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.core.Money

/** What an entry's slip says. [dot] is its category's colour, [note] the one line some kinds add under the figure, and [rows] its label and value pairs. [salary] and the rows named in [balances] can be hidden. */
data class SlipText(val title: String, val under: String, val dot: String?, val money: Money, val plus: Boolean, val note: String?, val at: String, val rows: List<Pair<String, String>>, val salary: Boolean = false, val balances: Set<String> = emptySet())

/** `.slip`: the receipt, the one real object on an entry's page. Hidden entries show it faded. */
@Composable
fun Slip(s: SlipText, faded: Boolean) = Column(
    Modifier.padding(horizontal = 8.dp).fillMaxWidth().alpha(if (faded) .55f else 1f).background(colours.paper, Torn).padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 29.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Text(s.title, Modifier.semantics { heading() }, textAlign = TextAlign.Center, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        if (s.dot != null) Dot(colours.category(s.dot))
        // After a sheet closes this line is what changed, so TalkBack says it
        Text(s.under, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, colours.ink3, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
    }
    MoneyFigure(s.money, Modifier.padding(top = 16.dp), s.plus, secret = Secret.SALARY.takeIf { s.salary })
    if (s.note != null) Text(s.note, Modifier.padding(top = 8.dp), colours.ink2, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    Text(s.at, Modifier.padding(top = if (s.note == null) 8.dp else 2.dp), if (s.note == null) colours.ink2 else colours.ink3, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
    if (s.rows.isNotEmpty()) {
        Dots(colours.rule2, 4.dp, 3.dp, Modifier.padding(top = 20.dp, bottom = 16.dp).fillMaxWidth())
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { s.rows.forEach { (label, value) -> SlipRow(label, value, Secret.BALANCE.takeIf { label in s.balances }) } }
    }
}

/** A label and its value with dots between them. A value too long for the line, as in large text, goes under its label. */
@Composable
private fun SlipRow(label: String, value: String, secret: Secret?) = Layout(
    {
        Text(label, color = colours.ink3, style = MaterialTheme.typography.labelMedium)
        VeilText(secret, style = MaterialTheme.typography.labelMedium.copy(textAlign = TextAlign.End)) { it.of(value) }
        Dots(colours.ink3.copy(alpha = .6f), 1.dp, 2.dp)
    },
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
) { (labelPart, valuePart, dotsPart), box ->
    val (l, v) = box.copy(minWidth = 0, minHeight = 0).let { labelPart.measure(it) to valuePart.measure(it) }
    val between = box.maxWidth - l.width - v.width - 16.dp.roundToPx()
    val oneLine = between >= 16.dp.roundToPx()
    val dots = dotsPart.measure(Constraints.fixedWidth(maxOf(between, 0)))
    layout(box.maxWidth, if (oneLine) maxOf(l.height, v.height) else l.height + v.height) {
        l.placeRelative(0, 0)
        v.placeRelative(box.maxWidth - v.width, if (oneLine) 0 else l.height)
        if (oneLine) dots.placeRelative(l.width + 8.dp.roundToPx(), l[FirstBaseline])
    }
}

/** A dashed or dotted line. Points, because Android 8 draws a dashed line as a solid one. */
@Composable
private fun Dots(colour: Color, dash: Dp, gap: Dp, modifier: Modifier = Modifier) = Spacer(
    modifier.height(1.dp).drawBehind {
        val (d, step, y) = Triple(dash.toPx(), (dash + gap).toPx(), size.height / 2)
        val ends = (0 until (size.width / step).toInt()).flatMap { listOf(Offset(it * step, y), Offset(it * step + d, y)) }
        drawPoints(ends, PointMode.Lines, colour, size.height)
    },
)

/** Round corners above and a torn foot below: teeth 10 wide and 5 high. */
private object Torn : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val (tooth, foot, round) = Triple(10.dp.toPx(), size.height - 5.dp.toPx(), CornerRadius(16.dp.toPx()))
        Outline.Generic(Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, foot, topLeftCornerRadius = round, topRightCornerRadius = round))
            var x = (size.width / 2 - tooth / 2) % tooth - tooth
            while (x < size.width) {
                moveTo(maxOf(x, 0f), foot)
                lineTo((x + tooth / 2).coerceIn(0f, size.width), size.height)
                lineTo(minOf(x + tooth, size.width), foot)
                close()
                x += tooth
            }
        })
    }
}
