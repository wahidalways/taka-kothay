package io.github.wahidalways.takakothay.ui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.data.Secret
import kotlinx.coroutines.delay

/** What's switched to show as dots. */
val LocalSecrets = compositionLocalOf { emptySet<Secret>() }

/** What of [LocalSecrets] isn't there at all, not even as dots or for a tap: only Lock and hiding shows it again (owner, 27 Dec). A hidden account always is. */
val LocalGone = compositionLocalOf { emptySet<Secret>() }

@Composable
fun gone(secret: Secret?): Boolean = secret in LocalGone.current && secret in LocalSecrets.current

/** Whether [secret] is hidden, by its own switch or with everything else. */
fun Set<Secret>.hide(secret: Secret?) = Secret.ALL in this || secret in this

/**
 * The accounts you hide (R75): [all] of them, and whether they're [seen] now. [reveal] shows them once you prove it's you, and
 * [show] does at once, or hides them again. Only Lock and hiding calls either: no tap elsewhere shows them (owner, 27 Dec).
 */
class AwayAccounts(val all: Set<Long> = emptySet(), val seen: Boolean = false, val reveal: (() -> Unit) -> Unit = { it() }, val show: (Boolean) -> Unit = {}) {
    /** The ones hidden now. */
    val ids: Set<Long> = if (seen) emptySet() else all
}

val LocalAway = compositionLocalOf { AwayAccounts() }

/** Runs what it's given once the PIN or a fingerprint says it's you; at once while there's no PIN (R42, R43). */
val LocalProve = staticCompositionLocalOf<(() -> Unit) -> Unit> { { it() } }

/** Runs what would show hidden money: after [LocalProve] with a PIN; without one, the first time after a warning, then at once (R65). */
val LocalReveal = staticCompositionLocalOf<(() -> Unit) -> Unit> { { it() } }

/** Runs what would show your salary on the plan, where it stays until you leave: a finger or the PIN each time, however the app was opened (owner, 26 Dec). */
val LocalSee = staticCompositionLocalOf<(() -> Unit) -> Unit> { { it() } }

/** With no PIN, until you choose "Show anyway": your accounts are hidden even with the switch off (R65). */
val LocalUnwarned = staticCompositionLocalOf { false }

/** Before hidden money shows with no PIN set. Back or a swipe keeps it hidden. */
@Composable
fun NoPinWarning(onClose: () -> Unit, onPin: () -> Unit, onShow: () -> Unit) = Sheet(onClose) { answer ->
    SheetTitle(stringResource(R.string.no_pin_warning))
    Text(stringResource(R.string.no_pin_warning_body), Modifier.padding(top = 8.dp, bottom = 20.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    MainButton(stringResource(R.string.pin_offer_yes), Modifier.fillMaxWidth()) { answer { onClose(); onPin() } }
    QuietButton(stringResource(R.string.show_anyway), Modifier.fillMaxWidth()) { answer { onClose(); onShow() } }
}

/** Whether a PIN is set. Without one, hiding stops nobody. */
val LocalHasPin = staticCompositionLocalOf { true }

/** What to call once something is hidden: with no PIN it offers to set one, unless you already chose to go without. */
@Composable
fun pinOffer(nav: Nav): () -> Unit {
    val unwarned = LocalUnwarned.current
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking) Question(stringResource(R.string.pin_offer), { asking = false; declined = true }, stringResource(R.string.pin_offer_body), R.string.pin_offer_yes, R.string.not_now) {
        asking = false
        nav.open(SettingsPlace(SettingsPage.PIN))
    }
    return { if (unwarned && !declined) asking = true }
}

/** "Not now" holds until the app starts again; Settings keeps saying it meanwhile. */
private var declined = false

/** Your accounts, away with your balances (R65): [content] gets the tap that shows them until you leave the page, or null while they show. */
@Composable
fun AccountsAway(content: @Composable (show: (() -> Unit)?) -> Unit) {
    val own = LocalSecrets.current
    val secrets = if (LocalUnwarned.current) own + Secret.BALANCE else own
    val reveal = if (gone(Secret.BALANCE)) guard(Secret.BALANCE) else LocalReveal.current
    val hidden = secrets.hide(Secret.BALANCE)
    var seen by remember { mutableStateOf(false) }
    // Hidden again after that, it's away again
    LaunchedEffect(hidden) { if (!hidden) seen = false }
    CompositionLocalProvider(LocalSecrets provides if (hidden && seen) secrets - Secret.BALANCE - Secret.ALL else secrets) { content(if (hidden && !seen) ({ reveal { seen = true } }) else null) }
}

/** [LocalReveal] while [secret] is hidden, for what would show it another way. A form that opens with an amount asks for [Secret.ALL]. What's [gone] doesn't open: it says where to go. */
@Composable
fun guard(secret: Secret?): (() -> Unit) -> Unit {
    val context = LocalContext.current
    val said = stringResource(R.string.gone_said)
    return if (gone(secret)) ({ Toast.makeText(context, said, Toast.LENGTH_LONG).show() })
    else if (secret != null && LocalSecrets.current.hide(secret)) LocalReveal.current else ({ it() })
}

/** The way to a page that opens with a hidden salary on it, or with answers that would tell it: [LocalSee], as opening the app doesn't say you want it seen. */
@Composable
fun salaryGuard(): (() -> Unit) -> Unit = if (gone(Secret.SALARY)) guard(Secret.SALARY) else if (Secret.SALARY in LocalSecrets.current) LocalSee.current else guard(Secret.ALL)

/** "Tk ••••" for "Tk 45,000". A minus goes too, as it says you owe. */
internal fun String.dotted() = replace(FIGURE, DOTS).replace("−", "")

private const val DOTS = "••••"
private const val NUMBER = """\p{Nd}+(?:[,.]\p{Nd}+)*"""
private val FIGURE = Regex(NUMBER)
private val PIECES = Regex("""(?<=[.,;।])\s+""")
private val AMOUNT = Regex("""−?(Tk |৳|\b[A-Z]{3} )$NUMBER""")

/** "Tk ••••, bKash, 2 entries" for "Tk 45,000, bKash, 2 entries": only what [io.github.wahidalways.takakothay.core.Money.text] wrote. */
internal fun String.withoutMoney() = replace(AMOUNT) { it.groupValues[1] + DOTS }

/** A sentence that has to stay without its amount while [secret] is hidden: dots, or "some money" once it's [gone]. */
@Composable
internal fun String.untold(secret: Secret?): String {
    val some = stringResource(R.string.some_money)
    return if (gone(secret)) replace(AMOUNT) { some } else if (secret != null && LocalSecrets.current.hide(secret)) withoutMoney() else this
}

/** An SMS without what dots stand in, and what's round them up to the next comma or full stop. */
internal fun String.withoutDots(): String = lines().map { line -> line.split(PIECES).filter { DOTS !in it }.joinToString(" ") }.filter { it.isNotBlank() }.joinToString("\n")

/**
 * Every text in the app, in place of Material's own: with [Secret.ALL] hidden, no amount in it shows (R70). An amount you
 * type goes round it, with [amountText] or a typed [MoneyFigure].
 */
@Composable
fun Text(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, autoSize: TextAutoSize? = null, fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified, overflow: TextOverflow = TextOverflow.Clip, maxLines: Int = Int.MAX_VALUE, style: TextStyle = LocalTextStyle.current,
) {
    val shown = if (Secret.ALL in LocalSecrets.current) text.withoutMoney() else text
    val hidden = stringResource(R.string.hidden)
    androidx.compose.material3.Text(
        shown, if (DOTS !in shown) modifier else modifier.semantics { contentDescription = shown.replace(DOTS, hidden) }, color, autoSize, fontSize,
        fontWeight = fontWeight, textAlign = textAlign, lineHeight = lineHeight, overflow = overflow, maxLines = maxLines, style = style,
    )
}

/** Whether one place shows dots now, and the tap that shows its figures for 5 seconds, once you prove it's you. With everything hidden there's no tap: the eye shows it all again. Nor for what's [gone], which shouldn't be drawn. */
class Veil(val on: Boolean, val gone: Boolean, private val hidden: String, private val show: String, private val watched: Boolean, private val onTap: (() -> Unit)?) {
    fun of(money: String) = if (on) money.dotted() else money

    /** On whatever draws [text]. TalkBack says "Hidden. Double-tap to show" (07 decision 7), then the figure itself. */
    fun over(text: String): Modifier = if (!watched) Modifier else Modifier.then(if (on && onTap != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = show, onClick = onTap) else Modifier).clearAndSetSemantics {
        contentDescription = if (text.endsWith(DOTS) && ' ' !in text.substringBeforeLast(DOTS).trim()) hidden else text.replace(DOTS, hidden)
        liveRegion = LiveRegionMode.Polite
    }
}

@Composable
fun veil(vararg secrets: Secret?): Veil {
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(seen) { if (seen) { delay(5_000); seen = false } }
    val reveal = LocalReveal.current
    val on = LocalSecrets.current
    val all = Secret.ALL in on
    val watched = all || secrets.any { it in on }
    val gone = secrets.any { it in on && it in LocalGone.current }
    return Veil(all || gone || watched && !seen, gone, stringResource(R.string.hidden), stringResource(R.string.show_figure), watched, if (all || gone) null else ({ reveal { seen = true } }))
}

/** Hides amounts, or shows them again. Anyone may hide them; showing them takes you. */
@Composable
fun Eye(hidden: Boolean, @StringRes hide: Int, @StringRes show: Int, tint: Color, nav: Nav, onHide: (Boolean) -> Unit) {
    val reveal = LocalReveal.current
    val offer = pinOffer(nav)
    IconButton({ if (hidden) reveal { onHide(false) } else { onHide(true); offer() } }) {
        Glyph(if (hidden) R.drawable.ic_hide else R.drawable.ic_show, stringResource(if (hidden) show else hide), Modifier.size(20.dp), tint)
    }
}

/** A line of words that names a [secret] amount: [text] puts it through [Veil.of]. With that [gone] so is the line, unless [text] leaves it out. */
@Composable
fun VeilText(secret: Secret?, modifier: Modifier = Modifier, color: Color = Color.Unspecified, style: TextStyle = LocalTextStyle.current, text: @Composable (Veil) -> String) {
    val veil = veil(secret)
    val shown = text(veil).let { if (Secret.ALL in LocalSecrets.current) it.withoutMoney() else it } // TalkBack is told this one
    if (veil.gone && DOTS in shown) return
    Text(shown, modifier.then(veil.over(shown)), color = color, style = style)
}
