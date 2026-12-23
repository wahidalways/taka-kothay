package io.github.wahidalways.takakothay.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.MainActivity
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.BackupFile
import io.github.wahidalways.takakothay.data.BackupProblem
import io.github.wahidalways.takakothay.data.Backups
import io.github.wahidalways.takakothay.data.Settings
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Backup and restore (R48, R56, flows H2 and H3; design/mockups/09-settings: backup, restore, password).

private const val SHORTEST = 8

@Composable
internal fun BackupPage(backups: Backups, store: Settings, texts: EntryTexts, scope: CoroutineScope, nav: Nav) {
    val last = store.lastBackup.collectAsState(null).value
    val locked = store.backupKey.collectAsState("").value
    // The first Back up now asks for a password, then goes on
    var asking by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var saving by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val (saved, failed, changed) = Triple(stringResource(R.string.backup_saved), stringResource(R.string.backup_failed), stringResource(R.string.password_changed))
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { to ->
        if (to != null) {
            saving = true
            scope.launch {
                val done = context.backUp(backups, store, to)
                saving = false
                nav.undoable(if (done) saved else failed, {}, null)
            }
        }
    }
    val restore = restorePicker(backups)
    val page = rememberCoroutineScope()

    Page(stringResource(R.string.backup), nav) {
        if (last != null) item("last") {
            Panel(Modifier.padding(top = 4.dp)) {
                Text(
                    if (saving) stringResource(R.string.backup_saving) else if (last == 0L) stringResource(R.string.backup_never) else stringResource(R.string.backup_last, texts.at(last)),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium,
                )
                Text(stringResource(R.string.backup_what), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
                FlowRow(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) {
                    MainButton(stringResource(R.string.backup_now)) {
                        if (!saving) page.launch { if (backups.key() == null) asking = true else save.launch(Backups.fileName()) }
                    }
                    SecondButton(stringResource(R.string.restore), onClick = restore)
                }
            }
        }
        if (!locked.isNullOrEmpty()) card("password", R.string.password, R.string.password_warning, listOf { Line(stringResource(R.string.password_change), stringResource(R.string.password_older), onTap = { asking = false }) })
    }
    asking?.let { thenSave ->
        PasswordSheet(stringResource(if (locked.isNullOrEmpty()) R.string.password_choose else R.string.password_change), onClose = { asking = null }) { password ->
            backups.setPassword(password)
            asking = null
            if (thenSave) save.launch(Backups.fileName()) else nav.undoable(changed, {}, null)
        }
    }
}

/** False, with nothing left behind, when it couldn't be saved. */
private suspend fun Context.backUp(backups: Backups, store: Settings, to: Uri): Boolean = withContext(Dispatchers.IO) {
    try {
        val key = backups.key() ?: throw IOException("no key")
        val language = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val at = (contentResolver.openOutputStream(to, "wt") ?: throw IOException("no stream")).use { backups.make(key, language, it) }
        store.setLastBackup(at)
        true
    } catch (e: Exception) {
        Log.w("TakaKothay", "backup: ${e.javaClass.name}")
        // Half a file would look like a backup
        runCatching { DocumentsContract.deleteDocument(contentResolver, to) }
        false
    }
}

@Composable
private fun PasswordSheet(title: String, onClose: () -> Unit, onDone: suspend (String) -> Unit) = Sheet(onClose, held = true) {
    // Not kept when the screen turns: a password is never written down
    var one by remember { mutableStateOf("") }
    var two by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    SheetTitle(title)
    Text(stringResource(R.string.password_warning), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    Field(R.string.password_new) { Well { Typing(one, stringResource(R.string.password_least), { one = it; problem = null }, password = true) } }
    Field(R.string.password_again) { Well { Typing(two, "", { two = it; problem = null }, password = true) } }
    Problem(problem)
    MainButton(stringResource(if (busy) R.string.wait else R.string.save), Modifier.fillMaxWidth().padding(top = 20.dp)) {
        problem = if (one.length < SHORTEST) R.string.password_short else if (one != two) R.string.password_differs else null
        if (problem == null && !busy) {
            busy = true
            scope.launch { onDone(one) }
        }
    }
}

@Composable
private fun Problem(@StringRes text: Int?) {
    if (text != null) Text(stringResource(text), Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
}

/** Call what it gives to pick a backup; the sheet that asks its password follows (flow H3). */
@Composable
fun restorePicker(backups: Backups): () -> Unit {
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked = it }
    picked?.let { RestoreSheet(backups, it) { picked = null } }
    // Any kind: file apps don't know what a .tkb is
    return { pick.launch(arrayOf("*/*")) }
}

@Composable
private fun RestoreSheet(backups: Backups, from: Uri, onClose: () -> Unit) = Sheet(onClose) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    // Entries you added that aren't in the file, once it's open
    var lost by remember { mutableStateOf<Int?>(null) }
    suspend fun <T> file(use: suspend (InputStream) -> T): T? = withContext(Dispatchers.IO) {
        try {
            (context.contentResolver.openInputStream(from) ?: throw IOException("no stream")).use { use(it) }
        } catch (e: BackupProblem) {
            problem = when (e.why) {
                BackupProblem.Why.NOT_A_BACKUP -> R.string.restore_not_one
                BackupProblem.Why.NEWER_APP -> R.string.restore_newer
                BackupProblem.Why.WRONG_PASSWORD -> R.string.restore_wrong
                BackupProblem.Why.DAMAGED -> R.string.restore_damaged
            }
            null
        } catch (e: Exception) {
            // Only the error's kind, as anywhere
            Log.w("TakaKothay", "restore: ${e.javaClass.name}")
            problem = R.string.restore_unread
            null
        }
    }
    fun restore() = try {
        backups.restore()
        context.startAgain()
    } catch (e: IOException) {
        problem = R.string.restore_unread
        busy = false
    }
    val madeAt = produceState<Long?>(null) { value = file { BackupFile.madeAt(it) } }.value

    SheetTitle(stringResource(R.string.restore_title))
    val gone = lost
    if (gone != null) {
        Text(pluralStringResource(R.plurals.restore_lost, gone, gone.toLong().lakh(lang)), Modifier.padding(top = 8.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        Problem(problem)
        MainButton(stringResource(R.string.restore_anyway), Modifier.fillMaxWidth().padding(top = 20.dp)) { if (!busy) { busy = true; restore() } }
        QuietButton(stringResource(R.string.cancel), Modifier.fillMaxWidth().padding(top = 4.dp), onClose)
        return@Sheet
    }
    if (madeAt != null) {
        Text(stringResource(R.string.restore_from, Instant.ofEpochMilli(madeAt).let { it.dhakaDate().dayMonth(lang) + " " + (if (lang == Lang.BN) it.dhakaDate().year.toString().toBanglaDigits() else it.dhakaDate().year) + ", " + it.dhakaTime().text(lang) }), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.restore_body), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        Field(R.string.password) { Well { Typing(password, "", { password = it; problem = null }, password = true) } }
    }
    Problem(problem)
    if (madeAt != null) MainButton(stringResource(if (busy) R.string.wait else R.string.restore), Modifier.fillMaxWidth().padding(top = 20.dp)) {
        if (password.isNotEmpty() && !busy) {
            busy = true
            scope.launch {
                val missing = file { backups.open(it, password) }
                if (missing == 0) restore() else { lost = missing; busy = false }
            }
        }
    }
}

/** The database can only change places while nothing has it open, so the app starts anew. */
private fun Context.startAgain() {
    startActivity(Intent.makeRestartActivityTask(ComponentName(this, MainActivity::class.java)))
    Runtime.getRuntime().exit(0)
}
