package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.toBanglaDigits

// The parts of design/mockups/kit.html that screens share. A part joins when a screen first needs it.

/** Every amount in the app is drawn here, so hiding them (R42, R65) happens in one place. */
@Composable
fun MoneyText(money: Money, modifier: Modifier = Modifier, exact: Boolean = false, color: Color = Color.Unspecified, style: TextStyle = LocalTextStyle.current) =
    Text(money.text(lang, exact), modifier, color = color, style = style, maxLines = 1)

@Composable
fun Glyph(@DrawableRes icon: Int, label: String?, modifier: Modifier = Modifier, tint: Color = colours.ink2) =
    Icon(painterResource(icon), label, modifier, tint)

/** `.tb`: a screen's title with Back before it, or its actions after it. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 64.dp).padding(start = if (onBack == null) 20.dp else 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconButton(onBack) { Glyph(R.drawable.ic_back, stringResource(R.string.back), Modifier.size(20.dp)) }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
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

/** `.btn.text` */
@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    TextButton(onClick, modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp)) { Text(text, color = colours.accText) }

/** `.seg`: a few choices on one line. The drawn switch is 32 high, the part you can tap 48 (Q8). */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    val well = colours.raised
    Row(
        Modifier.selectableGroup().drawBehind {
            drawRoundRect(well, Offset(0f, 8.dp.toPx()), Size(size.width, size.height - 16.dp.toPx()), CornerRadius(10.dp.toPx()))
        }.padding(horizontal = 2.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == chosen
            Box(Modifier.selectable(on, role = Role.RadioButton) { onChoose(value) }.heightIn(min = 48.dp).padding(vertical = 10.dp), Alignment.Center) {
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) colours.accCtr else Color.Transparent).heightIn(min = 28.dp).padding(horizontal = 12.dp),
                    Alignment.Center,
                ) {
                    Text(
                        label, style = MaterialTheme.typography.labelMedium,
                        color = if (on) colours.onAccCtr else colours.ink2, fontWeight = if (on) FontWeight.Medium else null,
                    )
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
