package io.github.wahidalways.takakothay.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import io.github.wahidalways.takakothay.data.Copy
import io.github.wahidalways.takakothay.data.Nightly
import io.github.wahidalways.takakothay.data.Settings
import java.io.File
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
internal fun BackupPage(backups: Backups, nightly: Nightly, store: Settings, texts: EntryTexts, scope: CoroutineScope, nav: Nav) {
    val last = store.lastBackup.collectAsState(null).value
    val locked = store.backupKey.collectAsState("").value
    // Asked again after a change here, and on coming back from the folder picker
    val folder = store.backupFolder.collectAsState(null).value
    val daily = store.backupDaily.collectAsState(null).value
    val google = store.googleCopy.collectAsState(null).value
    val on = produceState<Boolean?>(null, locked, folder, daily) { value = nightly.isOn() }.value
    val copies = produceState(emptyList<Copy>(), last, on) { value = nightly.copies() }.value
    // What goes on once there's a password
    var asking by rememberSaveable { mutableStateOf<After?>(null) }
    // Whoever sets the password can open the copy on another phone, with everything in it
    val prove = LocalProve.current
    var saving by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val (saved, failed, nightFailed) = Triple(stringResource(R.string.backup_saved), stringResource(R.string.backup_failed), stringResource(R.string.night_failed))
    val (changed, renewed) = stringResource(R.string.password_changed) to stringResource(R.string.password_renewed)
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
    fun copyNow(done: String) {
        saving = true
        scope.launch {
            val made = nightly.run(again = true)
            saving = false
            nav.undoable(if (made) done else nightFailed, {}, null)
        }
    }
    val chooseFolder = folderPicker(store, scope) { copyNow(saved) }
    fun turnOn() = page.launch {
        store.setBackupDaily(true)
        if (backups.key() == null) prove { asking = After.NIGHT } else if (!nightly.hasFolder()) chooseFolder() else copyNow(saved)
    }

    Page(stringResource(R.string.backup), nav) {
        if (last != null) item("last") {
            Panel(Modifier.padding(top = 4.dp)) {
                Text(
                    if (saving) stringResource(R.string.backup_saving) else if (last == 0L) stringResource(R.string.backup_never) else stringResource(R.string.backup_last, texts.at(last)),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium,
                )
                Text(stringResource(if (on != true) R.string.backup_what else if (ASKS_FOLDER) R.string.backup_night_chosen else R.string.backup_night), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
                if (copies.isNotEmpty()) Column(Modifier.padding(top = 12.dp).fillMaxWidth().background(colours.raised, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    copies.take(2).forEach { Text(it.name, color = colours.ink2, style = MaterialTheme.typography.bodySmall) }
                    val older = copies.size - 2
                    if (older > 0) Text(stringResource(R.string.backup_older, older.toLong().lakh(lang)), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                }
                FlowRow(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) {
                    MainButton(stringResource(R.string.backup_now)) {
                        if (!saving) page.launch { if (backups.key() == null) prove { asking = After.SAVE } else save.launch(Backups.fileName()) }
                    }
                    SecondButton(stringResource(R.string.restore), onClick = restore)
                }
            }
        }
        if (on != null) card("automatic", R.string.automatic, rows = listOfNotNull(
            // The Google copy is the night's latest, so it stops with it (my call)
            { SwitchRow(stringResource(R.string.night), stringResource(R.string.night_detail), on) { if (it) turnOn() else scope.launch { store.setBackupDaily(false); nightly.setGoogleCopy(false) } } },
            if (on && (google == true || Nightly.canGoogleCopy(context))) ({
                SwitchRow(stringResource(R.string.google), stringResource(R.string.google_detail), google == true) { scope.launch { nightly.setGoogleCopy(it); if (it) copyNow(saved) } }
            }) else null,
        ))
        if (!locked.isNullOrEmpty()) card("password", R.string.password, R.string.password_warning, listOf { Line(stringResource(R.string.password_change), stringResource(R.string.password_older), onTap = { prove { asking = After.CHANGE } }) })
    }
    asking?.let { after ->
        PasswordSheet(stringResource(if (locked.isNullOrEmpty()) R.string.password_choose else R.string.password_change), onClose = { asking = null }) { password ->
            backups.setPassword(password)
            asking = null
            when (after) {
                After.SAVE -> save.launch(Backups.fileName())
                After.NIGHT -> if (nightly.hasFolder()) copyNow(saved) else chooseFolder()
                // Older copies need the old password, so one with the new starts at once
                After.CHANGE -> if (nightly.isOn()) copyNow(renewed) else nav.undoable(changed, {}, null)
            }
        }
    }
}

private enum class After { SAVE, NIGHT, CHANGE }

/** Android 10 and newer let the app write to Documents/Taka Kothay by itself. */
private val ASKS_FOLDER = Build.VERSION.SDK_INT < 29

/** Call what it gives to choose where the nightly copies go, on Android 8 and 9. */
@Composable
private fun folderPicker(store: Settings, scope: CoroutineScope, onChosen: () -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val pick = rememberLauncherForActivityResult(PhoneFolder) { folder ->
        if (folder != null) scope.launch(Dispatchers.Main) {
            resolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            store.setBackupFolder(folder.toString())
            onChosen()
        }
    }
    return { pick.launch(DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:")) }
}

/** Opens at the phone's own storage: Android 8 hides it behind a menu, and starts on an empty Recent page. Its Documents folder may not exist. */
private object PhoneFolder : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?) = super.createIntent(context, input).putExtra("android.content.extra.SHOW_ADVANCED", true)
}

/** Setup's last step (flow A1 step 9). [onDone] says whether a backup can be made now. */
@Composable
fun BackupSetupStep(backups: Backups, nightly: Nightly, store: Settings, onDone: (Boolean) -> Unit) = Box(Modifier.imePadding()) {
    val draft = remember { NewPassword() }
    val scope = rememberCoroutineScope()
    val chooseFolder = folderPicker(store, scope) { onDone(true) }
    val canGoogle = Nightly.canGoogleCopy(LocalContext.current)
    var google by rememberSaveable { mutableStateOf<Boolean?>(null) }
    SetupPage(
        BACKUP_STEP, stringResource(R.string.keep_title), stringResource(if (ASKS_FOLDER) R.string.keep_body_chosen else R.string.keep_body), onBack = null, onSkip = { onDone(false) }, skip = R.string.not_now,
        foot = {
            MainButton(stringResource(if (draft.busy) R.string.wait else R.string.keep_on), Modifier.fillMaxWidth()) {
                if (draft.ready()) scope.launch {
                    backups.setPassword(draft.one)
                    nightly.setGoogleCopy(google == true)
                    draft.busy = false
                    if (ASKS_FOLDER) chooseFolder() else onDone(true)
                }
            }
        },
    ) {
        Panel(padding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) { PasswordFields(draft) }
        Note(R.string.password_warning)
        if (canGoogle) Panel {
            Text(stringResource(R.string.google_ask), fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.google_ask_body), Modifier.padding(top = 4.dp, bottom = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
            Segments(listOf(true to stringResource(R.string.yes), false to stringResource(R.string.no)), google) { google = it }
        }
    }
}

/** False, with nothing left behind, when it couldn't be saved. */
private suspend fun Context.backUp(backups: Backups, store: Settings, to: Uri): Boolean = withContext(Dispatchers.IO) {
    try {
        val key = backups.key() ?: throw IOException("no key")
        val at = (contentResolver.openOutputStream(to, "wt") ?: throw IOException("no stream")).use { backups.make(key, it) }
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
    val draft = remember { NewPassword() }
    val scope = rememberCoroutineScope()
    SheetTitle(title)
    Text(stringResource(R.string.password_warning), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    PasswordFields(draft)
    MainButton(stringResource(if (draft.busy) R.string.wait else R.string.save), Modifier.fillMaxWidth().padding(top = 20.dp)) {
        if (draft.ready()) scope.launch { onDone(draft.one) }
    }
}

/** A password typed twice. Not kept when the screen turns: it's never written down. */
private class NewPassword {
    var one by mutableStateOf("")
    var two by mutableStateOf("")
    var problem by mutableStateOf<Int?>(null)
    var busy by mutableStateOf(false)

    /** True once: from then on it's [busy]. */
    fun ready(): Boolean {
        if (busy) return false
        problem = if (one.length < SHORTEST) R.string.password_short else if (one != two) R.string.password_differs else null
        busy = problem == null
        return busy
    }
}

@Composable
private fun PasswordFields(draft: NewPassword) {
    Field(R.string.password_new) { Well { Typing(draft.one, stringResource(R.string.password_least), { draft.one = it; draft.problem = null }, password = true) } }
    Field(R.string.password_again) { Well { Typing(draft.two, "", { draft.two = it; draft.problem = null }, password = true) } }
    Problem(draft.problem)
}

@Composable
private fun Problem(@StringRes text: Int?) {
    if (text != null) Text(stringResource(text), Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
}

/** Call what it gives to pick a backup; the sheet that asks its password follows (flow H3). [found], the Google copy on a new install, is offered by itself. */
@Composable
fun restorePicker(backups: Backups, found: File? = null): () -> Unit {
    var picked by rememberSaveable { mutableStateOf(found?.takeIf { it.exists() }?.let(Uri::fromFile)) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked = it }
    picked?.let { RestoreSheet(backups, it, it.scheme == "file") { picked = null } }
    // Any kind: file apps don't know what a .tkb is
    return { pick.launch(arrayOf("*/*")) }
}

@Composable
private fun RestoreSheet(backups: Backups, from: Uri, fromGoogle: Boolean, onClose: () -> Unit) = Sheet(onClose) {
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
    suspend fun restore() = try {
        backups.restore(password)
        context.startAgain()
    } catch (e: IOException) {
        problem = R.string.restore_unread
        busy = false
    }
    val madeAt = produceState<Long?>(null) { value = file { BackupFile.madeAt(it) } }.value

    SheetTitle(stringResource(if (fromGoogle) R.string.restore_found else R.string.restore_title))
    val gone = lost
    if (gone != null) {
        Text(pluralStringResource(R.plurals.restore_lost, gone, gone.toLong().lakh(lang)), Modifier.padding(top = 8.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        Problem(problem)
        MainButton(stringResource(R.string.restore_anyway), Modifier.fillMaxWidth().padding(top = 20.dp)) { if (!busy) { busy = true; scope.launch { restore() } } }
        QuietButton(stringResource(R.string.cancel), Modifier.fillMaxWidth().padding(top = 4.dp), onClose)
        return@Sheet
    }
    if (madeAt != null) {
        Text(stringResource(R.string.restore_from, Instant.ofEpochMilli(madeAt).let { it.dhakaDate().dayMonth(lang) + " " + (if (lang == Lang.BN) it.dhakaDate().year.toString().toBanglaDigits() else it.dhakaDate().year) + ", " + it.dhakaTime().text(lang) }), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(if (fromGoogle) R.string.restore_found_body else R.string.restore_body), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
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
