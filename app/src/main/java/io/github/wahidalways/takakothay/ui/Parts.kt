package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.SmsRow
import io.github.wahidalways.takakothay.sms.cutAmount
import io.github.wahidalways.takakothay.sms.cutBalance
import io.github.wahidalways.takakothay.sms.withoutAmount
import io.github.wahidalways.takakothay.sms.withoutAmounts
import io.github.wahidalways.takakothay.sms.withoutBalance

// The parts of design/mockups/kit.html that screens share. A part joins when a screen first needs it.

/** An amount on its own. One that's a [secret] shows as dots while that's switched on (R42, R65). */
@Composable
fun MoneyText(money: Money, modifier: Modifier = Modifier, exact: Boolean = false, plus: Boolean = false, color: Color = Color.Unspecified, style: TextStyle = LocalTextStyle.current, secret: Secret? = null) {
    val veil = veil(secret)
    if (veil.gone) return
    val text = veil.of((if (plus) "+" else "") + money.text(lang, exact))
    Text(text, modifier.then(veil.over(text)), color = color, style = style, maxLines = 1, seen = !veil.on)
}

/** `.fig`: one amount as the page's big reading, to the poisha when it has any unless it's a sum, not [exact]. One being [typed] always shows. A long one shrinks to stay on its line. */
@Composable
fun MoneyFigure(
    money: Money, modifier: Modifier = Modifier, plus: Boolean = false, colour: Color = if (plus) colours.accText else colours.ink,
    unit: Color = colours.ink2, size: TextUnit = 52.sp, exact: Boolean = true, secret: Secret? = null, typed: Boolean = false,
) {
    val veil = veil(secret)
    if (veil.gone) return
    fun of(money: String) = if (typed) money else veil.of(money)
    val text = of((if (plus) "+" else "") + if (exact) money.exact(lang) else money.text(lang))
    val at = text.indexOfFirst { it.isDigit() || it == '•' }
    Row(modifier.then(if (!typed && LocalSecrets.current.hide(secret)) veil.over(text) else Modifier.clearAndSetSemantics { contentDescription = text })) {
        Text(
            text.take(at).trim(), Modifier.alignByBaseline().padding(end = 6.dp), unit,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Normal, lineHeightStyle = Tight),
        )
        Text(
            text.drop(at), Modifier.alignByBaseline(), colour, autoSize = TextAutoSize.StepBased(22.sp, size),
            // The reading's own font draws the dots at the top of the line
            style = (if (veil.on && !typed) MaterialTheme.typography.headlineSmall else Reading).copy(lineHeight = size, lineHeightStyle = Tight), maxLines = 1,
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
        Modifier.fillMaxWidth().belowCamera().heightIn(min = 64.dp).padding(start = if (onBack == null) 20.dp else 4.dp, end = 4.dp),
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

/** One card of a `.group`, whose column rounds the outer corners. It clips nothing itself: Android 8 can't draw one rounded clip inside another. */
@Composable
fun GroupCard(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(16.dp), content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().background(colours.card, RoundedCornerShape(4.dp)).padding(padding), content = content)

/** A row in a sheet or on a page you can [tap]: its shade is rounded and reaches a little past the words, which stay in line with the rest. */
fun Modifier.rowTap(tap: Modifier) = layout { row, c ->
    val more = 8.dp.roundToPx()
    val placed = row.measure(c.offset(horizontal = 2 * more))
    layout(placed.width - 2 * more, placed.height) { placed.place(-more, 0) }
}.clip(RoundedCornerShape(12.dp)).then(tap).padding(horizontal = 8.dp)

/** `.btn.fill` */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp)) { Text(text, textAlign = TextAlign.Center) }

/** The one thing a page is for, with a picture of it. */
@Composable
fun MainButton(text: String, @DrawableRes icon: Int, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 52.dp), shape = RoundedCornerShape(12.dp)) {
        Glyph(icon, null, Modifier.padding(end = 8.dp).size(20.dp), colours.onAcc)
        Text(text, textAlign = TextAlign.Center)
    }

/** `.btn.tonal`: an answer that weighs as much as the one on the next card. */
@Composable
fun TonalButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(colours.accCtr, colours.onAccCtr)) { Text(text, textAlign = TextAlign.Center) }

/** `.btn.text` */
@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    TextButton(onClick, modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp)) { Text(text, color = colours.accText, textAlign = TextAlign.Center) }

/** Deletes for good: red words in an outline, or [solid] where it's the last question. */
@Composable
fun DangerButton(text: String, modifier: Modifier = Modifier, solid: Boolean = false, onClick: () -> Unit) =
    if (solid) Button(onClick, modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(colours.danger, colours.onDanger)) { Text(text, textAlign = TextAlign.Center) }
    else OutlinedButton(onClick, modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colours.danger.copy(alpha = 0.5f))) { Text(text, color = colours.danger, textAlign = TextAlign.Center) }

/** `.seg`: a few choices on one line, or with [full] across the width. A [solid] one is a page's own switch, as a solid [Chip] is. The drawn switch is 32 high, the part you can tap 48 (Q8). */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, chosen: T, full: Boolean = false, solid: Boolean = false, well: Color = colours.raised, count: (T) -> Int = { 0 }, onChoose: (T) -> Unit) {
    val line = colours.rule2
    Row(
        Modifier.then(if (full) Modifier.fillMaxWidth() else Modifier).selectableGroup().drawBehind {
            val gap = (if (full) 4 else 8).dp.toPx()
            drawRoundRect(if (solid) line else well, Offset(0f, gap), Size(size.width, size.height - 2 * gap), CornerRadius(10.dp.toPx()), style = if (solid) Stroke(1.dp.toPx()) else Fill)
        }.padding(horizontal = 2.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == chosen
            // A tap shades the choice as it's drawn, not the taller part you can tap
            val taps = remember { MutableInteractionSource() }
            Box(
                Modifier.then(if (full) Modifier.weight(1f) else Modifier).selectable(on, taps, null, role = Role.RadioButton) { onChoose(value) }
                    .heightIn(min = 48.dp).padding(vertical = if (full) 6.dp else 10.dp),
                Alignment.Center,
            ) {
                Row(
                    Modifier.then(if (full) Modifier.fillMaxWidth() else Modifier).clip(RoundedCornerShape(8.dp)).background(if (!on) Color.Transparent else if (solid) colours.acc else colours.accCtr).indication(taps, LocalIndication.current).heightIn(min = if (full) 36.dp else 28.dp).padding(horizontal = 12.dp),
                    Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
                ) {
                    Text(
                        // The count keeps its room beside large text
                        label, if (full) Modifier.weight(1f, fill = false) else Modifier, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                        color = if (!on) colours.ink2 else if (solid) colours.onAcc else colours.onAccCtr, fontWeight = if (on) FontWeight.Medium else null,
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
    OutlinedButton(onClick, modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colours.rule2)) { Text(text, color = colours.ink, textAlign = TextAlign.Center) }

/** `.pad` in its panel: the app's own number pad, so money is typed one way everywhere. [onType] gets a digit or 000. With [bare] the keys have no panel, and with [onSave] Save stands beside them too, quiet until it's [ready]. */
@Composable
fun NumberPad(onType: (String) -> Unit, onDelete: () -> Unit, ready: Boolean = true, bare: Boolean = false, save: String? = null, @DrawableRes saveIcon: Int = R.drawable.ic_check, onSave: (() -> Unit)? = null) {
    val open = bare || onSave != null
    val lang = lang
    val gap = if (open) 0.dp else 8.dp
    // Counted, not measured: Save is as high as the four rows, and Bangla digits come out higher than they ask for
    val row = if (open) with(LocalDensity.current) { maxOf(54.dp, 32.sp.toDp()) } else 52.dp
    Row(
        Modifier.fillMaxWidth().then(if (open) Modifier else Modifier.background(colours.top, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))).navigationBarsPadding()
            .padding(start = 12.dp, end = if (open) 16.dp else 12.dp, top = if (open) 8.dp else 16.dp, bottom = 4.dp),
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(gap)) {
            listOf("123", "456", "789", " 0<").forEach { keys ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) {
                    keys.forEach { key ->
                        val side = key == ' ' || key == '<'
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (side || open) Color.Transparent else colours.raised)
                                .clickable(role = Role.Button) { if (key == '<') onDelete() else onType(if (key == ' ') "000" else key.toString()) }.then(if (open) Modifier.height(row) else Modifier.heightIn(min = row)),
                            Alignment.Center,
                        ) {
                            if (key == '<') Glyph(R.drawable.ic_delete, stringResource(R.string.pad_delete), Modifier.size(24.dp), if (open) colours.ink else colours.ink2)
                            else Text(
                                (if (side) "000" else key.toString()).let { if (lang == Lang.BN) it.toBanglaDigits() else it },
                                color = if (side && !open) colours.ink2 else colours.ink, fontSize = if (side) (if (open) 20.sp else 17.sp) else if (open) 27.sp else 24.sp, lineHeight = 28.sp,
                                fontWeight = if (open) FontWeight.Medium else null,
                            )
                        }
                    }
                }
            }
        }
        if (onSave != null) Column(
            Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp).size(88.dp, row * 4 - 8.dp).alpha(if (ready) 1f else 0.45f).clip(RoundedCornerShape(16.dp)).background(colours.acc).clickable(role = Role.Button, onClick = onSave),
            Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Glyph(saveIcon, null, Modifier.size(28.dp), colours.onAcc)
            Text(save ?: stringResource(R.string.save_short), color = colours.onAcc, fontSize = 18.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
    }
}

/**
 * What a pad typed so far, for a page that holds [value] itself. A fast second tap comes before the page is drawn again, and
 * would add to the old one. Drawn again, it's [value], as the page may have taken less.
 */
@Composable
internal fun <T> asTyped(value: T): MutableState<T> {
    val now = remember { mutableStateOf(value) }
    now.value // read, so each tap draws the pad again
    SideEffect { now.value = value }
    return now
}

/** An amount after one more [key] on the pad, or null for delete: up to 8 digits. The [first] key replaces what was there. shortcut: whole taka, a point key if someone misses poisha. */
fun typeOn(minor: Long, key: String?, first: Boolean = false): Long {
    val taka = minor / 100
    return 100 * when {
        key == null -> taka / 10
        first -> key.toLong()
        else -> "$taka$key".toLong().takeIf { it < 100_000_000 } ?: taka
    }
}

/** Whether the list is off its top, where [AddButton] is only a plus: that hides less of the rows (owner, 27 Dec). */
@Composable
fun LazyListState.scrolled(): Boolean = remember(this) { derivedStateOf { canScrollBackward } }.value

/** `.fab`: Add, for money no SMS tells of (R23, owner 25 Dec). It moves up while the Undo bar shows. */
@Composable
fun AddButton(nav: Nav, modifier: Modifier = Modifier, @StringRes text: Int = R.string.add_it, @StringRes label: Int = R.string.add_label, spot: Spot? = null, small: Boolean = false, onTap: () -> Unit) {
    val label = stringResource(label)
    Button(
        onTap, modifier.offset { IntOffset(0, -nav.bar()) }.padding(16.dp).then(if (spot == null) Modifier else Modifier.spot(nav.tour, spot)).heightIn(min = 52.dp).semantics { contentDescription = label },
        shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(colours.acc, colours.onAcc), elevation = ButtonDefaults.buttonElevation(4.dp), contentPadding = PaddingValues(start = 16.dp, end = 16.dp),
    ) {
        Glyph(R.drawable.ic_plus, null, Modifier.size(20.dp), colours.onAcc)
        AnimatedVisibility(!small) { Text(stringResource(text), Modifier.padding(start = 8.dp, end = 4.dp), fontWeight = FontWeight.Medium, maxLines = 1) }
    }
}

/** `.fc`: a filter chip, 32 high with 48 to tap (Q8). [dot] is a category's colour. A [solid] one is a page's own switch: bigger, and filled while it's on. */
@Composable
fun Chip(
    text: String, on: Boolean, @DrawableRes after: Int? = null, dot: Color? = null, ticks: Boolean = false,
    @DrawableRes before: Int? = null, beforeLabel: String? = null, solid: Boolean = false, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(if (solid) 10.dp else 8.dp)
    // A tap shows on the drawn chip, not on all you can tap
    val taps = remember { MutableInteractionSource() }
    val tint = if (solid) (if (on) colours.onAcc else colours.ink) else if (on) colours.onAccCtr else colours.ink2
    Box(
        (if (ticks) Modifier.toggleable(on, taps, null, role = Role.Checkbox) { onClick() } else Modifier.clickable(taps, null, role = Role.Button, onClick = onClick)).then(if (solid) Modifier.semantics { selected = on } else Modifier).heightIn(min = 48.dp),
        Alignment.Center,
    ) {
        Row(
            Modifier.clip(shape).indication(taps, LocalIndication.current).then(if (on) Modifier.background(if (solid) colours.acc else colours.accCtr) else Modifier.border(1.dp, colours.rule2, shape))
                .heightIn(min = if (solid) 36.dp else 32.dp).padding(horizontal = 12.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            if (before != null) Glyph(before, beforeLabel, Modifier.size(16.dp), tint)
            if (ticks && on) Glyph(R.drawable.ic_check, null, Modifier.size(16.dp), tint)
            if (dot != null) Dot(dot)
            Text(text, color = tint, style = if (solid) MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp) else MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.Medium else null)
            if (after != null) Glyph(after, null, Modifier.size(16.dp), tint)
        }
    }
}

@Composable
fun Dot(colour: Color) = Box(Modifier.size(8.dp).background(colour, CircleShape))

/** `.well`: a field's body. Its line shows where to tap, and turns your colour while you type in it. */
@Composable
fun Well(modifier: Modifier = Modifier, colour: Color = colours.raised, role: Role = Role.Button, onTap: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    var typing by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.fillMaxWidth().onFocusChanged { typing = it.hasFocus }.clip(shape).background(colour).then(if (onTap == null) Modifier else Modifier.clickable(role = role, onClick = onTap))
            .border(if (typing) 2.dp else 1.dp, if (typing) colours.accText else colours.ink3, shape).heightIn(min = 48.dp).padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content,
    )
}

/** Text you type, inside a [Well], with [hint] while it's empty. */
@Composable
fun RowScope.Typing(value: String, hint: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, search: Boolean = false, password: Boolean = false, digits: Boolean = false, lines: Int = 1) {
    // Given only a String, the cursor would start before it, and go back there when the phone turns
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    BasicTextField(
        field.copy(text = value), { field = it; onChange(it.text) }, modifier.weight(1f).padding(vertical = if (lines > 1) 12.dp else 0.dp).semantics { contentDescription = hint }, singleLine = lines == 1, maxLines = lines,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colours.ink), cursorBrush = SolidColor(colours.accText),
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else if (digits) KeyboardType.Number else KeyboardType.Text, imeAction = if (search) ImeAction.Search else ImeAction.Done),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
    ) { text ->
        Box(contentAlignment = if (lines > 1) Alignment.TopStart else Alignment.CenterStart) {
            if (value.isEmpty()) Text(hint, color = colours.ink3)
            text()
        }
    }
}

private val BubbleShape = RoundedCornerShape(4.dp, 12.dp, 12.dp, 12.dp)

/** The SMS an entry came from, as the message it was, but for the balance and the [salary] you hide (R42, R65). A [bare] one stands on something of its own. */
@Composable
fun SmsBubble(from: String, at: String, body: String, salary: Money? = null, bare: Boolean = false) = Column(
    Modifier.fillMaxWidth().then(if (bare) Modifier else Modifier.background(colours.raised, BubbleShape)).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 12.dp),
    Arrangement.spacedBy(4.dp),
) {
    // Large text puts the time on its own line instead of squeezing the sender
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(from, Modifier.padding(end = 8.dp), colours.ink2, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        Text(at, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
    }
    SmsText(body, salary, MaterialTheme.typography.labelMedium.copy(lineHeight = 20.sp))
}

/** An SMS the app keeps. A hidden account's has no balance, whatever else you hide (R75). */
@Composable
internal fun SmsBubble(sms: SmsRow, texts: EntryTexts, salary: Money? = null, bare: Boolean = false) {
    CompositionLocalProvider(LocalGone provides if (texts.awaySender(sms.senderId)) LocalGone.current + Secret.BALANCE else LocalGone.current) {
        SmsBubble(texts.sender(sms.senderId), texts.at(sms.sentAt), sms.body, salary, bare)
    }
}

/** An SMS as it came, with dots for what you hide. */
@Composable
internal fun SmsText(body: String, salary: Money?, style: TextStyle) {
    val gone = LocalGone.current
    val secrets = LocalSecrets.current - gone
    fun String.without(which: Set<Secret>): String {
        val without = if (Secret.BALANCE in which) withoutBalance() else this
        return if (salary != null && Secret.SALARY in which) without.withoutAmount(salary.minor) else without
    }
    val left = remember(body, salary, gone) { body.let { if (Secret.BALANCE in gone) it.cutBalance() else it }.let { if (salary != null && Secret.SALARY in gone) it.cutAmount(salary.minor) else it } }
    // Only one that has something to hide takes a tap
    val hidden = remember(left, salary, secrets) { if (Secret.ALL in secrets) left.withoutAmounts().let { if (salary != null) it.withoutAmount(salary.minor) else it } else left.without(secrets) }
    val veil = veil(*(if (hidden == left) emptyArray() else secrets.toTypedArray()))
    val text = (if (veil.on) hidden else left).ifEmpty { stringResource(R.string.hidden) }
    Text(text, veil.over(text), color = colours.ink2, style = style, seen = !veil.on)
}
