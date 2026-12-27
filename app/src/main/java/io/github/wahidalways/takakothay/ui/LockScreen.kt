package io.github.wahidalways.takakothay.ui

import androidx.annotation.StringRes
import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.LockSetup
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.Settings
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// App lock (R43, design/mockups/pin-note; 09-settings.html lock).

private const val DIGITS = 4

/** Where the pad's digits stand: new each time, so nobody learns a PIN from where your finger goes (owner, 26 Dec). */
private fun mixed(): String = ("0123456789").toList().shuffled(SecureRandom()).joinToString("")

/** The lock page's own, for its copy that fades away once it's open. */
private var lastMix = "1234567890"

/** A sensor Android trusts, with a finger on it. A phone's face unlock that a photo could fool doesn't count (my call). */
@Composable
private fun hasFingerprint(): Boolean {
    val context = LocalContext.current
    return remember { BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS }
}

/** Runs what it's given once a finger on the sensor matches one saved on the phone. */
internal val LocalFinger = staticCompositionLocalOf<(() -> Unit) -> Unit> { { it() } }

/** What stands in for the app until the PIN or a fingerprint opens it. With [onCancel] it's asked inside the open app, before something hidden shows. */
@Composable
fun LockScreen(setup: LockSetup, store: Settings, onFingerprint: () -> Unit, onCancel: (() -> Unit)? = null, onOpen: () -> Unit) {
    val scope = rememberCoroutineScope()
    val finger = setup.fingerprint && hasFingerprint()
    val until = store.pinWait.collectAsState(0L).value
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(until) { do { now = SystemClock.elapsedRealtime(); delay(500) } while (store.waiting(until, now)) }
    var typed by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    val waiting = !checking && store.waiting(until, now)
    var wrong by remember { mutableStateOf(false) }
    var keys by remember { mutableStateOf(mixed()) }
    SideEffect { lastMix = keys }
    var forgot by rememberSaveable { mutableStateOf(false) }
    var recovering by rememberSaveable { mutableStateOf(false) }
    // The fingerprint's box comes by itself, once each time you come here. Without it the pad is there (owner, 26 Dec)
    var asked by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) { onStopOrDispose { asked = false; keys = mixed() } }
    LifecycleResumeEffect(finger, recovering) {
        if (finger && !recovering && !asked) { asked = true; onFingerprint() }
        onPauseOrDispose {}
    }
    if (recovering) return Recover(store, { recovering = false }, onOpen)

    val enter = stringResource(R.string.pin_enter)
    PinFace(
        if (wrong || waiting) stringResource(R.string.pin_wrong) else if (onCancel == null) enter else stringResource(R.string.prove_title),
        if (waiting) stringResource(R.string.pin_wait, ((until - now + 999) / 1000).lakh(lang)) else if (wrong) stringResource(R.string.pin_retry) else if (onCancel == null) null else enter,
        typed, !checking && !waiting, warn = wrong || waiting, mark = onCancel == null, onFinger = onFingerprint.takeIf { finger },
        head = { if (onCancel != null) IconButton(onCancel) { Glyph(R.drawable.ic_back, stringResource(R.string.back), Modifier.size(24.dp), Band.ink) } },
        foot = { NoteLink(stringResource(R.string.pin_forgot)) { if (setup.hasCode) recovering = true else forgot = true } },
        // The seconds counting down aren't read out one by one
        quiet = waiting, keys = keys,
    ) { pin ->
        typed = pin
        wrong = false
        if (pin.length == DIGITS) {
            checking = true
            scope.launch {
                if (store.tryPin(pin)) onOpen() else { wrong = true; keys = mixed() }
                typed = ""
                checking = false
            }
        }
    }
    if (forgot) Notice(R.string.pin_forgot_title, stringResource(R.string.pin_forgot_body)) { forgot = false }
}

/** The lock page once it's open. It stays until the app under it is all there, then goes the way Android's own lock does: its words first, so the two pages' never mix, then its green. */
@Composable
internal fun Opened(setup: LockSetup, ready: suspend () -> Unit, onDone: () -> Unit) {
    val left = remember { Animatable(1f) }
    LaunchedEffect(Unit) { left.fadeOut(ready); onDone() }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = (left.value / 0.6f).coerceAtMost(1f) }.background(Band.back).waves().graphicsLayer { alpha = ((left.value - 0.6f) / 0.4f).coerceAtLeast(0f) }.clearAndSetSemantics {}) {
        PinFace(stringResource(R.string.pin_enter), null, "0".repeat(DIGITS), false, mark = true, onFinger = {}.takeIf { setup.fingerprint && hasFingerprint() }, foot = { NoteLink(stringResource(R.string.pin_forgot)) {} }, keys = remember { lastMix }) {}
    }
}

/** A page going away over the one that's [ready] under it. That one's first frames are the slow ones, so they come before it moves. */
internal suspend fun Animatable<Float, *>.fadeOut(ready: suspend () -> Unit) {
    ready()
    repeat(2) { withFrameNanos {} }
    animateTo(0f, tween(200))
}

/**
 * Every PIN page (design/mockups/start-note, owner 25 Dec): green like Welcome, a coin for each digit, and with [onFinger]
 * a fingerprint key on the pad. [mark] shows the app's sign, name and motto, and [head] is what its bar has.
 */
@Composable
private fun PinFace(
    title: String, says: String?, typed: String, live: Boolean, warn: Boolean = false, mark: Boolean = false, onFinger: (() -> Unit)? = null, head: @Composable RowScope.() -> Unit = {},
    foot: @Composable () -> Unit = {}, quiet: Boolean = false, keys: String = remember { mixed() }, onType: (String) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().background(Band.back).waves()) {
    Deep()
    val high = maxHeight
    val small = high < 700.dp
    Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = high).belowCamera().navigationBarsPadding(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
        if (mark) Spacer(Modifier) else Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, content = head)
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (mark) {
                // What the words and the pad leave free, up to the drawing's own size
                Taka(Modifier.height((high - 440.dp - 142.dp * LocalDensity.current.fontScale).coerceIn(48.dp, 92.dp)))
                Text(stringResource(R.string.name_shown), Modifier.padding(top = 12.dp), Band.ink, fontSize = 28.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium)
                Text(stringResource(R.string.motto), Modifier.padding(bottom = if (small) 12.dp else 24.dp), Band.coin, textAlign = TextAlign.Center)
            }
            Column(Modifier.semantics(mergeDescendants = true) { if (!quiet) liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                val size = if (mark) 18.sp else 24.sp
                Text(title, Modifier.semantics { heading() }, if (warn) Band.short else Band.ink, textAlign = TextAlign.Center, fontSize = size, lineHeight = size * 1.35f, fontWeight = FontWeight.Medium)
                // Its line stays when it's empty, or the coins would jump
                Text(says ?: " ", Modifier.padding(top = 4.dp), Band.ink2, textAlign = TextAlign.Center)
            }
            Dots(typed.length, Modifier.padding(top = 12.dp, bottom = 20.dp))
        }
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            PinPad(keys, typed, live, if (small) 50.dp else 58.dp, onFinger, onType)
            Box(Modifier.heightIn(min = if (small) 64.dp else 72.dp).padding(horizontal = 24.dp, vertical = 8.dp), Alignment.Center) { foot() }
        }
    }
}

/** "Forgot PIN?" with a recovery code: the right one lets you choose a new PIN, which comes with a new code (flow H4). */
@Composable
private fun Recover(store: Settings, onBack: () -> Unit, onOpen: () -> Unit) {
    val scope = rememberCoroutineScope()
    var right by remember { mutableStateOf(false) }
    if (right) return NewPin(store, onOpen = {}, onDone = onOpen)
    val until = store.pinWait.collectAsState(0L).value
    var typed by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(colours.nav).imePadding()) {
        PinBar(stringResource(R.string.pin_forgot_title), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.recover_body), color = colours.ink2)
            Well { Typing(typed, stringResource(R.string.recovery_code), { typed = it; wrong = false }) }
            if (wrong) Text(stringResource(if (store.waiting(until)) R.string.recover_wait else R.string.recover_wrong), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            MainButton(stringResource(R.string.next), Modifier.fillMaxWidth()) {
                if (!busy && typed.isNotBlank()) {
                    busy = true
                    scope.launch { right = store.tryCode(typed); wrong = !right; busy = false }
                }
            }
            Text(stringResource(R.string.recover_none), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PinBar(title: String, onBack: (() -> Unit)?) = Column(Modifier.padding(bottom = 16.dp)) {
    NoteBar(title, null, onBack)
    SmallPrint()
}

/** A new recovery code, shown this once. */
@Composable
private fun CodePage(code: String, onDone: () -> Unit) = Column(Modifier.fillMaxSize().background(colours.nav)) {
    PinBar(stringResource(R.string.recovery_title), null)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.recovery_body), color = colours.ink2)
        CodeSlip(code)
        Text(stringResource(R.string.recovery_keep), color = colours.ink2)
        Text(stringResource(R.string.recovery_once), fontWeight = FontWeight.Medium)
    }
    MainButton(stringResource(R.string.recovery_done), Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp), onDone)
}

/** The code on paper. A tap anywhere on it copies it. */
@Composable
private fun CodeSlip(code: String) {
    val context = LocalContext.current
    var copied by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(colours.paper).border(1.dp, colours.rule2, RoundedCornerShape(6.dp)).clickable(role = Role.Button) {
            // Hidden in the little preview Android 13 shows of what was copied
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, code).apply { description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) } })
            copied = true
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(code, Modifier.padding(horizontal = 12.dp, vertical = 20.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 1.sp))
        HorizontalDivider(color = colours.rule2)
        Row(Modifier.heightIn(min = 52.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Glyph(if (copied) R.drawable.ic_check else R.drawable.ic_copy, null, Modifier.size(20.dp), colours.accText)
            Text(stringResource(if (copied) R.string.copied else R.string.copy), color = colours.accText, fontWeight = FontWeight.Medium)
        }
    }
}

/** `.pins`: one dot for each digit, never the digits. */
@Composable
private fun Dots(n: Int, modifier: Modifier = Modifier) {
    val said = stringResource(R.string.pin_dots, n.toLong().lakh(lang), DIGITS.toLong().lakh(lang))
    Row(modifier.clearAndSetSemantics { contentDescription = said; liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(24.dp)) {
        repeat(DIGITS) { Box(Modifier.size(16.dp).then(if (it < n) Modifier.background(Band.coin, CircleShape) else Modifier.border(1.5.dp, Band.ink2, CircleShape))) }
    }
}

/** The digits on the green, with the fingerprint's own key beside the 0. */
@Composable
private fun PinPad(mix: String, typed: String, live: Boolean, keyHigh: Dp, onFinger: (() -> Unit)?, onChange: (String) -> Unit) = Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(10.dp)) {
    var now by asTyped(typed)
    fun type(to: String) { now = to; onChange(to) }
    (mix.take(9).chunked(3) + " ${mix.last()}<").forEach { keys ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            keys.forEach { key ->
                if (key == ' ' && onFinger == null) return@forEach Spacer(Modifier.weight(1f))
                val onTap = { if (key == ' ') onFinger?.invoke() ?: Unit else if (!live) Unit else if (key == '<') type(now.dropLast(1)) else if (now.length < DIGITS) type(now + key) }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (key == ' ') Band.ink else if (key == '<') Color.Transparent else Band.ink.copy(alpha = 0.1f)).clickable(role = Role.Button, onClick = onTap).heightIn(min = keyHigh),
                    Alignment.Center,
                ) {
                    when (key) {
                        ' ' -> Glyph(R.drawable.ic_fingerprint, stringResource(R.string.fingerprint), Modifier.size(30.dp), paletteOf(LocalAccent.current, dark = false).accText)
                        '<' -> Glyph(R.drawable.ic_delete, stringResource(R.string.pad_delete), Modifier.size(24.dp), Band.ink)
                        else -> Text(key.toString().let { if (lang == Lang.BN) it.toBanglaDigits() else it }, color = Band.ink, fontSize = 27.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

/** A new PIN, typed twice, in setup, in Settings and with a recovery code. Then its own recovery code, and the fingerprint, if the phone has one. [head] is what its bar has. */
@Composable
private fun NewPin(store: Settings, onOpen: () -> Unit, onDone: () -> Unit, head: @Composable RowScope.() -> Unit = {}) {
    // Leaving the page stops it, so it can't go back twice
    val scope = rememberCoroutineScope()
    // Never saved with the screen, so a PIN isn't left in the phone's own notes about the app
    var first by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var differ by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var code by remember { mutableStateOf<String?>(null) }
    val finger = hasFingerprint()
    val touch = LocalFinger.current
    val made = code
    if (made != null) CodePage(made) { if (finger) asking = true else onDone() }
    else PinFace(
        stringResource(if (first == null) R.string.lock_title else R.string.pin_again), if (first != null) null else stringResource(if (differ) R.string.pin_differ else R.string.lock_body),
        typed, !saving && !asking, warn = differ, head = head,
        foot = { Text(stringResource(R.string.lock_note), color = Band.ink2, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium) },
    ) { pin ->
        typed = pin
        differ = false
        if (pin.length == DIGITS) when (first) {
            null -> { first = pin; typed = "" }
            pin -> {
                saving = true
                // First, or the new lock would shut this page
                onOpen()
                scope.launch { store.setPin(pin); code = store.newCode() }
            }
            else -> { first = null; typed = ""; differ = true }
        }
    }
    if (asking) Sheet(onDone) { answer ->
        Glyph(R.drawable.ic_fingerprint, null, Modifier.size(40.dp), colours.accText)
        SheetTitle(stringResource(R.string.fingerprint_ask), Modifier.padding(top = 12.dp))
        Text(stringResource(R.string.fingerprint_ask_body), Modifier.padding(top = 4.dp, bottom = 20.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        MainButton(stringResource(R.string.fingerprint_yes), Modifier.fillMaxWidth()) { touch { answer { scope.launch { store.setFingerprint(true); onDone() } } } }
        QuietButton(stringResource(R.string.not_now), Modifier.fillMaxWidth()) { answer(onDone) }
    }
}

/** Flow A1 step 7. */
@Composable
fun LockSetupStep(store: Settings, onOpen: () -> Unit, onDone: () -> Unit) {
    // The bar's green grows down over the white page before it
    val down = remember { Animatable(0.12f) }
    LaunchedEffect(Unit) { down.animateTo(1f, tween(300, easing = LinearOutSlowInEasing)) }
    Box(Modifier.fillMaxSize().background(colours.nav).drawWithContent { clipRect(bottom = size.height * down.value) { this@drawWithContent.drawContent() } }) {
        NewPin(store, onOpen, onDone) {
            Spacer(Modifier.size(12.dp))
            CoinLine(LOCK_STEP, Modifier.weight(1f).padding(start = 4.dp, end = 12.dp))
            NoteLink(stringResource(R.string.not_now), onClick = onDone)
        }
    }
}

/** Settings > Lock and hiding: what shows as dots, and who can open the app. Settings asked who you are first, so it isn't asked again here. */
@Composable
internal fun LockPage(data: EntriesData, texts: EntryTexts, store: Settings, scope: CoroutineScope, nav: Nav) {
    val setup = store.lock.collectAsState(null).value ?: return
    val reports = store.reports.collectAsState(null).value
    val finger = hasFingerprint()
    val touch = LocalFinger.current
    val on = setup.pin != null
    val secrets = LocalSecrets.current
    val reveal = LocalReveal.current
    val offer = pinOffer(nav)
    val newPin = { nav.open(SettingsPlace(SettingsPage.PIN)) }
    var code by remember { mutableStateOf<String?>(null) }
    var balancesToo by rememberSaveable { mutableStateOf(false) }
    var after by rememberSaveable { mutableStateOf(false) }
    var renew by rememberSaveable { mutableStateOf(false) }
    val away = LocalAway.current
    var accounts by rememberSaveable { mutableStateOf(false) }
    // Whose choice of three is open
    var choosing by rememberSaveable { mutableStateOf<Secret?>(null) }
    val gone = LocalGone.current
    fun way(secret: Secret) = if (!secrets.hide(secret)) Hiding.SHOW else if (secret in gone) Hiding.GONE else Hiding.DOTS
    fun hide(secret: Secret, hidden: Boolean, gone: Boolean = false) {
        val set = { scope.launch { store.setHides(secret, hidden, gone) }; Unit }
        if (hidden || on) set() else reveal(set)
    }
    fun makeCode() { scope.launch { code = store.newCode() } }
    code?.let { return CodePage(it) { code = null } }
    Page(stringResource(R.string.lock), nav) {
        part("sample") { Sample(secrets, gone) }
        part("dots") { Head(stringResource(R.string.hide_money), stringResource(R.string.hide_money_note)) }
        rows("dots", listOf(
            { Line(stringResource(R.string.salary), onTap = { choosing = Secret.SALARY }) { Value(stringResource(way(Secret.SALARY).title)) } },
            { Line(stringResource(R.string.total_and_balances), onTap = { choosing = Secret.BALANCE }) { Value(stringResource(way(Secret.BALANCE).title)) } },
            { SwitchRow(stringResource(R.string.everything), stringResource(R.string.hiding_dots), Secret.ALL in secrets) { hide(Secret.ALL, it); if (it) offer() } },
            // With the PIN you've just given it, or while nothing's hidden, there's nobody to ask
            { Line(stringResource(R.string.hide_accounts), onTap = { if (on || away.all.isEmpty()) { away.show(true); accounts = true } else away.reveal { accounts = true } }) { data.accounts.count { it.id in away.all }.let { if (it > 0) Count(it) } } },
        ))
        if (!on && (secrets - Secret.ACCOUNT).isNotEmpty()) item("warning") { PageNote(R.string.hide_needs_pin, colours.short) }
        card("lock", R.string.lock_head, R.string.lock_page_note, rows = listOfNotNull(
            { SwitchRow(stringResource(R.string.pin_lock), null, on) { if (it) newPin() else scope.launch { store.setPin(null) } } },
            if (on && finger) ({ SwitchRow(stringResource(R.string.fingerprint), null, setup.fingerprint) { if (it) touch { scope.launch { store.setFingerprint(true) } } else scope.launch { store.setFingerprint(false) } } }) else null,
            if (on) ({ Line(stringResource(R.string.lock_after), onTap = { after = true }) { TIMES.firstOrNull { it.first == setup.afterSeconds }?.let { Value(stringResource(it.second)) } } }) else null,
            if (on) ({ Line(stringResource(R.string.pin_change), onTap = newPin) }) else null,
            if (on) ({ Line(stringResource(R.string.recovery_code), onTap = { if (setup.hasCode) renew = true else makeCode() }) { if (!setup.hasCode) Value(stringResource(R.string.recovery_none)) } }) else null,
            { Line(stringResource(R.string.reports), onTap = { nav.open(SettingsPlace(SettingsPage.REPORTS)) }) { if (reports != null) Value(stringResource(if (reports.away) R.string.out_of_sight else if (reports.pin && on) R.string.asks_pin else R.string.shown)) } },
        ))
    }
    // Leaving the app hides their names again, and this with them
    if (accounts && away.seen) Sheet({ accounts = false; away.show(false) }) {
        SheetTitle(stringResource(R.string.hide_accounts))
        Text(stringResource(R.string.hide_account_detail), Modifier.padding(top = 4.dp, bottom = 8.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        data.accounts.filter { it.kind != "cash" }.forEach { a -> SwitchRow(texts.account(a.id), null, a.id in away.all, 0.dp) { scope.launch { store.hideAccount(a.id, it) } } }
    }
    choosing?.let { secret ->
        ChoiceSheet(stringResource(if (secret == Secret.SALARY) R.string.salary else R.string.total_and_balances), Hiding.entries.map { it to stringResource(it.title) }, way(secret), { choosing = null }) {
            hide(secret, it != Hiding.SHOW, it == Hiding.GONE)
            // A balance before payday and after it tells the salary
            if (it != Hiding.SHOW) { if (secret == Secret.BALANCE || secrets.hide(Secret.BALANCE)) offer() else balancesToo = true }
        }
    }
    if (after) ChoiceSheet(stringResource(R.string.lock_after), TIMES.map { (seconds, name) -> seconds to stringResource(name) }, setup.afterSeconds, { after = false }) { scope.launch { store.setLockAfter(it) } }
    if (balancesToo) Question(stringResource(R.string.balances_too), { balancesToo = false; offer() }, stringResource(R.string.balances_too_body), R.string.hide_too, R.string.not_now) {
        balancesToo = false
        // The same way as the salary was just now
        hide(Secret.BALANCE, true, Secret.SALARY in gone)
        offer()
    }
    // The old one, written down somewhere, would stop working without a word
    if (renew) Question(stringResource(R.string.recovery_renew), { renew = false }, stringResource(R.string.recovery_renew_body), R.string.recovery_renew_yes, R.string.cancel) { renew = false; makeCode() }
}

/** The ways to keep something: as it is, as dots that a tap shows, or not there at all (owner, 27 Dec). */
private enum class Hiding(@StringRes val title: Int) { SHOW(R.string.hiding_show), DOTS(R.string.hiding_dots), GONE(R.string.hiding_gone) }

private val TIMES = listOf(0 to R.string.lock_0, 30 to R.string.lock_30, 60 to R.string.lock_60, 300 to R.string.lock_300)

/** Made-up money that shows what each switch below hides. */
@Composable
private fun Sample(secrets: Set<Secret>, gone: Set<Secret>) = Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp).border(1.dp, colours.rule2, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 4.dp)) {
    listOfNotNull(
        Triple(R.string.salary, 4_000_000L, secrets.hide(Secret.SALARY)).takeIf { Secret.SALARY !in gone }, Triple(R.string.sample_total, 4_850_000L, secrets.hide(Secret.BALANCE)).takeIf { Secret.BALANCE !in gone }, Triple(R.string.sample_tea, 6_000L, Secret.ALL in secrets),
    ).forEachIndexed { i, (name, minor, hidden) ->
        if (i > 0) HorizontalDivider(color = colours.rule)
        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).semantics(mergeDescendants = true) {}, Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(stringResource(name), style = MaterialTheme.typography.bodyMedium)
            Text(Money(minor).text(lang).let { if (hidden) it.dotted() else it }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}

/** Settings > Lock > a new PIN. Settings asked who you are before the Lock page opened. */
@Composable
internal fun PinPage(store: Settings, onOpen: () -> Unit, nav: Nav) = NewPin(store, onOpen, nav.back) { IconButton(nav.back) { Glyph(R.drawable.ic_back, stringResource(R.string.back), Modifier.size(24.dp), Band.ink) } }
