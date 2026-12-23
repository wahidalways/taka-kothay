package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.clickable
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextStyle
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.data.Secret
import kotlinx.coroutines.delay

/** What's switched to show as dots. */
val LocalSecrets = compositionLocalOf { emptySet<Secret>() }

/** "Tk ••••" for "Tk 45,000". A minus goes too, as it says you owe. */
internal fun String.dotted() = replace(FIGURE, DOTS).replace("−", "")

private const val DOTS = "••••"
private val FIGURE = Regex("""\p{Nd}[\p{Nd},.]*""")

/** Whether one place shows dots now, and the tap that shows its figures for 5 seconds. */
class Veil(val on: Boolean, private val hidden: String, private val show: String, private val watched: Boolean, private val onTap: () -> Unit) {
    fun of(money: String) = if (on) money.dotted() else money

    /** On whatever draws [text]. TalkBack says "Hidden. Double-tap to show" (07 decision 7), then the figure itself. */
    fun over(text: String): Modifier = if (!watched) Modifier else Modifier.then(if (on) Modifier.clickable(onClickLabel = show, onClick = onTap) else Modifier).clearAndSetSemantics {
        contentDescription = if (text.endsWith(DOTS) && ' ' !in text.substringBeforeLast(DOTS).trim()) hidden else text.replace(DOTS, hidden)
        liveRegion = LiveRegionMode.Polite
    }
}

@Composable
fun veil(vararg secrets: Secret?): Veil {
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(seen) { if (seen) { delay(5_000); seen = false } }
    val watched = LocalSecrets.current.let { on -> secrets.any { it in on } }
    return Veil(watched && !seen, stringResource(R.string.hidden), stringResource(R.string.show_figure), watched) { seen = true }
}

/** A line of words that names a [secret] amount: [text] puts it through [Veil.of]. */
@Composable
fun VeilText(secret: Secret?, modifier: Modifier = Modifier, color: Color = Color.Unspecified, style: TextStyle = LocalTextStyle.current, text: @Composable (Veil) -> String) {
    val veil = veil(secret)
    val shown = text(veil)
    Text(shown, modifier.then(veil.over(shown)), color = color, style = style)
}
