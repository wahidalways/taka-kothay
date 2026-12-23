package io.github.wahidalways.takakothay.ui

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.data.LockSetup
import io.github.wahidalways.takakothay.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// App lock (R43, design/mockups/02-first-open.html lock, locked and forgot; 09-settings.html lock).

private const val DIGITS = 4

/** A sensor Android trusts, with a finger on it. A phone's face unlock that a photo could fool doesn't count (my call). */
@Composable
private fun hasFingerprint(): Boolean {
    val context = LocalContext.current
    return remember { BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS }
}

/** What stands in for the app until the PIN or a fingerprint opens it. */
@Composable
fun LockScreen(setup: LockSetup, store: Settings, onFingerprint: () -> Unit, onOpen: () -> Unit) {
    val scope = rememberCoroutineScope()
    val finger = setup.fingerprint && hasFingerprint()
    val until = store.pinWait.collectAsState(0L).value
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until) { do { now = System.currentTimeMillis(); delay(500) } while (store.waiting(until, now)) }
    var typed by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    val waiting = !checking && store.waiting(until, now)
    var wrong by remember { mutableStateOf(false) }
    var forgot by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 48.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                Text(stringResource(R.string.app_name), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                val says = when {
                    waiting -> stringResource(R.string.pin_wait, ((until - now + 999) / 1000).lakh(lang))
                    wrong -> stringResource(R.string.pin_wrong)
                    else -> stringResource(R.string.pin_enter)
                }
                // The seconds counting down aren't read out one by one
                Text(says, Modifier.semantics { if (!waiting) liveRegion = LiveRegionMode.Polite }, colours.ink2, textAlign = TextAlign.Center)
                Dots(typed.length, Modifier.padding(vertical = 24.dp))
                if (finger) {
                    IconButton(onFingerprint, Modifier.size(56.dp).background(colours.card, CircleShape)) { Glyph(R.drawable.ic_fingerprint, stringResource(R.string.fingerprint), Modifier.size(28.dp)) }
                    Text(stringResource(R.string.pin_or_finger), color = colours.ink2, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                PinPad(typed, !checking && !waiting) { pin ->
                    typed = pin
                    wrong = false
                    if (pin.length == DIGITS) {
                        checking = true
                        scope.launch {
                            if (store.tryPin(pin)) onOpen() else wrong = true
                            typed = ""
                            checking = false
                        }
                    }
                }
                QuietButton(stringResource(R.string.pin_forgot), Modifier.navigationBarsPadding().padding(bottom = 8.dp)) { forgot = true }
            }
        }
    }
    if (forgot) Notice(R.string.pin_forgot_title, stringResource(R.string.pin_forgot_body)) { forgot = false }
}

/** `.pins`: one dot for each digit, never the digits. */
@Composable
private fun Dots(n: Int, modifier: Modifier = Modifier) {
    val said = stringResource(R.string.pin_dots, n.toLong().lakh(lang), DIGITS.toLong().lakh(lang))
    Row(modifier.clearAndSetSemantics { contentDescription = said; liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(24.dp)) {
        repeat(DIGITS) { Box(Modifier.size(16.dp).then(if (it < n) Modifier.background(colours.ink, CircleShape) else Modifier.border(1.5.dp, colours.ink2, CircleShape))) }
    }
}

@Composable
private fun PinPad(typed: String, live: Boolean, onChange: (String) -> Unit) =
    NumberPad({ if (live && typed.length < DIGITS) onChange(typed + it) }, { if (live) onChange(typed.dropLast(1)) }, pin = true)

/** A new PIN, typed twice, in setup and in Settings. Then the fingerprint, if the phone has one. */
@Composable
private fun NewPin(store: Settings, onOpen: () -> Unit, onDone: () -> Unit, page: @Composable (body: String, dots: @Composable () -> Unit, pad: @Composable () -> Unit) -> Unit) {
    // Leaving the page stops it, so it can't go back twice
    val scope = rememberCoroutineScope()
    // Never saved with the screen, so a PIN isn't left in the phone's own notes about the app
    var first by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var differ by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val finger = hasFingerprint()
    page(
        stringResource(if (differ) R.string.pin_differ else if (first != null) R.string.pin_again else if (finger) R.string.lock_body_finger else R.string.lock_body),
        { Box(Modifier.fillMaxWidth(), Alignment.Center) { Dots(typed.length, Modifier.padding(vertical = 24.dp)) } },
        {
            PinPad(typed, !saving && !asking) { pin ->
                typed = pin
                differ = false
                if (pin.length == DIGITS) when (first) {
                    null -> { first = pin; typed = "" }
                    pin -> {
                        saving = true
                        // First, or the new lock would shut this page
                        onOpen()
                        scope.launch { store.setPin(pin); if (finger) asking = true else onDone() }
                    }
                    else -> { first = null; typed = ""; differ = true }
                }
            }
        },
    )
    if (asking) Question(stringResource(R.string.fingerprint_ask), { onDone() }, stringResource(R.string.fingerprint_ask_body), no = R.string.not_now) { scope.launch { store.setFingerprint(true); onDone() } }
}

/** Setup's last step (flow A1 step 8). */
@Composable
fun LockSetupStep(store: Settings, onOpen: () -> Unit, onDone: () -> Unit) = NewPin(store, onOpen, onDone) { body, dots, pad ->
    SetupPage(LOCK_STEP, stringResource(R.string.lock_title), body, onBack = null, onSkip = onDone, skip = R.string.not_now, pad = pad) {
        dots()
        Note(R.string.lock_note)
    }
}

/** Settings > Lock. */
@Composable
internal fun LockPage(store: Settings, scope: CoroutineScope, nav: Nav) {
    val setup = store.lock.collectAsState(null).value ?: return
    val finger = hasFingerprint()
    val on = setup.pin != null
    val newPin = { nav.open(SettingsPlace(SettingsPage.PIN)) }
    Page(stringResource(R.string.lock), nav) {
        card("lock", rows = listOfNotNull(
            { SwitchRow(stringResource(R.string.pin_lock), stringResource(R.string.pin_lock_detail), on) { if (it) newPin() else scope.launch { store.setPin(null) } } },
            if (on) ({ Line(stringResource(R.string.pin_change), onTap = newPin) }) else null,
            if (on && finger) ({ SwitchRow(stringResource(R.string.fingerprint), stringResource(R.string.fingerprint_detail), setup.fingerprint) { scope.launch { store.setFingerprint(it) } } }) else null,
            if (on) ({
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.lock_after), Modifier.padding(end = 12.dp, top = 8.dp))
                    Segments(listOf(30 to stringResource(R.string.lock_30), 60 to stringResource(R.string.lock_60), 300 to stringResource(R.string.lock_300)), setup.afterSeconds) { scope.launch { store.setLockAfter(it) } }
                }
            }) else null,
        ))
        item("note") { Note(R.string.lock_page_note) }
    }
}

/** Settings > Lock > a new PIN. The old one isn't asked for: a fingerprint may have opened the app because it's forgotten (flow H4). */
@Composable
internal fun PinPage(store: Settings, onOpen: () -> Unit, nav: Nav) = NewPin(store, onOpen, nav.back) { body, dots, pad ->
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.pin_new), nav.back)
        val tight = tightForPad()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Text(body, Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, colours.ink2)
            dots()
            Note(R.string.lock_note)
            if (tight) pad()
        }
        if (!tight) pad()
    }
}
