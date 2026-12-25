package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.data.Secret
import kotlin.random.Random

/** What an entry's slip says. [what] happened stands small over [title], who it was with. [note] is the one line some kinds add under the figure, and [rows] its label and value pairs. A [salary] can be hidden. */
data class SlipText(val what: String?, val title: String, val money: Money, val plus: Boolean, val note: String?, val at: String, val rows: List<Pair<String, String>>, val salary: Boolean = false)

/** `.slip` (design/mockups/receipt-note-6, owner 25 Dec): the receipt, the one real object on an entry's page, and the same one you send. Hidden entries show it faded. [thread] is on what you send: a note's security thread, with the app's name on it. */
@Composable
fun Slip(s: SlipText, faded: Boolean = false, thread: Boolean = false) = Column(
    Modifier.padding(horizontal = 8.dp).fillMaxWidth().shadow(4.dp, Torn).clip(Torn).then(paper()).border(1.dp, colours.rule, Torn).then(if (thread) thread() else Modifier).alpha(if (faded) .55f else 1f).padding(start = if (thread) 38.dp else 20.dp, end = 20.dp, top = 20.dp, bottom = 29.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    if (s.what != null) Text(s.what, Modifier.padding(bottom = 2.dp), colours.accText, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    Text(s.title, Modifier.semantics { heading() }, textAlign = TextAlign.Center, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    MoneyFigure(s.money, Modifier.padding(top = 8.dp), s.plus, size = 60.sp, secret = Secret.SALARY.takeIf { s.salary })
    if (s.note != null) Text(s.note, Modifier.padding(top = 8.dp), colours.ink2, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    Text(s.at, Modifier.padding(top = if (s.note == null) 8.dp else 2.dp), if (s.note == null) colours.ink2 else colours.ink3, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
    if (s.rows.isNotEmpty()) {
        Dots(colours.rule2, 4.dp, 3.dp, Modifier.padding(top = 16.dp, bottom = 14.dp).fillMaxWidth())
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { s.rows.forEach { (label, value) -> SlipRow(label, value) } }
    }
}

/** A label and its value with dots between them. A value too long for the line, as in large text, goes under its label. */
@Composable
private fun SlipRow(label: String, value: String) = Layout(
    {
        Text(label, color = colours.ink3, style = MaterialTheme.typography.labelMedium)
        Text(value, textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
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

/** Paper: hardly any grain, and a little shade where it's torn. */
@Composable
private fun paper(): Modifier {
    val (paper, foot) = colours.paper to colours.paperFoot
    val grain = colours.ink.copy(alpha = .03f)
    return Modifier.drawWithCache {
        val shade = Brush.verticalGradient(0f to paper, .65f to paper, 1f to foot)
        val some = Random(7)
        val dots = List((size.width * size.height / (6.dp.toPx() * 6.dp.toPx())).toInt()) { Offset(some.nextFloat() * size.width, some.nextFloat() * size.height) }
        onDrawBehind {
            drawRect(shade)
            drawPoints(dots, PointMode.Points, grain, .8.dp.toPx(), StrokeCap.Round)
        }
    }
}

/** The app's name and its round mark down the side, over and over, whole ones only. In dp, so large text leaves it as thin. */
@Composable
private fun thread(): Modifier {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = with(LocalDensity.current) { 7.5.dp.toSp() }, lineHeight = TextUnit.Unspecified, fontWeight = FontWeight.Medium, color = Band.ink)
    val name = stringResource(R.string.name_bangla)
    val back = Band.back
    return Modifier.drawWithCache {
        val text = measurer.measure(name, style, softWrap = false)
        val (left, wide) = 12.dp.toPx() to 12.dp.toPx()
        val mark = 2.8.dp.toPx()
        val many = (size.height / (text.size.width + 16.dp.toPx())).toInt().coerceAtLeast(1)
        val each = size.height / many
        onDrawBehind {
            drawRect(back, Offset(left, 0f), Size(wide, size.height))
            val x = left + wide / 2
            repeat(many) {
                val middle = Offset(x, each * (it + .5f))
                rotate(90f, middle) { drawText(text, topLeft = middle - Offset(text.size.width / 2f, text.size.height / 2f)) }
                if (it > 0) {
                    drawCircle(style.color, mark, Offset(x, each * it), style = Stroke(.7.dp.toPx()))
                    drawCircle(style.color, mark * .36f, Offset(x, each * it))
                }
            }
        }
    }
}

/** A dashed or dotted line. Points, because Android 8 draws a dashed line as a solid one. */
@Composable
private fun Dots(colour: Color, dash: Dp, gap: Dp, modifier: Modifier = Modifier) = Spacer(
    modifier.height(1.dp).drawBehind {
        val (d, y) = dash.toPx() to size.height / 2
        // Spaced to end at both edges
        val many = ((size.width + gap.toPx()) / (dash + gap).toPx()).toInt()
        val step = (size.width - d) / (many - 1).coerceAtLeast(1)
        val ends = (0 until many).flatMap { listOf(Offset(it * step, y), Offset(it * step + d, y)) }
        drawPoints(ends, PointMode.Lines, colour, size.height)
    },
)

/** Round corners above and a torn foot below: teeth about 10 wide and 5 high. */
private object Torn : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val (tooth, foot, round) = Triple(10.dp.toPx(), size.height - 5.dp.toPx(), 12.dp.toPx())
        Outline.Generic(Path().apply {
            // All one line, so a border round it doesn't cross the foot
            moveTo(0f, foot)
            lineTo(0f, round)
            arcTo(Rect(0f, 0f, round * 2, round * 2), 180f, 90f, false)
            lineTo(size.width - round, 0f)
            arcTo(Rect(size.width - round * 2, 0f, size.width, round * 2), 270f, 90f, false)
            lineTo(size.width, foot)
            val teeth = (size.width / tooth).toInt().coerceAtLeast(1)
            val each = size.width / teeth
            for (i in teeth - 1 downTo 0) {
                lineTo((i + .5f) * each, size.height)
                lineTo(i * each, foot)
            }
            close()
        })
    }
}
