package io.github.wahidalways.takakothay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.lifecycleScope
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.Theme
import io.github.wahidalways.takakothay.data.countCash
import io.github.wahidalways.takakothay.data.setOwn
import io.github.wahidalways.takakothay.data.startCashWallet
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.ui.Accounts
import io.github.wahidalways.takakothay.ui.Ask
import io.github.wahidalways.takakothay.ui.Blocked
import io.github.wahidalways.takakothay.ui.CashNow
import io.github.wahidalways.takakothay.ui.FoundSms
import io.github.wahidalways.takakothay.ui.Frame
import io.github.wahidalways.takakothay.ui.Later
import io.github.wahidalways.takakothay.ui.Look
import io.github.wahidalways.takakothay.ui.MoneyText
import io.github.wahidalways.takakothay.ui.Panel
import io.github.wahidalways.takakothay.ui.Reading
import io.github.wahidalways.takakothay.ui.SettingsScreen
import io.github.wahidalways.takakothay.ui.Welcome
import io.github.wahidalways.takakothay.ui.colours
import io.github.wahidalways.takakothay.ui.isDark
import io.github.wahidalways.takakothay.ui.lang
import io.github.wahidalways.takakothay.ui.name
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// AppCompat, for the app's own language on Android 8–12 (07 section 5). It decides which step of first open shows (flow A1), then the app frame.
class MainActivity : AppCompatActivity() {
    private enum class Step { WELCOME, ASK, BLOCKED, READING, FOUND, ACCOUNTS, CASH, MAIN }

    private var box by mutableStateOf<AppContainer?>(null)
    private var step by mutableStateOf<Step?>(null)
    private var hasSms by mutableStateOf(false)
    private var canAskAgain = false
    private var fromBanner by mutableStateOf(false)

    private val askSms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        // Allow was tapped twice: Android answers the second tap with nothing while its popup is still open
        if (answers.isNotEmpty()) lifecycleScope.launch {
            val c = container()
            c.settings.setSmsAsked()
            hasSms = smsGranted()
            when {
                hasSms -> refresh()
                // No popup came: refused twice, or Android 15's restricted setting for a downloaded APK (flow A2, 07 section 9).
                // A second refusal flips the flag too, but there the popup did show.
                !canAskAgain && !shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS) -> step = Step.BLOCKED
                else -> step = Step.MAIN
            }
        }
    }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // A new language or a turned phone makes a new screen; it carries on at the same step
        step = savedInstanceState?.getString(STEP)?.let(Step::valueOf)
        fromBanner = savedInstanceState?.getBoolean(FROM_BANNER) ?: false
        setContent {
            val c = box ?: return@setContent
            val theme = c.settings.theme.collectAsState(null).value ?: return@setContent
            val dark = isDark(theme)
            // The status bar's icons follow the app's theme, which can differ from the phone's
            val onBand = step == Step.WELCOME
            LaunchedEffect(dark, onBand) {
                fun bar(dark: Boolean) = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bar(dark || onBand), bar(dark))
            }
            Look(dark) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                        when (step) {
                            Step.WELCOME -> Welcome { chosen ->
                                step = Step.ASK
                                // The phone's own language stays "the phone's language" in Settings
                                if (chosen != shownLanguage()) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(chosen))
                            }
                            Step.ASK -> Ask(first = !fromBanner, onBack = { step = if (fromBanner) Step.MAIN else Step.WELCOME }) {
                                canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)
                                askSms.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                            }
                            Step.BLOCKED -> Blocked(onOpen = ::openAppInfo, onLater = { step = Step.MAIN })
                            Step.READING -> {
                                val state = c.sync.import.collectAsState().value
                                LaunchedEffect(state.finished) { if (state.finished) step = Step.FOUND }
                                Reading(state) { c.scope.launch { c.sync.firstImport() } }
                            }
                            Step.FOUND -> loaded { c.sync.found() }?.let { found -> FoundSms(found) { go { if (c.db.dao().accountLines().isEmpty()) Step.CASH else Step.ACCOUNTS } } }
                            Step.ACCOUNTS -> loaded { c.db.dao().accountLines() }?.let { lines ->
                                Accounts(lines, c.senders, onBack = { step = Step.FOUND }) { own -> go { c.db.setOwn(own); Step.CASH } }
                            }
                            Step.CASH -> CashNow(onBack = { go { if (c.db.dao().accountLines().isEmpty()) Step.FOUND else Step.ACCOUNTS } }) { taka ->
                                go {
                                    val now = System.currentTimeMillis()
                                    if (taka == null) c.db.startCashWallet(now) else c.db.countCash(taka * 100, now)
                                    c.settings.setSetupDone()
                                    Step.MAIN
                                }
                            }
                            Step.MAIN -> Main(c) { c.scope.launch { c.settings.setTheme(it) } }
                            null -> {}
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STEP, step?.name)
        outState.putBoolean(FROM_BANNER, fromBanner)
    }

    /** Saves what a step asked, then shows the next one. */
    private fun go(save: suspend () -> Step) {
        lifecycleScope.launch { step = save() }
    }

    @Composable
    private fun <T : Any> loaded(load: suspend () -> T): T? = produceState<T?>(null) { value = load() }.value

    private fun shownLanguage() = if (resources.configuration.locales[0].language == "bn") "bn" else "en"

    @Composable
    private fun Main(c: AppContainer, onTheme: (Theme) -> Unit) {
        val banner = @Composable { if (!hasSms) SmsOff { fromBanner = true; step = Step.ASK } }
        Frame(
            home = { banner(); Later() },
            entries = {
                banner()
                Entries(remember(c) { c.db.dao().entryLines() }.collectAsState(null).value ?: return@Frame, c.senders)
            },
            settings = { SettingsScreen(c.settings.theme.collectAsState(null).value ?: return@Frame, onTheme) },
        )
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { refresh() }
    }

    /** Each open: the first import once SMS is allowed, else the catch-up (R4), which also reads a new sender's 6 months (R6). */
    private suspend fun refresh() {
        val c = container()
        hasSms = smsGranted()
        val asked = c.settings.smsAsked()
        val imported = c.settings.firstImportDone()
        when {
            !asked && !imported -> if (step == null) step = Step.WELCOME
            !hasSms -> if (step == null || step == Step.READING) step = Step.MAIN
            !imported -> {
                // The notification popup follows on the same screen, also when SMS was allowed in App info: the
                // fake-SMS warning needs it (07 decision 1). Not again when the screen turns during the import.
                if (step != Step.READING && c.sync.import.value.total == 0 && Build.VERSION.SDK_INT >= 33) {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                step = Step.READING
                c.scope.launch { c.sync.firstImport() }
            }
            else -> {
                if (step !in AFTER_IMPORT) step = if (c.settings.setupDone()) Step.MAIN else Step.FOUND
                c.scope.launch { c.sync.catchUp(c.alerts::fake) }
            }
        }
    }

    // The container parses the rule files, so it's built off the main thread
    private suspend fun container(): AppContainer = box ?: withContext(Dispatchers.IO) { applicationContext.container }.also { box = it }

    private companion object {
        const val STEP = "step"
        const val FROM_BANNER = "fromBanner"
        val AFTER_IMPORT = setOf(Step.FOUND, Step.ACCOUNTS, Step.CASH, Step.MAIN)
    }

    private fun smsGranted() = listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
        .all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun openAppInfo() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
}

/** Flow A2's banner while SMS access is off; a tap shows the explanation again. */
@Composable
private fun SmsOff(onTap: () -> Unit) = Panel(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), PaddingValues()) {
    Text(stringResource(R.string.sms_off_banner), Modifier.fillMaxWidth().clickable(onClick = onTap).padding(16.dp))
}

/** The plain list that becomes the Entries tab in M1.9. */
@Composable
private fun Entries(lines: List<EntryLine>, senders: Map<String, Sender>) {
    if (lines.isEmpty()) {
        Text(stringResource(R.string.no_entries), Modifier.padding(horizontal = 20.dp), colours.ink2)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
        itemsIndexed(lines, key = { _, e -> e.id }) { i, e ->
            val account = senders[e.senderId]?.name(lang) ?: stringResource(R.string.cash)
            val at = Instant.ofEpochMilli(e.occurredAt)
            val top = if (i == 0) 16.dp else 0.dp
            val bottom = if (i == lines.lastIndex) 16.dp else 0.dp
            Column(Modifier.clip(RoundedCornerShape(top, top, bottom, bottom)).background(colours.card).padding(horizontal = 16.dp)) {
                if (i > 0) HorizontalDivider(color = colours.rule)
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            e.who ?: when (e.type) {
                                EntryKind.CASH_FROM_ELSEWHERE -> stringResource(R.string.cash_elsewhere)
                                EntryKind.CASH_NOT_ITEMISED -> stringResource(R.string.cash_not_itemised)
                                else -> account
                            },
                        )
                        Text("$account · ${at.dhakaDate().shortText(lang)}, ${at.dhakaTime().text(lang)}", color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                    }
                    val out = e.direction == Direction.OUT
                    MoneyText(Money(if (out) -e.amountMinor else e.amountMinor, e.currency), color = if (out) colours.ink else colours.accText, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
