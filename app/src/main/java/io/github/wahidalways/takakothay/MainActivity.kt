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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.Theme
import io.github.wahidalways.takakothay.reading.SmsSync
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.ui.Frame
import io.github.wahidalways.takakothay.ui.Later
import io.github.wahidalways.takakothay.ui.Look
import io.github.wahidalways.takakothay.ui.MainButton
import io.github.wahidalways.takakothay.ui.MoneyText
import io.github.wahidalways.takakothay.ui.Panel
import io.github.wahidalways.takakothay.ui.QuietButton
import io.github.wahidalways.takakothay.ui.SettingsScreen
import io.github.wahidalways.takakothay.ui.colours
import io.github.wahidalways.takakothay.ui.isDark
import io.github.wahidalways.takakothay.ui.lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

// AppCompat, for the app's own language on Android 8–12 (07 section 5). First open gets its real screens in M1.8.
class MainActivity : AppCompatActivity() {
    private enum class Step { ASK, BLOCKED, READING, MAIN }

    private var box by mutableStateOf<AppContainer?>(null)
    private var step by mutableStateOf<Step?>(null)
    private var hasSms by mutableStateOf(false)
    private var canAskAgain = false
    private var fromBanner by mutableStateOf(false)

    private val askSms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        lifecycleScope.launch {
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
        setContent {
            val c = box ?: return@setContent
            val theme = c.settings.theme.collectAsState(null).value ?: return@setContent
            val dark = isDark(theme)
            // The status bar's icons follow the app's theme, which can differ from the phone's
            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            Look(dark) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                        when (step) {
                            Step.ASK -> {
                                BackHandler(fromBanner) { step = Step.MAIN }
                                Ask {
                                    canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)
                                    askSms.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                                }
                            }
                            Step.BLOCKED -> Blocked(onOpen = ::openAppInfo, onLater = { step = Step.MAIN })
                            Step.READING -> Reading(c.sync.import.collectAsState().value, onRetry = { c.scope.launch { c.sync.firstImport() } }) { step = Step.MAIN }
                            Step.MAIN -> Main(c) { c.scope.launch { c.settings.setTheme(it) } }
                            null -> {}
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Main(c: AppContainer, onTheme: (Theme) -> Unit) {
        val senders = remember(c) { c.files.entries.mapNotNull { (file, rules) -> rules.sender?.let { file.removeSuffix(".toml") to it } }.toMap() }
        val banner = @Composable { if (!hasSms) SmsOff { fromBanner = true; step = Step.ASK } }
        Frame(
            home = { banner(); Later() },
            entries = {
                banner()
                Entries(remember(c) { c.db.dao().entryLines() }.collectAsState(null).value ?: return@Frame, senders)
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
        when {
            !hasSms -> if (step == null) step = if (c.settings.smsAsked()) Step.MAIN else Step.ASK
            !c.settings.firstImportDone() -> {
                // The notification popup follows on the same screen, also when SMS was allowed in App info: the
                // fake-SMS warning needs it (07 decision 1). Not again when the screen turns during the import.
                if (step != Step.READING && c.sync.import.value.total == 0 && Build.VERSION.SDK_INT >= 33) {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                step = Step.READING
                c.scope.launch { c.sync.firstImport() }
            }
            else -> {
                if (step != Step.READING) step = Step.MAIN
                c.scope.launch { c.sync.catchUp(c.alerts::fake) }
            }
        }
    }

    // The container parses the rule files, so it's built off the main thread
    private suspend fun container(): AppContainer = box ?: withContext(Dispatchers.IO) { applicationContext.container }.also { box = it }

    private fun smsGranted() = listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
        .all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun openAppInfo() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
}

@Composable
private fun Page(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
}

@Composable
private fun Fact(title: Int, detail: Int) {
    Column {
        Text(stringResource(title), style = MaterialTheme.typography.labelLarge)
        Text(stringResource(detail), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Title(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)

/** Flow A1 step 2: why SMS access is needed and that nothing leaves the phone (R1). */
@Composable
private fun Ask(onAllow: () -> Unit) = Page {
    Title(stringResource(R.string.sms_title))
    Text(stringResource(R.string.sms_intro))
    Fact(R.string.sms_reads, R.string.sms_reads_detail)
    Fact(R.string.sms_never_sends, R.string.sms_never_sends_detail)
    Fact(R.string.sms_online, R.string.sms_online_detail)
    Text(stringResource(R.string.sms_popup_note), style = MaterialTheme.typography.bodyMedium)
    MainButton(stringResource(R.string.sms_allow), Modifier.fillMaxWidth(), onAllow)
}

/** No popup came (flow A2 step 3): the steps in App info, including Android 15's restricted setting (07 section 9). */
@Composable
private fun Blocked(onOpen: () -> Unit, onLater: () -> Unit) = Page {
    Title(stringResource(R.string.blocked_title))
    Text(stringResource(R.string.blocked_steps))
    MainButton(stringResource(R.string.open_app_info), Modifier.fillMaxWidth(), onOpen)
    QuietButton(stringResource(R.string.not_now), Modifier.fillMaxWidth(), onLater)
}

/** Flow A1 step 4: a progress bar while 6 months are read (R2), then what was found. */
@Composable
private fun Reading(state: SmsSync.Import, onRetry: () -> Unit, onDone: () -> Unit) = Page {
    val found = state.found
    when {
        state.failed -> {
            Title(stringResource(R.string.failed_title))
            Text(stringResource(R.string.failed_body))
            MainButton(stringResource(R.string.try_again), Modifier.fillMaxWidth(), onRetry)
        }
        found == null -> {
            Title(stringResource(R.string.reading_title))
            Text(stringResource(R.string.reading_body))
            LinearProgressIndicator({ if (state.total == 0) 0f else state.done.toFloat() / state.total }, Modifier.fillMaxWidth(), colours.accText, colours.raised)
            Text(stringResource(R.string.reading_count, state.money.toLong().lakh(lang)))
        }
        found.money == 0 -> {
            Title(stringResource(R.string.none_title))
            Text(stringResource(R.string.none_body))
            MainButton(stringResource(R.string.go_on), Modifier.fillMaxWidth(), onDone)
        }
        else -> {
            Title(stringResource(R.string.found_title, found.money.toLong().lakh(lang)))
            Panel(padding = PaddingValues(horizontal = 16.dp)) {
                found.bySender.forEachIndexed { i, (sender, n) ->
                    if (i > 0) HorizontalDivider(color = colours.rule)
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(sender.name(lang), Modifier.weight(1f))
                        Text(n.toLong().lakh(lang), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (found.unread > 0) Text(stringResource(R.string.found_unread, found.unread.toLong().lakh(lang)), style = MaterialTheme.typography.bodyMedium)
            MainButton(stringResource(R.string.go_on), Modifier.fillMaxWidth(), onDone)
        }
    }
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
            val account = senders[e.senderId]?.name(lang).orEmpty()
            val at = Instant.ofEpochMilli(e.occurredAt)
            val top = if (i == 0) 16.dp else 0.dp
            val bottom = if (i == lines.lastIndex) 16.dp else 0.dp
            Column(Modifier.clip(RoundedCornerShape(top, top, bottom, bottom)).background(colours.card).padding(horizontal = 16.dp)) {
                if (i > 0) HorizontalDivider(color = colours.rule)
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.who ?: account)
                        Text("$account · ${at.dhakaDate().shortText(lang)}, ${at.dhakaTime().text(lang)}", color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                    }
                    val out = e.direction == Direction.OUT
                    MoneyText(Money(if (out) -e.amountMinor else e.amountMinor, e.currency), color = if (out) colours.ink else colours.accText, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private fun Sender.name(lang: Lang) = if (lang == Lang.BN) nameBn else name
