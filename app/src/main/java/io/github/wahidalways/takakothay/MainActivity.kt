package io.github.wahidalways.takakothay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import io.github.wahidalways.takakothay.reading.SmsSync
import io.github.wahidalways.takakothay.sms.Sender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

// SMS in the app (M1.6), plain until the app frame arrives in M1.7 and first open in M1.8.
class MainActivity : ComponentActivity() {
    private enum class Step { ASK, BLOCKED, READING, LIST }

    private var box by mutableStateOf<AppContainer?>(null)
    private var step by mutableStateOf<Step?>(null)
    private var hasSms by mutableStateOf(false)
    private var canAskAgain = false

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
                else -> step = Step.LIST
            }
        }
    }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    val c = box ?: return@Surface
                    val lang = if (LocalConfiguration.current.locales[0].language == "bn") Lang.BN else Lang.EN
                    val senders = remember(c) { c.files.entries.mapNotNull { (file, rules) -> rules.sender?.let { file.removeSuffix(".toml") to it } }.toMap() }
                    Column(Modifier.safeDrawingPadding()) {
                        when (step) {
                            Step.ASK -> Ask {
                                canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)
                                askSms.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                            }
                            Step.BLOCKED -> Blocked(onOpen = ::openAppInfo, onLater = { step = Step.LIST })
                            Step.READING -> Reading(c.sync.import.collectAsState().value, lang, onRetry = { c.scope.launch { c.sync.firstImport() } }) { step = Step.LIST }
                            Step.LIST -> Entries(remember(c) { c.db.dao().entryLines() }.collectAsState(emptyList()).value, hasSms, lang, senders) { step = Step.ASK }
                            null -> {}
                        }
                    }
                }
            }
        }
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
            !hasSms -> if (step == null) step = if (c.settings.smsAsked()) Step.LIST else Step.ASK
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
                if (step != Step.READING) step = Step.LIST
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
}

@Composable
private fun Fact(title: Int, detail: Int) {
    Column {
        Text(stringResource(title), fontWeight = FontWeight.Bold)
        Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Flow A1 step 2: why SMS access is needed and that nothing leaves the phone (R1). */
@Composable
private fun Ask(onAllow: () -> Unit) = Page {
    Text(stringResource(R.string.sms_title), style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.sms_intro))
    Fact(R.string.sms_reads, R.string.sms_reads_detail)
    Fact(R.string.sms_never_sends, R.string.sms_never_sends_detail)
    Fact(R.string.sms_online, R.string.sms_online_detail)
    Text(stringResource(R.string.sms_popup_note), style = MaterialTheme.typography.bodyMedium)
    Button(onAllow, Modifier.fillMaxWidth()) { Text(stringResource(R.string.sms_allow)) }
}

/** No popup came (flow A2 step 3): the steps in App info, including Android 15's restricted setting (07 section 9). */
@Composable
private fun Blocked(onOpen: () -> Unit, onLater: () -> Unit) = Page {
    Text(stringResource(R.string.blocked_title), style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.blocked_steps))
    Button(onOpen, Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_app_info)) }
    TextButton(onLater, Modifier.fillMaxWidth()) { Text(stringResource(R.string.not_now)) }
}

/** Flow A1 step 4: a progress bar while 6 months are read (R2), then what was found. */
@Composable
private fun Reading(state: SmsSync.Import, lang: Lang, onRetry: () -> Unit, onDone: () -> Unit) = Page {
    val found = state.found
    when {
        state.failed -> {
            Text(stringResource(R.string.failed_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.failed_body))
            Button(onRetry, Modifier.fillMaxWidth()) { Text(stringResource(R.string.try_again)) }
        }
        found == null -> {
            Text(stringResource(R.string.reading_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.reading_body))
            LinearProgressIndicator({ if (state.total == 0) 0f else state.done.toFloat() / state.total }, Modifier.fillMaxWidth())
            Text(stringResource(R.string.reading_count, state.money.toLong().lakh(lang)))
        }
        found.money == 0 -> {
            Text(stringResource(R.string.none_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.none_body))
            Button(onDone, Modifier.fillMaxWidth()) { Text(stringResource(R.string.go_on)) }
        }
        else -> {
            Text(stringResource(R.string.found_title, found.money.toLong().lakh(lang)), style = MaterialTheme.typography.headlineSmall)
            found.bySender.forEach { (sender, n) ->
                Row(Modifier.fillMaxWidth()) {
                    Text(sender.name(lang), Modifier.weight(1f))
                    Text(n.toLong().lakh(lang))
                }
                HorizontalDivider()
            }
            if (found.unread > 0) Text(stringResource(R.string.found_unread, found.unread.toLong().lakh(lang)), style = MaterialTheme.typography.bodyMedium)
            Button(onDone, Modifier.fillMaxWidth()) { Text(stringResource(R.string.go_on)) }
        }
    }
}

/** The plain list that becomes the Entries tab in M1.9, with flow A2's banner while SMS access is off. */
@Composable
private fun Entries(lines: List<EntryLine>, hasSms: Boolean, lang: Lang, senders: Map<String, Sender>, onBanner: () -> Unit) {
    if (!hasSms) {
        Card(Modifier.fillMaxWidth().padding(16.dp).clickable(onClick = onBanner)) {
            Text(stringResource(R.string.sms_off_banner), Modifier.padding(16.dp))
        }
    }
    if (lines.isEmpty()) {
        Text(stringResource(R.string.no_entries), Modifier.fillMaxWidth().padding(24.dp))
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(lines, key = { it.id }) { e ->
            val account = senders[e.senderId]?.name(lang).orEmpty()
            val at = Instant.ofEpochMilli(e.occurredAt)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.who ?: account)
                    Spacer(Modifier.height(2.dp))
                    Text("$account · ${at.dhakaDate().shortText(lang)}, ${at.dhakaTime().text(lang)}", style = MaterialTheme.typography.bodySmall)
                }
                Text(Money(if (e.direction == Direction.OUT) -e.amountMinor else e.amountMinor, e.currency).text(lang))
            }
            HorizontalDivider()
        }
    }
}

private fun Sender.name(lang: Lang) = if (lang == Lang.BN) nameBn else name
