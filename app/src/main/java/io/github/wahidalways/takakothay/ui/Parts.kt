package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.toBanglaDigits

// The parts of design/mockups/kit.html that screens share. A part joins when a screen first needs it.

/** Every amount in the app is drawn here, so hiding them (R42, R65) happens in one place. */
@Composable
fun MoneyText(money: Money, modifier: Modifier = Modifier, exact: Boolean = false, plus: Boolean = false, color: Color = Color.Unspecified, style: TextStyle = LocalTextStyle.current) =
    Text((if (plus) "+" else "") + money.text(lang, exact), modifier, color = color, style = style, maxLines = 1)

/** `.fig`: one amount as the page's big reading, to the poisha when it has any. A long one shrinks to stay on its line. */
@Composable
fun MoneyFigure(money: Money, modifier: Modifier = Modifier, plus: Boolean = false) {
    val text = (if (plus) "+" else "") + money.exact(lang)
    val at = text.indexOfFirst(Char::isDigit)
    // As high as digits need: the font keeps twice that free for Bangla's vowel signs
    val tight = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both, LineHeightStyle.Mode.Tight)
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        Text(
            text.take(at).trim(), Modifier.alignByBaseline().padding(end = 6.dp), colours.ink2,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Normal, lineHeightStyle = tight),
        )
        Text(
            text.drop(at), Modifier.alignByBaseline(), if (plus) colours.accText else colours.ink, autoSize = TextAutoSize.StepBased(22.sp, 52.sp),
            style = Reading.copy(lineHeight = 52.sp, lineHeightStyle = tight), maxLines = 1,
        )
    }
}

/** Whole taka, or every poisha when there are any, as the SMS said it. */
fun Money.exact(lang: Lang): String = text(lang, exact = minor % 100 != 0L)

@Composable
fun Glyph(@DrawableRes icon: Int, label: String?, modifier: Modifier = Modifier, tint: Color = colours.ink2) =
    Icon(painterResource(icon), label, modifier, tint)

/** `.tb`: a screen's title with Back before it, or its actions after it. A page that shows its own heading leaves [title] empty. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, @DrawableRes backIcon: Int = R.drawable.ic_back, backLabel: String = stringResource(R.string.back), actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 64.dp).padding(start = if (onBack == null) 20.dp else 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconButton(onBack) { Glyph(backIcon, backLabel, Modifier.size(20.dp)) }
        if (title.isEmpty()) Spacer(Modifier.weight(1f)) else Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        actions()
    }
}

/** `.card`: depth is a step in tone, never a shadow. */
@Composable
fun Panel(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(16.dp), content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colours.card).padding(padding), content = content)

/** Stands in for a page whose step hasn't come yet. */
@Composable
fun Later() = Text(stringResource(R.string.page_later), Modifier.padding(horizontal = 20.dp), colours.ink2)

/** `.btn.fill` */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp)) { Text(text) }

/** `.btn.tonal`: an answer that weighs as much as the one on the next card. */
@Composable
fun TonalButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(colours.accCtr, colours.onAccCtr)) { Text(text) }

/** `.btn.text` */
@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    TextButton(onClick, modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp)) { Text(text, color = colours.accText) }

/** `.seg`: a few choices on one line, or with [full] across the width. The drawn switch is 32 high, the part you can tap 48 (Q8). */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, chosen: T, full: Boolean = false, well: Color = colours.raised, count: (T) -> Int = { 0 }, onChoose: (T) -> Unit) {
    Row(
        Modifier.then(if (full) Modifier.fillMaxWidth() else Modifier).selectableGroup().drawBehind {
            val gap = (if (full) 4 else 8).dp.toPx()
            drawRoundRect(well, Offset(0f, gap), Size(size.width, size.height - 2 * gap), CornerRadius(10.dp.toPx()))
        }.padding(horizontal = 2.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == chosen
            Box(
                Modifier.then(if (full) Modifier.weight(1f) else Modifier).selectable(on, role = Role.RadioButton) { onChoose(value) }
                    .heightIn(min = 48.dp).padding(vertical = if (full) 6.dp else 10.dp),
                Alignment.Center,
            ) {
                Row(
                    Modifier.then(if (full) Modifier.fillMaxWidth() else Modifier).clip(RoundedCornerShape(8.dp)).background(if (on) colours.accCtr else Color.Transparent).heightIn(min = if (full) 36.dp else 28.dp).padding(horizontal = 12.dp),
                    Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
                ) {
                    Text(
                        label, style = MaterialTheme.typography.labelMedium,
                        color = if (on) colours.onAccCtr else colours.ink2, fontWeight = if (on) FontWeight.Medium else null,
                    )
                    count(value).takeIf { it > 0 }?.let {
                        Text(
                            it.toLong().lakh(lang), Modifier.background(colours.ink, RoundedCornerShape(5.dp)).widthIn(min = 18.dp).padding(horizontal = 5.dp, vertical = 1.dp),
                            colours.card, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

/** `.btn`: the outlined second choice. */
@Composable
fun SecondButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colours.rule2)) { Text(text, color = colours.ink) }

/** `.pad` in its panel: the app's own number pad, so money is typed one way everywhere. [onType] gets a digit or 000. */
@Composable
fun NumberPad(onType: (String) -> Unit, onDelete: () -> Unit) {
    val lang = lang
    Column(
        Modifier.fillMaxWidth().background(colours.top, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 4.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        listOf("123", "456", "789", " 0<").forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    val bare = key == ' ' || key == '<'
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (bare) Color.Transparent else colours.raised)
                            .clickable(role = Role.Button) { if (key == '<') onDelete() else onType(if (key == ' ') "000" else key.toString()) }.heightIn(min = 52.dp),
                        Alignment.Center,
                    ) {
                        if (key == '<') Glyph(R.drawable.ic_delete, stringResource(R.string.pad_delete), Modifier.size(24.dp))
                        else Text(
                            (if (bare) "000" else key.toString()).let { if (lang == Lang.BN) it.toBanglaDigits() else it },
                            color = if (bare) colours.ink2 else colours.ink, fontSize = if (bare) 17.sp else 24.sp, lineHeight = 28.sp,
                        )
                    }
                }
            }
        }
    }
}

/** `.fc`: a filter chip, 32 high with 48 to tap (Q8). [dot] is a category's colour. */
@Composable
fun Chip(text: String, on: Boolean, @DrawableRes after: Int? = null, dot: Color? = null, ticks: Boolean = false, onClick: () -> Unit) = Box(
    (if (ticks) Modifier.toggleable(on, role = Role.Checkbox) { onClick() } else Modifier.clickable(role = Role.Button, onClick = onClick)).heightIn(min = 48.dp),
    Alignment.Center,
) {
    val tint = if (on) colours.onAccCtr else colours.ink2
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).then(if (on) Modifier.background(colours.accCtr) else Modifier.border(1.dp, colours.rule2, RoundedCornerShape(8.dp)))
            .heightIn(min = 32.dp).padding(horizontal = 12.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        if (ticks && on) Glyph(R.drawable.ic_check, null, Modifier.size(16.dp), tint)
        if (dot != null) Dot(dot)
        Text(text, color = tint, style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.Medium else null)
        if (after != null) Glyph(after, null, Modifier.size(16.dp), tint)
    }
}

@Composable
fun Dot(colour: Color) = Box(Modifier.size(8.dp).background(colour, CircleShape))

/** `.well`: a field's body. */
@Composable
fun Well(modifier: Modifier = Modifier, colour: Color = colours.raised, content: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colour).heightIn(min = 48.dp).padding(horizontal = 14.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content,
)

/** Text you type, inside a [Well], with [hint] while it's empty. */
@Composable
fun RowScope.Typing(value: String, hint: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, search: Boolean = false) {
    // Given only a String, the cursor would start before it, and go back there when the phone turns
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    BasicTextField(
        field.copy(text = value), { field = it; onChange(it.text) }, modifier.weight(1f).semantics { contentDescription = hint }, singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colours.ink), cursorBrush = SolidColor(colours.accText),
        keyboardOptions = KeyboardOptions(imeAction = if (search) ImeAction.Search else ImeAction.Done),
    ) { text ->
        Box(contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(hint, color = colours.ink3)
            text()
        }
    }
}

/** The SMS an entry came from, as the message it was. */
@Composable
fun SmsBubble(from: String, at: String, body: String) = Column(
    Modifier.fillMaxWidth().background(colours.raised, RoundedCornerShape(4.dp, 12.dp, 12.dp, 12.dp)).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 12.dp),
    Arrangement.spacedBy(4.dp),
) {
    // Large text puts the time on its own line instead of squeezing the sender
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(from, Modifier.padding(end = 8.dp), colours.ink2, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        Text(at, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
    }
    Text(body, color = colours.ink2, style = MaterialTheme.typography.labelMedium, lineHeight = 20.sp)
}
